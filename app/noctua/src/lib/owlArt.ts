/*
 * What the owl's year looks like (lib/owlYear.ts says when): the shapes of
 * the visitors and the marked days as SVG path data in the scene's units,
 * and the seeded positions of the rain, snow and fireflies. The Android
 * app's OwlArt.kt holds the same paths and the same seeds, so a change here
 * is a change there.
 *
 * A colour is a hex string, or a token starting with "$" for one that
 * follows the theme (see NightOwl.svelte's --owl-* variables).
 */

import { BRANCH_TIP_X, branchWidth, branchY } from "./nightSky.ts";
import { LEAF_SLOTS, leafGrowth, mulberry32, type LeafSlot, type OwlDay } from "./owlYear.ts";

export interface Shape {
  d: string;
  fill?: string;
  stroke?: string;
  width?: number;
  opacity?: number;
}

/** A group of shapes that moves as one: a squirrel's tail, a bird's whole body. */
export interface Part {
  name: string;
  shapes: Shape[];
}

const n = (v: number) => +v.toFixed(2);
/** An ellipse as path data, so every shape is a path in both clients. */
export function ellipse(cx: number, cy: number, rx: number, ry = rx): string {
  return `M ${n(cx - rx)} ${n(cy)} A ${n(rx)} ${n(ry)} 0 1 0 ${n(cx + rx)} ${n(cy)} A ${n(rx)} ${n(ry)} 0 1 0 ${n(cx - rx)} ${n(cy)} Z`;
}

/** The twig hanging off to the left of the owl joins the branch here. */
export const TWIG_X = 58;
/** How far the branch at [x] moves for each unit it bends under the owl. */
export const sag = (x: number) => {
  const t = (x + 220) / 800;
  return 4 * t * (1 - t);
};
export const topOf = (x: number, bend = 0) => branchY(x, bend) - branchWidth(x) / 2;
export const underOf = (x: number, bend = 0) => branchY(x, bend) + branchWidth(x) / 2;
/** The end of the twig, where the bauble hangs. */
export const twigEnd = (bend = 0) => ({ x: TWIG_X - 32, y: branchY(TWIG_X, bend) + 22 });

/** Where the stalk of a leaf in [slot] meets the wood. */
export function slotAt(slot: LeafSlot, bend = 0): { x: number; y: number } {
  if (slot.twig) return { x: TWIG_X + slot.twig[0], y: branchY(TWIG_X, bend) + slot.twig[1] };
  const x = slot.x ?? 0;
  const half = branchWidth(x) / 2 - 1.5;
  return { x, y: branchY(x, bend) + (slot.below ? half : -half) };
}
export const LEAF_POSITIONS = LEAF_SLOTS.map((slot) => slotAt(slot));

// ── Visitors, each drawn around its feet at (0, 0) ─────────────────────────

/** Sits left of the owl, facing it. */
export const SQUIRREL_X = 50;
export const SQUIRREL: Part[] = [
  {
    name: "tail",
    shapes: [
      { d: "M 0 -3 C -30 -2 -38 -30 -24 -48 C -14 -60 6 -58 3 -44 C -2 -52 -14 -50 -16 -40 C -20 -26 -10 -15 -2 -13 Z", fill: "#a14e27" },
      { d: "M -19 -46 C -25.5 -38 -26 -25 -16 -13", stroke: "#c97a45", width: 2, opacity: 0.6 },
    ],
  },
  {
    name: "body",
    shapes: [
      { d: ellipse(4, -14, 10.5, 14), fill: "#c0612f" },
      { d: ellipse(8.5, -12, 5, 9), fill: "#f0d3a8" },
    ],
  },
  {
    name: "head",
    shapes: [
      { d: ellipse(10, -31, 8.5), fill: "#c0612f" },
      { d: ellipse(17.5, -29.5, 4.6, 3.6), fill: "#c0612f" },
      { d: "M 5 -37 L 4 -47 L 11 -39.5 Z", fill: "#a14e27" },
      { d: ellipse(13.2, -32.5, 1.8), fill: "#1a1c45" },
      { d: ellipse(12.6, -33.2, 0.6), fill: "#ffffff" },
      { d: ellipse(21.6, -30, 1.1), fill: "#3a2016" },
    ],
  },
  {
    name: "acorn",
    shapes: [
      { d: ellipse(15.6, -19.6, 3.4, 4.4), fill: "#b8893f" },
      { d: "M 12 -21 C 12 -24.8 19.2 -24.8 19.2 -21 Z", fill: "#7a5634" },
    ],
  },
  { name: "paw", shapes: [{ d: ellipse(12, -20, 3, 2.2), fill: "#a14e27" }, { d: ellipse(6, -1.5, 7, 2.6), fill: "#a14e27" }] },
];

