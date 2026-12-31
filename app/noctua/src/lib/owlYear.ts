/*
 * The owl's year: what the scene at the end of the feed shows besides the
 * owl, the moon and the stars — the season on the branch, the day's weather,
 * a visitor on some days and a few marked days. Worked out from the date
 * alone, without drawing anything, so both clients show the same branch on
 * the same day without asking the server. The Android app's OwlYear.kt
 * mirrors this line for line; owlYear.test.ts and OwlYearTest pin the same
 * rolls in both.
 *
 * Why: decisions/2026-11-29-the-owls-year.md.
 */

import { sunTimes } from "./nightSky.ts";

/** mulberry32: small, and the same in Kotlin with Int arithmetic. A number in [0, 1). */
export function mulberry32(seed: number): () => number {
  let state = seed | 0;
  return () => {
    state = (state + 0x6d2b79f5) | 0;
    let t = Math.imul(state ^ (state >>> 15), 1 | state);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

export type Weather = "clear" | "cloudy" | "rain" | "snow" | "fog" | "wind" | "storm";
export const WEATHERS: Weather[] = ["clear", "cloudy", "rain", "snow", "fog", "wind", "storm"];

/**
 * How likely each weather is, by month (January first), in the order of
 * WEATHERS. Rain is rarer than real days with a drop of rain: a rainy scene
 * is a whole day of it, and it was too often (2026-12-01).
 */
const WEATHER_WEIGHTS: number[][] = [
  [24, 30, 6, 24, 14, 2, 0],
  [24, 30, 8, 18, 12, 8, 0],
  [30, 32, 12, 5, 5, 16, 0],
  [34, 36, 14, 2, 2, 10, 2],
  [44, 32, 12, 0, 2, 4, 6],
  [50, 23, 9, 0, 2, 4, 12],
  [54, 18, 8, 0, 1, 4, 15],
  [52, 21, 8, 0, 3, 4, 12],
  [40, 30, 9, 0, 12, 7, 2],
  [26, 32, 12, 0, 18, 12, 0],
  [16, 41, 14, 3, 18, 8, 0],
  [20, 36, 9, 18, 15, 2, 0],
];

export type Visitor =
  | "squirrel"
  | "robin"
  | "bluetit"
  | "snail"
  | "ladybird"
  | "butterfly"
  | "fireflies"
  | "moth"
  | "bat"
  | "web";

interface VisitorRule {
  visitor: Visitor;
  /** By day while the owl sleeps, by night while it watches, or either. */
  when: "day" | "night" | "both";
  fits: (month: number, weather: Weather, dayOfYear: number) => boolean;
  weight: (month: number, weather: Weather) => number;
}

const among = (weather: Weather, list: Weather[]) => list.includes(weather);

/** Winter in the owl's year: December to February. */
export const isWinter = (month: number) => month === 12 || month <= 2;

/**
 * In this order in both clients: the pick walks the list. Each visitor
 * comes in the months it really is about in Central Europe, most often in its
 * own season (decisions/2026-11-29-the-owls-year.md, 2026-11-30).
 */
const VISITOR_RULES: VisitorRule[] = [
  // Squirrels don't hibernate: out all year, in snow too, busiest in autumn.
  { visitor: "squirrel", when: "day", fits: (_, w) => !among(w, ["rain", "storm"]), weight: (m) => (m >= 9 && m <= 11 ? 5 : isWinter(m) ? 4 : 3) },
  // Robins and blue tits stay all year, most noticed in winter (and the tits in spring).
  { visitor: "robin", when: "day", fits: (_, w) => w !== "storm", weight: (m) => (m >= 11 || m <= 2 ? 4 : 1) },
  { visitor: "bluetit", when: "day", fits: (_, w) => !among(w, ["rain", "storm"]), weight: (m) => ((m >= 3 && m <= 5) || isWinter(m) ? 3 : 1) },
  // Snails come out whenever it is mild and wet.
  { visitor: "snail", when: "both", fits: (m, w) => m >= 3 && m <= 11 && w === "rain", weight: () => 7 },
  // Ladybirds and brimstones overwinter as adults and are out on the first warm days.
  { visitor: "ladybird", when: "day", fits: (m, w) => m >= 3 && m <= 10 && among(w, ["clear", "cloudy"]), weight: (m) => (m >= 4 && m <= 8 ? 2 : 1) },
  { visitor: "butterfly", when: "day", fits: (m, w) => m >= 2 && m <= 10 && w === "clear", weight: (m) => (m >= 4 && m <= 9 ? 3 : 1) },
  { visitor: "fireflies", when: "night", fits: (_, w, doy) => doy >= 160 && doy <= 198 && among(w, ["clear", "cloudy"]), weight: () => 10 },
  // Some moth flies all year: winter moths in November and December, early moths from January.
  { visitor: "moth", when: "night", fits: (_, w) => !among(w, ["rain", "storm", "fog", "snow"]), weight: (m) => (m >= 5 && m <= 9 ? 3 : 2) },
  // Bats hibernate in deep winter but fly on mild nights in November and March.
  { visitor: "bat", when: "night", fits: (m, w) => m >= 3 && m <= 11 && among(w, ["clear", "cloudy", "wind"]), weight: (m) => (m >= 4 && m <= 10 ? 3 : 2) },
  // Dewy webs in autumn, frosted ones on clear or foggy winter days.
  {
    visitor: "web",
    when: "both",
    fits: (m, w) => (m >= 9 && m <= 11 && among(w, ["fog", "clear", "cloudy"])) || (isWinter(m) && among(w, ["fog", "clear"])),
    weight: (m, w) => (isWinter(m) ? 3 : w === "fog" ? 8 : 2),
  },
];

/** How often a visitor comes, when one fits: 5 in 10 days, 4 in 10 nights, most midsummer nights for the fireflies. */
const DAY_CHANCE = 0.5;
const NIGHT_CHANCE = 0.4;
const FIREFLY_CHANCE = 0.8;

export type Marked = "christmas" | "nikolaus" | "newyear" | "easter" | "perseids" | "halloween";

/** Marked days with nothing to show by day leave the day's visitor be. */
const NIGHT_ONLY: Marked[] = ["newyear", "perseids"];

/** Easter Sunday in [year] (the anonymous Gregorian computus). */
export function easterSunday(year: number): { month: number; day: number } {
  const a = year % 19;
  const b = Math.floor(year / 100);
  const c = year % 100;
  const d = Math.floor(b / 4);
  const e = b % 4;
  const f = Math.floor((b + 8) / 25);
  const g = Math.floor((b - f + 1) / 3);
  const h = (19 * a + b - d - g + 15) % 30;
  const i = Math.floor(c / 4);
  const k = c % 4;
  const l = (32 + 2 * e + 2 * i - h - k) % 7;
  const m = Math.floor((a + 11 * h + 22 * l) / 451);
  return { month: Math.floor((h + l - 7 * m + 114) / 31), day: ((h + l - 7 * m + 114) % 31) + 1 };
}

export function markedDay(year: number, month: number, day: number): Marked | null {
  const easter = easterSunday(year);
  const fromEaster = Math.round(
    (Date.UTC(year, month - 1, day) - Date.UTC(year, easter.month - 1, easter.day)) / 86_400_000,
  );
  if (fromEaster >= -2 && fromEaster <= 1) return "easter"; // Good Friday to Easter Monday
  if (month === 12 && day >= 24 && day <= 26) return "christmas";
  if (month === 12 && day === 31) return "newyear";
  if (month === 12 && day === 6) return "nikolaus";
  if (month === 10 && day === 31) return "halloween";
  if (month === 8 && day >= 11 && day <= 13) return "perseids";
  return null;
}

export interface OwlDay {
  year: number;
  month: number;
  day: number;
  dayOfYear: number;
  weather: Weather;
  /** Who comes by while the owl sleeps, and while it watches. */
  dayVisitor: Visitor | null;
  nightVisitor: Visitor | null;
  /** Snow on the branch and the owl's head: it snowed today, or yesterday and it stayed cold and dry. */
  snowLies: boolean;
  /** Rime on the branch: a cold, clear or foggy day without snow. */
  frost: boolean;
  marked: Marked | null;
  /** How much of the summer's leaves are on the branch, 0 to 1; a windy autumn day takes some early. */
  leaves: number;
}

export function dayOfYear(year: number, month: number, day: number): number {
  return Math.round((Date.UTC(year, month - 1, day) - Date.UTC(year, 0, 1)) / 86_400_000) + 1;
}

function pick<T>(entries: [T, number][], u: number): T | null {
  const total = entries.reduce((sum, [, w]) => sum + w, 0);
  if (total <= 0) return null;
  let x = u * total;
  for (const [item, w] of entries) {
    x -= w;
    if (x < 0) return item;
  }
  return entries[entries.length - 1][0];
}

function rollWeather(random: () => number, month: number): Weather {
  return pick(
    WEATHERS.map((w, i): [Weather, number] => [w, WEATHER_WEIGHTS[month - 1][i]]),
    random(),
  )!;
}

const seedOf = (year: number, month: number, day: number) => year * 10_000 + month * 100 + day;

/** The owl's day for a date: one seeded roll, the same on every device. */
export function owlDay(year: number, month: number, day: number): OwlDay {
  const random = mulberry32(seedOf(year, month, day));
  const rolled = rollWeather(random, month);
  const doy = dayOfYear(year, month, day);
  const marked = markedDay(year, month, day);
  // A night with something to watch in the sky gets it: rain, storm and fog clear.
  const weather: Weather =
    marked && NIGHT_ONLY.includes(marked) && among(rolled, ["rain", "storm", "fog"]) ? "clear" : rolled;
  const visitorFor = (when: "day" | "night", chance: number): Visitor | null => {
    const u1 = random();
    const u2 = random();
    const fits = VISITOR_RULES.filter((r) => (r.when === when || r.when === "both") && r.fits(month, weather, doy));
    const odds = fits.some((r) => r.visitor === "fireflies") ? FIREFLY_CHANCE : chance;
    if (u1 >= odds) return null;
    return pick(fits.map((r): [Visitor, number] => [r.visitor, r.weight(month, weather)]), u2);
  };
  const dayVisitor = visitorFor("day", DAY_CHANCE);
  const nightVisitor = visitorFor("night", NIGHT_CHANCE);

  const before = new Date(Date.UTC(year, month - 1, day - 1));
  const pm = before.getUTCMonth() + 1;
  const yesterday = rollWeather(mulberry32(seedOf(before.getUTCFullYear(), pm, before.getUTCDate())), pm);
  const snowLies =
    rolled === "snow" ||
    (yesterday === "snow" && among(rolled, ["clear", "cloudy", "fog", "wind"]) && (month >= 11 || month <= 3));

  const s = season(doy);
  return {
    year,
    month,
    day,
    dayOfYear: doy,
    weather,
    // A marked day replaces the visitor, so the branch never gets crowded.
    dayVisitor: marked && !NIGHT_ONLY.includes(marked) ? null : dayVisitor,
    nightVisitor: marked ? null : nightVisitor,
    snowLies,
    frost: s.cold && among(weather, ["clear", "fog"]) && !snowLies,
    marked,
    leaves: Math.max(0, s.fullness - (weather === "wind" && doy > 260 ? 0.12 : 0)),
  };
}

/**
 * Which date's roll holds at [at]: the owl's day runs from sunrise to
 * sunrise in Frankfurt, so nothing changes while it is awake. Sunrise there
 * is always after 03:00 UTC and Berlin's midnight before it, so the UTC date
 * of the last sunrise is the day, with no time zones to handle.
 */
export function owlDate(at: Date): { year: number; month: number; day: number } {
  const sun = sunTimes(at);
  const d = new Date(Date.UTC(at.getUTCFullYear(), at.getUTCMonth(), at.getUTCDate() - (sun && at < sun.sunrise ? 1 : 0)));
  return { year: d.getUTCFullYear(), month: d.getUTCMonth() + 1, day: d.getUTCDate() };
}

export function owlDayAt(at: Date): OwlDay {
  const d = owlDate(at);
  return owlDay(d.year, d.month, d.day);
}

// ── The season on the branch ───────────────────────────────────────────────

export interface Season {
  /** How much of the summer's leaves are out, 0 to 1. */
  fullness: number;
  /** How swollen the buds are, 0 to 1, before the leaves. */
  buds: number;
  /** How much blossom, 0 to 1. */
  blossom: number;
  acorns: boolean;
  /** Deep winter: the owl fluffs up. */
  cold: boolean;
}

const clamp01 = (v: number) => Math.max(0, Math.min(1, v));

export function season(doy: number): Season {
  const fullness = doy < 85 ? 0 : doy < 135 ? (doy - 85) / 50 : doy < 275 ? 1 : doy < 336 ? 1 - (doy - 275) / 61 : 0;
  return {
    fullness,
    buds: doy >= 48 && doy < 100 ? clamp01((doy - 48) / 30) : 0,
    blossom: doy >= 76 && doy < 122 ? Math.min(clamp01((doy - 76) / 10), clamp01((122 - doy) / 12)) : 0,
    acorns: doy >= 252 && doy < 318,
    cold: doy < 60 || doy >= 335,
  };
}

/** A leaf's colour through the year, by day of the year: lime in spring, deep green, yellow, orange, rust. */
const LEAF_STOPS: [number, number][] = [
  [80, 0xb4d66a],
  [130, 0x7aa653],
  [200, 0x5b8a3f],
  [250, 0x5b8a3f],
  [268, 0x9fa83b],
  [284, 0xe0b02e],
  [300, 0xdf8a2c],
  [318, 0xc4562a],
  [336, 0x94452c],
];

function mixRgb(a: number, b: number, t: number): number {
  const ch = (c: number, s: number) => (c >> s) & 0xff;
  const mix = (s: number) => Math.round(ch(a, s) + (ch(b, s) - ch(a, s)) * t);
  return (mix(16) << 16) | (mix(8) << 8) | mix(0);
}

/** The colour, as 0xRRGGBB, of a leaf whose own clock reads [day] (the day of the year, shifted by the leaf). */
export function leafColor(day: number, dark: boolean): number {
  let color = LEAF_STOPS[0][1];
  if (day >= LEAF_STOPS[LEAF_STOPS.length - 1][0]) color = LEAF_STOPS[LEAF_STOPS.length - 1][1];
  else {
    for (let i = 1; i < LEAF_STOPS.length; i++) {
      if (day < LEAF_STOPS[i][0]) {
        const [d0, c0] = LEAF_STOPS[i - 1];
        const [d1, c1] = LEAF_STOPS[i];
        color = mixRgb(c0, c1, clamp01((day - d0) / (d1 - d0)));
        break;
      }
    }
  }
  return dark ? mixRgb(color, 0x1e2a14, 0.18) : color;
}

export const hex = (rgb: number) => `#${rgb.toString(16).padStart(6, "0")}`;

/** Where a leaf grows. */
export interface LeafSlot {
  /** Along the branch, on its upper side or ([below]) its lower one… */
  x?: number;
  below?: boolean;
  /** …or on the twig, this far from where the twig joins. */
  twig?: [number, number];
  /** Pointing at this many degrees (0 right, 90 down). */
  angle: number;
  size: number;
  /** When it comes and goes: leaves out while the season's fullness is above it. Low ones bud first and fall last. */
  order: number;
  /** Shifts its colour by up to ten days either way, so the branch turns one leaf at a time. */
  jitter: number;
  dark: boolean;
}

/** The first nine are where the summer branch always had its leaves; the rest fill it out. */
export const LEAF_SLOTS: LeafSlot[] = [
  { x: 324, angle: -22, size: 0.9, order: 0.02, jitter: -1, dark: false },
  { x: 92, angle: -118, size: 0.9, order: 0.1, jitter: 0.4, dark: false },
  { x: 292, angle: -58, size: 0.9, order: 0.18, jitter: 0.8, dark: false },
  { twig: [-32, 22], angle: 150, size: 1, order: 0.24, jitter: -0.3, dark: false },
  { x: 262, below: true, angle: 112, size: 0.8, order: 0.3, jitter: 0.2, dark: true },
  { x: 100, angle: -72, size: 0.8, order: 0.36, jitter: 0.9, dark: true },
  { twig: [-11, 12.5], angle: 58, size: 0.75, order: 0.42, jitter: -0.6, dark: false },
  { x: 312, below: true, angle: 64, size: 0.85, order: 0.48, jitter: 0.1, dark: true },
  { twig: [-32, 22], angle: 196, size: 0.85, order: 0.54, jitter: 0.5, dark: true },
  { x: 20, angle: -104, size: 0.85, order: 0.62, jitter: -0.8, dark: false },
  { x: 236, angle: -112, size: 0.8, order: 0.68, jitter: 0.3, dark: true },
  { x: 40, below: true, angle: 118, size: 0.8, order: 0.74, jitter: 0.7, dark: false },
  { x: -8, angle: -70, size: 0.9, order: 0.8, jitter: -0.2, dark: true },
  { x: 250, angle: -66, size: 0.85, order: 0.86, jitter: -0.5, dark: false },
  { x: 284, below: true, angle: 88, size: 0.75, order: 0.92, jitter: 0.6, dark: true },
];

/**
 * Whether the leaf in [slot] is on the branch while [visitor] is there: out
 * by the season, and not growing through the bird that perches there or the web's fork.
 */
export function leafOut(slot: LeafSlot, day: OwlDay, visitor: Visitor | null): boolean {
  if (day.leaves <= slot.order) return false;
  if (slot.below && slot.x !== undefined && slot.x > 250 && (day.dayVisitor === "web" || day.nightVisitor === "web")) return false;
  if (visitor === "robin" || visitor === "bluetit") return slot.x !== 292;
  return true;
}

/** Whether the blossom at the branch's tip makes way for [visitor], which perches or passes there. */
export const tipTaken = (visitor: Visitor | null) =>
  visitor === "robin" || visitor === "bluetit" || visitor === "snail" || visitor === "ladybird";

/** How big a leaf in [slot] is on [doy]: small in early spring, full from June. */
export function leafGrowth(slot: LeafSlot, doy: number): number {
  return doy < 160 ? Math.max(0.4, Math.min(1, (doy - 85 - slot.order * 30) / 34)) : 1;
}
