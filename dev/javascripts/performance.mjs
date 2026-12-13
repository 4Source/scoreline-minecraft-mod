// The performance page: loads performance.json from the site's root and draws the controls, the list and the charts.
// What they show is decided in performance-data.mjs. Every text is set as text, never as HTML, because the names come
// from a file outside the page. On every other page this script ends at once.
import {
  FORMAT,
  ORDERS,
  formatChange,
  formatValue,
  isJump,
  jumpEnd,
  pointLabel,
  pointText,
  pointUrl,
  rating,
  rows,
  ticks,
} from './performance-data.mjs';

const SVG = 'http://www.w3.org/2000/svg';
const MEASURES = [
  { measure: 'time', title: 'Time' },
  { measure: 'memory', title: 'Memory' },
];

/** The chart's height and the room around its lines, in CSS pixels, so the texts keep their size at every width. */
const CHART = { height: 190, left: 62, right: 26, top: 12, bottom: 24 };
/** The small line in the list, in the units of its viewBox. */
const SPARK = { width: 68, height: 22, margin: 4 };

/** Creates an element; attributes that are null are left out, children are elements or texts. */
function create(name, attributes = {}, ...children) {
  return fill(document.createElement(name), attributes, children);
}

function createSvg(name, attributes = {}, ...children) {
  return fill(document.createElementNS(SVG, name), attributes, children);
}

function fill(element, attributes, children) {
  for (const [key, value] of Object.entries(attributes)) {
    if (value !== null) {
      element.setAttribute(key, value);
    }
  }
  element.append(...children);
  return element;
}

/** Splits a line at its jumps; a part that ends in one has the height where the old benchmark's line ends. */
function parts(line, measure) {
  const all = [{ entries: [line[0]], end: null }];
  for (let i = 1; i < line.length; i++) {
    if (isJump(line[i - 1], line[i], measure)) {
      all[all.length - 1].end = { index: line[i].index, value: jumpEnd(line[i - 1], line[i], measure) };
      all.push({ entries: [], end: null });
    }
    all[all.length - 1].entries.push(line[i]);
  }
  return all;
}

/** The lines of one benchmark, the same in the list and in the charts. */
function polylines(line, measure, x, y) {
  return parts(line, measure).map(({ entries, end }) => {
    const points = entries.map(({ index, value }) => `${x(index)},${y(value[measure])}`);
    if (end) {
      points.push(`${x(end.index)},${y(end.value)}`);
    }
    return createSvg('polyline', { class: 'performance-line', points: points.join(' ') });
  });
}

/** Where a point of the range stands. At even distances, not by date: a busy day would put points on top of each other. */
function positions(range, left, right) {
  const steps = range.to - range.from;
  return (index) => (steps === 0 ? (left + right) / 2 : left + ((index - range.from) * (right - left)) / steps);
}

function drawSpark(line, measure, range) {
  const { width, height, margin } = SPARK;
  const values = line.map(({ value }) => value[measure]);
  const min = Math.min(...values) * 0.85;
  const max = Math.max(...values) * 1.1 || 1;
  const x = positions(range, margin, width - margin);
  const y = (value) => margin + ((max - value) / (max - min)) * (height - 2 * margin);
  const svg = createSvg('svg', { class: `performance-${measure}`, viewBox: `0 0 ${width} ${height}`, 'aria-hidden': 'true' });
  svg.append(...polylines(line, measure, x, y));
  for (let i = 0; i < line.length; i++) {
    // A single point has no line to see
    if (line.length === 1 || (i > 0 && isJump(line[i - 1], line[i], measure))) {
      svg.append(createSvg('circle', { class: 'performance-dot', cx: x(line[i].index), cy: y(values[i]), r: 2.5 }));
    }
  }
  return svg;
}

