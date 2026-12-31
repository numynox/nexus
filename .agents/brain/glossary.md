# Glossary

The nouns of the three domains, as they appear in code and in the UI. All UI is
English only (`<html lang="en">`); the German text you will find in
`supabase/seed.sql` and in Tankerkoenig responses is *data*, not a translation
layer. Do not add a second language without an ADR.

Read this before naming a table, a column, or a label. Several of these words
mean something narrower than they look.

---

## Cross-app

| Code | UI | Notes |
| :--- | :--- | :--- |
| `profiles` | — | one row per `auth.users` row, shared by all three apps; holds `full_name` and `email` only |
| `session` | — | the Supabase session; the Svelte store every app gates its UI on |
| `base_url` / `getBaseUrl()` | — | the app's GitHub Pages prefix (`/nexus/<app>`); every internal link is built from it |

## Noctua (RSS reader)

| Code | UI | Notes |
| :--- | :--- | :--- |
| `feeds` | Feed | an RSS source. Global: the catalogue is shared by all users. `filter` holds per-feed keyword exclusions applied at fetch time |
| `articles` | Article | one entry from a feed, deduplicated on `(feed_id, url)`. `summary` is the feed's own description — **not** a generated summary. Visible only while one of *your* sections contains its feed, unlike the feed itself |
| `sections` | Section | a user's named, ordered grouping of feeds — the personal arrangement of the shared catalogue. `icon` is a key from `SECTION_ICONS`, not an emoji. Sections have no colour — see `decisions/2026-09-06-sections-have-no-colour.md` |
| `sections_feeds` | — | join table, carries the feed's `sort_order` within a section |
| `article_reads` | — | **read**: durable, per-user, in the database; drives statistics |
| `noctua_seen_articles` (localStorage) | — | **seen**: device-local, disposable; drives "hide what I've already looked at". "Mark all as seen" marks seen only, never read |
| `article_stars` | Starred | **intent**, not history: what you meant to come back to. `/read` is where you have been, `/starred` is what you saved |
| `noctua_recommendations` | Recommend / Recommended by … | one reader marking an article for **everyone** — the one deliberately shared thing in Noctua. Pinned above the days ("Recommended") for the others, once per device, then just highlighted. The request called it "notify"; there is no push notification (`decisions/2026-10-31-noctua-recommendations.md`) |
| — | Library | Android only: the starred and read lists as one tab with two shelves; the web keeps `/starred` and `/read` |
| end of the feed (`EndOfFeed`, the end panel) | Nothing new / That's everything | the panel after the last article, where pulling up refreshes. "Nothing new" when no article is left to show, "That's everything" below a list. The owl lives here (`decisions/2026-10-27-the-owl-at-the-end-of-the-feed.md`) |
| older articles (`recentDays`, `olderIds`) | Feed goes back / Show N older articles | unseen articles from before the last days the feed covers (3 unless set otherwise, per device); left out until asked for at the end of the feed (`decisions/2026-12-31-the-feed-ends-after-the-recent-days.md`) |
| the owl's year (`owlDay`, `OwlDay`) | (none) | what the owl's scene shows besides the owl and the sky, from the date alone and the same on both clients: the **season** on the branch, the day's **weather** (rolled, weighted by month), a **visitor** by day or by night (squirrel, robin, snail, bat…) and a **marked day** (Christmas, Nikolaus, New Year's Eve, Easter, Perseids, Halloween). Never stored (`decisions/2026-11-29-the-owls-year.md`) |

"Read" and "seen" are two different things tracked in two different places.
Clearing seen history does not touch statistics. On Android "seen" lives in
the app's DataStore instead of `localStorage` — still per device.

## Vibilia (fuel and vehicle costs)

