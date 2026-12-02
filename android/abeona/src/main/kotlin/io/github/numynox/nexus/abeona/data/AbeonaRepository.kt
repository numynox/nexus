package io.github.numynox.nexus.abeona.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import io.github.numynox.nexus.abeona.domain.AlternativesOrigin
import io.github.numynox.nexus.abeona.domain.applyRefresh
import io.github.numynox.nexus.abeona.domain.followsReplacement
import io.github.numynox.nexus.abeona.domain.refreshLegs
import io.github.numynox.nexus.abeona.domain.intake.TransitPort
import io.github.numynox.nexus.abeona.domain.intake.adoptRefound
import io.github.numynox.nexus.abeona.domain.intake.checkSavedLeg
import io.github.numynox.nexus.abeona.domain.intake.clearReplacement
import io.github.numynox.nexus.abeona.domain.intake.isCheckable
import io.github.numynox.nexus.abeona.domain.liveUpdates
import io.github.numynox.nexus.core.data.NexusJson
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put

/**
 * The Android counterpart of app/abeona/src/lib/data.ts: every query,
 * RPC, Edge Function call and Storage request Abeona makes, and the only code
 * that talks to Supabase. Everything is scoped to the caller's household
 * (decisions/2026-11-02-abeona-train-companion.md); RLS enforces it.
 */
class AbeonaRepository(private val supabase: SupabaseClient) {
    // ── Household ───────────────────────────────────────────────────────────

    private val householdLock = Mutex()
    private var household: Pair<String, String>? = null

    /**
     * The caller's household, created on first use. Asked once per signed-in
     * user and remembered; every household-scoped query goes through here.
     */
    suspend fun householdId(): String = householdLock.withLock {
        supabase.auth.awaitInitialization()
        val user = supabase.auth.currentUserOrNull()?.id ?: error("Not signed in.")
        household?.takeIf { it.first == user }?.second
            ?: NexusJson.decodeFromString<String>(supabase.postgrest.rpc("abeona_ensure_household").data)
                .also { household = user to it }
    }

    suspend fun members(): List<HouseholdMember> {
        householdId()
        return supabase.postgrest.rpc("abeona_list_household_members").decodeList()
    }

    /** Adds a Nexus user by email; their own trips come along if they had a household alone. */
    suspend fun invite(email: String) {
        householdId()
        supabase.postgrest.rpc("abeona_invite_to_household", buildJsonObject { put("p_email", email.trim()) })
    }

    /** Leaves the shared household; the trips stay with it, and a fresh one starts. */
    suspend fun leaveHousehold() {
        val fresh = NexusJson.decodeFromString<String>(supabase.postgrest.rpc("abeona_leave_household").data)
        householdLock.withLock {
            household = supabase.auth.currentUserOrNull()?.id?.let { it to fresh }
        }
    }

    // ── Trips ───────────────────────────────────────────────────────────────

    private val tripColumns = Columns.raw("*,abeona_legs(*)")

    /** Trips not yet over (arrived less than two hours ago), soonest first. */
    suspend fun upcomingTrips(now: Instant = Instant.now()): List<Trip> {
        val household = householdId()
        return supabase.from("abeona_trips").select(tripColumns) {
            filter {
                eq("household_id", household)
                eq("status", "planned")
                gte("planned_arrival", now.minus(2, ChronoUnit.HOURS).toString())
            }
            order("planned_departure", Order.ASCENDING)
        }.decodeList<TripRow>().map { it.toTrip() }
    }

    /** Trips that have arrived, newest first: [limit] of them departing before [before]. */
    suspend fun pastTrips(before: Instant, limit: Int, now: Instant = Instant.now()): List<Trip> {
        val household = householdId()
        return supabase.from("abeona_trips").select(tripColumns) {
            filter {
                eq("household_id", household)
                lt("planned_arrival", now.toString())
                lt("planned_departure", before.toString())
            }
            order("planned_departure", Order.DESCENDING)
            limit(limit.toLong())
        }.decodeList<TripRow>().map { it.toTrip() }
    }

    suspend fun trip(id: String): Trip? {
        householdId()
        return supabase.from("abeona_trips").select(tripColumns) { filter { eq("id", id) } }
            .decodeList<TripRow>().firstOrNull()?.toTrip()
    }

