// Tests of the performance page's calculations; run with: node --test "docs-tests/**/*.test.mjs"
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

import * as data from '../docs/javascripts/performance-data.mjs';

// Shared with the release summary's tests in Java, so the two cannot drift apart
const shared = '../tools/src/test/resources/io/github/foursource/scoreline/tools/perf/';
const read = (name) => JSON.parse(readFileSync(new URL(shared + name, import.meta.url), 'utf8'));
const example = read('example-history.json');
const expected = read('example-changes.json');
const all = { from: 0, to: example.points.length - 1, sort: 'worst', isGrouped: false, withoutJumps: true };

const keys = (groups) => groups.flatMap((group) => group.rows.map((row) => row.key));
const closeTo = (actual, wanted) => assert.ok(Math.abs(actual - wanted) < 1e-9, `${actual} is not ${wanted}`);

/** A history of releases; each benchmark is a list of values, null where a release lacks it. */
function historyOf(benchmarks) {
  const length = Math.max(...Object.values(benchmarks).map((values) => values.length));
  return {
    benchmarks: Object.fromEntries(
      Object.keys(benchmarks).map((id) => [id, { id, name: `name ${id}`, area: 'Area', parameters: '' }]),
    ),
    points: Array.from({ length }, (_, i) => ({
      kind: 'release',
      name: `v${i + 1}`,
      values: Object.fromEntries(
        Object.entries(benchmarks)
          .filter(([, values]) => values[i])
          .map(([id, values]) => [id, { code: 'A', measuredTime: values[i].time, ...values[i] }]),
      ),
    })),
  };
}

test('T-644 the list agrees with the release summary', () => {
  // T-644: the page and the release summary disagree
  const [{ area, rows }] = data.rows(example, all);
  assert.equal(area, null);
  assert.deepEqual(rows.map((row) => row.key), expected.map((row) => row.key));
  rows.forEach((row, i) => {
    closeTo(row.time.ratio, expected[i].time);
    if ('memory' in expected[i]) {
      closeTo(row.memory.ratio, expected[i].memory);
    } else {
      closeTo(row.memory.bytes, expected[i].memoryBytes);
    }
  });
});

test('T-645 a range has both its ends', () => {
  // T-645: an end is missing; a single point breaks the row
  assert.deepEqual(data.linePoints(example, 'b01', 1, 3).map((entry) => entry.index), [1, 2, 3]);
  const single = data.linePoints(example, 'b03', 2, 2);
  assert.equal(single.length, 1);
  assert.deepEqual(data.change(single, 'time', true), { ratio: 1 });
});

test('T-646 the switch takes the jumps out of the percentage', () => {
  // T-646: the switch works the wrong way round
  const line = data.linePoints(example, 'b02[players=50]', 0, 3);
  closeTo(data.change(line, 'time', true).ratio, 1050 / 1000);
  closeTo(data.change(line, 'time', false).ratio, 3150 / 1000);
  closeTo(data.change(line, 'memory', true).ratio, 2500 / 2000);
  closeTo(data.change(line, 'memory', false).ratio, 7500 / 2000);
  const steady = data.linePoints(example, 'b05', 0, 3);
  assert.deepEqual(data.change(steady, 'time', true), data.change(steady, 'time', false));
});

test('T-647 fields the file leaves out equal the shown ones', () => {
  // T-647: a left-out value is undefined, and the percentage NaN
  const [first] = data.linePoints(example, 'b05', 0, 0);
  assert.equal(first.value.steadyTime, 300);
  assert.equal(first.value.steadyMemory, 600);
  assert.equal(first.value.timeCode, first.value.code);
  const last = data.linePoints(example, 'b03', 3, 3)[0];
  assert.equal(last.value.steadyMemory, 100);
  assert.notEqual(last.value.timeCode, last.value.code);
});

test('T-648 a jump is where the benchmark changed', () => {
  // T-648: one change is drawn twice, or a fair step as a jump
  const jumps = (key, measure) => {
    const line = data.linePoints(example, key, 0, 3);
    return line.slice(1).map((entry, i) => data.isJump(line[i], entry, measure));
  };
  assert.deepEqual(jumps('b03', 'time'), [false, false, false]);
  assert.deepEqual(jumps('b03', 'memory'), [false, false, true]);
  // The nightly run changed; the release after it has the same codes
  assert.deepEqual(jumps('b02[players=10]', 'time'), [true, false, false]);
  assert.deepEqual(jumps('b02[players=10]', 'memory'), [true, false, false]);
});

