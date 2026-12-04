package io.github.numynox.nexus.abeona.ui.trip

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.numynox.nexus.abeona.AppContainer
import io.github.numynox.nexus.abeona.data.AlternativesResponse
import io.github.numynox.nexus.abeona.data.Claim
import io.github.numynox.nexus.abeona.data.Compensation
import io.github.numynox.nexus.abeona.data.Journey
import io.github.numynox.nexus.abeona.data.Leg
import io.github.numynox.nexus.abeona.data.ShareLink
import io.github.numynox.nexus.abeona.data.Trip
import io.github.numynox.nexus.abeona.data.TripSummary
import io.github.numynox.nexus.abeona.data.TripEdit
import io.github.numynox.nexus.abeona.data.toInstantOrNull
import io.github.numynox.nexus.abeona.domain.AlternativesOrigin
import io.github.numynox.nexus.abeona.domain.TravelDay
import io.github.numynox.nexus.abeona.domain.alternativesOrigin
import io.github.numynox.nexus.abeona.domain.alternativesReason
import io.github.numynox.nexus.abeona.domain.travelDay
import io.github.numynox.nexus.abeona.data.Alternative
import io.github.numynox.nexus.abeona.domain.takeConnection
import io.github.numynox.nexus.abeona.domain.missedShortConnection
import io.github.numynox.nexus.abeona.domain.followed
import io.github.numynox.nexus.abeona.live.LiveSignals
import io.github.numynox.nexus.abeona.ui.common.PickedFile
import io.github.numynox.nexus.abeona.ui.common.isLiveDay
import io.github.numynox.nexus.abeona.widget.NextTripWidget
import io.github.numynox.nexus.core.data.describe
import io.github.numynox.nexus.core.ui.Loadable
import io.github.numynox.nexus.core.ui.valueOrNull
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TripDetail(
    val trip: Trip,
    /** Set when the trip came from the offline pack. */
    val offlineSince: Instant? = null,
    /** The last live refresh that did not get through, to say so quietly. */
    val refreshError: String? = null,
)

/** An alternatives search for the rest of the trip: from where, and what came back. */
data class AlternativesState(
    val origin: AlternativesOrigin,
    val loading: Boolean = true,
    val result: AlternativesResponse? = null,
    val error: String? = null,
)

/** After the ride: what the delay is worth, and the household's claim for it. */
data class AfterRide(
    val compensation: Compensation,
    val claim: Claim?,
    val busy: Boolean = false,
)

/** The connections from a missed ride's stop, to pick the one actually taken. */
data class ReplacementSearch(
    val missedIdx: Int,
    val loading: Boolean = true,
    val options: List<Journey>? = null,
    val error: String? = null,
)