/** The names below a chart. Where two would touch, releases go before nightly runs and newer ones before older ones. */
function drawLabels(points, range, x) {
  const labels = [];
  for (let index = range.to; index >= range.from; index--) {
    const text = pointLabel(points[index]);
    // About 6.5 pixels per letter, and some space between two names
    labels.push({ text, at: x(index), width: text.length * 6.5 + 8, isRelease: points[index].kind === 'release' });
  }
  const placed = [];
  for (const label of [...labels.filter((l) => l.isRelease), ...labels.filter((l) => !l.isRelease)]) {
    if (placed.every((other) => Math.abs(other.at - label.at) >= (other.width + label.width) / 2)) {
      placed.push(label);
    }
  }
  return placed.map(({ text, at, isRelease }) =>
    createSvg('text', { class: isRelease ? 'performance-release' : null, x: at, y: CHART.height - 7, 'text-anchor': 'middle' }, text),
  );
}

function drawChart({ line, measure, range, points, repository, width, tooltip }) {
  const { height, left, right, top, bottom } = CHART;
  const ends = parts(line, measure).flatMap(({ end }) => (end ? [end.value] : []));
  const marks = ticks(Math.max(...line.map(({ value }) => value[measure]), ...ends));
  const x = positions(range, left, width - right);
  const y = (value) => height - bottom - (value / marks[marks.length - 1]) * (height - top - bottom);
  const svg = createSvg('svg', { class: `performance-chart performance-${measure}`, viewBox: `0 0 ${width} ${height}`, width, height });

  for (const mark of marks) {
    svg.append(
      createSvg('line', { class: 'performance-grid', x1: left, x2: width - right, y1: y(mark), y2: y(mark) }),
      createSvg('text', { x: left - 8, y: y(mark) + 4, 'text-anchor': 'end' }, formatValue(mark, measure)),
    );
  }
  for (let index = range.from; index <= range.to; index++) {
    if (points[index].kind === 'release') {
      svg.append(createSvg('line', { class: 'performance-release-line', x1: x(index), x2: x(index), y1: top, y2: height - bottom }));
    }
  }
  svg.append(...drawLabels(points, range, x), ...polylines(line, measure, x, y));

  const distance = (width - left - right) / Math.max(1, range.to - range.from);
  // Larger than the dot, but not over the neighbour's
  const reach = Math.max(5, Math.min(13, distance / 2));
  // Many nightly runs get smaller dots, so they do not merge into a band
  const nightlyRadius = Math.max(1, Math.min(3.5, distance / 4));
  line.forEach((entry, i) => {
    const { index, point, value } = entry;
    const radius = point.kind === 'release' ? 5 : nightlyRadius;
    const at = { cx: x(index), cy: y(value[measure]) };
    const text = pointText(line, i, measure);
    const url = pointUrl(repository, point);
    const label = text.join('. ') + (url ? '. Opens the changes on GitHub' : '');
    const mark = url
      ? createSvg('a', { class: 'performance-point', href: url, 'aria-label': label })
      : createSvg('g', { class: 'performance-point', tabindex: 0, role: 'img', 'aria-label': label });
    if (i > 0 && isJump(line[i - 1], entry, measure)) {
      const end = { cx: at.cx, cy: y(jumpEnd(line[i - 1], entry, measure)) };
      mark.append(
        createSvg('circle', { class: 'performance-reach', ...end, r: reach }),
        createSvg('circle', { class: 'performance-dot performance-end', ...end, r: radius }),
      );
    }
    mark.append(createSvg('circle', { class: 'performance-reach', ...at, r: reach }), createSvg('circle', { class: 'performance-dot', ...at, r: radius }));
    tooltip.attach(mark, url ? [...text, 'Click: the changes on GitHub'] : text);
    svg.append(mark);
  });
  return svg;
}

