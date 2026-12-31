import assert from "node:assert/strict";
import { test } from "node:test";
import { BATS, batAt, BURSTS, CLOUDS_FAIR, CLOUDS_WET, ladybirdPlace, slotAt } from "./owlArt.ts";
import { branchY } from "./nightSky.ts";
import { spiderAt } from "./owlSpider.ts";
import { easterSunday, hex, LEAF_SLOTS, leafColor, leafGrowth, leafOut, markedDay, mulberry32, owlDate, owlDay, season } from "./owlYear.ts";

test("mulberry32 gives the same numbers as the Android app's", () => {
  const random = mulberry32(20261129);
  assert.deepEqual(
    [random(), random(), random()].map((v) => v.toFixed(10)),
    ["0.5282446686", "0.8922686258", "0.7637745398"],
  );
});

// The same table is pinned in the Android app's OwlYearTest: both clients roll the same day.
const ROLLS: [number, number, number, string, string | null, string | null, boolean, boolean, string | null, string][] = [
  [2026, 11, 29, "cloudy", null, null, false, false, null, "0.0492"],
  [2026, 11, 30, "cloudy", "robin", "bat", false, false, null, "0.0328"],
  [2026, 12, 1, "cloudy", "squirrel", null, false, false, null, "0.0164"],
  [2027, 1, 14, "cloudy", "bluetit", null, true, false, null, "0.0000"],
  [2027, 4, 26, "fog", "bluetit", null, false, false, null, "0.6200"],
  [2027, 6, 24, "clear", null, "moth", false, false, null, "1.0000"],
  [2027, 7, 19, "clear", null, null, false, false, null, "1.0000"],
  [2027, 9, 21, "fog", "web", null, false, false, null, "1.0000"],
  [2027, 10, 14, "rain", "snail", null, false, false, null, "0.8033"],
  [2027, 12, 24, "fog", null, null, false, true, "christmas", "0.0000"],
  [2028, 2, 29, "fog", null, "web", true, false, null, "0.0000"],
  [2030, 8, 12, "clear", null, null, false, false, "perseids", "1.0000"],
];

test("the rolls both clients agree on", () => {
  for (const [y, m, d, weather, dayVisitor, nightVisitor, snowLies, frost, marked, leaves] of ROLLS) {
    const o = owlDay(y, m, d);
    assert.deepEqual(
      [o.weather, o.dayVisitor, o.nightVisitor, o.snowLies, o.frost, o.marked, o.leaves.toFixed(4)],
      [weather, dayVisitor, nightVisitor, snowLies, frost, marked, leaves],
      `${y}-${m}-${d}`,
    );
  }
});

test("rain is the exception, not the rule", () => {
  let days = 0;
  let rain = 0;
  for (let y = 2027; y < 2047; y++)
    for (let d = 1; d <= 30; d++) {
      days++;
      if (owlDay(y, 11, d).weather === "rain") rain++;
    }
  // Even November, the wettest month, rains on fewer than one day in six.
  assert.ok(rain / days < 1 / 6, `${rain} of ${days}`);
});

test("the weather follows the seasons", () => {
  const count = (months: number[], weather: string) => {
    let n = 0;
    for (let y = 2027; y < 2037; y++)
      for (const m of months) for (let d = 1; d <= 28; d++) if (owlDay(y, m, d).weather === weather) n++;
    return n;
  };
  assert.equal(count([5, 6, 7, 8, 9, 10], "snow"), 0);
  assert.ok(count([12, 1, 2], "snow") > 100);
  assert.equal(count([11, 12, 1, 2, 3], "storm"), 0);
  assert.ok(count([6, 7, 8], "storm") > 50);
});

test("winter nights get visitors too", () => {
  let nights = 0;
  let visited = 0;
  for (let y = 2027; y < 2037; y++)
    for (const m of [12, 1, 2])
      for (let d = 1; d <= 28; d++) {
        nights++;
        if (owlDay(y, m, d).nightVisitor) visited++;
      }
  assert.ok(visited / nights > 0.2, `${visited} of ${nights}`);
});

test("visitors fit the season, and a marked day replaces them", () => {
  for (let y = 2027; y < 2031; y++) {
    for (let doy = 0; doy < 365; doy++) {
      const at = new Date(Date.UTC(y, 0, 1 + doy));
      const o = owlDay(y, at.getUTCMonth() + 1, at.getUTCDate());
      const winter = o.month === 12 || o.month <= 2;
      if (o.nightVisitor === "fireflies") assert.ok(o.month === 6 || o.month === 7);
      if (o.dayVisitor === "snail" || o.nightVisitor === "snail") assert.ok(o.weather === "rain" && !winter);
      if (o.nightVisitor === "bat") assert.ok(!winter, "bats hibernate in deep winter");
      if (o.dayVisitor === "butterfly") assert.ok(o.month >= 2 && o.month <= 10);
      if (o.nightVisitor === "moth") assert.ok(!["rain", "storm", "fog", "snow"].includes(o.weather));
      assert.ok(!["fireflies", "moth", "bat"].includes(o.dayVisitor ?? ""), "night visitors stay at night");
      if (o.marked) assert.equal(o.nightVisitor, null);
      if (o.marked === "christmas") assert.equal(o.dayVisitor, null);
    }
  }
});

