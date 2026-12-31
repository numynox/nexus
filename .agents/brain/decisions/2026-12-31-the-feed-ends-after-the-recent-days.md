# ADR: Noctua's feed ends after the recent days

**Date:** 2026-12-31
**Status:** Accepted

## Context
The owl at the end of the feed (`2026-10-27-the-owl-at-the-end-of-the-feed.md`)
is the reward for getting there, and a reader who never gets there never sees
it. A section shows up to 300 unseen articles, however old, so anyone away for
a few days faces a list with no reachable end. The one way out offered,
"Mark all as read", did not work: it wrote read marks, while the feed hides
only what is *seen*, so the whole list was back after a refresh.

## Decision
- **"Mark all" marks seen, not read.** It clears the feed on this device and
  writes nothing to `article_reads`: clearing noise is not reading, and must
  not count in the statistics. The undo takes back exactly those marks. The
  action is gone from the starred page, where seen hides nothing.
- **The feed ends after the last 3 days**, counted in hours back from when it
  was loaded. Older unseen articles are left out and the end panel offers
  "Show N older articles", which brings them in and goes to the first of them.
  The next refresh starts without them again. Nothing is deleted or marked.
- **1, 3 or 7 days, or no limit, per device** (`recentDays` on the web,
  `recent_days` on Android), as for every reading preference.
- A same-story cluster is recent while any article of it is, a search looks
  through everything, others' recommendations stay pinned whatever their age,
  and an article without a date is never old.

## Consequences
- The header's count, "All caught up" and the progress bar cover only what is
  shown. Showing the older articles starts the progress over.
- A feed that publishes less than every three days shows its articles only to
  a reader who looks in within that time; after that they wait behind the
  button.
- "Mark all" leaves articles waiting behind the button alone, as they were not
  shown.
- For a section with hundreds of articles a day, 3 days may still be too long
  to finish; 1 day is the setting for it.
- The rule lives twice, in `lib/recentWindow.ts` and `olderIds` in Android's
  `FeedList.kt`. Seen is device-local, so there is nothing for Postgres to
  share.
- Read marks written by the old "Mark all as read" remain in the statistics;
  they cannot be told from real ones.