/** Perch at the tip, facing the owl. */
export const BIRD_X = 300;
export const ROBIN: Part[] = [
  {
    name: "bird",
    shapes: [
      { d: "M 7 -12 L 19 -7 L 17 -3 L 6 -7 Z", fill: "#5f4e3a" },
      { d: ellipse(0, -11, 10.5, 9.5), fill: "#86704f" },
      { d: ellipse(-3.9, -9.6, 6.9, 7.6), fill: "#e8693a" },
      { d: ellipse(-1, -5, 5, 3.4), fill: "#f3e4d0" },
      { d: ellipse(-5, -20, 6.8), fill: "#86704f" },
      { d: ellipse(-7.2, -17.8, 4.8), fill: "#e8693a" },
      { d: "M -11.6 -20.4 L -16.4 -19.2 L -11.6 -17.8 Z", fill: "#6b5641" },
      { d: ellipse(-8, -21.2, 1.3), fill: "#141414" },
      { d: ellipse(-8.4, -21.6, 0.45), fill: "#ffffff" },
      { d: "M -0.6 -13.6 C 0.6 -17.4 6.4 -17 10 -12.6 C 12.4 -9.6 14.4 -7.6 17 -5.6 C 11 -4.2 3.4 -4.4 0.6 -8.6 C -0.6 -10.4 -1 -12 -0.6 -13.6 Z", fill: "#6f5c45" },
      { d: "M 5.6 -7.6 C 8.4 -6.4 11 -5.9 13.4 -5.8 M 6.6 -10 C 9 -8.4 11 -7.4 13.2 -6.7", stroke: "#5a4a37", width: 0.7 },
      { d: "M -3 -2 L -4 1 M 2 -2 L 2 1", stroke: "#4a3a2c", width: 1.2 },
    ],
  },
];
export const BLUE_TIT: Part[] = [
  {
    name: "bird",
    shapes: [
      { d: "M 7 -12 L 18 -8 L 16 -4 L 6 -7 Z", fill: "#35609c" },
      { d: ellipse(0, -11, 10, 9), fill: "#f1cf3e" },
      { d: "M -2 -15 C 4 -19 10 -15 9 -8 C 5 -10 1 -12 -2 -15 Z", fill: "#7aa35a" },
      { d: "M -5 -12.5 C -5.6 -9 -5.2 -6 -4 -3.8", stroke: "#1f2a4a", width: 1.2 },
      { d: ellipse(-5, -20, 6.6), fill: "#fbfbf6", stroke: "$snowEdge", width: 0.6 },
      { d: "M -11.5 -21 A 6.6 6.6 0 0 1 1.5 -21 C -3 -23 -8 -23 -11.5 -21 Z", fill: "#3f7fd0" },
      { d: "M -10.6 -19.6 L 0.4 -19.6", stroke: "#1f2a4a", width: 1.3 },
      { d: "M -6 -14 C -3 -13 0 -14 1 -16", stroke: "#1f2a4a", width: 1.2 },
      { d: "M -11.4 -18.4 L -14.6 -17.6 L -11.4 -16.8 Z", fill: "#5a6070" },
      { d: ellipse(-8, -19.6, 1.1), fill: "#141414" },
      { d: ellipse(-8.35, -20, 0.45), fill: "#ffffff" },
      { d: "M -0.6 -13.6 C 0.6 -17.4 6.4 -17 10 -12.6 C 12.4 -9.6 14.4 -7.6 17 -5.6 C 11 -4.2 3.4 -4.4 0.6 -8.6 C -0.6 -10.4 -1 -12 -0.6 -13.6 Z", fill: "#4c7fc4" },
      { d: "M 2 -9.2 C 4 -10.2 5.4 -11.6 6.4 -13.6", stroke: "#fbfbf6", width: 1.3 },
      { d: "M 7 -7.4 C 9.4 -6.4 11.4 -6 13.6 -5.8 M 8.2 -9.6 C 10 -8.2 11.6 -7.3 13.4 -6.7", stroke: "#35609c", width: 0.7 },
      { d: "M -3 -2 L -4 1 M 2 -2 L 2 1", stroke: "#5a6070", width: 1.2 },
    ],
  },
];

