import assert from "node:assert/strict";
import { test } from "node:test";
import { olderIds, recentDaysPhrase, toRecentDays } from "./recentWindow.ts";

const NOW = Date.UTC(2026, 11, 31, 12);
const HOUR = 60 * 60 * 1000;
const at = (id: string, hoursAgo: number) => ({
  id,
  time: NOW - hoursAgo * HOUR,
});

test("articles past the window are older, up to the hour", () => {
  const articles = [at("1", 1), at("2", 72), at("3", 73)];
  assert.deepEqual([...olderIds(articles, {}, 3, NOW)], ["3"]);
  assert.deepEqual([...olderIds(articles, {}, 1, NOW)], ["2", "3"]);
});

test("no limit leaves nothing out", () => {
  assert.equal(olderIds([at("1", 9999)], {}, 0, NOW).size, 0);
});

test("a cluster is recent as a whole while any of it is", () => {
  const articles = [at("1", 1), at("2", 100), at("3", 100), at("4", 200)];
  const groups = { "1": "1", "2": "1", "3": "3", "4": "3" };
  assert.deepEqual([...olderIds(articles, groups, 3, NOW)], ["3", "4"]);
});

test("an article without a date is never old", () => {
  assert.equal(olderIds([{ id: "1", time: 0 }], {}, 3, NOW).size, 0);
});

test("a missing or damaged setting is the default", () => {
  assert.equal(toRecentDays(undefined), 3);
  assert.equal(toRecentDays("7"), 3);
  assert.equal(toRecentDays(0), 0);
  assert.equal(recentDaysPhrase(1), "the last day");
  assert.equal(recentDaysPhrase(7), "the last 7 days");
});
