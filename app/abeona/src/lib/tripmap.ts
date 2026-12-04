/**
 * What the trip's map shows at a moment of the travel day: the route split
 * where the traveller is, the stops and which of them are named, the
 * traveller with a direction, the train still on its way to the boarding
 * stop, and what the camera frames. Pure, from the clock and the live values,
 * like the travel day — and mirrored in Kotlin by
 * android/abeona/.../domain/TripMapModel.kt. Change both together; the cases
 * both suites run are in tripmap.fixtures.json
 * (decisions/2026-12-02-abeona-map-on-the-travel-day.md).
 */
import { rideProgress } from "./progress.ts";
import { distanceMetres } from "./travelday.ts";
import type { Leg, Stopover } from "./transit";

/** [lon, lat], as the legs' polylines. */
export type Point = [number, number];

/** The moment the map draws: off the travel day it is the overview. */
export type MapMoment = "overview" | "before_leaving" | "at_station" | "on_board" | "changing" | "arrived";

/** The stretch of the train to catch's run up to the boarding stop (abeona-transit approach.ts). */
export interface ApproachRun {
  stops: Stopover[];
  polyline: Point[] | null;
}

/** The traveller: the train's Wi-Fi, the device's position, or where the timetable puts the train. */
export interface MapMarkerInput {
  lat: number;
  lon: number;
  kind: "wifi" | "location" | "timetable";
  /** Metres, for a device fix. */
  accuracy?: number | null;
  /** When it was read (ms); a timetable estimate is always now. */
  at?: number | null;
}

export interface MapInput {
  /** The journey as followed. */
  legs: Leg[];
  moment: MapMoment;
  /** The ride the day is about: on board, or the one to catch. */
  legIndex: number | null;
  now: number;
  marker: MapMarkerInput | null;
  approach?: ApproachRun | null;
}

/**
 * How a line is drawn: the whole route off the travel day; on it, what lies
 * behind the traveller, the ride in focus ahead of them, the rides after it
 * (as the journey bar: burgundy once done, muted ahead), and the train to
 * catch on its way here.
 */
export type LineKind = "route" | "travelled" | "ahead" | "later" | "walk" | "cancelled" | "approach";

export interface MapLine {
  kind: LineKind;
  points: Point[];
  /** No route of its own, straight through its stops: a guess, dashed. */
  estimated: boolean;
}

export interface MapStop {
  name: string;
  lat: number;
  lon: number;
  role: "start" | "change" | "end" | "stop";
  /** Behind the traveller: drawn muted. */
  passed: boolean;
  /** Named on the small map too; every stop is named full screen. */
  named: boolean;
  /** The next stop on board, where to get off, or where to board. */
  highlight: "next" | "exit" | "board" | null;
  /** For the stop's sheet: the time there (arrival, or departure where a ride starts), and the platform. */
  planned: string | null;
  current: string | null;
  plannedPlatform: string | null;
  platform: string | null;
  /** On board: stops from the next one to this one (1 = the next). */
  stopsAway: number | null;
}

export interface MapMarker extends MapMarkerInput {
  /** Degrees clockwise from north, along the line; null when unknown. */
  heading: number | null;
  /** A reading over two minutes old: drawn faded. */
  stale: boolean;
}

export interface MapTrain {
  lat: number;
  lon: number;
  heading: number | null;
}

export interface MapScene {
  lines: MapLine[];
  stops: MapStop[];
  marker: MapMarker | null;
  /** The train to catch on its way to the boarding stop, by the timetable and the distance along its line. */
  train: MapTrain | null;
  /** What the small map frames at this moment: on board the whole ride. */
  frame: Point[];
  /** What full screen "Now" frames: the small map's frame, but on board close up on here and the next stop. */
  close: Point[];
  /** The ride in focus, for "This ride" full screen; the whole trip when there is none. */
  ride: Point[];
  whole: Point[];
}

/** A marker older than this is drawn faded. */
export const STALE_MS = 2 * 60_000;
/** On board full screen, where to get off is framed with the next stop once it is this close. */
export const EXIT_FRAME_MS = 30 * 60_000;
/** The arrival stop and the next departure stop of a change closer than this are one place. */
const SAME_PLACE_METRES = 40;

function ms(value: string | null | undefined): number | null {
  if (!value) return null;
  const t = Date.parse(value);
  return Number.isNaN(t) ? null : t;
}