/** Crawls along the branch right of the owl, a little further each hour of the day, always short of its tip. */
export const snailX = (hour: number) => 240 + (hour / 24) * 56;
const shellSpiral = (() => {
  let d = "";
  for (let t = 0; t <= 3.3 * Math.PI; t += 0.25) {
    const r = 0.8 + t * 0.62;
    d += `${d ? "L" : "M"} ${n(-2 + Math.cos(t + 1.2) * r)} ${n(-10.2 + Math.sin(t + 1.2) * r)} `;
  }
  return d.trim();
})();
export const SNAIL: Part[] = [
  {
    name: "body",
    shapes: [
      { d: "M 12.6 -9.6 L 11 -16.4 M 15 -9.4 L 16.4 -16", stroke: "#c9b591", width: 1.3 },
      { d: ellipse(11, -16.6, 1.35), fill: "#3a2e25" },
      { d: ellipse(16.4, -16.2, 1.35), fill: "#3a2e25" },
      { d: "M -15 0 Q -10 -3.4 -2 -3.6 L 8 -3.8 C 10 -4 10.8 -6.4 11.2 -8.6 C 11.8 -11.4 16 -11.4 16.4 -8.4 C 16.8 -5.6 16.4 -2.2 15 0 Z", fill: "#c9b591" },
      { d: "M 16 -5 L 18.6 -3.6", stroke: "#c9b591", width: 1.1 },
      { d: "M -13 -0.5 L 14.4 -0.5", stroke: "#a8936d", width: 1 },
    ],
  },
  {
    name: "shell",
    shapes: [
      { d: ellipse(-2, -10.2, 7.8), fill: "#c4874a" },
      { d: shellSpiral, stroke: "#7d5129", width: 1.15 },
      { d: "M -7.6 -13.4 A 6.4 6.4 0 0 1 -1.4 -17", stroke: "#e2b07a", width: 1.1, opacity: 0.7 },
    ],
  },
];

/** The leaf the ladybird walks on, once it has grown big enough to carry it. */
const LADYBIRD_LEAF = LEAF_SLOTS[2];
/** Where the ladybird walks: on the upper leaf right of the owl; in early spring, before that leaf is out, along the bark left of the owl. */
export function ladybirdPlace(day: OwlDay): { x: number; y: number; angle: number } {
  const growth = leafGrowth(LADYBIRD_LEAF, day.dayOfYear);
  if (day.leaves > LADYBIRD_LEAF.order && growth >= 0.75) {
    const a = (LADYBIRD_LEAF.angle * Math.PI) / 180;
    const at = slotAt(LADYBIRD_LEAF);
    return { x: at.x + 11.5 * growth * Math.cos(a), y: at.y + 11.5 * growth * Math.sin(a), angle: LADYBIRD_LEAF.angle };
  }
  return { x: 70, y: branchY(70, 0), angle: -2.4 };
}
export const LADYBIRD: Part[] = [
  {
    name: "bug",
    shapes: [
      { d: ellipse(5.2, 0, 1.9), fill: "#1a1a1a" },
      { d: `${ellipse(5.8, -1.1, 0.55)} ${ellipse(5.8, 1.1, 0.55)}`, fill: "#fbfbf6" },
      { d: ellipse(0.3, 0, 4.4, 4.2), fill: "#d8312b" },
      { d: "M -4 0 L 4.6 0", stroke: "#1a1a1a", width: 0.6 },
      { d: `${ellipse(-1.4, -2, 0.9)} ${ellipse(-1.4, 2, 0.9)} ${ellipse(1.8, -2.4, 0.7)} ${ellipse(1.8, 2.4, 0.7)}`, fill: "#1a1a1a" },
    ],
  },
];

