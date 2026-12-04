# ADR: Abeona's maps calmer and clearer

**Date:** 2026-12-04
**Status:** Accepted

## Context
After the names moved clear of the route
(`2026-12-04-abeona-map-labels-clear-of-the-route.md`), the maps were still
heavy on a phone. A 5 px ride with a 9 px white casing glared on the dark map.
The 8 px stop rings and a pill behind every name made the small map look clumsy.
CARTO's own place names fought the trip's names at full strength. The camera's
even 32/72 px padding put the first stop under the full-screen controls and
its name against the bottom edge.

## Decision
- **Basemap.** With CARTO, the land (`*_nolabels`) and the place names
  (`*_only_labels`) are two tile layers. The names layer is drawn at 70 % and
  sits under the route. The OpenStreetMap fallback stays one layer. The tests
  showed the public key serves every variant.
- **Lines and dots.** Rides are 3.5 wide with a 1.5 casing in the map's own
  tone (white, or #262624 on the dark map). Stop dots are 2.5 / 4.5 / 6 in
  radius and the traveller is 6.5 with a 14 halo. Web and Android share the
  numbers (`RIDE_WIDTH`, `CASING`).
- **Names.** Text with a halo in the map's tone. Only the stop that matters
  now keeps the burgundy chip.
- **Camera.** Asymmetric margins (web `margins()`, Android `mapMargins`).
  The small map gets 32 at the sides, 44 at the top and 40 at the bottom.
  Full screen measures the controls: in portrait it fits under them, and on a
  wide screen it fits beside them, clear of the close button and the
  navigation bar.

## Consequences
CARTO serves twice the tiles, all from the same cache-friendly host. The
halo is drawn as a stroked copy of the text. On Android the fill must say
`drawStyle = Fill` again, or the stroke stays on the shared text paint and the
name comes out bold. Label avoidance radii follow the smaller dots
(`stopRadius` 8 / 6 / 4, traveller 16).