function has(p: { lat: number | null; lon: number | null }): p is { lat: number; lon: number } {
  return typeof p.lat === "number" && typeof p.lon === "number";
}

/** A leg's line: its route, else straight through its stops. */
type Place = { lat: number | null; lon: number | null };

export function legPoints(leg: { polyline?: Point[] | null; from: Place; to: Place; stopovers?: Place[] }): Point[] {
  if (leg.polyline && leg.polyline.length >= 2) return leg.polyline;
  return [leg.from, ...(leg.stopovers ?? []), leg.to].filter(has).map((s) => [s.lon, s.lat] as Point);
}

function isEstimated(leg: Leg): boolean {
  return leg.mode !== "walk" && !(leg.polyline && leg.polyline.length >= 2);
}

/** Degrees clockwise from north, from a to b. */
export function bearing(a: Point, b: Point): number {
  const rad = Math.PI / 180;
  const y = Math.sin((b[0] - a[0]) * rad) * Math.cos(b[1] * rad);
  const x = Math.cos(a[1] * rad) * Math.sin(b[1] * rad) - Math.sin(a[1] * rad) * Math.cos(b[1] * rad) * Math.cos((b[0] - a[0]) * rad);
  return ((Math.atan2(y, x) / rad) % 360 + 360) % 360;
}

/**
 * Where [p] meets [line]: the segment it is nearest to (its first point's
 * index) and the point on it, on a flat projection around p.
 */
export function project(line: Point[], p: Point): { index: number; point: Point } | null {
  if (line.length < 2) return null;
  const k = Math.cos((p[1] * Math.PI) / 180);
  let best: { index: number; point: Point; d: number } | null = null;
  for (let i = 0; i < line.length - 1; i++) {
    const a = line[i];
    const b = line[i + 1];
    const ax = (a[0] - p[0]) * k;
    const ay = a[1] - p[1];
    const dx = (b[0] - a[0]) * k;
    const dy = b[1] - a[1];
    const len = dx * dx + dy * dy;
    const t = len === 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / len));
    const x = ax + t * dx;
    const y = ay + t * dy;
    const d = x * x + y * y;
    if (!best || d < best.d) best = { index: i, point: [a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1])], d };
  }
  return best && { index: best.index, point: best.point };
}

/** The direction of travel at [p] on [line]; null when the line has no length there. */
function headingOn(line: Point[], p: Point): number | null {
  const at = project(line, p);
  if (!at) return null;
  const a = line[at.index];
  const b = line[at.index + 1];
  if (a[0] === b[0] && a[1] === b[1]) return null;
  return Math.round(bearing(a, b));
}

function round(p: Point): Point {
  return [Math.round(p[0] * 1e6) / 1e6, Math.round(p[1] * 1e6) / 1e6];
}

/** The rides' indices, walks left out. */
function rideIndices(legs: Leg[]): number[] {
  return legs.flatMap((l, i) => (l.mode === "walk" ? [] : [i]));
}

/** The approaching train's run as a leg, so its position comes from the same progress as on board. */
function approachLeg(run: ApproachRun) {
  const first = run.stops[0];
  const last = run.stops[run.stops.length - 1];
  return {
    from: { ...first, planned: first.planned_departure, current: first.departure },
    to: { ...last, planned: last.planned_arrival, current: last.arrival },
    stopovers: run.stops.slice(1, -1),
    polyline: run.polyline,
  };
}

/** Within this of getting off, the views stop taking turns: the map stays on "Now" to follow. */
export const HOLD_NOW_MS = 10 * 60_000;

/**
 * Whether the map's views may take turns (Now, This ride, Whole trip): only on
 * board with the stop to get off at further than HOLD_NOW_MS away. Waiting at
 * the station, changing and close to getting off the map stays on "Now".
 */
export function viewsTakeTurns(moment: MapMoment, legs: Leg[], legIndex: number | null, now: number): boolean {
  if (moment !== "on_board" || legIndex === null) return false;
  const to = legs[legIndex]?.to;
  const exitAt = ms(to?.current) ?? ms(to?.planned);
  return exitAt === null || exitAt - now > HOLD_NOW_MS;
}

