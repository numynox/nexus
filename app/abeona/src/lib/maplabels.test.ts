// Run with `npm run test:abeona` (node --test; Node strips the types).
// The cases live in maplabels.fixtures.json, which the Android tests run too
// (MapLabelsFixturesTest): add a case there, not here.
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { type LabelInput, type LabelPlace, type LabelSpace, mapName, placeLabels } from "./maplabels.ts";

const fixtures: {
  cases: { name: string; labels: LabelInput[]; space: LabelSpace; expect: LabelPlace[] }[];
  names: { name: string; expect: string }[];
} = JSON.parse(readFileSync(new URL("./maplabels.fixtures.json", import.meta.url), "utf8"));

for (const c of fixtures.cases) {
  test(`placeLabels: ${c.name}`, () => {
    assert.deepEqual(placeLabels(c.labels, c.space), c.expect);
  });
}

test("mapName", () => {
  for (const n of fixtures.names) assert.equal(mapName(n.name), n.expect, n.name);
});