export const BUTTERFLY: Part[] = [
  {
    name: "wings",
    shapes: [
      { d: "M 0 0 C -4 -12 -16 -14 -15 -5 C -14 1 -6 2 0 0 Z M 0 0 C 4 -12 16 -14 15 -5 C 14 1 6 2 0 0 Z", fill: "#f3df5d" },
      { d: "M 0 0 C -3 6 -10.5 9 -11 4 C -11.3 0.5 -5 0 0 0 Z M 0 0 C 3 6 10.5 9 11 4 C 11.3 0.5 5 0 0 0 Z", fill: "#e9cf42" },
      { d: `${ellipse(-8, -5, 1.2)} ${ellipse(8, -5, 1.2)}`, fill: "#e08a2c" },
    ],
  },
  {
    name: "body",
    shapes: [
      { d: "M 0 -4 C -0.8 -7 -2 -8.6 -3.6 -9.4 M 0 -4 C 0.8 -7 2 -8.6 3.6 -9.4", stroke: "#8a7a3a", width: 0.7 },
      { d: "M 0 -4 L 0 4", stroke: "#5b5020", width: 1.6 },
    ],
  },
];
/** Where the butterfly wanders at [t] seconds, around the left of the owl. */
export function butterflyAt(t: number): { x: number; y: number } {
  return { x: 110 + 70 * Math.sin((2 * Math.PI * t) / 14.6), y: 240 + 24 * Math.sin((2 * Math.PI * t) / 6.2) };
}
/** Where it settles when tapped: on the owl's head. */
export const BUTTERFLY_REST = { x: 196, y: 236 };

/** Drawn with its head towards +y: the way it flies as it circles the moon. */
export const MOTH: Part[] = [
  {
    name: "wings",
    shapes: [
      { d: "M 0 0 C -4 1 -8.5 -1 -7.5 -4.5 C -6 -7 -1.5 -5 0 -2 Z M 0 0 C 4 1 8.5 -1 7.5 -4.5 C 6 -7 1.5 -5 0 -2 Z", fill: "#bfae8a", stroke: "#a08d68", width: 0.5 },
      { d: "M 0 2.5 C -3 6 -10 7.5 -11 4.5 C -11 0 -5 -2.5 0 -1 Z M 0 2.5 C 3 6 10 7.5 11 4.5 C 11 0 5 -2.5 0 -1 Z", fill: "#d6c9ae", stroke: "#a08d68", width: 0.5 },
      { d: `${ellipse(-6.6, 3, 1)} ${ellipse(6.6, 3, 1)}`, fill: "#8f7d5a" },
    ],
  },
  {
    name: "body",
    shapes: [
      { d: "M 0 3 L -2.4 6.6 M 0 3 L 2.4 6.6", stroke: "#a08d68", width: 0.6 },
      { d: ellipse(0, 0, 1.4, 3.8), fill: "#8f7d5a" },
    ],
  },
];

export const BAT: Part[] = [
  {
    name: "wings",
    shapes: [
      {
        d: "M 0 2 C -4 -2 -8 -4 -13 -2 C -11 -1 -10 1 -10 3 C -8 1 -6 2 -5 4 C -4 2 -2 2 0 4 C 2 2 4 2 5 4 C 6 2 8 1 10 3 C 10 1 11 -1 13 -2 C 8 -4 4 -2 0 2 Z",
        fill: "$bat",
        stroke: "$rim",
        width: 1.1,
      },
    ],
  },
  { name: "body", shapes: [{ d: "M -1.9 0 L -1.8 -3 L -0.2 -1.2 Z M 1.9 0 L 1.8 -3 L 0.2 -1.2 Z", fill: "$bat" }, { d: ellipse(0, 1.6, 2, 3), fill: "$bat" }] },
];
/** A bat crossing the sky, [phase] of the way, from the right to beyond the left edge. */
export function batAt(phase: number, y: number): { x: number; y: number } {
  return { x: 420 - 500 * phase, y: y - 60 * Math.sin(Math.PI * phase) + 10 * phase };
}
/** Where in its crossing a bat is when the scene appears, so it is in sight from the start. */
export const BAT_START = 0.45;
/**
 * The one bat of a bat night, and Halloween's three: [y, scale, phase offset].
 * Low enough that the arc of their crossing stays below the panel's top.
 */