export function tripMap(input: MapInput): MapScene {
  const { legs, moment, now } = input;
  const live = moment !== "overview" && moment !== "arrived";
  const rides = rideIndices(legs);
  const focus = input.legIndex !== null && legs[input.legIndex]?.mode !== "walk" ? input.legIndex : null;
  const focusLeg = focus !== null ? legs[focus] : null;
  const onBoard = moment === "on_board" && focusLeg !== null;
  const progress = onBoard ? rideProgress(focusLeg!, now) : null;

  // Where the traveller is on the ride in focus: the marker, else the timetable's estimate.
  const here: Point | null = input.marker
    ? [input.marker.lon, input.marker.lat]
    : progress?.estimate
      ? [progress.estimate.lon, progress.estimate.lat]
      : null;

  // ── Lines
  const lines: MapLine[] = [];
  legs.forEach((leg, i) => {
    const points = legPoints(leg);
    if (points.length < 2) return;
    const estimated = isEstimated(leg);
    if (leg.mode === "walk") return lines.push({ kind: "walk", points, estimated: false });
    if (leg.cancelled) return lines.push({ kind: "cancelled", points, estimated });
    if (!live || focus === null) return lines.push({ kind: "route", points, estimated });
    if (i < focus) return lines.push({ kind: "travelled", points, estimated });
    if (i > focus) return lines.push({ kind: "later", points, estimated });
    if (onBoard && here) {
      const at = project(points, here);
      if (at) {
        const travelled = [...points.slice(0, at.index + 1), round(at.point)];
        const ahead = [round(at.point), ...points.slice(at.index + 1)];
        if (travelled.length >= 2) lines.push({ kind: "travelled", points: travelled, estimated });
        if (ahead.length >= 2) lines.push({ kind: "ahead", points: ahead, estimated });
        return;
      }
    }
    lines.push({ kind: "ahead", points, estimated });
  });

  // The way between two rides that end and start at different stops, where no walk is saved.
  rides.forEach((r, k) => {
    const next = rides[k + 1];
    if (next === undefined || next !== r + 1) return;
    const a = legs[r].to;
    const b = legs[next].from;
    if (!has(a) || !has(b) || distanceMetres(a.lat, a.lon, b.lat, b.lon) < SAME_PLACE_METRES) return;
    lines.push({ kind: "walk", points: [[a.lon, a.lat], [b.lon, b.lat]], estimated: false });
  });

  // ── The train on its way to the boarding stop
  let train: MapTrain | null = null;
  const waiting = moment === "before_leaving" || moment === "at_station" || moment === "changing";
  if (waiting && input.approach && input.approach.stops.length >= 2) {
    const run = approachLeg(input.approach);
    const p = rideProgress(run, now);
    if (p?.estimate) {
      const line = legPoints(run);
      const at: Point = [p.estimate.lon, p.estimate.lat];
      train = { lat: round(at)[1], lon: round(at)[0], heading: headingOn(line, at) };
      if (line.length >= 2) lines.unshift({ kind: "approach", points: line, estimated: !(run.polyline && run.polyline.length >= 2) });
    }
  }

  // ── Stops
  const stops: MapStop[] = [];
  const seen = new Map<string, MapStop>();
  // One dot per place: a change at one stop is the arrival's dot, named and highlighted as either asks.
  const add = (stop: MapStop) => {
    const key = `${stop.name}|${stop.lat.toFixed(4)}|${stop.lon.toFixed(4)}`;
    const known = seen.get(key);
    if (!known) {
      seen.set(key, stop);
      stops.push(stop);
      return;
    }
    known.named ||= stop.named;
    known.highlight ??= stop.highlight;
    known.passed &&= stop.passed;
  };
  const progressPassed = new Map<string, boolean>();
  progress?.stops.forEach((s) => progressPassed.set(`${s.id ?? ""}|${s.name}`, s.passed));
  const stopsAway = new Map<string, number>();
  if (progress && progress.next !== null) {
    progress.stops.forEach((s, j) => {
      if (j >= progress.next!) stopsAway.set(`${s.id ?? ""}|${s.name}`, j - progress.next! + 1);
    });
  }
  const nextStop = progress && progress.next !== null ? progress.stops[progress.next] : null;
  const lastRide = rides[rides.length - 1];
  const previousRide = focus !== null ? rides.filter((r) => r < focus).pop() : undefined;

  rides.forEach((r, k) => {
    const leg = legs[r];
    const before = live && focus !== null && r < focus;
    const isFocus = r === focus;
    const key = (s: { id: string | null; name: string }) => `${s.id ?? ""}|${s.name}`;
    // Where the ride starts: the trip's start, or the boarding stop of a change.
    if (has(leg.from)) {
      const board = live && isFocus && !onBoard;
      add({
        name: leg.from.name, lat: leg.from.lat, lon: leg.from.lon, role: k === 0 ? "start" : "change",
        passed: before || (isFocus && onBoard),
        named: !live || board,
        highlight: board ? "board" : null,
        planned: leg.from.planned, current: leg.from.current,
        plannedPlatform: leg.from.planned_platform, platform: leg.from.platform,
        stopsAway: null,
      });
    }
    // The stops it passes.
    for (const s of leg.stopovers) {
      if (s.cancelled || !has(s)) continue;
      const isNext = onBoard && isFocus && nextStop !== null && key(s) === key(nextStop);
      add({
        name: s.name, lat: s.lat, lon: s.lon, role: "stop",
        passed: before || (isFocus && (progressPassed.get(key(s)) ?? false)),
        named: isNext,
        highlight: isNext ? "next" : null,
        planned: s.planned_arrival ?? s.planned_departure, current: s.arrival ?? s.departure,
        plannedPlatform: null, platform: null,
        stopsAway: isFocus ? stopsAway.get(key(s)) ?? null : null,
      });
    }
    // Where it ends: a change, or the destination.
    if (has(leg.to)) {
      const end = r === lastRide;
      const exit = onBoard && isFocus;
      const isNext = exit && nextStop !== null && key(leg.to) === key(nextStop);
      add({
        name: leg.to.name, lat: leg.to.lat, lon: leg.to.lon, role: end ? "end" : "change",
        passed: before,
        // Named: off the travel day every change and the end; on it the destination, and where to get off.
        named: !live || end || exit || (moment === "changing" && r === previousRide),
        highlight: exit ? (isNext ? "next" : "exit") : null,
        planned: leg.to.planned, current: leg.to.current,
        plannedPlatform: leg.to.planned_platform, platform: leg.to.platform,
        stopsAway: exit ? stopsAway.get(key(leg.to)) ?? null : null,
      });
    }
  });

  // ── The traveller
  let marker: MapMarker | null = null;
  if (input.marker) {
    const m = input.marker;
    const line = onBoard && focusLeg ? legPoints(focusLeg) : null;
    marker = {
      ...m,
      heading: line ? headingOn(line, [m.lon, m.lat]) : null,
      stale: m.kind !== "timetable" && typeof m.at === "number" && now - m.at > STALE_MS,
    };
  }

  // ── The camera
  const whole = lines.filter((l) => l.kind !== "approach").flatMap((l) => l.points);
  const ride = focusLeg ? legPoints(focusLeg) : whole;
  const pt = (s: { lat: number | null; lon: number | null } | null | undefined): Point[] => (s && has(s) ? [[s.lon, s.lat]] : []);
  const me: Point[] = input.marker && input.marker.kind !== "timetable" ? [[input.marker.lon, input.marker.lat]] : [];
  const trainAt: Point[] = train ? [[train.lon, train.lat]] : [];
  let frame: Point[] = [];
  let close: Point[] | null = null;
  switch (moment) {
    case "before_leaving":
    case "at_station":
      frame = [...pt(focusLeg?.from), ...trainAt, ...me];
      break;
    case "on_board": {
      // The small map shows the whole ride; full screen "Now" follows close up.
      frame = ride;
      if (here && nextStop) {
        close = [here, ...pt(nextStop)];
        const exitAt = focusLeg ? ms(focusLeg.to.current) ?? ms(focusLeg.to.planned) : null;
        if (focusLeg && exitAt !== null && exitAt - now <= EXIT_FRAME_MS) close.push(...pt(focusLeg.to));
      }
      break;
    }
    case "changing": {
      frame = [...pt(previousRide !== undefined ? legs[previousRide].to : null), ...pt(focusLeg?.from), ...trainAt, ...me];
      break;
    }
    default:
      frame = whole;
  }
  const distinct = (pts: Point[]) => pts.filter((p, i) => pts.findIndex((q) => q[0] === p[0] && q[1] === p[1]) === i);
  frame = distinct(frame.length === 0 ? whole : frame);
  close = close ? distinct(close) : frame;

  return { lines, stops, marker, train, frame, close, ride, whole };
}