    /** Saves a searched journey as a trip; the legs go in verbatim, as the contract gave them. */
    suspend fun saveTrip(journey: Journey, input: SaveTripInput): String {
        householdId()
        val trip = buildJsonObject {
            put("title", input.title?.trim()?.takeIf { it.isNotEmpty() })
            put("source", if (input.past) "import" else input.source ?: "search")
            if (input.past) input.arrivalDelayMinutes?.let { put("arrival_delay_minutes", it) }
            put("provider", journey.provider)
            put("refresh_token", journey.refreshToken)
            put("fare_type", input.fareType.wire)
            put("train_binding", input.trainBinding)
            put("travel_class", input.travelClass)
            put("price_cents", input.priceCents)
            put("traveller_count", input.travellerCount)
            put("bahncard_discounts", discountsJson(input.bahncardDiscounts))
        }
        val params = buildJsonObject {
            put("p_trip", trip)
            put("p_legs", NexusJson.encodeToJsonElement(journey.legs))
        }
        return NexusJson.decodeFromString<String>(supabase.postgrest.rpc("abeona_save_trip", params).data)
    }

    /**
     * The trip's ticket facts as the "Edit trip" sheet changes them, in one
     * update of abeona_trips (household RLS allows it). A blank title clears it.
     */
    suspend fun editTrip(tripId: String, edit: TripEdit) {
        supabase.from("abeona_trips").update(
            buildJsonObject {
                put("title", edit.title?.trim()?.takeIf { it.isNotEmpty() })
                put("fare_type", edit.fareType.wire)
                put("train_binding", edit.trainBinding)
                put("travel_class", edit.travelClass)
                put("price_cents", edit.priceCents)
                put("traveller_count", edit.travellerCount)
                put("bahncard_discounts", discountsJson(edit.bahncardDiscounts))
            },
        ) { filter { eq("id", tripId) } }
        // A ride's coach and seats go to its own row (the legs' RLS lets members write them).
        edit.seats.forEach { seat ->
            supabase.from("abeona_legs").update(
                buildJsonObject {
                    put("coach", seat.coach.clean(8))
                    put("seats", seat.seats.clean(40))
                },
            ) {
                filter {
                    eq("trip_id", tripId)
                    eq("idx", seat.idx)
                }
            }
        }
    }

    /**
     * The highest speed seen on board a ride ([idx] in the trip's legs), as
     * the live companion records it: written to the leg directly, a whole
     * km/h between 1 and 450 (the column's check).
     */
    suspend fun setTopSpeed(tripId: String, idx: Int, kmh: Int) {
        supabase.from("abeona_legs").update(buildJsonObject { put("top_speed_kmh", kmh.coerceIn(1, 450)) }) {
            filter {
                eq("trip_id", tripId)
                eq("idx", idx)
            }
        }
    }

    private fun discountsJson(discounts: List<Int>) = JsonArray(discounts.sorted().map { JsonPrimitive(it) })

    suspend fun deleteTrip(trip: Trip) {
        supabase.from("abeona_trips").delete { filter { eq("id", trip.id) } }
        trip.ticketPath?.let { path -> runCatching { tickets.delete(path) } }
    }

    /**
     * Asks the provider for the trip's live values, writes them through
     * abeona_update_trip_live, and returns the trip as it now stands.
     */
    suspend fun refreshTrip(given: Trip, now: Instant = Instant.now()): Trip {
        val trip = if (runCatching { checkTimetable(given, now).changed }.getOrDefault(false)) this.trip(given.id) ?: given else given
        val body = buildJsonObject {
            put("action", "refresh")
            put("refresh_token", trip.refreshToken)
            put(
                "legs",
                NexusJson.encodeToJsonElement(
                    trip.legs.map { RefreshLegRef(it.tripRef, it.from.id, it.to.id, it.from.name, it.to.name) },
                ),
            )
        }
        val response = NexusJson.decodeFromString<RefreshResponse>(transit(body))
        val refreshed = trip.legs.indices.map { response.legs.getOrNull(it) }
        val updates = liveUpdates(refreshed)
        if (updates.isNotEmpty()) {
            supabase.postgrest.rpc(
                "abeona_update_trip_live",
                buildJsonObject {
                    put("p_trip_id", trip.id)
                    put("p_legs", NexusJson.encodeToJsonElement(updates))
                },
            )
        }
        val updated = applyRefresh(trip, refreshed, now.toString())
        return if (trip.followsReplacement) refreshReplacement(updated) else updated
    }