const ORDERS = {
  worst: ['b9', 'b11', 'b10'],
  best: ['b10', 'b9', 'b11'],
  timeUp: ['b9', 'b10', 'b11'],
  timeDown: ['b11', 'b10', 'b9'],
  memoryUp: ['b11', 'b9', 'b10'],
  memoryDown: ['b10', 'b9', 'b11'],
  name: ['b10', 'b11', 'b9'],
  id: ['b9', 'b10', 'b11'],
};
for (const [sort, order] of Object.entries(ORDERS)) {
  test(`T-649 sorts by ${sort}`, () => {
    // T-649: two orders swapped; sorted as text
    const history = historyOf({
      b11: [{ time: 100, memory: 100 }, { time: 101, memory: 120 }],
      b10: [{ time: 100, memory: 100 }, { time: 110, memory: 60 }],
      b9: [{ time: 100, memory: 100 }, { time: 130, memory: 100 }],
    });
    assert.deepEqual(keys(data.rows(history, { ...all, to: 1, sort })), order);
  });
}

test('T-649 has no other orders', () => {
  // T-649: a new order is not tested
  assert.deepEqual(Object.keys(data.ORDERS), Object.keys(ORDERS));
});

test('T-649 growth from 0 bytes comes first from 8 bytes on', () => {
  // T-649: two benchmarks from 0 bytes end in a random order; a tiny object at the top
  const from0 = (memory) => [{ time: 100, memory: 0 }, { time: 100, memory }];
  const history = historyOf({ b1: from0(7), b2: from0(8), b3: [{ time: 1, memory: 1 }, { time: 900, memory: 1 }], b4: from0(99) });
  assert.deepEqual(keys(data.rows(history, { ...all, to: 1 })), ['b2', 'b4', 'b3', 'b1']);
});

test('T-650 groups by area', () => {
  // T-650: an empty heading; the order is lost in the groups
  const areas = (range) => data.rows(example, { ...all, ...range, isGrouped: true }).map((g) => [g.area, g.rows.map((r) => r.key)]);
  assert.deepEqual(areas({}), [
    ['Client', ['b01']],
    ['Network', ['b04']],
    ['Server', ['b05', 'b06']],
    ['TAB list', ['b02[players=50]', 'b02[players=10]']],
    ['Texts', ['b03']],
  ]);
  assert.deepEqual(areas({ to: 1 }).map(([area]) => area), ['Client', 'Server', 'TAB list', 'Texts']);
});

test('T-651 counts from the first to the last point a benchmark has', () => {
  // T-651: a young benchmark shows no change; an empty row
  closeTo(data.change(data.linePoints(example, 'b04', 0, 3), 'time', true).ratio, 22 / 20);
  closeTo(data.change(data.linePoints(example, 'b05', 0, 3), 'time', true).ratio, 330 / 300);
  assert.ok(!keys(data.rows(example, { ...all, from: 2 })).includes('b05'));
});

test('T-652 a point links to its comparison on GitHub', () => {
  // T-652: a link without a start
  const url = (point) => data.pointUrl('https://example.test/repo', point);
  assert.equal(url({ name: 'v0.5.0', commit: 'abc', comparedWith: 'v0.4.0' }), 'https://example.test/repo/compare/v0.4.0...v0.5.0');
  assert.equal(url({ name: '', commit: 'abc', comparedWith: '012' }), 'https://example.test/repo/compare/012...abc');
  assert.equal(url({ name: 'v0.4.0', commit: 'abc', comparedWith: '' }), null);
});

test('T-653 values have the fitting unit', () => {
  // T-653: the wrong unit at a boundary; "1000 ns"
  assert.deepEqual([999, 999.7, 1000, 25049, 1250000, 5.234, 0].map(data.formatTime), ['999 ns', '1.00 µs', '1.00 µs', '25.0 µs', '1.25 ms', '5.23 ns', '0 ns']);
  assert.deepEqual([0, 24.0001, 936, 999.7, 39384, 2500000].map(data.formatBytes), ['0 B', '24 B', '936 B', '1.00 KB', '39.4 KB', '2.50 MB']);
});

test('T-654 changes have a sign', () => {
  // T-654: "−0 %"; a change shown as ±0 % is red, or red and green are swapped
  assert.deepEqual([1.123, 0.97, 1.004, 0.996].map((ratio) => data.formatChange({ ratio })), ['+12 %', '−3 %', '±0 %', '±0 %']);
  assert.equal(data.formatChange({ bytes: 48 }), '+48 B');
  assert.deepEqual([1.123, 0.97, 1.004, 0.996].map((ratio) => data.rating({ ratio })), ['worse', 'better', 'same', 'same']);
  assert.equal(data.rating({ bytes: 48 }), 'worse');
});

/** One benchmark's line with these bytes, one point each; the time never changes. */
const memoryLine = (...values) => data.linePoints(historyOf({ b1: values.map((memory) => ({ time: 1, memory })) }), 'b1', 0, values.length - 1);

