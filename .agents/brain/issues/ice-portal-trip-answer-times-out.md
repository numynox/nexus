# The ICE Portal's trip answer can time out

**Status:** Workaround in place
**Discovered:** 2026-12-04

## Problem
Only the ICE Portal's `tripInfo/trip` names the train number. `status` gives
speed, position, the type ("ICE") and the trainset (`tzn`). The trip answer
carries every stop, and on a busy train's Wi-Fi it can miss a short timeout.
The parse then still succeeds, as "ICE" with no number. Nothing can match that
to a ride, and the sheet used to say "ICE Portal names ICE, not one of your
rides" while the phone was on ICE 683.

## Impact
The Wi-Fi stops deciding the travel day for that poll. Polls replace one
another, so one lost answer was enough.

## Workaround
`live/Onboard.kt`:
- The trip request gets 6 s, the status 2.5 s.
- `withKnownTrain` fills a missing number from the last one the same portal
  and trainset gave, for 30 minutes.
- Without a number the sheet says "ICE Portal is on, but did not say which
  train".
- While the live companion runs, the trip screen no longer asks the portal
  itself. One asker every 15 s halves the requests.

## Resolution
—