    /**
     * Where the train to catch is now, on its way to the boarding stop: the
     * stop it is at or last left by its live times and how many stops it
     * still has to there, and the stretch of its run the map places it on.
     * Either is null when it is not known. Nothing is saved.
     */
    suspend fun approach(leg: Leg): ApproachResponse? {
        val ref = leg.tripRef ?: return null
        val body = buildJsonObject {
            put("action", "approach")
            put("trip_ref", ref)
            put("from_id", leg.from.id)
            put("from_name", leg.from.name)
        }
        return NexusJson.decodeFromString<ApproachResponse>(transit(body))
    }

    /** When each trip's replacement rides were last looked up again, in this process. */
    private val replacementRefound = java.util.concurrent.ConcurrentHashMap<String, Instant>()

    /** When each trip was last checked against the timetable, in this process. */
    private val timetableChecked = java.util.concurrent.ConcurrentHashMap<String, Instant>()

    /** What checking a trip against the timetable changed. */
    data class Refound(
        /** Anything written: a ride attached or dropped, a connection taken. */
        val changed: Boolean,
        /** Rides this call found no longer in the timetable. */
        val dropped: List<Leg> = emptyList(),
        /** The connection Abeona took instead: the same trains, adjusted. */
        val adjusted: List<Leg>? = null,
    )

    /**
     * Every ride still to come checked against the timetable
     * (intake/Match.kt checkSavedLeg), found when the trip was saved or not.
     * Found: attached through abeona_attach_leg when it was unfound or
     * dropped, or its trip ref changed. Missing on a date the timetable
     * covers: marked dropped (abeona_mark_leg_dropped; cancelled, so the
     * binding is lifted), and when the same trains still run with workable
     * changes (clearReplacement), that connection is taken as the trip's
     * replacement. Rides a connection taken instead replaces are left out.
     * At most every [CheckUnsettled] per trip while a ride is unfound or
     * dropped, else every [CheckSettled]. The web does the same (data.ts checkTimetable).
     */
    suspend fun checkTimetable(trip: Trip, now: Instant = Instant.now()): Refound {
        if (trip.finalizedAt != null) return Refound(false)
        val replacedFrom = if (trip.followsReplacement) trip.missedLegIdx ?: Int.MAX_VALUE else Int.MAX_VALUE
        val todo = trip.legs.withIndex().filter { (idx, leg) ->
            idx < replacedFrom && isCheckable(leg) && leg.from.plannedAt?.isAfter(now) == true
        }
        if (todo.isEmpty()) return Refound(false)
        val unsettled = todo.any { (_, leg) -> leg.tripRef.isNullOrEmpty() || leg.dropped }
        val last = timetableChecked[trip.id]
        if (last != null && last.plus(if (unsettled) CheckUnsettled else CheckSettled).isAfter(now)) return Refound(false)
        timetableChecked[trip.id] = now
        var changed = false
        val droppedIdx = mutableListOf<Int>()
        val newlyDropped = mutableListOf<Leg>()
        for ((idx, leg) in todo) {
            val check = runCatching { checkSavedLeg(leg, intakePort) }.getOrNull() ?: continue
            val found = check.found
            if (found != null) {
                if (leg.tripRef.isNullOrEmpty() || leg.dropped || found.tripRef != leg.tripRef) {
                    val data = supabase.postgrest.rpc(
                        "abeona_attach_leg",
                        buildJsonObject {
                            put("p_trip_id", trip.id)
                            put("p_idx", idx)
                            put("p_leg", NexusJson.encodeToJsonElement(found))
                        },
                    ).data
                    changed = changed || data.trim() == "true"
                }
            } else if (check.dropped || leg.dropped) {
                droppedIdx += idx
                if (!leg.dropped) {
                    val data = supabase.postgrest.rpc(
                        "abeona_mark_leg_dropped",
                        buildJsonObject {
                            put("p_trip_id", trip.id)
                            put("p_idx", idx)
                        },
                    ).data
                    if (data.trim() == "true") {
                        changed = true
                        newlyDropped += leg
                    }
                }
            }
        }
        // The same trains, still workable: followed without asking. Not over a connection someone already chose.
        var adjusted: List<Leg>? = null
        if (droppedIdx.isNotEmpty() && trip.missedLegIdx == null) {
            runCatching { clearReplacement(trip.legs, droppedIdx.min(), intakePort) }.getOrNull()?.let { (missedIdx, replacement) ->
                recordDisruption(trip.id, missedIdx, replacement)
                adjusted = replacement
                changed = true
            }
        }
        return Refound(changed, newlyDropped, adjusted)
    }

