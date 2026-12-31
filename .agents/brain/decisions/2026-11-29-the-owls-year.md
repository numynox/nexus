# ADR: The owl's year

**Date:** 2026-11-29
**Status:** Accepted

## Context
The owl at the end of the feed (`2026-10-27-the-owl-at-the-end-of-the-feed.md`)
looked the same every day apart from the moon's phase. The wish was for it to
follow the season and vary from day to day, for example leaves turning,
snow on the branch, a squirrel or the day's weather, while still sitting on
the app's own background with no frame, and working in light and dark themes
(dark first). A prototype with examples was agreed first. On review, weather
stays rolled at random rather than real, and visitors come on 5 in 10 days
and 4 in 10 nights. Of ten candidate marked days, six were kept: Christmas,
Nikolaus, New Year's Eve, Easter, the Perseids, and Halloween with a pumpkin
and bats. St Martin, Advent, Rosenmontag and a birthday were dropped.

## Decision
- **Four layers, all from the date alone.** `owlDay(date)` returns the
  season on the branch, the day's weather, a visitor by day and one by night,
  and the marked day. It lives in `lib/owlYear.ts` and `owl/OwlYear.kt`, which
  mirror each other line for line. There is no table, no RPC and no network.
  Both use mulberry32 seeded with the date, so they roll the same day. A
  table of rolls is pinned in both test suites (`owlYear.test.ts`,
  `OwlYearTest`) to keep them in step.
- **The season is continuous; only the weather and the visitors are rolled.**
  The leaves come and go through a fullness from 0 to 1. Each of 15 leaf slots
  has its own threshold and colour shift, so the branch greens and turns one
  leaf at a time. Buds, blossom and acorns have their own windows, and the
  owl fluffs up in deep winter.
- **The weather is weighted by month.** It is one of clear, cloudy, rain,
  snow, fog, wind, or a storm (summer only). Snow stays on the branch for a
  day if the next one is dry and cold.
  *2026-12-01:* rain came up too often (a quarter of November days, and the
  first two days after release both rained), and a rainy scene is a whole
  day of it. Rain is now about 40% rarer in every month, the difference
  going to cloudy: about 14% of November days, 9% over the year.
- **The owl's day runs from sunrise to sunrise in Frankfurt.** Nothing
  changes while it is awake, and New Year's Eve still holds after midnight.
  It is the UTC date of the last sunrise, so there are no time zones to
  handle.
- **Visitors must fit the season and the weather.** A snail only comes in
  rain, fireflies around midsummer, and bats on autumn nights. A marked day
  replaces the visitor so the branch never gets crowded. On the two sky
  nights, New Year's Eve and the Perseids, rain, storm and fog clear.
  *2026-11-30:* the first rules left every night from November to March
  without a visitor (each night visitor was a summer one), so the visitors
  now come in the months they really do in Central Europe, most often in
  their own season. Squirrels, robins and blue tits come all year;
  brimstones from February; ladybirds and snails from March to October and
  November. Some moth flies on any dry night, bats on mild nights from March
  to November. A web is dewy from September to November and frosted on clear
  or foggy winter days. Fireflies stay at midsummer.
- **No box ever shows.** Weather fades out towards the panel's edges, which
  are measured in scene units (`view` on the web, `SceneView` on Android).
  Falling things start just above the panel. Colours mix the theme's
  background and text, the way the moon and stars already do. On light
  themes, snow gets a blue-grey edge so it does not vanish on white.
  *2026-12-31:* that covered only the weather. Clouds, bats, two of the four
  New Year bursts and the bauble were still cut off. On most phones, and on the
  web, there is nothing above the 360×470 scene, so **everything that is not
  weather must fit inside the scene itself** (`nothingInTheSkyIsCutOff` in both
  test suites). The bauble is the exception: it hangs a little below the scene,
  and Android's clip leaves the spacer under it free for that.
- **Visitors need something to stand on.** The ladybird sits on its leaf
  only once the leaf is grown, and on the bark before that. Leaves, blossom
  and acorns make way for whoever is in their place.
  The spider's web is strung in a fork, never hung from one side: a bare shoot
  under the branch comes with it, day and night, on the days that have a web.
  Its spider hides under the bark, sits in the middle for a few seconds in
  every 40, and hurries there on a tap. Where it is follows from the time and
  the last tap alone (`spiderAt`), so both clients and the tests agree.
- **Every visitor and marked thing has a tap.** For example, the squirrel
  flees and peeks back, the snail hides in its shell, the butterfly settles
  on the owl's head, and the bauble swings. With animations off, the scene
  is a still picture and taps do nothing.
- **The shapes are data.** `lib/owlArt.ts` and `owl/OwlArt.kt` hold the same
  SVG path strings and the same particle seeds. The web draws them with CSS
  animations; Android draws them from the owl's clock, so the screenshot
  tests hold them still.

## Consequences
- A new visitor or marked day is a change in four places: the rules and the
  shapes, each on both clients. The pinned rolls catch rules that drift
  apart; the shapes rely on copying the path strings across unchanged.
- Changing a weight, the rule order or a seed changes every future day's
  roll. That is harmless, since nothing stores a roll, but the pinned table
  in both tests must be updated together.
- More leaves are on the summer branch than before (15 instead of 9). The
  first nine slots are where the old leaves were.
- The web measures its panel with a ResizeObserver to fade the weather at
  the panel's edges. Android takes the same from `SceneFrame`.
- `EndOfFeed` takes an `owlDay` override so the screenshot tests can pin
  each layer. The first four owl screenshots pin a clear day without
  visitors, so they stay as they were.
