# The ICE Portal's trip answer can be missing

**Status:** Resolved
**Discovered:** 2026-12-04

## Problem
The app read the train number (`vzn`) only from the ICE Portal's
`tripInfo/trip`. `status` gave speed, position, the type ("ICE") and the
trainset (`tzn`, e.g. "ICE9025": the physical set, not the train number).
Without the trip answer the parse still succeeded, as "ICE" with no number,
and nothing could match that to a ride.

It was first put down to a timeout on busy Wi-Fi. On ICE 683 (series 412,
trainset 9025) the real cause showed: `tripInfo/trip` answered **404**, while
the portal's own page still showed the trip. Its `status` now carries
`"vzn": 683` (a number, not a string) and `launchTime`.

## Impact
The Wi-Fi could not decide the travel day, and the sheet said "ICE Portal is
on, but did not say which train". On such trains the next stop, its track and
the delay reason from the trip answer are gone too.

## Workaround
`live/Onboard.kt` keeps the earlier hardening: the trip request gets 6 s,
`withKnownTrain` keeps a number the same portal and trainset gave for
30 minutes, and only one asker polls every 15 s.

## Resolution
2026-12-04: `parseIcePortal` reads `vzn` from `status` when the trip answer
has none. `tripInfo/trip` stays as the source on older portals. The endpoint
the newer portal's own page loads its stops from is not known yet; find it
(view-source on board) before relying on next-stop data from the Wi-Fi.
