# ADR: The Live Update's bar is the journey in minutes

**Date:** 2026-12-03
**Status:** Accepted

## Context
The Live Update's bar (Android 16's ProgressStyle) gave every ride an equal
segment, so a 15-minute regional train stayed as readable as a 4-hour ICE
(`2026-11-24-abeona-journey-header.md`). On a real trip, Erlangen → Nürnberg →
Hamburg, that made the bar read about 60 % done when, by time, the trip was
about 30 % done. The owner asked for a bar proportional to the time, and
plainer.

## Decision
The bar measures minutes from the first departure:
- **A ride is a solid segment as long as it takes**, by the expected times. It
  is in the brand colour, `watch` when it is at least 5 minutes late leaving
  or arriving (the delay alerts' default), and `bad` when it does not run.
- **A change is a gap as long as the wait**: a segment in the faintest grey.
  Android allows no transparent segment: it draws one in its default colour,
  and lightens or darkens every colour to a 1.3:1 contrast with the shade. A change
  at risk or impossible gets a red point in the middle of its gap, or on the
  boundary when the wait is zero or negative. Safe and tight changes get no
  mark.
- **The way to the first station is not on the bar.** Before the first train,
  the tracker waits at its start.
- **The tracker is a badge:** the train on board, a station pin (the
  vocabulary's `Place`) before the first train, while changing and on
  arrival. While changing it moves through the gap by the minutes since the
  arrival.
- **No start or end icon.**
- Behind the tracker the platform draws the bar thick, ahead of it thin
  (`setStyledByProgress`).

This supersedes the Live Update bar of `2026-11-24-abeona-journey-header.md`.

## Consequences
- A short ride on a long trip is a sliver and a short change a narrow gap. The
  platform's own gap between segments keeps a change visible however short it
  is.
- ProgressStyle points are dots and cannot carry an icon. So the warning is a
  red dot in the gap; the warning icon itself stays in the text line and in
  the alerts.
- Android draws at most 15 segments. A journey with more than eight rides
  (rides plus gaps over 15) falls back to one plain segment. Its warnings are
  still marked.
- The in-app journey bar under the scene is a different component and keeps
  its own rules.