test('T-654 memory from 0 bytes is shown in bytes from 8 bytes on', () => {
  // T-654: "±0 B"; a few bytes are red; a percentage from 0
  const shown = (first, last) => {
    const line = memoryLine(first, last);
    const change = data.change(line, 'memory', true);
    // The tooltip follows the same rule
    assert.equal(data.pointText(line, 1, 'memory')[2], `${data.formatChange(change)} since v1`);
    return [data.formatChange(change), data.rating(change)];
  };
  assert.deepEqual(shown(0, 0), ['±0 %', 'same']);
  assert.deepEqual(shown(0, 7), ['±0 %', 'same']);
  assert.deepEqual(shown(0, 8), ['+8 B', 'worse']);
  assert.deepEqual(shown(0.9, 8), ['+8 B', 'worse']);
  assert.deepEqual(shown(1, 3), ['+200 %', 'worse']);
  assert.deepEqual(shown(24, 0.00001), ['−100 %', 'better']);
});

test('T-647 memory below 1 byte is 0', () => {
  // T-647: what the JVM allocates beside the benchmark is drawn as a line that goes up and down
  const line = memoryLine(0.0000073, 0.0000076, 0.0000176, 0.0000076);
  assert.deepEqual(line.map(({ value }) => [value.memory, value.steadyMemory]), [[0, 0], [0, 0], [0, 0], [0, 0]]);
  assert.equal(data.formatChange(data.change(line, 'memory', true)), '±0 %');
  assert.deepEqual(memoryLine(0.99, 1).map(({ value }) => value.memory), [0, 1]);
  const [{ value }] = data.linePoints(historyOf({ b1: [{ time: 0.5, memory: 500, steadyMemory: 0.4 }] }), 'b1', 0, 0);
  assert.deepEqual([value.time, value.memory, value.steadyMemory], [0.5, 500, 0]);
});

test('T-659 an axis has few round marks up to the largest value', () => {
  // T-659: the highest point lies above the chart; marks such as 1.47 µs
  assert.deepEqual(data.ticks(4400), [0, 1000, 2000, 3000, 4000, 5000]);
  assert.deepEqual(data.ticks(1000), [0, 200, 400, 600, 800, 1000]);
  assert.deepEqual(data.ticks(0), [0, 1]);
  for (const max of [0.3, 7, 24, 101, 936, 1270, 24988, 39384]) {
    const marks = data.ticks(max);
    assert.ok(marks.at(-1) >= max && marks.at(-2) < max && marks.length >= 4 && marks.length <= 6, `${max}: ${marks}`);
  }
});

test('T-660 the old line ends where the mod left it', () => {
  // T-660: the chart and the percentage disagree about a step both versions could run
  const line = data.linePoints(example, 'b03', 2, 3);
  assert.equal(data.jumpEnd(line[0], line[1], 'memory'), 100);
  const [before, after] = data.linePoints(historyOf({
    b1: [{ time: 1, memory: 1000 }, { time: 1, memory: 5500, steadyMemory: 1100, code: 'B' }],
  }), 'b1', 0, 1);
  closeTo(data.jumpEnd(before, after, 'memory'), 1100);
  const [zero, grown] = data.linePoints(historyOf({
    b1: [{ time: 1, memory: 0 }, { time: 1, memory: 500, steadyMemory: 48, code: 'B' }],
  }), 'b1', 0, 1);
  assert.equal(data.jumpEnd(zero, grown, 'memory'), 48);
});

test('T-661 a tooltip says what is known and nothing else', () => {
  // T-661: a jump is told as a slowdown; a nightly run has no name
  const line = data.linePoints(example, 'b02[players=50]', 0, 3);
  assert.deepEqual(data.pointText(line, 0, 'memory'), ['v1.0.0', '2.00 KB']);
  assert.deepEqual(data.pointText(line, 1, 'time'), [
    'Nightly run, Jan 20, 2026',
    'Benchmark changed',
    'The old one ended at 1.00 µs, the new one starts at 3.00 µs',
    'Measured in this run: 2.90 µs',
  ]);
  assert.deepEqual(data.pointText(line, 2, 'memory'), ['v1.1.0', '7.50 KB', '+25 % since Jan 20']);
  assert.deepEqual(data.pointText(line, 3, 'time'), ['Nightly run, Feb 10, 2026', 'About 3.15 µs', '+5 % since v1.1.0', 'Measured in this run: 3.00 µs']);
});

test('T-724 the page has one element for the charts', () => {
  // T-724: MkDocs gives a heading the same ID, so the script draws into the heading and finds no repository
  const file = (name) => readFileSync(new URL(`../docs/${name}`, import.meta.url), 'utf8');
  const page = file('performance.md');
  const [, id] = page.match(/<div id="([^"]+)" data-repository="https:/);
  // As MkDocs makes them from the text
  const headings = [...page.matchAll(/^#+ (.+)$/gm)].map(([, text]) => text.toLowerCase().replace(/[^\w\s-]/g, '').trim().replace(/[\s-]+/g, '-'));
  assert.ok(headings.length > 0 && !headings.includes(id), `${id} is also the ID of a heading`);
  assert.ok(file('javascripts/performance.mjs').includes(`getElementById('${id}')`), 'the script looks for another element');
  assert.ok(file('stylesheets/extra.css').includes(`\n#${id} {`), 'the styles are for another element');
});
