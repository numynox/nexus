/**
 * How far back the feed goes before it ends at the owl
 * (decisions/2026-12-31-the-feed-ends-after-the-recent-days.md). Pure, and the
 * same rule as Android's `olderIds` (ui/feed/FeedList.kt).
 */

/** The choices in the settings, in days; 0 is no limit. */
export const RECENT_DAYS_OPTIONS = [1, 3, 7, 0] as const;
export type RecentDays = (typeof RECENT_DAYS_OPTIONS)[number];
export const DEFAULT_RECENT_DAYS: RecentDays = 3;

const DAY = 24 * 60 * 60 * 1000;

/** What is stored may be missing (an older version wrote it) or damaged. */
export function toRecentDays(value: unknown): RecentDays {
  return (
    RECENT_DAYS_OPTIONS.find((option) => option === value) ??
    DEFAULT_RECENT_DAYS
  );
}

/** "the last day" / "the last 3 days" */
export function recentDaysPhrase(days: RecentDays): string {
  return days === 1 ? "the last day" : `the last ${days} days`;
}

/**
 * The ids of the articles too old for the feed. A story told by several feeds
 * is one story: while any article of its cluster is recent, all of it is. An
 * article without a date (time 0) is never old, as nothing says it is.
 */
export function olderIds(
  articles: Array<{ id: string; time: number }>,
  groupKeys: Record<string, string>,
  days: RecentDays,
  now: number,
): Set<string> {
  if (days === 0) return new Set();

  const cutoff = now - days * DAY;
  const keyOf = (id: string) => groupKeys[id] ?? id;
  const recentKeys = new Set(
    articles
      .filter(({ time }) => time === 0 || time >= cutoff)
      .map(({ id }) => keyOf(id)),
  );

  return new Set(
    articles.map(({ id }) => id).filter((id) => !recentKeys.has(keyOf(id))),
  );
}
