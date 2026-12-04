# ADR: The map's names keep clear of the route

**Date:** 2026-12-04
**Status:** Accepted

## Context
The map put every name above its stop, pushed in from an edge or below the
stop when cut off. On board the small map frames the whole ride
(`2026-12-02-abeona-map-on-the-travel-day.md`), so names sit near the edges
and near each other. On the owner's real rides they lay across the route,
over the traveller, and over each other: "Würzburg Hbf", "Nürnberg Hbf" and
"Erlangen" in one heap at the end of an ICE from Hamburg; "Brennero, Stazione
di Brennero" pushed in from the edge over its own stop and the traveller
standing at it. Timetable names made it worse: "Rovereto, Stazione di
Rovereto", "München Hbf Gl.5-10", "VERONA PORTA NUOVA" beside "Verona Porta
Nuova".

## Decision
- **Placement is a shared, pure function of screen pixels.**
  `lib/maplabels.ts` and `domain/MapLabels.kt` take each name's stop and
  measured size, the route as drawn, the dots and the traveller and train,
  and return where each name goes. `maplabels.fixtures.json` runs on both
  clients. The renderers (Leaflet, the MapLibre overlay, the schematic map)
  measure, project and place; they decide nothing.
- **Each name tries sixteen places**: eight around its stop, and the same
  further out for a stop the traveller stands at. A place past the edge is
  pushed in first, then costs what it covers: route, other dots, the
  traveller or train, its own stop, names already placed. Above and close
  wins a tie.
- **Most important first**: the next stop, where to get off or board, the
  destination, changes, the start, stops passed. A name that only fits over
  another is left out unless it must be shown (the next stop, where to get
  off). The same text is written once.
- **The map writes names short** (`mapName`): a repeated station after a
  comma, " Hauptbahnhof" to " Hbf", a trailing " Bahnhof" or platform range
  dropped, a shouted name in title case. The stop's sheet keeps the whole
  name.
- **Again on every camera move**, since the room around a stop changes with
  the view.
- Tested against the owner's rides (Hamburg–Nürnberg–Erlangen,
  Hanau–Nürnberg with the S1, Brescia–Verona–München–Erlangen) on the web
  map with real tiles, before and after.

## Consequences
- A name can now be missing from the small map when it would only fit over a
  more important one; full screen, zoomed in, it comes back.
- Projecting the route costs a pass over its points per camera move. The
  polylines are a few hundred points, so this is cheap, but a much denser
  route would need simplifying first.
- `mapName` is a heuristic over names seen so far; a new provider's
  convention may need a rule.