    /**
     * The connection taken instead (replacement_legs, a JSON column, not
     * abeona_legs rows): refreshed leg by leg through each ride's trip ref
     * (no refresh token belongs to it), and written back as a whole. A ride
     * still to come that the refresh did not find has a stale trip ref (the
     * timetable renumbers its trips on a new import): it is looked up again
     * (checkSavedLeg) and takes the ride found (adoptRefound), at most every
     * [CheckUnsettled] per trip. The web does the same (data.ts refreshReplacement).
     */
    private suspend fun refreshReplacement(trip: Trip, now: Instant = Instant.now()): Trip {
        val replacement = trip.replacementLegs ?: return trip
        val body = buildJsonObject {
            put("action", "refresh")
            put("refresh_token", kotlinx.serialization.json.JsonNull)
            put(
                "legs",
                NexusJson.encodeToJsonElement(replacement.map { RefreshLegRef(it.tripRef, it.from.id, it.to.id, it.from.name, it.to.name) }),
            )
        }
        val response = runCatching { NexusJson.decodeFromString<RefreshResponse>(transit(body)) }.getOrNull() ?: return trip
        var fresh = refreshLegs(replacement, replacement.indices.map { response.legs.getOrNull(it) })
        val stale = replacement.indices.filter { i ->
            val leg = replacement[i]
            response.legs.getOrNull(i) == null && isCheckable(leg) && leg.to.plannedAt?.isAfter(now) == true
        }
        val last = replacementRefound[trip.id]
        if (stale.isNotEmpty() && (last == null || !last.plus(CheckUnsettled).isAfter(now))) {
            replacementRefound[trip.id] = now
            for (i in stale) {
                val found = runCatching { checkSavedLeg(fresh[i], intakePort) }.getOrNull()?.found ?: continue
                fresh = fresh.toMutableList().also { it[i] = adoptRefound(it[i], found) }
            }
        }
        if (fresh == replacement) return trip
        supabase.from("abeona_trips").update(
            buildJsonObject { put("replacement_legs", NexusJson.encodeToJsonElement(fresh)) },
        ) { filter { eq("id", trip.id) } }
        return trip.copy(replacementLegs = fresh)
    }

    // ── After the ride ──────────────────────────────────────────────────────

    /** What the trip's delay is worth, by the rules in abeona_compensation_rules; null for a trip not visible. */
    suspend fun compensation(tripId: String): Compensation? {
        val data = supabase.postgrest.rpc("abeona_compensation", buildJsonObject { put("p_trip_id", tripId) }).data
        return if (data.isBlank() || data == "null") null else NexusJson.decodeFromString(data)
    }

    /** What a finished trip adds up to, for its postcard; null for a trip not visible. */
    suspend fun tripSummary(tripId: String): TripSummary? {
        val data = supabase.postgrest.rpc("abeona_trip_summary", buildJsonObject { put("p_trip_id", tripId) }).data
        return if (data.isBlank() || data == "null") null else NexusJson.decodeFromString(data)
    }

    /** The trip's claim, if one was started. */
    suspend fun claim(tripId: String): Claim? =
        supabase.from("abeona_claims").select { filter { eq("trip_id", tripId) } }.decodeList<Claim>().firstOrNull()

    /**
     * Moves the trip's claim to [status], creating it on first use. Claimed and
     * paid stamp their date; going back to open clears both. The web does the same.
     */
    suspend fun setClaimStatus(tripId: String, status: String, amountCents: Int?, existing: Claim?, now: Instant = Instant.now()): Claim {
        val row = buildJsonObject {
            put("trip_id", tripId)
            put("status", status)
            put("amount_cents", amountCents)
            put("claimed_at", if (status == "open") null else existing?.claimedAt ?: now.toString())
            put("paid_at", if (status == "paid") existing?.paidAt ?: now.toString() else null)
            put("updated_at", now.toString())
        }
        return supabase.from("abeona_claims").upsert(row) {
            onConflict = "trip_id"
            select()
        }.decodeSingle()
    }

