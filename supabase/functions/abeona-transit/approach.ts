// Where the train to catch is now, on its way to the boarding stop: the
// last stop it is at or has left by its live times. Facts only: a stop
// counts by a realtime time the provider reports, never by the timetable.

import type { Stopover } from "./contract.ts";
import { cutBetween } from "./polyline.ts";

export interface Approach {
  /** The stop the train is at or last left. */
  stop: string;
  state: "at" | "left";
  /** Stops it still calls at up to and including the boarding stop. */
  stops_away: number;
}

function at(value: string | null): number {
  return value ? Date.parse(value) : NaN;
}

/**
 * `stops` is the train's whole run in order, `board` the boarding stop's
 * index in it. Null when the run starts at the boarding stop, when the train
 * has reached it, or when no stop before it has a live time in the past.
 */
export function approachOf(stops: Stopover[], board: number, now: number): Approach | null {
  if (board <= 0 || board >= stops.length) return null;
  if (at(stops[board].arrival) <= now) return null;
  let found: { i: number; state: Approach["state"] } | null = null;
  for (let i = 0; i < board; i++) {
    const s = stops[i];
    if (s.cancelled) continue;
    const departure = at(s.departure);
    const arrival = at(s.arrival);
    if (departure <= now) {
      found = { i, state: "left" };
    } else if (i > 0 && arrival <= now && at(s.departure ?? s.planned_departure) > now) {
      found = { i, state: "at" };
    }
  }
  if (!found) return null;
  const away = stops.slice(found.i + 1, board + 1).filter((s) => !s.cancelled).length;
  return { stop: stops[found.i].name, state: found.state, stops_away: away };
}

/**
 * The stretch of the train's run the map draws while it comes: from the stop
 * before the one it last left (by its live time, else the timetable) to the
 * boarding stop, with its line. The clients place the train on it by time
 * and distance, as they do on board (RideProgress). Null when the run starts
 * at the boarding stop.
 */
export interface ApproachRun {
  stops: Stopover[];
  /** [[lon, lat], …] from the first of [stops] to the boarding stop; null without a route. */
  polyline: [number, number][] | null;
}

export function approachRunOf(
  stops: Stopover[],
  board: number,
  now: number,
  line: [number, number][] | null,
): ApproachRun | null {
  if (board <= 0 || board >= stops.length) return null;
  let left = 0;
  for (let i = 0; i < board; i++) {
    const s = stops[i];
    if (s.cancelled) continue;
    if (at(s.departure ?? s.planned_departure) <= now) left = i;
  }
  const start = Math.max(0, left - 1);
  const run = stops.slice(start, board + 1);
  const from = run[0];
  const to = run[run.length - 1];
  const cut = line && typeof from.lat === "number" && typeof from.lon === "number" &&
      typeof to.lat === "number" && typeof to.lon === "number"
    ? cutBetween(line, [from.lon, from.lat], [to.lon, to.lat])
    : null;
  return { stops: run, polyline: cut };
}
