// Run with `npm run test:abeona` (node --test; Node strips the types).
// The cases live in tripmap.fixtures.json, which the Android tests run too
// (TripMapFixturesTest): add a case there, not here.
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import type { Leg, Stopover } from "./transit.ts";
import { type ApproachRun, type MapMoment, tripMap, viewsTakeTurns } from "./tripmap.ts";

type Raw = Record<string, unknown>;

interface Case {
  name: string;
  moment: MapMoment;
  legIndex: number | null;
  now: string;
  marker: { lat: number; lon: number; kind: "wifi" | "location" | "timetable"; accuracy?: number; at?: string } | null;
  approach: boolean;
  cancelFirst?: boolean;
  expect: {
    lines: [string, number][];
    stops: { name: string; role: string; named: boolean; passed: boolean; highlight: string | null; stopsAway: number | null }[];
    marker: { heading: number | null; stale: boolean } | null;
    train: { lat: number; lon: number; heading: number | null } | null;
    frame: [number, number][];
    close?: [number, number][];
  };
}

const fixtures: {
  legs: Raw[];
  approach: Raw;
  cases: Case[];
  turns: { name: string; moment: MapMoment; legIndex: number | null; now: string; expect: boolean }[];
} = JSON.parse(
  readFileSync(new URL("./tripmap.fixtures.json", import.meta.url), "utf8"),
);

function stopTime(s: Raw) {
  return {
    id: (s.id as string) ?? null,
    name: s.name as string,
    lat: (s.lat as number) ?? null,
    lon: (s.lon as number) ?? null,
    planned: (s.planned as string) ?? null,
    current: (s.current as string) ?? null,
    planned_platform: (s.planned_platform as string) ?? null,
    platform: (s.platform as string) ?? null,
    cancelled: false,
  };
}

function stopover(s: Raw): Stopover {
  return {
    id: (s.id as string) ?? null,
    name: s.name as string,
    lat: (s.lat as number) ?? null,
    lon: (s.lon as number) ?? null,
    planned_arrival: (s.planned_arrival as string) ?? null,
    arrival: (s.arrival as string) ?? null,
    planned_departure: (s.planned_departure as string) ?? null,
    departure: (s.departure as string) ?? null,
    cancelled: (s.cancelled as boolean) ?? false,
  };
}

function leg(l: Raw): Leg {
  return {
    mode: l.mode as Leg["mode"],
    product: null,
    line_name: (l.line_name as string) ?? null,
    trip_ref: null,
    headsign: null,
    operator: null,
    from: stopTime(l.from as Raw),
    to: stopTime(l.to as Raw),
    stopovers: ((l.stopovers as Raw[]) ?? []).map(stopover),
    polyline: (l.polyline as [number, number][]) ?? null,
    cancelled: false,
    realtime: false,
  };
}

const approach: ApproachRun = {
  stops: (fixtures.approach.stops as Raw[]).map(stopover),
  polyline: (fixtures.approach.polyline as [number, number][]) ?? null,
};

function near(actual: number, expected: number, message: string) {
  assert.ok(Math.abs(actual - expected) < 1e-4, `${message}: ${actual} is not ${expected}`);
}

for (const c of fixtures.cases) {
  test(c.name, () => {
    const legs = fixtures.legs.map(leg);
    if (c.cancelFirst) legs[0] = { ...legs[0], cancelled: true };
    const scene = tripMap({
      legs,
      moment: c.moment,
      legIndex: c.legIndex,
      now: Date.parse(c.now),
      marker: c.marker && { ...c.marker, at: c.marker.at ? Date.parse(c.marker.at) : null },
      approach: c.approach ? approach : null,
    });
    assert.deepEqual(scene.lines.map((l) => [l.kind, l.points.length]), c.expect.lines);
    assert.deepEqual(
      scene.stops.map((s) => ({ name: s.name, role: s.role, named: s.named, passed: s.passed, highlight: s.highlight, stopsAway: s.stopsAway })),
      c.expect.stops,
    );
    assert.deepEqual(scene.marker && { heading: scene.marker.heading, stale: scene.marker.stale }, c.expect.marker);
    if (c.expect.train === null) {
      assert.equal(scene.train, null);
    } else {
      assert.ok(scene.train, "a train");
      near(scene.train.lat, c.expect.train.lat, "train lat");
      near(scene.train.lon, c.expect.train.lon, "train lon");
      assert.equal(scene.train.heading, c.expect.train.heading);
    }
    assert.equal(scene.frame.length, c.expect.frame.length, "frame size");
    scene.frame.forEach((p, i) => {
      near(p[0], c.expect.frame[i][0], `frame ${i} lon`);
      near(p[1], c.expect.frame[i][1], `frame ${i} lat`);
    });
    const close = c.expect.close ?? c.expect.frame;
    assert.equal(scene.close.length, close.length, "close-up size");
    scene.close.forEach((p, i) => {
      near(p[0], close[i][0], `close-up ${i} lon`);
      near(p[1], close[i][1], `close-up ${i} lat`);
    });
  });
}

for (const t of fixtures.turns) {
  test(t.name, () => {
    assert.equal(viewsTakeTurns(t.moment, fixtures.legs.map(leg), t.legIndex, Date.parse(t.now)), t.expect);
  });
}