export const BATS: [number, number, number][] = [
  [84, 1.3, 0],
  [118, 1.05, 0.33],
  [136, 0.9, 0.69],
];

/**
 * The web is strung in a fork: a bare shoot leaves the branch right of the owl
 * and runs under it, so wood holds the threads above and below, and one long
 * thread closes the open side. The shoot is there on every day with a web, by
 * day and by night, and rides the branch with it.
 */
export const WEB_SHOOT = "M 234 416 C 247 444 282 462 326 465";
export const WEB_CENTRE = { x: 291, y: 438.5 };
/** Where the threads end, clockwise: on the branch, on the closing thread, on the shoot. */
export const WEB_ANCHORS: [number, number][] = [
  [256, underOf(256) - 1],
  [279, underOf(279) - 1],
  [302, underOf(302) - 1],
  [323, underOf(323) - 1],
  [321, 440],
  [323.4, 464.8],
  [297.2, 460.6],
  [271.3, 451.3],
  [249.8, 437.1],
];
/** How far out the rings are, of the way from the middle to where the threads end. */
const WEB_RINGS = [0.2, 0.38, 0.56, 0.74];
/** Whether the web's shoot is on the branch on [day]. */
export const webShoot = (day: OwlDay) => day.dayVisitor === "web" || day.nightVisitor === "web";

/** The threads, with the middle at [cy]; the rings sag inwards between them. */
export function webPath(cy: number): string {
  const cx = WEB_CENTRE.x;
  const p = (x: number, y: number) => `${x.toFixed(1)} ${y.toFixed(1)}`;
  const rays = WEB_ANCHORS.map(([x, y]) => `M ${p(cx, cy)} L ${p(x, y)}`);
  const [from, mid, to] = WEB_ANCHORS.slice(3, 6);
  const closing = `M ${p(...from)} Q ${p(2 * mid[0] - (from[0] + to[0]) / 2, 2 * mid[1] - (from[1] + to[1]) / 2)} ${p(...to)}`;
  const rings = WEB_RINGS.map((ring) => {
    const at = WEB_ANCHORS.map(([x, y]) => [cx + (x - cx) * ring, cy + (y - cy) * ring] as const);
    const arcs = at.map(([ax, ay], i) => {
      const [x, y] = at[(i + 1) % at.length];
      return `Q ${p(cx + ((ax + x) / 2 - cx) * 0.84, cy + ((ay + y) / 2 - cy) * 0.84)} ${p(x, y)}`;
    });
    return `M ${p(...at[0])} ${arcs.join(" ")}`;
  });
  return [...rays, closing, ...rings].join(" ");
}

// ── The season's things on the branch ─────────────────────────────────────

/** Where blossom opens, as [x, y below the branch's top (negative above), size]; the first three on the twig. */
export function blossoms(bend = 0): [number, number, number][] {
  const end = twigEnd(bend);
  const join = branchY(TWIG_X, bend);
  return [
    [end.x + 2, end.y + 3, 1],
    [end.x - 8, end.y - 5, 0.85],
    [TWIG_X - 10, join + 14, 0.8],
    [316, topOf(316, bend) - 6, 0.95],
    [302, topOf(302, bend) - 5, 0.8],
    [86, topOf(86, bend) - 6, 0.9],
    [268, branchY(268, bend) + 8, 0.8],
  ];
}

/** Five petals around a pink heart, at the origin, [rotation] degrees turned. */
export function flower(rotation: number): Shape[] {
  let petals = "";
  for (let i = 0; i < 5; i++) {
    const a = ((i * 72 + rotation) * Math.PI) / 180;
    petals += `${ellipse(Math.cos(a) * 3.3, Math.sin(a) * 3.3, 3.1)} `;
  }
  return [
    { d: petals.trim(), fill: "$petal", stroke: "$petalEdge", width: 0.6 },
    { d: ellipse(0, 0, 1.7), fill: "#eba0b6" },
    { d: ellipse(0, 0, 0.7), fill: "#e7b43a" },
  ];
}

