// What the performance page shows: lines, percentages, order and texts, from the history in performance.json (written by
// tools, PerformanceHistory). Nothing here touches the page, so Node can test it (docs-tests/). The release run's summary
// calculates and sorts the same way in Java (BenchmarkChange); both are tested with the same example.

/** The format of performance.json this script reads. */
export const FORMAT = 1;

/** Below this, memory is 0: such a rest is what the JVM allocates beside the benchmark, divided by the calls. */
const ZERO_BYTES = 1;
/** From here on, memory that was 0 counts as grown; below, as unchanged. */
const FROM_ZERO_BYTES = 8;

/** For each measure the fields of a value: the shown one, the one without benchmark changes, the benchmark's code. */
const FIELDS = {
  time: { shown: 'time', steady: 'steadyTime', code: 'timeCode' },
  memory: { shown: 'memory', steady: 'steadyMemory', code: 'code' },
};

function withoutNoise(bytes) {
  return bytes < ZERO_BYTES ? 0 : bytes;
}

/**
 * One benchmark's line in a range of points, both ends included. Points without the benchmark are left out, and fields
 * that the file leaves out, because they equal another one, are filled in. Memory below 1 byte becomes 0.
 */
export function linePoints(history, key, from, to) {
  const line = [];
  for (let index = from; index <= to; index++) {
    const point = history.points[index];
    const value = point.values[key];
    if (value) {
      const filled = { steadyTime: value.time, steadyMemory: value.memory, timeCode: value.code, ...value };
      line.push({
        index,
        point,
        value: { ...filled, memory: withoutNoise(filled.memory), steadyMemory: withoutNoise(filled.steadyMemory) },
      });
    }
  }
  return line;
}

/** Whether the benchmark itself changed between two neighbours of a line, so their values do not compare. */
export function isJump(previous, next, measure) {
  const { code } = FIELDS[measure];
  return previous.value[code] !== next.value[code];
}

/** Where the old benchmark's line ends at a jump: its last value, with the mod's own change if the run could tell it. */
export function jumpEnd(previous, next, measure) {
  const { shown, steady } = FIELDS[measure];
  const before = previous.value[steady];
  const after = next.value[steady];
  return before < ZERO_BYTES || previous.value[shown] < ZERO_BYTES
    ? Math.max(0, previous.value[shown] + after - before)
    : (previous.value[shown] * after) / before;
}

/** The change between two values: { ratio }, or { bytes } where memory grew from 0, because that has no ratio. */
function changeBetween(first, last, measure) {
  if (measure === 'memory' && first === 0) {
    return last >= FROM_ZERO_BYTES ? { bytes: last } : { ratio: 1 };
  }
  return { ratio: last / first };
}

/** The change from a line's first point to its last, with or without the jumps in between. */
export function change(line, measure, withoutJumps) {
  const field = FIELDS[measure][withoutJumps ? 'steady' : 'shown'];
  return changeBetween(line[0].value[field], line[line.length - 1].value[field], measure);
}

/** A change as a number to sort by; growth from 0 is larger than every ratio. */
function rank(value) {
  return 'ratio' in value ? value.ratio : Infinity;
}

// Not the difference: Infinity - Infinity is NaN
const ascending = (a, b) => (a < b ? -1 : a > b ? 1 : 0);
const worse = (row) => Math.max(rank(row.time), rank(row.memory));
const better = (row) => Math.min(rank(row.time), rank(row.memory));

/** The orders of the list: name in the control, and comparison. Equal rows keep the file's order, which is by ID. */
export const ORDERS = {
  worst: { label: 'Slower or bigger first', compare: (a, b) => ascending(worse(b), worse(a)) },
  best: { label: 'Faster or smaller first', compare: (a, b) => ascending(better(a), better(b)) },
  timeUp: { label: 'Time, highest increase first', compare: (a, b) => ascending(rank(b.time), rank(a.time)) },
  timeDown: { label: 'Time, lowest increase first', compare: (a, b) => ascending(rank(a.time), rank(b.time)) },
  memoryUp: { label: 'Memory, highest increase first', compare: (a, b) => ascending(rank(b.memory), rank(a.memory)) },
  memoryDown: { label: 'Memory, lowest increase first', compare: (a, b) => ascending(rank(a.memory), rank(b.memory)) },
  name: { label: 'Name', compare: (a, b) => ascending(a.benchmark.name, b.benchmark.name) },
  id: { label: 'ID', compare: (a, b) => Number(a.benchmark.id.slice(1)) - Number(b.benchmark.id.slice(1)) },
};

