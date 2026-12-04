/**
 * Where the map's names go: beside their stop, clear of the route, the dots
 * and each other, and inside the map. Pure and in screen pixels, after the
 * renderer has projected everything — and mirrored in Kotlin by
 * android/abeona/.../domain/MapLabels.kt. Change both together; the cases
 * both suites run are in maplabels.fixtures.json
 * (decisions/2026-12-04-abeona-map-labels-clear-of-the-route.md).
 *
 * Each name tries eight places around its stop, and the same a step
 * further out, the most important name first; a place past the map's edge is
 * pushed back in. A place costs what it covers: route drawn under it, a dot,
 * a name already placed, the traveller, its own stop. Above the stop and
 * close to it wins when all else is equal. A name that can only be had over
 * another name is left out, unless it must be shown (the next stop, where to
 * get off). A name already written is not written again.
 */

/** [x, y] in px, down from the map's top left. */
export type ScreenPoint = [number, number];

export interface LabelInput {
  /** The stop's index in the scene, handed back with its place. */
  id: number;
  /** The stop, projected. */
  x: number;
  y: number;
  /** The name's measured size. */
  width: number;
  height: number;
  /** Between the stop and the name's nearest edge. */
  gap: number;
  /** Lower goes first, and wins a place both want. */
  rank: number;
  /** Shown even over another name, when nothing better is free. */
  required: boolean;
  /** What it says: a name already on the map is not written twice (two platforms' stops of one station). */
  text: string;
}

export interface LabelSpace {
  width: number;
  height: number;
  /** Names keep this far from the map's edges. */
  inset: number;
  /** The route as drawn, projected: names keep off it. */
  lines: ScreenPoint[][];
  /** The stops' dots: [x, y, radius]. */
  dots: [number, number, number][];
  /** What a name must not hide, the traveller and the train: [x, y, radius]. */
  marks: [number, number, number][];
}

export interface LabelPlace {
  id: number;
  left: number;
  top: number;
}

/**
 * A stop's name as the map writes it, short enough to sit beside the stop:
 * "Rovereto, Stazione di Rovereto" is "Rovereto", "Innsbruck Hauptbahnhof"
 * "Innsbruck Hbf", "Kufstein Bahnhof" "Kufstein", "München Hbf Gl.5-10"
 * "München Hbf", "BRESCIA" "Brescia". The stop's sheet keeps the whole name.
 */
export function mapName(name: string): string {
  let n = name.trim().replace(/\s+Gl\.\s*[\d\s,-]+$/i, "");
  const comma = n.indexOf(", ");
  if (comma > 0 && n.slice(comma + 2).toLowerCase().includes(n.slice(0, comma).toLowerCase())) n = n.slice(0, comma);
  n = n.replace(/\s+Hauptbahnhof$/i, " Hbf").replace(/\s+Bahnhof$/i, "");
  // Some timetables shout: "VERONA PORTA NUOVA" is "Verona Porta Nuova".
  if (n === n.toUpperCase() && n !== n.toLowerCase() && n.length > 4) {
    n = n.toLowerCase().replace(/(^|[\s(/-])(\p{L})/gu, (_, a: string, b: string) => a + b.toUpperCase());
  }
  return n || name;
}

/**
 * Which name goes first: the next stop, then where to get off or board, the
 * destination, the changes, the start, the stops passed by.
 */
export function labelRank(stop: { highlight: string | null; role: string }): number {
  if (stop.highlight === "next") return 0;
  if (stop.highlight !== null) return 1;
  return stop.role === "end" ? 2 : stop.role === "change" ? 3 : stop.role === "start" ? 4 : 5;
}

type Box = { left: number; top: number; right: number; bottom: number };

/** The eight places around a stop, in order of preference when they cost the same: above, below, the sides, the corners. */
const PLACES: [number, number][] = [
  [0, -1],
  [0, 1],
  [1, 0],
  [-1, 0],
  [1, -1],
  [-1, -1],
  [1, 1],
  [-1, 1],
];

/** How much further out the outer ring of places is, in px. */
const FURTHER = 16;

/** What covering each thing costs: per px of route, per dot, per mark, per share of a name or of the edge. */
const COST = { line: 4, dot: 300, mark: 2000, label: 5000, edge: 3000, place: 1 } as const;

/** How much of the segment a–b lies inside [box] (Liang–Barsky), in px. */
function clipped(a: ScreenPoint, b: ScreenPoint, box: Box): number {
  const dx = b[0] - a[0];
  const dy = b[1] - a[1];
  let t0 = 0;
  let t1 = 1;
  const edges: [number, number][] = [
    [-dx, a[0] - box.left],
    [dx, box.right - a[0]],
    [-dy, a[1] - box.top],
    [dy, box.bottom - a[1]],
  ];
  for (const [p, q] of edges) {
    if (p === 0) {
      if (q < 0) return 0;
      continue;
    }
    const r = q / p;
    if (p < 0) {
      if (r > t1) return 0;
      if (r > t0) t0 = r;
    } else {
      if (r < t0) return 0;
      if (r < t1) t1 = r;
    }
  }
  return (t1 - t0) * Math.hypot(dx, dy);
}

function overlap(a: Box, b: Box): number {
  const w = Math.min(a.right, b.right) - Math.max(a.left, b.left);
  const h = Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top);
  return w > 0 && h > 0 ? w * h : 0;
}