/** An acorn hanging from the underside of the branch at the origin. */
export const ACORN: Shape[] = [
  { d: "M 0 0 L 1 6", stroke: "#6b4a2f", width: 1.6 },
  { d: ellipse(1.2, 15, 4.6, 6.4), fill: "#b8893f" },
  { d: ellipse(0, 13, 1.2, 3), fill: "#e3c27a", opacity: 0.55 },
  { d: "M -4.6 10 C -5 5 7 5 7 10 C 5 11.4 -3 11.4 -4.6 10 Z", fill: "#7a5634" },
  { d: "M -3 8.6 L 5.6 8.6", stroke: "#5c3e24", width: 0.7 },
];
export const ACORN_XS = [238, 272];

/** The snow lying on the branch's upper side. */
const SNOW_BUMPS = (() => {
  const random = mulberry32(505);
  return Array.from({ length: 92 }, () => 2.2 + random() * 2.6);
})();
/** How much of its height the snow keeps at [x]: it thins out towards the branch's tip. */
const snowDepth = (x: number) => Math.max(0, Math.min(1, (BRANCH_TIP_X - x) / 30));
/** How far things standing on the branch are raised when snow lies: they stand in it, not under it. */
export const SNOW_LIFT = 2;
/** Snow on the squirrel's tail, in the squirrel's units: it moves with the tail. */
export const TAIL_SNOW = "M -25 -47 C -15 -61.5 6 -60.5 4 -46 C 1 -53 -3 -53.5 -8 -52.5 C -14 -52.5 -19 -50 -25 -47 Z";
export function snowPath(bend: number): string {
  const top: string[] = [];
  const base: string[] = [];
  SNOW_BUMPS.forEach((bump, i) => {
    const x = -220 + i * 6;
    const t = topOf(x, bend);
    top.push(`${x} ${n(t - (bump + (x < 0 ? 1.5 : 0)) * snowDepth(x))}`);
    base.push(`${x} ${n(t + 2 * snowDepth(x))}`);
  });
  return `M ${top.join(" L ")} L ${base.reverse().join(" L ")} Z`;
}
/** The snow cap on the owl's head and on its ear tufts, in the owl's own units. */
export const SNOW_CAP =
  "M -40 -160 C -34 -186 34 -186 40 -160 C 33 -165 26 -168 18 -167 C 10 -170 -6 -171 -14 -168 C -24 -168 -33 -165 -40 -160 Z";

/** Rime along the branch's upper edge. */
export function frostPath(bend: number): string {
  const points: string[] = [];
  for (let x = -200; x < 314; x += 12) points.push(`${x} ${n(topOf(x, bend) + 0.2)}`);
  return `M ${points.join(" L ")}`;
}
// ── Marked days ────────────────────────────────────────────────────────────

/** Christmas: lights in loops under the branch, all along it for a wide panel, and a bauble on the twig. */
export const LIGHT_XS = [-210, -160, -110, -60, -10, 40, 90, 140, 190, 240, 290];
export const BULB_COLOURS = ["#ffcf5a", "#ff6b5a", "#7fd1ff", "#9ef08a"];
export function lights(bend: number): { wire: string; bulbs: { x: number; y: number; colour: string }[] } {
  let wire = "";
  const bulbs: { x: number; y: number; colour: string }[] = [];
  for (let i = 0; i < LIGHT_XS.length - 1; i++) {
    const a = LIGHT_XS[i];
    const b = LIGHT_XS[i + 1];
    const ya = underOf(a, bend) - 1;
    const yb = underOf(b, bend) - 1;
    const mx = (a + b) / 2;
    const my = (ya + yb) / 2 + 12;
    wire += `M ${a} ${n(ya)} Q ${mx} ${n(my)} ${b} ${n(yb)} `;
    [0.3, 0.7].forEach((t, j) => {
      bulbs.push({
        x: n((1 - t) ** 2 * a + 2 * t * (1 - t) * mx + t * t * b),
        y: n((1 - t) ** 2 * ya + 2 * t * (1 - t) * my + t * t * yb + 3),
        colour: BULB_COLOURS[(i * 2 + j) % 4],
      });
    });
  }
  return { wire: wire.trim(), bulbs };
}
/** The bauble, hanging from its string at the origin. */
export const BAUBLE: Shape[] = [
  { d: "M 0 0 L 0 13", stroke: "$text", width: 0.8 },
  { d: ellipse(0, 20, 7), fill: "#c8323c" },
  { d: "M -2.5 11.5 L 2.5 11.5 L 2.5 14.5 L -2.5 14.5 Z", fill: "#d9b44a" },
  { d: ellipse(-2.4, 17.6, 2, 1.3), fill: "#ffffff", opacity: 0.55 },
];

