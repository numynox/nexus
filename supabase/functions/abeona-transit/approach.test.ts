// deno test supabase/functions/abeona-transit/approach.test.ts
import { assertEquals } from "jsr:@std/assert@1";
import { approachOf, approachRunOf } from "./approach.ts";
import type { Stopover } from "./contract.ts";

function stop(name: string, arrival: string | null, departure: string | null, live = true, cancelled = false): Stopover {
  const iso = (t: string | null) => (t ? `2026-11-15T${t}:00Z` : null);
  return {
    id: name,
    name,
    lat: null,
    lon: null,
    planned_arrival: iso(arrival),
    arrival: live ? iso(arrival) : null,
    planned_departure: iso(departure),
    departure: live ? iso(departure) : null,
    cancelled,
  };
}

const now = Date.parse("2026-11-15T12:10:00Z");

Deno.test("left the last stop it has a live departure for", () => {
  const run = [stop("A", null, "12:00"), stop("B", "12:05", "12:06"), stop("C", "12:15", "12:16"), stop("Board", "12:25", "12:27")];
  assertEquals(approachOf(run, 3, now), { stop: "B", state: "left", stops_away: 2 });
});

Deno.test("at a stop it has arrived at and not yet left", () => {
  const run = [stop("A", null, "12:00"), stop("B", "12:08", "12:12"), stop("Board", "12:25", "12:27")];
  assertEquals(approachOf(run, 2, now), { stop: "B", state: "at", stops_away: 1 });
});

Deno.test("nothing without live times", () => {
  const run = [stop("A", null, "12:00", false), stop("B", "12:05", "12:06", false), stop("Board", "12:25", "12:27", false)];
  assertEquals(approachOf(run, 2, now), null);
});

Deno.test("nothing before it starts, at the start, or once it has reached the boarding stop", () => {
  assertEquals(approachOf([stop("A", null, "12:20"), stop("Board", "12:25", "12:27")], 1, now), null);
  assertEquals(approachOf([stop("Board", null, "12:20"), stop("B", "12:25", null)], 0, now), null);
  assertEquals(approachOf([stop("A", null, "12:00"), stop("Board", "12:09", "12:11")], 1, now), null);
});

Deno.test("cancelled stops are neither where it is nor counted", () => {
  const run = [stop("A", null, "12:00"), stop("B", "12:05", "12:06", true, true), stop("C", "12:15", "12:16", true, true), stop("Board", "12:25", "12:27")];
  assertEquals(approachOf(run, 3, now), { stop: "A", state: "left", stops_away: 1 });
});

Deno.test("the run to draw starts a stop before the one the train last left", () => {
  const run = [stop("A", null, "11:50"), stop("B", "11:58", "12:00"), stop("C", "12:05", "12:06"), stop("D", "12:15", "12:16"), stop("Board", "12:25", "12:27")];
  assertEquals(approachRunOf(run, 4, now, null)?.stops.map((s) => s.name), ["B", "C", "D", "Board"]);
});

Deno.test("before the train leaves its first stop, the run starts there", () => {
  const run = [stop("A", null, "12:30"), stop("B", "12:38", "12:40"), stop("Board", "12:50", "12:52")];
  assertEquals(approachRunOf(run, 2, now, null)?.stops.map((s) => s.name), ["A", "B", "Board"]);
});

Deno.test("the run's line is cut to its first stop and the boarding stop", () => {
  const at = (name: string, lon: number, dep: string) => ({ ...stop(name, dep, dep), lon, lat: 0 });
  const run = [at("A", 0, "11:50"), at("B", 1, "12:00"), at("Board", 2, "12:30")];
  const line: [number, number][] = [[-1, 0], [0, 0], [0.5, 0.1], [1, 0], [1.5, 0.1], [2, 0], [3, 0]];
  assertEquals(approachRunOf(run, 2, now, line)?.polyline, [[0, 0], [0.5, 0.1], [1, 0], [1.5, 0.1], [2, 0]]);
});

Deno.test("no run when the train starts at the boarding stop", () => {
  assertEquals(approachRunOf([stop("Board", null, "12:30"), stop("X", "12:40", null)], 0, now, null), null);
});