    suspend fun setTripPrice(tripId: String, priceCents: Int?) {
        supabase.from("abeona_trips").update(buildJsonObject { put("price_cents", priceCents) }) { filter { eq("id", tripId) } }
    }

    suspend fun setForceMajeure(tripId: String, value: Boolean) {
        supabase.from("abeona_trips").update(buildJsonObject { put("force_majeure", value) }) { filter { eq("id", tripId) } }
    }

    /** Records the ride that was missed and what was taken instead; nulls clear it. */
    suspend fun recordDisruption(tripId: String, missedLegIdx: Int?, replacement: List<Leg>?) {
        supabase.from("abeona_trips").update(
            buildJsonObject {
                put("missed_leg_idx", missedLegIdx)
                put("replacement_legs", replacement?.takeIf { it.isNotEmpty() }?.let { NexusJson.encodeToJsonElement(it) } ?: kotlinx.serialization.json.JsonNull)
            },
        ) { filter { eq("id", tripId) } }
    }

    /** Claims to send, claims waiting for an answer, and what was earned back in [year]. */
    suspend fun claimsOverview(year: Int): ClaimsOverview {
        householdId()
        return NexusJson.decodeFromString(
            supabase.postgrest.rpc("abeona_claims_overview", buildJsonObject { put("p_year", year) }).data,
        )
    }

    /**
     * Connections from the stop of a missed ride at its planned time, to pick
     * the one actually taken: the alternatives search, after the fact.
     */
    suspend fun connectionsAfter(trip: Trip, missed: Leg): AlternativesResponse = alternatives(
        trip,
        AlternativesOrigin(missed.from.id, missed.from.name, missed.from.lat, missed.from.lon, missed.from.plannedAt ?: Instant.now()),
    )

    /** From the start of [year] to the start of the next, in the phone's zone. */
    suspend fun statistics(year: Int, zone: ZoneId = ZoneId.systemDefault()): Statistics {
        householdId()
        val from = java.time.LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant()
        val to = java.time.LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant()
        return NexusJson.decodeFromString(
            supabase.postgrest.rpc(
                "abeona_statistics",
                buildJsonObject { put("p_from", from.toString()); put("p_to", to.toString()) },
            ).data,
        )
    }

    /** The household's rides that arrived in [year], one thinned line per pair of stations. */
    suspend fun travelMap(year: Int, zone: ZoneId = ZoneId.systemDefault()): List<TravelMapLine> {
        householdId()
        val from = java.time.LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant()
        val to = java.time.LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant()
        return supabase.postgrest.rpc(
            "abeona_travel_map",
            buildJsonObject { put("p_from", from.toString()); put("p_to", to.toString()) },
        ).decodeList()
    }

    // ── Share links (abeona_share_links, opened by abeona-public) ───────────

    /** The trip's live share links, one per kind at most. */
    suspend fun shareLinks(tripId: String, now: Instant = Instant.now()): List<ShareLink> =
        supabase.from("abeona_share_links").select {
            filter {
                eq("trip_id", tripId)
                gt("expires_at", now.toString())
            }
        }.decodeList()

    /** Makes a link of [kind] ("ics" or "status"); the database chooses the token and the expiry. */
    suspend fun createShareLink(tripId: String, kind: String, now: Instant = Instant.now()): ShareLink {
        // An expired link of the same kind still holds the (trip, kind) slot.
        supabase.from("abeona_share_links").delete {
            filter {
                eq("trip_id", tripId)
                eq("kind", kind)
                lte("expires_at", now.toString())
            }
        }
        return supabase.from("abeona_share_links").insert(buildJsonObject { put("trip_id", tripId); put("kind", kind) }) { select() }
            .decodeSingle()
    }

    /** Revoking deletes the row: the link opens nothing from then on. */
    suspend fun revokeShareLink(token: String) {
        supabase.from("abeona_share_links").delete { filter { eq("token", token) } }
    }

    // ── BahnCards ──────────────────────────────────────────────────────────

    /** Every card of the household, the one running longest first. */
    suspend fun bahnCards(): List<BahnCard> {
        val household = householdId()
        return supabase.from("abeona_bahncards").select {
            filter { eq("household_id", household) }
            order("valid_to", Order.DESCENDING)
        }.decodeList()
    }