test("the sky clears on the nights with something to watch", () => {
  for (let y = 2020; y < 2060; y++) {
    assert.ok(!["rain", "storm", "fog"].includes(owlDay(y, 12, 31).weather));
    for (const d of [11, 12, 13]) assert.ok(!["rain", "storm", "fog"].includes(owlDay(y, 8, d).weather));
  }
});

test("Easter and the other marked days", () => {
  assert.deepEqual(easterSunday(2026), { month: 4, day: 5 });
  assert.deepEqual(easterSunday(2027), { month: 3, day: 28 });
  assert.deepEqual(easterSunday(2030), { month: 4, day: 21 });
  assert.equal(markedDay(2027, 3, 26), "easter"); // Good Friday
  assert.equal(markedDay(2027, 3, 29), "easter"); // Easter Monday
  assert.equal(markedDay(2027, 3, 30), null);
  assert.equal(markedDay(2026, 12, 6), "nikolaus");
  assert.equal(markedDay(2026, 12, 24), "christmas");
  assert.equal(markedDay(2026, 12, 31), "newyear");
  assert.equal(markedDay(2026, 10, 31), "halloween");
  assert.equal(markedDay(2026, 8, 13), "perseids");
  assert.equal(markedDay(2026, 11, 11), null); // St Martin was dropped
});

test("the owl's day runs from sunrise to sunrise", () => {
  assert.deepEqual(owlDate(new Date("2026-12-21T06:00:00Z")), { year: 2026, month: 12, day: 20 }); // 07:00 CET, still dark
  assert.deepEqual(owlDate(new Date("2026-12-21T09:00:00Z")), { year: 2026, month: 12, day: 21 });
  // New Year's night, after midnight in Berlin: still New Year's Eve for the owl.
  assert.equal(owlDay(2026, 12, 31).marked, "newyear");
  assert.deepEqual(owlDate(new Date("2026-12-31T23:30:00Z")), { year: 2026, month: 12, day: 31 });
});

test("the branch through the year", () => {
  assert.equal(season(20).fullness, 0);
  assert.ok(season(20).cold);
  assert.ok(season(70).buds > 0 && season(90).blossom > 0);
  assert.equal(season(200).fullness, 1);
  assert.ok(season(270).acorns);
  assert.ok(season(333).fullness > 0 && season(333).fullness < 0.1);
  assert.equal(hex(leafColor(200, false)), "#5b8a3f");
  assert.equal(hex(leafColor(290, false)), "#e0a22d");
  assert.equal(hex(leafColor(100, true)), "#86a753");
});

// The panel shows no more than the scene itself, so nothing in the sky may reach past it.
test("nothing in the sky is cut off", () => {
  for (const [x, y, s] of [...CLOUDS_FAIR, ...CLOUDS_WET]) {
    // The cloud reaches 43 left, 42 right and 25 up of its middle, and drifts by -22 to 14.
    assert.ok(y - 25 * s > 5, `cloud at ${x}, ${y}: top`);
    assert.ok(x - 43 * s - 22 > 0 && x + 42 * s + 14 < 360, `cloud at ${x}, ${y}: sides`);
  }
  for (const [x, y] of BURSTS) assert.ok(y - 26 > 5 && x - 26 > 0 && x + 26 < 360, `burst at ${x}, ${y}`);
  for (const [y, scale] of BATS) for (let p = 0; p <= 1; p += 0.01) assert.ok(batAt(p, y).y - 5 * scale > 5, `bat at ${y}`);
});

test("the ladybird always has something to walk on, March to October", () => {
  const leaf = LEAF_SLOTS[2];
  for (let doy = 60; doy <= 304; doy++) {
    const date = new Date(Date.UTC(2027, 0, doy));
    const day = owlDay(2027, date.getUTCMonth() + 1, date.getUTCDate());
    const at = ladybirdPlace(day);
    if (at.x < 180) {
      assert.equal(at.y, branchY(at.x, 0));
    } else {
      assert.ok(leafOut(leaf, day, "ladybird"), `no leaf on day ${doy}`);
      // Its head, 2 on in its walk and 7 before its middle, is still on the blade.
      const from = slotAt(leaf);
      assert.ok(Math.hypot(at.x - from.x, at.y - from.y) + 9 < 20 * leaf.size * 1.35 * leafGrowth(leaf, doy), `off its leaf on day ${doy}`);
    }
  }
});

test("the spider never jumps, and comes to the middle after every tap", () => {
  const frame = 1 / 60;
  const calm = (step: (t: number) => number, until: number) => {
    for (let t = 0; t < until; t += frame) assert.ok(Math.abs(step(t + frame) - step(t)) < 0.03, `jump at ${t}`);
  };
  calm((t) => spiderAt(t).out, 90);
  // Tapped at any point of its rounds, and again while it is still about.
  for (let at = 0; at < 40; at += 0.5) {
    const from = spiderAt(at);
    assert.deepEqual(spiderAt(0, 0, from), from);
    calm((t) => spiderAt(0, t, from).out, 50);
    assert.equal(spiderAt(0, 2, from).out, 1);
    assert.equal(spiderAt(0, 7, from).out, 0);
  }
});