| Code | UI | Notes |
| :--- | :--- | :--- |
| `cars` | Vehicle | the sidebar and routes say "Vehicle"; the tables, columns and RPCs all say `car`. Keep the split: `car_*` in SQL, "Vehicle" in labels |
| `car_access` | Members / Sharing | grants a non-owner full access to a car; owner plus these rows are what `list_car_members` returns |
| `refuel_events` | Refuel | one fill-up: mileage, litres, total, price per litre, station, plus `is_full_refuel` and `missed_previous_refuel`. `missed_previous_refuel` means a fill went unrecorded before this one, so the statistics RPCs return `null` consumption for that interval instead of a wrong number |
| `car_expenses` | Expense | non-fuel cost against a vehicle |
| `vibilia_odometer_readings` | Odometer reading | a dated mileage without a cost, e.g. from a service record before the car was bought. On the odometer chart (`get_car_odometer_plot`) and in the logbook, never in statistics or spend (`decisions/2026-11-13-vibilia-odometer-readings.md`) |
| `fuel_stations` | Station | a Tankerkoenig station. Its `id` **is** the Tankerkoenig id, not ours |
| `fuel_prices` | Price | one price reading for one fuel type at one station at one `checked_at`. Only the last 21 days are kept |
| `fuel_prices_daily` | — | min/max/avg per station, fuel type and **Europe/Berlin day**; the long-term history behind the "weekly market low" line once raw readings are pruned |
| `fuel_type` | E5 / E10 / Diesel | stored capitalised; the Tankerkoenig API wants lowercase — mapped inside the Edge Function |
| `opening_times`, `overrides`, `whole_day` | Open now | Tankerkoenig's opening-hours shape, stored raw as JSONB and interpreted in SQL |
| fuel level estimate | Fuel Level | derived, never stored (`get_car_fuel_level_estimate`): last refuel minus driving hours × litres per hour (`drive`), or minus days × litres per day (`time`) |
| `vibilia_car_bluetooth_devices` | Bluetooth | the car's head-unit address; linked in the Android app, per car not per phone |
| `vibilia_drive_intervals` | — | one phone's report of one connection: **interval**. Raw, overlapping between phones |
| drive period | Drive | intervals merged across phones (`get_car_drive_periods`) — what the UI calls a drive |
| leg | — | the stretch between two consecutive refuels; **tracked** when drive tracking was already running at its start |
| drive model | Driving | per car: km per drive from an assumed average speed by drive duration, scaled by tracked legs; litres at the car's L/100 km (`get_car_drive_model`) |
| distance driven per day | Distance driven | derived (`get_car_distance_driven_per_day`): a day's kilometres from Bluetooth drives only — tracked legs spread over their days plus the open leg's estimate, never a leg booked whole on its refuel day. The logbook's square graph (Android) |
| `vibilia_commutes` | Commute | one person's commute in one car: weekdays, a window each way, home and work with a radius. Private to that person |
| `to_work` / `to_home` | To work / Home | the two directions of a commute, in columns (`to_work_from`), the RPC's `direction` and the Android code (`CommuteDirection`) |
| expected travel time | Travel time | median of your own drives that started in the window (`get_vibilia_commute_expectation`) |
| `sms_number`, `sms_to_work`, `sms_to_home` | Text someone | one contact the phone texts the arrival time to, on the chosen ways |
| announce commute | Say the arrival time in the car | device-local switch; the phone speaks the arrival time through the car (Android only) |
| track drives | Record drives on this phone | device-local switch; without it the phone still remembers the connected car for the refuel form |

## Annona (food expiration)