/** Nikolaus: a boot on the branch left of the owl, with a candy cane in it. */
export const BOOT_X = 74;
export const BOOT: Shape[] = [
  { d: "M 2.5 -26 L 2.5 -36 A 4.5 4.5 0 0 1 11.5 -36 L 11.5 -34.5", stroke: "$snowEdge", width: 4.4 },
  { d: "M 2.5 -26 L 2.5 -36 A 4.5 4.5 0 0 1 11.5 -36 L 11.5 -34.5", stroke: "#fbfbf6", width: 3.2 },
  { d: "M 1.7 -29.2 L 3.3 -30.4 M 1.7 -33.2 L 3.3 -34.4 M 4.4 -38.6 L 3.3 -39.7 M 8 -39.6 L 8.4 -41.1 M 10.6 -37 L 12.1 -37.4", stroke: "#d8312b", width: 1.5 },
  { d: "M -8.1 0 L -8.1 -21.6 L 6.8 -21.6 L 6.8 -9.5 C 14.9 -9.5 18.9 -6.1 18.9 0 Z", fill: "#c8323c" },
  { d: "M -10.5 -27 L 9.2 -27 C 11.1 -27 11.1 -19.7 9.2 -19.7 L -10.5 -19.7 C -12.4 -19.7 -12.4 -27 -10.5 -27 Z", fill: "#fbfbf6", stroke: "$snowEdge", width: 0.7 },
  { d: "M -7.4 -0.8 L 18.2 -0.8", stroke: "#8e1f28", width: 1.5 },
  { d: ellipse(-11.3, -23.5, 3.5), fill: "#fbfbf6", stroke: "$snowEdge", width: 0.7 },
];

/** Easter: painted eggs on threads under the branch, [x, colour, pattern, thread length]. */
export const EGGS: [number, string, string, number][] = [
  [76, "#e8693a", "#f5d04a", 10],
  [108, "#5fb3e0", "#fbfbf6", 16],
  [252, "#9ad06a", "#e8693a", 9],
  [290, "#d77ad0", "#fbfbf6", 15],
  [316, "#f5d04a", "#5fb3e0", 8],
];
/** An egg on its thread from the origin. */
export function egg(colour: string, pattern: string, thread: number): Shape[] {
  const y = thread + 6;
  return [
    { d: `M 0 0 L 0 ${thread}`, stroke: "$text", width: 0.7 },
    { d: ellipse(0, y, 4.6, 6), fill: colour },
    { d: `M -3.6 ${y - 0.5} l 1.8 -1.8 l 1.8 1.8 l 1.8 -1.8 l 1.8 1.8`, stroke: pattern, width: 1.2 },
    { d: `${ellipse(-1.6, y + 3, 0.9)} ${ellipse(1.8, y + 2.6, 0.9)}`, fill: pattern },
  ];
}

/** Halloween: a pumpkin on the branch left of the owl; its face glows by night. */
export const PUMPKIN_X = 62;
export const PUMPKIN: Shape[] = [
  { d: "M -1.7 -24 C -1.2 -30 2.3 -32 4.6 -31 L 3.5 -28.8 C 1.8 -28.8 1.2 -26.5 1.7 -24 Z", fill: "#5e6a3a" },
  { d: ellipse(-8, -12.6, 9.2, 12), fill: "#d9731f" },
  { d: ellipse(8, -12.6, 9.2, 12), fill: "#d9731f" },
  { d: ellipse(0, -13.2, 9.8, 13.2), fill: "#ec8a2c" },
];
export const PUMPKIN_FACE =
  "M -8 -16 L -3.4 -16 L -5.7 -20.6 Z M 3.4 -16 L 8 -16 L 5.7 -20.6 Z M -8 -9.2 Q 0 -3.4 8 -9.2 Q 3.4 -6.9 1.7 -8.5 L 0 -6.9 L -1.7 -8.5 Q -3.4 -6.9 -8 -9.2 Z";

