# ADR: The map on the travel day follows the moment

**Date:** 2026-12-02
**Status:** Accepted

## Context
The trip map drew the whole route at one scale, with the traveller as a dot,
whatever the moment. At the station it showed where Frankfurt is relative to
Bamberg, not whether the train is on its way. On board it did not say which
part was behind or which stop is next, and it named nothing. Full screen it
had no way back to the traveller once panned. The share page had no map, and
alternatives had no way to show where a connection goes. The owner asked for
a map that helps during the ride. Before any design, we listed what a
traveller wants to see at each moment. Offline tiles were left out: the map
stays online as before.

## Decision
- **One scene model, written twice and pinned by fixtures.** `lib/tripmap.ts`
  and `domain/TripMapModel.kt` turn the legs, the moment, the ride, the time,
  the position and the train on its way into lines, stops, a marker, a train
  and a frame. `tripmap.fixtures.json` runs on both clients. The renderers
  (Leaflet, MapLibre, the schematic fallback) only draw the scene.
- **Lines speak the journey bar's language.** Behind the traveller is
  burgundy and ahead is faded burgundy. Rides after the current one are
  muted, a cancelled ride is `bad`, and a walk is dashed. On board, the ride
  is split where the traveller is: at the position fix projected onto the
  route, or at the timetable's estimate.
- **The small map frames the moment** instead of the trip:
  - before leaving or at the station: the station, the train and the
    traveller;
  - on board: here and the next stop, plus the stop to get off at when it is
    under 30 minutes away (since 2026-12-03 full screen "Now" only; see the
    addendum);
  - changing: both platforms' stations and the train on its way.
- **The traveller's marker says how much to trust it.** It shows:
  - a heading taken from the route;
  - the fix's accuracy as a circle;
  - fading after 2 minutes without news;
  - a hollow dot when the timetable is the only source.
- **The train to catch is drawn on its way.** `abeona-transit`'s `approach`
  action also returns `run`: the stops from the last one the train left up to
  the boarding stop, and the route cut to them. The client places the train
  by timetable and distance along that line, with the same `rideProgress` it
  uses for its own position. No live vehicle positions are needed. Older
  deployments omit `run` and the map simply has no train.
- **Full screen is for looking around.** It offers:
  - three framings: Now / This ride / Whole trip;
  - follow mode, which a pan ends, with a "Back to now" or "Recentre" button;
  - every stop named;
  - a tap on a stop opens a sheet with its time, how far ahead it is and its
    platform.
- **Alternatives preview their route** on a small map, with the trip as
  followed drawn muted beneath it. A tap on a connection shows it there.
- **The share page has the map** too. It shows the on-board split and the
  timetable's position, since the viewer has no fix. For that,
  `abeona_shared_trip` exposes stop coordinates, stopovers and the route line
  (addendum in `2026-11-04-abeona-share-links.md`).

## Consequences
- `abeona-transit` and `abeona-public` must be deployed by hand before the
  clients that read `run`, stopovers and polylines ship. Both clients
  tolerate the old responses.
- The train's position is an estimate: it is only as good as the timetable
  and the route line, and it is wrong when the train is held somewhere. It is
  drawn muted with a dashed approach line for that reason.
- One more Transitous call is not needed: `approach` already fetched the
  trip. It now asks for `detailedLegs`, which makes the response larger.
- Labels are Compose views over MapLibre on Android rather than symbol
  layers, so the map needs no glyph server. Many labels in full screen cost a
  recomposition per camera move.

## Addendum: the small map shows the whole ride on board (2026-12-03)
After riding with it, the owner preferred the small map on board to frame
the whole ride, as "This ride" does, over the close-up on here and the next
stop. The close-up moved to full screen "Now", which still follows the
traveller. The scene now carries both: `frame` for the small map and
`close` for full screen "Now"; they differ only on board.