/** One box for all points. It is only for the eyes: a screen reader gets the same text as the point's label. */
function createTooltip() {
  const box = create('div', { class: 'performance-tooltip', 'aria-hidden': 'true', hidden: '' });
  let shownFor = null;
  const hide = () => {
    box.hidden = true;
    shownFor = null;
  };
  const show = (element, text, left, top) => {
    if (shownFor !== element) {
      box.replaceChildren(...text.map((line) => create('div', {}, line)));
      box.hidden = false;
      shownFor = element;
    }
    const { width, height } = box.getBoundingClientRect();
    box.style.left = `${Math.max(8, Math.min(left + 14, window.innerWidth - width - 8))}px`;
    box.style.top = `${top + 18 + height > window.innerHeight ? top - height - 12 : top + 18}px`;
  };
  document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape') {
      hide();
    }
  });
  return {
    box,
    hide,
    attach(element, text) {
      let wasShown = false;
      element.addEventListener('pointerdown', () => {
        wasShown = shownFor === element;
      });
      element.addEventListener('pointermove', (event) => show(element, text, event.clientX, event.clientY));
      element.addEventListener('pointerleave', (event) => {
        // A finger leaves with every tap; the text stays until the next one
        if (event.pointerType !== 'touch') {
          hide();
        }
      });
      element.addEventListener('focus', () => {
        const { right, bottom } = element.getBoundingClientRect();
        show(element, text, right - 14, bottom - 10);
      });
      element.addEventListener('blur', hide);
      // A finger cannot hover: the first tap shows the text, the second one follows the link
      element.addEventListener('click', (event) => {
        if (event.pointerType === 'touch' && !wasShown) {
          event.preventDefault();
          show(element, text, event.clientX, event.clientY);
        }
      });
    },
  };
}