/** The route's length inside [box]. Segments wholly beside it are skipped first. */
function routeIn(lines: ScreenPoint[][], box: Box): number {
  let sum = 0;
  for (const line of lines) {
    for (let i = 0; i < line.length - 1; i++) {
      const a = line[i];
      const b = line[i + 1];
      if (Math.max(a[0], b[0]) < box.left || Math.min(a[0], b[0]) > box.right) continue;
      if (Math.max(a[1], b[1]) < box.top || Math.min(a[1], b[1]) > box.bottom) continue;
      sum += clipped(a, b, box);
    }
  }
  return sum;
}

/** [box] pushed in from an edge it crosses, as far as the map has room: a name never leaves the map. */
function inside(box: Box, l: LabelInput, space: LabelSpace): Box {
  const dx = Math.min(Math.max(box.left, space.inset), Math.max(space.inset, space.width - space.inset - l.width)) - box.left;
  const dy = Math.min(Math.max(box.top, space.inset), Math.max(space.inset, space.height - space.inset - l.height)) - box.top;
  return { left: box.left + dx, top: box.top + dy, right: box.right + dx, bottom: box.bottom + dy };
}

/** A name's box at place [dx, dy] around its stop. */
function boxAt(l: LabelInput, [dx, dy]: [number, number], gap: number): Box {
  const left = dx === 0 ? l.x - l.width / 2 : dx > 0 ? l.x + gap : l.x - gap - l.width;
  const top = dy === 0 ? l.y - l.height / 2 : dy > 0 ? l.y + gap : l.y - gap - l.height;
  return { left, top, right: left + l.width, bottom: top + l.height };
}

/**
 * The names' places, in [labels]' order of rank; a name left out is not
 * returned. A stop out of view gets no name.
 */
export function placeLabels(labels: LabelInput[], space: LabelSpace): LabelPlace[] {
  const placed: { id: number; box: Box }[] = [];
  const order = labels
    .map((l, i) => ({ l, i }))
    .filter(({ l }) => l.x >= 0 && l.x <= space.width && l.y >= 0 && l.y <= space.height)
    .sort((a, b) => a.l.rank - b.l.rank || a.i - b.i)
    .map(({ l }) => l);
  const written = new Set<string>();
  for (const l of order) {
    if (written.has(l.text.toLowerCase())) continue;
    let best: { box: Box; cost: number; covers: boolean } | null = null;
    // The eight places beside the stop, then the same a step further out, for a stop the traveller stands at.
    const places = [0, FURTHER].flatMap((extra) => PLACES.map((place) => ({ place, gap: l.gap + extra })));
    places.forEach(({ place, gap }, k) => {
      const box = inside(boxAt(l, place, gap), l, space);
      // Room around the text, so a line passing just by does not touch it.
      const pad: Box = { left: box.left - 2, top: box.top - 2, right: box.right + 2, bottom: box.bottom + 2 };
      const area = l.width * l.height;
      const outside =
        area -
        overlap(box, { left: space.inset, top: space.inset, right: space.width - space.inset, bottom: space.height - space.inset });
      let names = 0;
      for (const p of placed) names += overlap(pad, p.box);
      const hit = ([x, y, r]: [number, number, number]) => overlap(pad, { left: x - r, top: y - r, right: x + r, bottom: y + r }) > 0;
      // The other stops' dots; its own counts as a mark, as pushed in from an edge a name can slide over it.
      const dots = space.dots.filter((d) => (d[0] !== l.x || d[1] !== l.y) && hit(d)).length;
      const marks = [...space.marks, [l.x, l.y, Math.max(l.gap - 3, 1)] as [number, number, number]].filter(hit).length;
      const cost =
        COST.line * routeIn(space.lines, pad) +
        COST.dot * dots +
        COST.mark * marks +
        (COST.label * names) / area +
        (COST.edge * outside) / area +
        COST.place * k;
      if (!best || cost < best.cost) best = { box, cost, covers: names > 0 };
    });
    const chosen = best as { box: Box; cost: number; covers: boolean } | null;
    if (!chosen || (chosen.covers && !l.required)) continue;
    placed.push({ id: l.id, box: chosen.box });
    written.add(l.text.toLowerCase());
  }
  return placed.map((p) => ({ id: p.id, left: Math.round(p.box.left), top: Math.round(p.box.top) }));
}