| Code | UI | Notes |
| :--- | :--- | :--- |
| `annona_products` | Product | the *kind* of thing — "Barilla Farfalle 200g". Identified by `ean` where known |
| `annona_items` | Item | one physical package of a product, with its own `expiration_date` and location. Products are catalogue; items are stock |
| `is_consumed` | Consume | items are never deleted when used up, they are flagged — so the log survives |
| `annona_storage_locations` | Location | Fridge, Pantry, Freezer… |
| `annona_categories` | Category | shared list, seeded from `DEFAULT_CATEGORIES` on first login; each has a `color` and `icon` key resolved through `lib/categoryMeta.ts` |
| `annona_item_log` | Activity / Comments | append-only trail per item (`created`, `consumed`, `expiration_changed`, `location_changed`, `comment`, …) with the acting `user_id` — the only record of *who* in a shared database |
| `ean` | Barcode | scanned with the camera; the scan path is Product-first: find by EAN, else look it up in Open Food Facts, then create the product and add an item |
| `energy_kcal_100g` … `salt_100g` | Nutrition | the EU nutrition declaration per 100 g/ml, as printed on the packet |
| `nutrition_source` | — | `openfoodfacts` when the values came from a lookup; NULL when typed by hand |
| — | Pantry | Android's home tab: the dashboard figures, then everything in stock grouped Expired / This week / This month / Later / No date |
| `annona_storage_locations` (Android) | Places | the Android tab and settings group for locations; the rows are the same "Location" |
| reminders | Remind me before things expire | Android only, device-local: a daily notification of items expiring within 1–14 days |

Products, categories and locations in Annona are **shared by every user**, not
owned. There is no "my products".

## Abeona (train rides)

