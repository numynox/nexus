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
2026-12-04, in two steps:
- `parseIcePortal` reads `vzn` from `status` when the trip answer has none.
- The newer portal (an Angular app on the train) loads its trip from
  **`api1/rs/trip`**, with `status`, every 10 s (found in its `main.*.js`:
  `ICEP_API_URL:"/api1/rs/"`, `getResponse("trip")`). The answer is flat:
  `displayValue` ("ICE 683"), `vzn`, `actualNextStop` (an index into
  `stops`), and per stop `stationName`, ISO `scheduledTime`/`actualTime`,
  `scheduledPlatform`/`actualPlatform`, `cancelled`, `notifications`.
  `OnboardWifi` asks `api1/rs/trip` first and falls back to
  `api1/rs/tripInfo/trip`; `parseIcePortal` reads either shape.
- What the app takes from it beyond the next stop (`withTrainTimes`, only for
  what is shown, never stored): a stop the train calls `cancelled` is
  cancelled at once; its `actualTime`s and platforms stand in for the ride's
  while the timetable's live times are over 5 minutes old (poor train
  internet). `gpsStatus` other than `VALID` drops the Wi-Fi position.
- Not used: `status.wagonClass` said `FIRST` in a second class coach, so it
  is not the traveller's class; `passengerChangeAllowed`, `progress`,
  `launchTime`, `internet`.
- The shape of a stop's `notifications` has not been seen filled yet; the
  delay reason reads a string or an object's `text`/`message`, which is a
  guess. Check it on a late train.