    /** Inserts a card, or updates it when [id] is given; returns it as stored. */
    suspend fun saveBahnCard(input: BahnCardInput, id: String? = null): BahnCard {
        val household = householdId()
        val row = buildJsonObject {
            if (id == null) put("household_id", household)
            // Blank is rejected by the table: no name shows the kind.
            put("name", input.name?.trim()?.takeIf { it.isNotEmpty() })
            put("kind", input.kind)
            put("travel_class", input.travelClass)
            put("valid_from", input.validFrom.toString())
            put("valid_to", input.validTo.toString())
            put("card_number", input.cardNumber?.trim()?.takeIf { it.isNotEmpty() })
            put("subscription", input.subscription)
            put("notice_weeks", input.noticeWeeks.coerceIn(0, 26))
        }
        val table = supabase.from("abeona_bahncards")
        return if (id == null) {
            table.insert(row) { select() }.decodeSingle()
        } else {
            table.update(row) { select(); filter { eq("id", id) } }.decodeSingle()
        }
    }

    suspend fun deleteBahnCard(card: BahnCard) {
        supabase.from("abeona_bahncards").delete { filter { eq("id", card.id) } }
        card.filePath?.let { path -> runCatching { tickets.delete(path) } }
    }

    /**
     * Uploads the card's PDF or image to `<household_id>/bahncards/<card_id>/<file>`
     * and records it on the card. Access follows the card, not the prefix
     * (decisions/2026-11-03-abeona-bahncard-files-follow-the-card.md).
     */
    suspend fun uploadBahnCardFile(card: BahnCard, fileName: String, mimeType: String, bytes: ByteArray): String {
        val path = "${householdId()}/bahncards/${card.id}/${safeFileName(fileName)}"
        tickets.upload(path, bytes) {
            upsert = true
            contentType = ContentType.parse(mimeType)
        }
        supabase.from("abeona_bahncards").update(buildJsonObject { put("file_path", path) }) { filter { eq("id", card.id) } }
        card.filePath?.takeIf { it != path }?.let { old -> runCatching { tickets.delete(old) } }
        return path
    }

    suspend fun removeBahnCardFile(card: BahnCard) {
        supabase.from("abeona_bahncards").update(buildJsonObject { put("file_path", null as String?) }) { filter { eq("id", card.id) } }
        card.filePath?.let { path -> runCatching { tickets.delete(path) } }
    }

    /** Subscriptions whose cancellation deadline is at most [withinDays] away, or passed while the card runs. */
    suspend fun bahnCardDeadlines(withinDays: Int = DEADLINE_DAYS): List<BahnCardDeadline> {
        householdId()
        return supabase.postgrest.rpc("abeona_bahncard_deadlines", buildJsonObject { put("p_within_days", withinDays) }).decodeList()
    }

    // ── Timetable (the abeona-transit Edge Function) ────────────────────────

    private suspend fun transit(body: JsonObject): String =
        supabase.functions.invoke(function = "abeona-transit", body = body).bodyAsText()