/** New Year's Eve: bursts far off in the sky, [x, y, colour]. */
export const BURSTS: [number, number, string][] = [
  [70, 44, "#ffcf5a"],
  [196, 36, "#ff7a8a"],
  [128, 112, "#8fd3ff"],
  [322, 152, "#b6f08a"],
];
export function burstRays(x: number, y: number): string {
  let d = "";
  for (let k = 0; k < 14; k++) {
    const a = (k / 14) * Math.PI * 2;
    d += `M ${n(x + Math.cos(a) * 5)} ${n(y + Math.sin(a) * 5)} L ${n(x + Math.cos(a) * 24)} ${n(y + Math.sin(a) * 24)} `;
  }
  return d.trim();
}

// ── Weather ────────────────────────────────────────────────────────────────

/** A cloud, centred on the origin. */
export const CLOUD = "M -34 10 C -46 10 -46 -7 -31 -7 C -31 -21 -13 -25 -5 -15 C 1 -30 27 -28 26 -9 C 41 -11 45 10 30 10 Z";
/** [x, y, scale]: a few on a cloudy day, more when it rains or snows. All of each stays inside the scene, as far as it drifts. */
export const CLOUDS_FAIR: [number, number, number][] = [
  [246, 96, 1.25],
  [96, 52, 0.9],
  [178, 36, 0.75],
];
export const CLOUDS_WET: [number, number, number][] = [
  [262, 84, 1.45],
  [150, 48, 1.25],
  [78, 84, 1.1],
  [214, 36, 1.05],
];
export const BOLT = "M 96 44 L 84 82 L 96 82 L 80 128";

/** Fog: wide soft bands [x, y, rx, ry], two behind the owl and one low in front. */
export const FOG_BACK: [number, number, number, number][] = [
  [160, 140, 230, 26],
  [200, 330, 240, 32],
];
export const FOG_FRONT: [number, number, number, number] = [170, 438, 250, 22];

export interface Drop {
  x: number;
  /** Where in its fall it starts, 0 to 1. */
  phase: number;
  /** Seconds for one fall. */
  duration: number;
  opacity: number;
}
export const RAIN: Drop[] = (() => {
  const random = mulberry32(101);
  return Array.from({ length: 64 }, () => ({
    x: -20 + random() * 420,
    phase: random(),
    duration: 0.62 + random() * 0.3,
    opacity: 0.35 + random() * 0.3,
  }));
})();

export interface Flake extends Drop {
  r: number;
  /** Where in its sway it starts, 0 to 1. */
  sway: number;
}
export const SNOW: Flake[] = (() => {
  const random = mulberry32(202);
  return Array.from({ length: 50 }, () => ({
    x: -10 + random() * 390,
    phase: random(),
    duration: 8 + random() * 6,
    opacity: 0.6 + random() * 0.4,
    r: 0.9 + random() * 1.8,
    sway: random(),
  }));
})();

export const FIREFLIES = (() => {
  const random = mulberry32(303);
  return Array.from({ length: 9 }, () => ({
    x: 20 + random() * 320,
    y: 260 + random() * 150,
    blink: 2.4 + random() * 2,
    drift: 4 + random() * 4,
    phase: random(),
  }));
})();

/** Leaves blown past on a windy day: [y, phase]. */
export const BLOWN = (() => {
  const random = mulberry32(404);
  return Array.from({ length: 4 }, (_, i) => ({ y: 150 + random() * 200, phase: i / 4 + random() * 0.1, jitter: random() - 0.5 }));
})();
/** Gusts drawn as thin curls, [y]. */
export const GUSTS = [130, 230, 330];
export function gustPath(y: number): string {
  return `M 360 ${y} C 300 ${y - 10} 240 ${y + 10} 170 ${y} C 140 ${y - 4} 120 ${y - 18} 138 ${y - 22}`;
}

/** How fast things fall, in scene units over one fall: from above the visible sky to below the branch. */
export const fallFrom = (top: number) => ({ top: top - 20, length: 490 - top });

/** A shape's colour for SVG: a "$token" becomes the matching --owl-* variable. */
export function paint(colour: string | undefined): string {
  if (!colour) return "none";
  if (!colour.startsWith("$")) return colour;
  return `var(--owl-${colour.slice(1).replace(/[A-Z]/g, (c) => `-${c.toLowerCase()}`)})`;
}