class TripViewModel(
    private val container: AppContainer,
    private val application: Application,
    private val tripId: String,
) : ViewModel() {
    private val store = container.trips

    private val _detail = MutableStateFlow<Loadable<TripDetail>>(Loadable.Loading)
    val detail: StateFlow<Loadable<TripDetail>> = _detail.asStateFlow()

    private val _alternatives = MutableStateFlow<AlternativesState?>(null)
    /** Null until a search ran, by itself (something is wrong) or on demand. */
    val alternatives: StateFlow<AlternativesState?> = _alternatives.asStateFlow()

    private val _afterRide = MutableStateFlow<AfterRide?>(null)
    /** Null before arrival, offline, or while loading. */
    val afterRide: StateFlow<AfterRide?> = _afterRide.asStateFlow()

    private val _summary = MutableStateFlow<TripSummary?>(null)
    /** What the trip added up to (abeona_trip_summary), once arrived: the postcard. Null before, offline, or while loading. */
    val summary: StateFlow<TripSummary?> = _summary.asStateFlow()

    private val _replacements = MutableStateFlow<ReplacementSearch?>(null)
    val replacements: StateFlow<ReplacementSearch?> = _replacements.asStateFlow()

    private val _shareLinks = MutableStateFlow<List<ShareLink>?>(null)
    /** The trip's live share links; null until loaded, or offline. */
    val shareLinks: StateFlow<List<ShareLink>?> = _shareLinks.asStateFlow()

    private val _shareBusy = MutableStateFlow<String?>(null)
    /** The kind of link being made or revoked right now. */
    val shareBusy: StateFlow<String?> = _shareBusy.asStateFlow()

    private var auto: Job? = null
    private var probe: Job? = null
    private var searching: Job? = null
    /** The refresh the last automatic search was for: one search per refresh. */
    private var searchedFor: String? = null

    init {
        // The live companion's refreshes (and any other screen's) land here too.
        viewModelScope.launch {
            store.refreshed.collect { fresh ->
                if (fresh.id != tripId) return@collect
                if (_detail.value.valueOrNull == null) return@collect
                _detail.value = Loadable.Ready(TripDetail(fresh))
                // Once per refresh: searchIfNeeded remembers the last one.
                searchIfNeeded(fresh)
            }
        }
    }

    fun load(): Job = viewModelScope.launch {
        if (_detail.value !is Loadable.Ready) _detail.value = Loadable.Loading
        try {
            val fetched = store.trip(tripId)
            val trip = fetched.value
            if (trip == null) {
                _detail.value = Loadable.Failed("This trip no longer exists.")
                return@launch
            }
            _detail.value = Loadable.Ready(TripDetail(trip, fetched.offlineSince))
            if (fetched.offlineSince == null) launch { loadShareLinks() }
            if (fetched.offlineSince == null && hasArrived(trip)) launch { loadAfterRide() }
            // Final trips (frozen by the job, or imported as past trips) never change again.
            if (fetched.offlineSince == null && !isOver(trip) && trip.finalizedAt == null) refreshNow()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _detail.value = Loadable.Failed(e.describe())
        }
    }

    private suspend fun loadShareLinks() {
        _shareLinks.value = runCatching { container.repository.shareLinks(tripId) }.getOrElse { _shareLinks.value }
    }

    /** Makes a link of [kind] ("status" or "ics") and hands it to [onCreated], to share. */
    fun createShareLink(kind: String, onError: (String) -> Unit, onCreated: (ShareLink) -> Unit) {
        if (_shareBusy.value != null) return
        _shareBusy.value = kind
        viewModelScope.launch {
            runCatching { container.repository.createShareLink(tripId, kind) }
                .onSuccess { link ->
                    _shareLinks.value = (_shareLinks.value.orEmpty().filter { it.kind != kind }) + link
                    onCreated(link)
                }
                .onFailure { onError(it.describe()) }
            _shareBusy.value = null
        }
    }

    fun revokeShareLink(link: ShareLink, onError: (String) -> Unit) {
        if (_shareBusy.value != null) return
        _shareBusy.value = link.kind
        viewModelScope.launch {
            runCatching { container.repository.revokeShareLink(link.token) }
                .onSuccess { _shareLinks.value = _shareLinks.value.orEmpty().filter { it.token != link.token } }
                .onFailure { onError(it.describe()) }
            _shareBusy.value = null
        }
    }

    /**
     * Saves the "Edit trip" sheet: title, ticket facts, travellers and
     * BahnCards in one update. The store puts it into the offline pack and
     * hands it to the live companion; the compensation is asked again, since
     * the price and the fare count there.
     */
    fun editTrip(edit: TripEdit, onError: (String) -> Unit, onDone: () -> Unit) {
        val trip = _detail.value.valueOrNull?.trip ?: return
        viewModelScope.launch {
            runCatching { store.edit(trip, edit) }
                .onSuccess {
                    updateTrip { latest -> edit.applyTo(latest) }
                    NextTripWidget.refresh(application)
                    onDone()
                    if (hasArrived(trip)) loadAfterRide()
                }
                .onFailure { onError(it.describe()) }
        }
    }

    private suspend fun loadAfterRide() {
        val repository = container.repository
        _summary.value = runCatching { repository.tripSummary(tripId) }.getOrNull() ?: _summary.value
        _afterRide.value = runCatching {
            coroutineScope {
                val compensation = async { repository.compensation(tripId) }
                val claim = async { repository.claim(tripId) }
                compensation.await()?.let { AfterRide(it, claim.await()) }
            }
        }.getOrElse { _afterRide.value }
    }

    private fun afterRideAction(onError: (String) -> Unit, block: suspend () -> Unit) {
        _afterRide.value = _afterRide.value?.copy(busy = true)
        viewModelScope.launch {
            runCatching { block() }.onFailure { onError(it.describe()) }
            loadAfterRide()
        }
    }

    fun setClaimStatus(status: String, onError: (String) -> Unit) {
        val current = _afterRide.value ?: return
        if ((current.claim?.status ?: "open") == status) return
        afterRideAction(onError) {
            container.repository.setClaimStatus(tripId, status, current.claim?.amountCents ?: current.compensation.amountCents, current.claim)
        }
    }

    fun setPrice(cents: Int, onError: (String) -> Unit) = afterRideAction(onError) {
        container.repository.setTripPrice(tripId, cents)
        updateTrip { it.copy(priceCents = cents) }
    }

    fun setForceMajeure(value: Boolean, onError: (String) -> Unit) = afterRideAction(onError) {
        container.repository.setForceMajeure(tripId, value)
        updateTrip { it.copy(forceMajeure = value) }
    }

    /** Records (or with nulls clears) the missed ride and what was taken instead. */
    fun recordDisruption(missedIdx: Int?, legs: List<Leg>?, onError: (String) -> Unit, onDone: () -> Unit = {}) = afterRideAction(onError) {
        container.repository.recordDisruption(tripId, missedIdx, legs)
        updateTrip { it.copy(missedLegIdx = missedIdx, replacementLegs = legs?.takeIf { l -> l.isNotEmpty() }) }
        _replacements.value = null
        onDone()
    }

    /** Connections from the missed ride's stop at its planned time. */
    fun searchReplacements(missedIdx: Int): Job = viewModelScope.launch {
        val trip = _detail.value.valueOrNull?.trip ?: return@launch
        val missed = trip.legs.getOrNull(missedIdx) ?: return@launch
        _replacements.value = ReplacementSearch(missedIdx)
        _replacements.value = try {
            ReplacementSearch(missedIdx, loading = false, options = container.repository.connectionsAfter(trip, missed).alternatives.map { Journey(it.provider, it.refreshToken, it.legs) })
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            ReplacementSearch(missedIdx, loading = false, error = e.describe())
        }
    }

    fun clearReplacementSearch() {
        _replacements.value = null
    }

    private fun updateTrip(change: (Trip) -> Trip) {
        val latest = _detail.value.valueOrNull ?: return
        _detail.value = Loadable.Ready(latest.copy(trip = change(latest.trip)))
    }

    /** Live values from the provider; the screen keeps showing what it has meanwhile. */
    fun refresh(): Job = viewModelScope.launch { refreshNow() }

    private suspend fun refreshNow() {
        val current = _detail.value.valueOrNull ?: return
        try {
            // The store hands the result to the collector in init as well.
            val fresh = store.refresh(current.trip)
            _detail.value = Loadable.Ready(TripDetail(fresh))
            NextTripWidget.refresh(application)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val latest = _detail.value.valueOrNull ?: return
            _detail.value = Loadable.Ready(latest.copy(refreshError = e.describe()))
        }
    }

    /**
     * While the screen is visible and the trip is today, refresh every
     * minute (the Edge Function's cache keeps a refresh for as long), at once
     * when what is shown is older; stops when the screen goes away. While the
     * live companion follows this trip it refreshes for the screen.
     */
    fun setVisible(visible: Boolean) {
        auto?.cancel()
        probe?.cancel()
        if (!visible) return
        // The train's Wi-Fi, every 15 s while the trip is live: cheap, and nothing at all off a
        // train's network. While the live companion runs it asks the portal itself, at the same
        // pace, and the screen reads its answer: one asker, so a busy train network is asked half as often.
        probe = viewModelScope.launch {
            while (isActive) {
                val trip = _detail.value.valueOrNull?.trip
                val companion = io.github.numynox.nexus.abeona.live.LiveCompanion.running.value != null
                if (trip != null && !companion && isLiveDay(trip, Instant.now())) {
                    LiveSignals.setOnboard(runCatching { container.onboard.status() }.getOrNull())
                }
                delay(PROBE_EVERY)
            }
        }
        auto = viewModelScope.launch {
            while (isActive) {
                val trip = _detail.value.valueOrNull?.trip
                val age = trip?.refreshedAt.toInstantOrNull()?.let { Duration.between(it, Instant.now()).toMillis() } ?: Long.MAX_VALUE
                val followed = io.github.numynox.nexus.abeona.live.LiveCompanion.running.value == tripId
                if (trip != null && isToday(trip) && !isOver(trip) && trip.finalizedAt == null && !followed && age >= REFRESH_EVERY - 5_000) {
                    refreshNow()
                }
                delay(TICK_EVERY)
            }
        }
    }

    /** The travel day of [trip] now, with this phone's settings and signals; null outside its live window. */
    /** The travel day on the legs as travelled: a connection taken from the alternatives replaces the plan's. */
    private suspend fun dayOf(trip: Trip, now: Instant = Instant.now()): TravelDay? {
        val followed = trip.followed
        if (!isLiveDay(followed, now)) return null
        return travelDay(followed.legs, now, container.preferences.current().stationMinutes, LiveSignals.forTrip(followed, now))
    }

    /** By itself only when a change is at risk, missed, or a train cancelled — and once per refresh. */
    private suspend fun searchIfNeeded(trip: Trip) {
        val day = dayOf(trip) ?: return
        if (alternativesReason(trip.followed.legs, day) == null || trip.refreshedAt == searchedFor) return
        searchedFor = trip.refreshedAt
        findAlternatives()
    }

    /** Connections from where the traveller is to the destination, marked against the ticket. */
    fun findAlternatives(): Job = viewModelScope.launch {
        val trip = _detail.value.valueOrNull?.trip ?: return@launch
        val now = Instant.now()
        val day = dayOf(trip, now) ?: return@launch
        val followed = trip.followed
        val origin = alternativesOrigin(followed.legs, day, now) ?: return@launch
        // The position saw a short change missed: DB's binding is lifted, the server marks accordingly.
        val missedShort = missedShortConnection(followed.legs, day)
        searching?.cancel()
        _alternatives.value = AlternativesState(origin, loading = true, result = _alternatives.value?.result)
        searching = launch {
            _alternatives.value = try {
                AlternativesState(origin, loading = false, result = container.repository.alternatives(followed, origin, missedShort))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AlternativesState(origin, loading = false, result = _alternatives.value?.result, error = e.describe())
            }
        }
    }

    /**
     * Follows [alternative] from now on: stored as the trip's replacement
     * (missed_leg_idx, replacement_legs), which the dashboard, the companion
     * and the compensation all read. A connection the ticket may not cover is
     * only taken after the traveller confirmed it on the screen.
     */
    fun takeConnection(alternative: Alternative, onError: (String) -> Unit, onDone: () -> Unit) {
        val trip = _detail.value.valueOrNull?.trip ?: return
        viewModelScope.launch {
            val day = dayOf(trip) ?: return@launch onError("This trip is not under way.")
            val taken = takeConnection(trip.legs, trip.missedLegIdx, trip.replacementLegs, day, alternative.legs)
                ?: return@launch onError("There is no ride left to replace.")
            runCatching { container.repository.recordDisruption(tripId, taken.missedIdx, taken.replacement) }
                .onSuccess {
                    updateTrip { it.copy(missedLegIdx = taken.missedIdx, replacementLegs = taken.replacement) }
                    _detail.value.valueOrNull?.trip?.let { store.publish(it) }
                    _alternatives.value = null
                    NextTripWidget.refresh(application)
                    onDone()
                }
                .onFailure { onError(it.describe()) }
        }
    }

    /**
     * Before the travel day, a ride no longer in the timetable: connections
     * from where it would have left, from the arrival of the ride before it
     * (else its own departure), to the destination.
     */
    fun findDroppedAlternatives(): Job = viewModelScope.launch {
        val trip = _detail.value.valueOrNull?.trip ?: return@launch
        val idx = trip.legs.indexOfFirst { !it.isWalk && it.dropped }.takeIf { it >= 0 } ?: return@launch
        val dropped = trip.legs[idx]
        val before = trip.legs.take(idx).lastOrNull { !it.isWalk }
        val time = before?.to?.plannedAt ?: dropped.from.plannedAt ?: return@launch
        val origin = AlternativesOrigin(dropped.from.id, dropped.from.name, dropped.from.lat, dropped.from.lon, time)
        searching?.cancel()
        _alternatives.value = AlternativesState(origin, loading = true)
        searching = launch {
            _alternatives.value = try {
                AlternativesState(origin, loading = false, result = container.repository.alternatives(trip, origin))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AlternativesState(origin, loading = false, error = e.describe())
            }
        }
    }

    /** [alternative] instead of the dropped ride and everything after it, followed from then on. */
    fun takeInstead(alternative: Alternative, onError: (String) -> Unit, onDone: () -> Unit) {
        val trip = _detail.value.valueOrNull?.trip ?: return
        val idx = trip.legs.indexOfFirst { !it.isWalk && it.dropped }.takeIf { it >= 0 } ?: return
        viewModelScope.launch {
            runCatching { container.repository.recordDisruption(tripId, idx, alternative.legs) }
                .onSuccess {
                    updateTrip { it.copy(missedLegIdx = idx, replacementLegs = alternative.legs) }
                    _detail.value.valueOrNull?.trip?.let { store.publish(it) }
                    _alternatives.value = null
                    NextTripWidget.refresh(application)
                    onDone()
                }
                .onFailure { onError(it.describe()) }
        }
    }

    /** Back to the plan: forgets the connection taken instead. */
    fun followPlan(onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { container.repository.recordDisruption(tripId, null, null) }
                .onSuccess {
                    updateTrip { it.copy(missedLegIdx = null, replacementLegs = null) }
                    _detail.value.valueOrNull?.trip?.let { store.publish(it) }
                }
                .onFailure { onError(it.describe()) }
        }
    }

    fun delete(onError: (String) -> Unit, onDone: () -> Unit) {
        val trip = _detail.value.valueOrNull?.trip ?: return
        viewModelScope.launch {
            runCatching { store.delete(trip) }
                .onSuccess {
                    NextTripWidget.refresh(application)
                    onDone()
                }
                .onFailure { onError(it.describe()) }
        }
    }

    /** Reads the picked document and puts it in the wallet: Storage, the trip row, and this phone. */
    fun attachTicket(uri: Uri, onError: (String) -> Unit, onDone: () -> Unit) {
        val trip = _detail.value.valueOrNull?.trip ?: return
        viewModelScope.launch {
            runCatching {
                val file = PickedFile.read(application, uri, "ticket.pdf")
                store.attachTicket(trip, file.name, file.mimeType, file.bytes)
            }.onSuccess { updated ->
                val latest = _detail.value.valueOrNull ?: return@onSuccess
                _detail.value = Loadable.Ready(latest.copy(trip = updated))
                onDone()
            }.onFailure { onError(it.describe()) }
        }
    }

    private fun hasArrived(trip: Trip) = trip.expectedArrival.isBefore(Instant.now())

    private fun isOver(trip: Trip) = trip.expectedArrival.plus(Duration.ofHours(1)).isBefore(Instant.now())

    private fun isToday(trip: Trip): Boolean {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        return trip.departureAt.atZone(zone).toLocalDate() <= today && trip.arrivalAt.atZone(zone).toLocalDate() >= today
    }

    private companion object {
        const val REFRESH_EVERY = 60_000L
        const val TICK_EVERY = 15_000L
        const val PROBE_EVERY = 15_000L
    }
}