    suspend fun stations(query: String): List<Station> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        return NexusJson.decodeFromString<StationsResponse>(
            transit(buildJsonObject { put("action", "locations"); put("query", q.take(100)) }),
        ).stations
    }

    suspend fun journeys(
        from: Station,
        to: Station,
        time: Instant?,
        arriveBy: Boolean,
        products: ProductFilter,
        cursor: String? = null,
    ): JourneysResponse = NexusJson.decodeFromString(
        transit(
            buildJsonObject {
                put("action", "journeys")
                put("from", from.id)
                put("to", to.id)
                time?.let { put("time", it.toString()) }
                put("arrive_by", arriveBy)
                put("products", products.wire)
                cursor?.let { put("cursor", it) }
            },
        ),
    )

    /**
     * Connections from [from] (a stop, by id else by position) to the trip's
     * destination, marked by the Edge Function against what the ticket allows
     * now. One request per refresh; save the live values first, since the
     * allowance reads them.
     */
    suspend fun alternatives(trip: Trip, from: AlternativesOrigin, connectionMissed: Boolean = false): AlternativesResponse {
        fun place(id: String?, lat: Double?, lon: Double?) = id ?: if (lat != null && lon != null) "$lat,$lon" else null
        val origin = place(from.id, from.lat, from.lon)
        val destination = trip.legs.lastOrNull()?.to?.let { place(it.id, it.lat, it.lon) }
        if (origin == null || destination == null) error("This trip has no stop to search from.")
        return NexusJson.decodeFromString(
            transit(
                buildJsonObject {
                    put("action", "alternatives")
                    put("trip_id", trip.id)
                    put("from", origin)
                    put("to", destination)
                    put("time", from.time.toString())
                    // The phone saw a short change missed (missedShortConnection): it lifts the binding.
                    if (connectionMissed) put("connection_missed", true)
                },
            ),
        )
    }

    // ── Tickets (Storage bucket abeona-tickets) ──────────────────────────────

    private val tickets get() = supabase.storage.from("abeona-tickets")

    /**
     * Uploads a ticket to `<household_id>/<trip_id>/<file>` (the path rule
     * of decisions/2026-11-02-abeona-ticket-storage.md) and records it on
     * the trip. Returns the object path.
     */
    suspend fun uploadTicket(trip: Trip, fileName: String, mimeType: String, bytes: ByteArray): String {
        val path = "${trip.householdId}/${trip.id}/${safeFileName(fileName)}"
        tickets.upload(path, bytes) {
            upsert = true
            contentType = ContentType.parse(mimeType)
        }
        supabase.from("abeona_trips").update(buildJsonObject { put("ticket_path", path) }) { filter { eq("id", trip.id) } }
        trip.ticketPath?.takeIf { it != path }?.let { old -> runCatching { tickets.delete(old) } }
        return path
    }

    /** Attaches a ticket to a trip just saved (intake), whose row the caller does not hold yet. */
    suspend fun attachTicket(tripId: String, fileName: String, mimeType: String, bytes: ByteArray): String {
        val path = "${householdId()}/$tripId/${safeFileName(fileName)}"
        tickets.upload(path, bytes) {
            upsert = true
            contentType = ContentType.parse(mimeType)
        }
        supabase.from("abeona_trips").update(buildJsonObject { put("ticket_path", path) }) { filter { eq("id", tripId) } }
        return path
    }

    /** The timetable as intake's matching asks it (domain/intake/Match.kt). */
    val intakePort: TransitPort = object : TransitPort {
        override suspend fun stations(query: String): List<Station> = this@AbeonaRepository.stations(query)

        override suspend fun journeys(from: String, to: String, time: Instant): List<Journey> =
            NexusJson.decodeFromString<JourneysResponse>(
                transit(
                    buildJsonObject {
                        put("action", "journeys")
                        put("from", from)
                        put("to", to)
                        put("time", time.toString())
                        put("arrive_by", false)
                        put("products", ProductFilter.All.wire)
                    },
                ),
            ).journeys
    }

    /** A ticket or BahnCard file, with the session, never a signed URL (decisions/2026-11-02-abeona-ticket-storage.md). */
    suspend fun downloadTicket(path: String): ByteArray = tickets.downloadAuthenticated(path)

    companion object {
        /** How often a trip is checked against the timetable while a ride is unfound or dropped; the web uses the same. */
        val CheckUnsettled: java.time.Duration = java.time.Duration.ofMinutes(15)

        /** How often a trip whose rides were all found is checked against the timetable. */
        val CheckSettled: java.time.Duration = java.time.Duration.ofHours(3)

        /** How far ahead the reminder and the Trips banner look for a cancellation deadline; the web uses the same. */
        const val DEADLINE_DAYS = 14

        /** Where the web's status page lives (GitHub Pages, DEPLOYMENT.md). */
        const val STATUS_PAGE = "https://numynox.github.io/nexus/abeona/status"

        /**
         * Where a share link points: the calendar file straight from the
         * abeona-public Edge Function, the status page on the website.
         */
        fun shareUrl(link: ShareLink, supabaseUrl: String): String =
            if (link.kind == "ics") "${supabaseUrl.trimEnd('/')}/functions/v1/abeona-public?t=${link.token}"
            else "$STATUS_PAGE?t=${link.token}"

        /** Letters, digits, dot, dash and underscore; Storage keys are picky, and so are people's file names. */
        fun safeFileName(name: String): String =
            name.trim().replace(Regex("[^A-Za-z0-9._-]+"), "-").trim('-').take(80).ifEmpty { "ticket.pdf" }
    }
}