/**
 * The list: groups of rows, each row with its line in the range and its changes. Without grouping it is one group
 * without an area.
 */
export function rows(history, { from, to, sort, isGrouped, withoutJumps }) {
  const sorted = Object.entries(history.benchmarks)
    .map(([key, benchmark]) => ({ key, benchmark, line: linePoints(history, key, from, to) }))
    .filter((row) => row.line.length > 0)
    .map((row) => ({
      ...row,
      time: change(row.line, 'time', withoutJumps),
      memory: change(row.line, 'memory', withoutJumps),
    }))
    .sort(ORDERS[sort].compare);
  if (!isGrouped) {
    return [{ area: null, rows: sorted }];
  }
  const areas = [...new Set(sorted.map((row) => row.benchmark.area))].sort(ascending);
  return areas.map((area) => ({ area, rows: sorted.filter((row) => row.benchmark.area === area) }));
}

/** GitHub's comparison of a point with what it was measured against; null for the history's first point. */
export function pointUrl(repository, point) {
  return point.comparedWith ? `${repository}/compare/${point.comparedWith}...${point.name || point.commit}` : null;
}

/** A release's name, or a nightly run's date as in "Dec 13". */
export function pointLabel(point) {
  return (
    point.name ||
    new Date(point.date).toLocaleDateString('en-US', { month: 'short', day: 'numeric', timeZone: 'UTC' })
  );
}

/** A number in the largest unit that fits; small ones are written by the given function. */
function withUnit(value, units, small) {
  let unit = 0;
  let scaled = value;
  // Rounded first, so 999.7 ns becomes 1.00 µs and not 1000 ns
  while (unit < units.length - 1 && Number(scaled.toPrecision(3)) >= 1000) {
    scaled /= 1000;
    unit++;
  }
  return (unit === 0 ? small(scaled) : scaled.toPrecision(3)) + ' ' + units[unit];
}

export function formatTime(nanos) {
  return withUnit(nanos, ['ns', 'µs', 'ms'], (value) => (value === 0 ? '0' : value.toPrecision(3)));
}

/** Bytes are whole; the measured average of a call can be a little above. */
export function formatBytes(bytes) {
  return withUnit(bytes, ['B', 'KB', 'MB'], (value) => String(Math.round(value)));
}

export function formatValue(value, measure) {
  return measure === 'time' ? formatTime(value) : formatBytes(value);
}

/** A change as it is shown: whole percent or whole bytes. */
function roundChange(value) {
  return 'ratio' in value ? Math.round((value.ratio - 1) * 100) : Math.round(value.bytes);
}

/** Whether a change is shown as 'worse', 'better' or, when it is rounded to 0, 'same'. */
export function rating(value) {
  const rounded = roundChange(value);
  return rounded > 0 ? 'worse' : rounded < 0 ? 'better' : 'same';
}

/** A change with its sign: "+12 %", "−3 %", "±0 %" or "+48 B". */
export function formatChange(value) {
  const rounded = roundChange(value);
  const sign = rounded > 0 ? '+' : rounded < 0 ? '−' : '±';
  return `${sign}${Math.abs(rounded)} ${'ratio' in value ? '%' : 'B'}`;
}

/** What the tooltip of a line's point says, line by line. */
export function pointText(line, position, measure) {
  const { point, value } = line[position];
  const { shown } = FIELDS[measure];
  const previous = line[position - 1];
  const about = measure === 'time' ? 'About ' : '';
  const text = [point.name || `Nightly run, ${pointLabel(point)}, ${point.date.slice(0, 4)}`];
  if (previous && isJump(previous, line[position], measure)) {
    const end = jumpEnd(previous, line[position], measure);
    text.push('Benchmark changed');
    text.push(`The old one ended at ${formatValue(end, measure)}, the new one starts at ${formatValue(value[shown], measure)}`);
  } else {
    text.push(about + formatValue(value[shown], measure));
    if (previous) {
      const since = changeBetween(previous.value[shown], value[shown], measure);
      text.push(`${formatChange(since)} since ${pointLabel(previous.point)}`);
    }
  }
  if (measure === 'time') {
    text.push(`Measured in this run: ${formatTime(value.measuredTime)}`);
  }
  return text;
}

/** The marks of an axis from 0 to at least the largest value: round numbers, three to five steps. */
export function ticks(max) {
  if (max <= 0) {
    return [0, 1];
  }
  const power = 10 ** Math.floor(Math.log10(max / 5));
  const step = [1, 2, 2.5, 5, 10].map((factor) => factor * power).find((size) => size * 5 >= max);
  return Array.from({ length: Math.ceil(max / step) + 1 }, (_, i) => i * step);
}