| Code | UI | Notes |
| :--- | :--- | :--- |
| `abeona_households` | Household | the people who see each other's trips. Bounded, unlike Annona's everyone-sees-everything; one per user, made on first use |
| `abeona_household_members` | Members | accounts in a household. Inviting someone who is alone in their own household **merges** it in |
| `abeona_bahncards` | BahnCard | DB's discount card (25, 50) or flat rate (100), the **household's** (any number), with an optional `name` (renamable; else shown as "BahnCard 50"), class, validity and an optional card file. Shown as "BahnCard 50 · 2nd class". Only the digital card **inside DB Navigator** counts as proof; Abeona's copy is a reference and says so. No "Open in DB Navigator" button next to a card: the app cannot be opened at one card The ticket viewer shows the ones the ticket needs (`cardsForTrip`) |
| `subscription` | Renews automatically | the card renews unless cancelled before its deadline. Turned off once it is cancelled, which also silences the reminder |
| `notice_weeks` | Notice period | weeks before `valid_to` by which a subscription must be cancelled. Default 4 (DB shortened it from 6); editable per card |
| cancellation deadline | Cancel by … | derived: `valid_to` − notice period (`abeona_bahncard_deadlines`). The Trips banner (both clients) and the Android reminder look 14 days ahead |
| `traveller_count`, `bahncard_discounts` | Travellers & BahnCards | on `abeona_trips`: what the ticket needs — how many people it is for (null: unknown) and the BahnCard discounts it was booked with, one per card ("2 · BC25, BC50"). Not who: a ticket prints persons, not names. Read from the ticket (`ticketSummary`), editable when saving and from the trip's ⋮ menu. A BahnCard 100 is the fare type `bahncard100`, not a discount |
| `abeona_trips` | Trip | one journey from origin to destination, with the ticket facts the app knows (`fare_type`, `train_binding`, class, price) and the stored ticket file |
| `abeona_legs` | Leg / ride | one train, bus or walk within a trip. `planned_*` never change after saving; `departure`, `arrival` and the current platforms are the live values. Not Vibilia's "leg" between refuels. `coach` and `seats` are the ticket's reservation; `top_speed_kmh` the highest speed the train's Wi-Fi reported |
| stopover | Stops | an intermediate stop of a leg, stored as JSON on the leg |
| transfer confidence | Safe / Tight / At risk / Impossible | derived, never stored: minutes available for a change against minutes needed (same platform 2, other platform 5, walk + 3). **Impossible** when 0 minutes or less are available (a cancelled ride stays at risk). Computed identically in both clients |
| train binding lifted | You may take another train | derived: a bound ticket (Sparpreis and similar) at ≥ 20 min expected delay at the destination, a cancelled ride, an impossible change, or a change under 5 min (live) that the phone's position saw missed (`missedShortConnection`). Judged on the booked journey; `binding_lifted_reason` says which. Never for regional tickets, the Deutschlandticket or a BahnCard 100 |
| `fare_type` | Ticket | `flex`, `saver`, `regional`, `deutschlandticket`, `bahncard100`, `other` |
| ticket wallet | Ticket | the stored ticket file shown full-screen at full brightness; next to it always the "Open DB Navigator" button, because some proofs are only valid in DB's app |
| live companion | Live companion | Android only: a foreground service during a trip that refreshes every minute and keeps an ongoing notification (a Live Update on Android 16+), with alerts. Starts by itself (setting on by default) at the time to the station plus 15 min before departure, at least 30, or when a trip under way is opened; stopped by hand, it stays off for that trip. It stops 30 min after the expected arrival and cannot be started again after that. "Start live companion" shows only when it will not start by itself, on the travel day (from the evening before for departures before 03:00); otherwise small print says when it starts. With the setting on, it also follows the phone's position while it runs |
| live dashboard | (the trip page while live) | both clients: one **live card**, then the map with the traveller on it. The card holds everything live, most urgent first: the scene strip that is the ride's rail; what happens now with its time, delay and countdown; then rows in the row grid: the next stop and the stops left, the change, the next train, where the trip ends; the binding lifted or another connection followed; last, how fresh it is. On board the band has the speed (the train's Wi-Fi, else the phone's position). Laid out in `abeona-design.md` §8. The trip's actions are in the top bar (ticket, refresh, ⋮) |
| delay | +6 | shown one way on both clients (`ShiftedTime`), the minutes in the `watch` colour, never red: the new time is the one to read. With room, the new time large and beside it the minutes late above the planned time, struck and grey; in rows, the new time with "+6" under or beside it, so the time column keeps its width. On time: the time alone. Notifications and the widget's text use "(+6)" |
| ride progress | Next stop · n stops left | derived, never stored (`progress.ts`, `domain/RideProgress.kt`): a ride's stops (cancelled stopovers left out), the one the train stands at or heads for, stops left up to and including where the ride ends, and where the timetable puts the train on its line (the hollow dot on the map) |
| evidence | How Abeona knows | behind the source pill (an icon: Wi-Fi, location or clock) on the live card: what each signal says right now: Train Wi-Fi, Location, Timetable; the one that placed the traveller "Decides". The web has no train Wi-Fi, and its location is the browser's, only while the page is open and asked for (`abeona_trip_location`) |
| scene | (none) | the landscape with a railway, drawn in code on both clients (`Scene`, `scene.ts`, `SceneModel.kt`): the real sky where the trip is, the land passing while on board. States `idle`, `parked`, `waiting`, `riding`, `stopped`, `arrived`; sizes full, header and **strip**, which on the travel day is the ride's rail (`abeona-design.md` §7); on the travel day the strip is the live card's header and its bar the whole journey (rides as dots, a change as a walker on a dashed connector) |
| status | (a colour and an icon) | `ok` green, `watch` gold, `bad` red: the only colours that mean something, always with an icon. Burgundy is the brand and never a status (`decisions/2026-11-15-abeona-design-system.md`, `decisions/2026-11-15-abeona-burgundy.md`) |
| row grid | (none) | time left, mark, name, platform boxed at the right: the columns every row about a stop or train uses (`StopRow`) |
| travel day | (the hero card) | derived, never stored (`travelday.ts`, `domain/TravelDay.kt`): where the traveller is on a live trip. States `before_leaving` "Time to leave", `at_station` "Head to the platform", `on_board` "On board", `changing` "Change trains", `arrived` "Arrived". One hero card per state on both clients and in the live notification |
| time to the station | Time to the station | per device (web `abeona_station_minutes`, Android DataStore), default 15 min: door to platform. The **time to leave** is the first ride's expected departure minus it |
| time to leave reminder | Time to leave reminder | Android only, device-local, off by default: one notification at the time to leave, moved if the train is late |
| signals | (none; the copy says "Looks like …") | Android only, never stored except the top speed: the train's Wi-Fi (**on-board Wi-Fi**: ICE Portal, ÖBB Railnet; names the train, gives speed and next stop, the ICE Portal the **delay reason** as DB words it, Railnet the **exit side**) and the phone's position. They confirm or correct the travel day; "missed" means a signal says the traveller is not on the ride the clock expects |
| alerts | Alerts · Act now · Updates | Android, device-local: one notification per subject, a newer one replaces the older. **Act now**: platform change, connection at risk, impossible or missed, cancellation, get off, you may take another train (always on). **Updates**: a ride's delay once from X min (default 5), the delay at the destination at the compensation thresholds, back on track (`decisions/2026-11-22-abeona-alerts-wake-only-to-act.md`) |
| get off reminder | Get off at … in 5 min | Android alert, once per ride, 5 min before the expected arrival while on board; worked out from stored times. Setting "Get off reminder", on by default |
| back on track | … works again · … is on time again | the quiet alert that replaces a warning about a change or a delay once it no longer holds |
| coach, seats | Coach 24 · Seat 66 | `abeona_legs.coach` / `seats`: the ticket's reservation as printed (DB "Wg. 24, Pl. 66", Trenitalia "Coach 7, seats 10C, 10D"), read by `seatOf()` or typed in the edit sheet. Never "Pl." for a seat: "Pl." is the platform. Not the coach order, which Abeona does not have (`decisions/2026-11-22-abeona-coach-and-seat-from-the-ticket.md`) |
| top speed | top speed | `abeona_legs.top_speed_kmh`, recorded by the Android companion from the train's Wi-Fi; on the postcard and the year's "Top speed" card |
| postcard | (the card after arrival; Share postcard) | an arrived trip's figures from `abeona_trip_summary`: travelled, on board, CO₂ saved, top speed, at the end; shareable as an image (`decisions/2026-11-22-abeona-arrival-postcard.md`) |
| stops of a ride | n stops | a ride's intermediate stops (`stopovers`) with their times and delays, opened under the band, the next train or a later ride on the live card, and on the timeline; a stop the feed names without its town gets it from `abeona-transit` ("Stuttgart, Hauptbahnhof") |
| tray-table mode | (none) | the trip screen in two panes when the window is wide or a phone lies in landscape: the card or timeline left, the map right |
| alternatives | Alternatives | connections from the current train's next stop or the current station to the destination (`abeona-transit` action `alternatives`), ranked by arrival then changes. Offered by themselves when a change is missed, impossible or at risk or a train cancelled, and on demand. **Take this connection** follows one; one the ticket does not or may not cover asks first ("I understand, take it") |
| `abeona_fare_rules` | (the hint under the alternatives) | per fare type: long-distance covered, products never covered, train-bound, binding liftable, and an English hint ending in "check the terms". Reference data, read-only through the API |
| validity | Covered by your ticket / Check the terms / Needs another ticket | an alternative's mark (`valid`, `check`, `invalid`) from `abeona_allowed_products` and the rules, with a note in English |
| year in review | Year in review | the statistics of one calendar year as story cards (`abeona_statistics`), the top speed among them |
| final | Final times recorded | a leg whose live values the snapshot job (`abeona-refresh-trips`) froze 15–90 min after arrival (`abeona_legs.final`); the trip's `finalized_at` is set once every ride is final. Nothing overwrites final values |
| real arrival | arrived … | derived (`abeona_trip_arrival`): the recorded replacement's arrival, else the final, live or planned one. The statistics and the compensation read it |
| missed connection | What happened · Record a missed connection | `missed_leg_idx` (the ride missed or cancelled) and `replacement_legs` (the trains taken instead, picked from the connections at that stop or entered by hand) on the trip |
| followed legs | You follow another connection · Back to the plan | derived (`followed.ts`, `domain/Followed.kt`): the rides before `missed_leg_idx`, then `replacement_legs`, with a ride left early cut at that stop. Set during a trip by taking an alternative; the dashboard, timeline and companion follow it, the replacement is refreshed leg by leg. A replacement ride that is a booked train keeps the booked (ticket's) platforms where the timetable has none (`withBookedPlatforms`); one whose trip ref went stale (the timetable renumbers trips on a new import) is looked up again and takes the ride found (`adoptRefound`) |
| dropped ride | Not in the timetable · Timetable changed · Adjusted for a timetable change | `abeona_legs.dropped_at` (and `cancelled`): a ride of an upcoming trip missing from the timetable on a date it covers (later trains of its kind run between its stops, or the same train the next day or a week on); checked for every ride, found when saved or not (`checkTimetable`). The binding is lifted as for a cancellation. When the same trains still run with workable changes, Abeona follows them by itself ("Adjusted"); otherwise "Find another connection" |
| `force_majeure` | Caused by a storm, flooding or a person on the track | ticked by the traveller; excludes compensation |
| compensation | Compensation | derived (`abeona_compensation`) from `abeona_compensation_rules`: verdict `eligible` "… to claim", `below_minimum` "under DB's €4 minimum", `unknown_price` "add the fare", `unknown_arrival` "When did you arrive?", `not_eligible` "No compensation"; with a German text for DB's form ("Copy for the form") and the claim deadline |
| `abeona_compensation_rules` | (the reasons and hints on the card) | passenger-rights figures as rows: tiers (60 min 25 %, 120 min 50 %), flat rates (Deutschlandticket, BahnCard 100), the €4 minimum, the three-month deadline, the night taxi, force majeure. Reference data; verify against fahrgastrechte.info |
| `abeona_claims` | Your claim / Claims | one per trip: `open` "Open" / "Not claimed yet", `claimed`, `paid`, `rejected`. "Earned back" is what was paid in a year |
| claim reminder | Remind me to claim | Android only, device-local, off by default: the day after a late trip and 28, 7 and 1 days before the deadline |
| past trip | Save past trip · A past trip | a trip saved after it happened (`source = 'import'`): from the search for a past date, or the CSV script. Final from the start, never refreshed; the delay is typed by hand |
| `from_country` / `to_country` | Countries | ISO code of a ride's ends, from the stop's time zone or id. The year in review counts them |
| CO₂ saved | Footprint · kg CO₂ saved against the car | derived (`abeona_statistics`): km × (car − rail or bus) per passenger-km, one traveller, from `abeona_co2_factors` (UBA, approximate) |
| travel map | Where you went | derived (`abeona_travel_map`): one line per pair of stations ridden in a year, with a count |
| `abeona_share_links` | Share · Live status · Calendar | a token link to one trip, `status` (a page for whoever picks you up, until six hours after arrival) or `ics` (a calendar that follows delays, 30 days past the trip). Revoke deletes it. Opened by `abeona-public` |
| share text | Read from DB Navigator | what DB Navigator's "Teilen" gives: route, date, then per ride the line, "Nach …", "Ab"/"An" with time, station and platform, and a bahn.de link whose `vbid` is kept only as a reference (`intake/shareText.ts`, `ShareText.kt`) |
| ticket intake | Add from a ticket or share · Read from your ticket | a DB or Trenitalia ticket PDF's text read on the device (pdf.js, PdfBox), never on a server: fare, class, travellers, BahnCard, binding, rides, price. A DB ticket for both directions becomes two trips, saved one after the other, each with the PDF. Saved as `source = 'share'` or `'pdf'`; the PDF goes into the wallet (`decisions/2026-11-04-abeona-intake.md`, `decisions/2026-11-12-abeona-trenitalia-and-two-way-tickets.md`) |
| matching | Found in the timetable · n of m rides found | parsed rides looked up through `abeona-transit`, whole journey first, then ride by ride; a ride not found is saved as printed, without live updates |