function createPage(container, history) {
  const { points } = history;
  const repository = container.dataset.repository;
  const state = { from: 0, to: points.length - 1, sort: 'worst', isGrouped: true, withoutJumps: true };
  let selected = null;
  let groups = [];

  const tooltip = createTooltip();
  const list = create('div', { class: 'performance-list' });
  const detail = create('div', { class: 'performance-detail', 'aria-live': 'polite' });

  const select = (label, options, value, onChange) => {
    const control = create('select', {}, ...options.map(([key, text]) => create('option', { value: key }, text)));
    control.value = value;
    control.addEventListener('change', () => {
      onChange(control.value);
      drawAll();
    });
    return { control, element: create('label', {}, `${label} `, control) };
  };
  const checkbox = (label, key) => {
    const control = create('input', { type: 'checkbox' });
    control.checked = state[key];
    control.addEventListener('change', () => {
      state[key] = control.checked;
      drawAll();
    });
    return create('label', {}, control, ` ${label}`);
  };
  const names = points.map((point, index) => [index, point.name || `Nightly ${pointLabel(point)}`]);
  const from = select('From', names, state.from, (value) => (state.from = Number(value)));
  const to = select('to', names, state.to, (value) => (state.to = Number(value)));
  const sort = select('Sort by', Object.entries(ORDERS).map(([key, { label }]) => [key, label]), state.sort, (value) => (state.sort = value));

  const find = () => groups.flatMap((group) => group.rows).find((row) => row.key === selected);

  function drawRow(row) {
    const { benchmark, key, line } = row;
    const button = create(
      'button',
      { type: 'button', class: 'performance-row', 'data-key': key, 'aria-pressed': String(key === selected) },
      create(
        'span',
        {},
        create('span', { class: 'performance-name' }, benchmark.name),
        ' ',
        create('span', { class: 'performance-muted' }, benchmark.id),
        create('span', { class: 'performance-sub performance-muted' }, [benchmark.class, benchmark.parameters].filter(Boolean).join(' · ')),
      ),
      ...MEASURES.map(({ measure, title }) =>
        create(
          'span',
          { class: 'performance-value' },
          drawSpark(line, measure, state),
          create('span', { class: 'performance-hidden' }, `${title} `),
          create('span', { class: `performance-${rating(row[measure])}` }, formatChange(row[measure])),
        ),
      ),
    );
    button.addEventListener('click', () => {
      selected = key;
      for (const other of list.querySelectorAll('[data-key]')) {
        other.setAttribute('aria-pressed', String(other === button));
      }
      drawDetail();
    });
    return button;
  }

  function drawList() {
    list.replaceChildren(
      create('div', { class: 'performance-row performance-head performance-muted', 'aria-hidden': 'true' }, create('span', {}, 'Benchmark'), create('span', {}, 'Time'), create('span', {}, 'Memory')),
      ...groups.flatMap(({ area, rows: inGroup }) => [
        ...(area === null ? [] : [create('div', { class: 'performance-area', role: 'heading', 'aria-level': 2 }, area)]),
        ...inGroup.map(drawRow),
      ]),
    );
  }

  function drawDetail() {
    const row = find();
    tooltip.hide();
    if (!row) {
      detail.replaceChildren(create('p', {}, 'No benchmark was measured in this range.'));
      return;
    }
    const { benchmark, line } = row;
    const range = `${pointLabel(points[state.from])} to ${pointLabel(points[state.to])}`;
    const about = [benchmark.id, benchmark.class, benchmark.parameters, benchmark.area, range].filter(Boolean).join(' · ');
    const boxes = MEASURES.map(({ measure, title }) => {
      const first = line[0].value[measure];
      const last = line[line.length - 1].value[measure];
      const box = create(
        'div',
        { class: 'performance-box' },
        create(
          'div',
          {},
          `${title} `,
          create('strong', { class: `performance-${rating(row[measure])}` }, formatChange(row[measure])),
          ' ',
          create('span', { class: 'performance-muted' }, `${formatValue(first, measure)} → ${formatValue(last, measure)}`),
        ),
      );
      return { box, measure };
    });
    detail.replaceChildren(
      create('div', { class: 'performance-title' }, benchmark.name),
      create('div', { class: 'performance-muted' }, about),
      ...boxes.map(({ box }) => box),
      create(
        'div',
        { class: 'performance-legend performance-muted' },
        create('span', {}, '● release'),
        create('span', {}, '• nightly run'),
        create('span', {}, '○ ● the benchmark itself changed'),
      ),
    );
    for (const { box, measure } of boxes) {
      const style = getComputedStyle(box);
      const width = Math.floor(box.clientWidth - parseFloat(style.paddingLeft) - parseFloat(style.paddingRight));
      box.append(drawChart({ line, measure, range: state, points, repository, width, tooltip }));
    }
  }

  function drawAll() {
    for (const option of from.control.options) {
      option.disabled = Number(option.value) > state.to;
    }
    for (const option of to.control.options) {
      option.disabled = Number(option.value) < state.from;
    }
    groups = rows(history, state);
    if (!find()) {
      selected = groups[0]?.rows[0]?.key ?? null;
    }
    drawList();
    drawDetail();
  }

  container.replaceChildren(
    create(
      'div',
      { class: 'performance-controls' },
      create('span', {}, from.element, ' ', to.element),
      sort.element,
      checkbox('Group by area', 'isGrouped'),
      checkbox('Percentages without benchmark changes', 'withoutJumps'),
    ),
    create('div', { class: 'performance-columns' }, list, detail),
    tooltip.box,
  );
  drawAll();

  // The charts are drawn for one width
  let drawnWidth = detail.clientWidth;
  new ResizeObserver(() => {
    if (detail.clientWidth !== drawnWidth) {
      drawnWidth = detail.clientWidth;
      drawDetail();
    }
  }).observe(detail);
}

/** The history lies at the site's root, above the docs versions; base is the relative path from the page to its version. */
function historyUrl() {
  const { base } = JSON.parse(document.getElementById('__config').textContent);
  const versionRoot = new URL(base.replace(/\/?$/, '/'), location.href);
  return new URL('../performance.json', versionRoot);
}

async function load(url) {
  const response = await fetch(url);
  if (!response.ok) {
    throw new Error(`${url}: ${response.status}`);
  }
  const history = await response.json();
  if (history.format !== FORMAT) {
    throw new Error(`${url}: format ${history.format}, this page reads ${FORMAT}`);
  }
  return history;
}

// Not "performance": MkDocs gives the page's heading that ID
const container = document.getElementById('benchmark-history');
if (container) {
  const url = historyUrl();
  try {
    createPage(container, await load(url));
  } catch (error) {
    console.warn('Scoreline docs: the performance history could not be shown', error);
    container.replaceChildren(create('p', {}, 'The performance history could not be loaded: ', create('a', { href: url }, 'performance.json'), '.'));
  }
}
