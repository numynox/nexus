package io.github.numynox.nexus.abeona.domain

import io.github.numynox.nexus.abeona.data.Leg
import io.github.numynox.nexus.abeona.data.StopTime
import io.github.numynox.nexus.abeona.data.Stopover
import io.github.numynox.nexus.abeona.data.toInstantOrNull
import java.time.Duration
import java.time.Instant
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// What the trip's map shows at a moment of the travel day, mirrored from the
// web's app/abeona/src/lib/tripmap.ts. Change both together; the cases both
// test suites run are in app/abeona/src/lib/tripmap.fixtures.json
// (TripMapFixturesTest, decisions/2026-12-02-abeona-map-on-the-travel-day.md).

/** A point on the map, in the polylines' order. */
data class MapPoint(val lon: Double, val lat: Double)

/** The moment the map draws: off the travel day it is the overview. */
enum class MapMoment { Overview, BeforeLeaving, AtStation, OnBoard, Changing, Arrived }

/** The stretch of the train to catch's run up to the boarding stop (abeona-transit approach.ts). */
@kotlinx.serialization.Serializable
data class ApproachRun(
    val stops: List<Stopover> = emptyList(),
    /** [[lon, lat], …]; null without a route. */
    val polyline: List<List<Double>>? = null,
)

/** Where the traveller is, and what said so. */
enum class MarkerKind { Wifi, Location, Timetable }

data class MapMarkerInput(
    val lat: Double,
    val lon: Double,
    val kind: MarkerKind,
    /** Metres, for a device fix. */
    val accuracy: Double? = null,
    /** When it was read; a timetable estimate is always now. */
    val at: Instant? = null,
)

/** How a line is drawn (tripmap.ts LineKind). */
enum class LineKind { Route, Travelled, Ahead, Later, Walk, Cancelled, Approach }

data class MapLine(val kind: LineKind, val points: List<MapPoint>, val estimated: Boolean)

enum class StopRole { Start, Change, End, Stop }

enum class StopHighlight { Next, Exit, Board }

data class MapStop(
    val name: String,
    val lat: Double,
    val lon: Double,
    val role: StopRole,
    /** Behind the traveller: drawn muted. */
    val passed: Boolean,
    /** Named on the small map too; every stop is named full screen. */
    val named: Boolean,
    val highlight: StopHighlight?,
    /** For the stop's sheet: the time there (arrival, or departure where a ride starts) and the platform. */
    val planned: String?,
    val current: String?,
    val plannedPlatform: String?,
    val platform: String?,
    /** On board: stops from the next one to this one (1 = the next). */
    val stopsAway: Int?,
)

data class MapMarker(
    val lat: Double,
    val lon: Double,
    val kind: MarkerKind,
    val accuracy: Double?,
    /** Degrees clockwise from north, along the line; null when unknown. */
    val heading: Int?,
    /** A reading over two minutes old: drawn faded. */
    val stale: Boolean,
)

data class MapTrain(val lat: Double, val lon: Double, val heading: Int?)

data class MapScene(
    val lines: List<MapLine>,
    val stops: List<MapStop>,
    val marker: MapMarker?,
    /** The train to catch on its way to the boarding stop, by the timetable and the distance along its line. */
    val train: MapTrain?,
    /** What the small map frames at this moment: on board the whole ride. */
    val frame: List<MapPoint>,
    /** What full screen "Now" frames: the small map's frame, but on board close up on here and the next stop. */
    val close: List<MapPoint>,
    /** The ride in focus, for "This ride" full screen; the whole trip when there is none. */
    val ride: List<MapPoint>,
    val whole: List<MapPoint>,
)

/** A marker older than this is drawn faded. */
val STALE_MARKER: Duration = Duration.ofMinutes(2)

/** On board full screen, where to get off is framed with the next stop once it is this close. */
val EXIT_FRAME: Duration = Duration.ofMinutes(30)

/** Within this of getting off, the views stop taking turns: the map stays on "Now" to follow. */
val HOLD_NOW: Duration = Duration.ofMinutes(10)

/**
 * Whether the map's views may take turns (Now, This ride, Whole trip): only on
 * board with the stop to get off at further than [HOLD_NOW] away. Waiting at
 * the station, changing and close to getting off the map stays on "Now".
 * As tripmap.ts viewsTakeTurns.
 */
fun viewsTakeTurns(moment: MapMoment, legs: List<Leg>, legIndex: Int?, now: Instant): Boolean {
    if (moment != MapMoment.OnBoard || legIndex == null) return false
    val to = legs.getOrNull(legIndex)?.to ?: return false
    val exitAt = to.current.toInstantOrNull() ?: to.planned.toInstantOrNull() ?: return true
    return Duration.between(now, exitAt) > HOLD_NOW
}

/** The arrival stop and the next departure stop of a change closer than this are one place. */
private const val SAME_PLACE_METRES = 40.0

/** A leg's line: its route, else straight through its stops. */
fun legPoints(leg: Leg): List<MapPoint> {
    val line = leg.polyline?.filter { it.size >= 2 }?.map { MapPoint(it[0], it[1]) }.orEmpty()
    if (line.size >= 2) return line
    val stops = listOf(leg.from.lat to leg.from.lon) + leg.stopovers.map { it.lat to it.lon } + listOf(leg.to.lat to leg.to.lon)
    return stops.mapNotNull { (lat, lon) -> if (lat != null && lon != null) MapPoint(lon, lat) else null }
}

private fun Leg.estimatedLine(): Boolean = !isWalk && (polyline?.count { it.size >= 2 } ?: 0) < 2

/** Degrees clockwise from north, from a to b. */
fun bearing(a: MapPoint, b: MapPoint): Double {
    val rad = PI / 180
    val y = sin((b.lon - a.lon) * rad) * cos(b.lat * rad)
    val x = cos(a.lat * rad) * sin(b.lat * rad) - sin(a.lat * rad) * cos(b.lat * rad) * cos((b.lon - a.lon) * rad)
    return ((atan2(y, x) / rad) % 360 + 360) % 360
}

/** Where [p] meets [line]: the segment it is nearest to (its first point's index) and the point on it. */
fun project(line: List<MapPoint>, p: MapPoint): Pair<Int, MapPoint>? {
    if (line.size < 2) return null
    val k = cos(p.lat * PI / 180)
    var best: Triple<Int, MapPoint, Double>? = null
    for (i in 0 until line.size - 1) {
        val a = line[i]
        val b = line[i + 1]
        val ax = (a.lon - p.lon) * k
        val ay = a.lat - p.lat
        val dx = (b.lon - a.lon) * k
        val dy = b.lat - a.lat
        val len = dx * dx + dy * dy
        val t = if (len == 0.0) 0.0 else (-(ax * dx + ay * dy) / len).coerceIn(0.0, 1.0)
        val x = ax + t * dx
        val y = ay + t * dy
        val d = x * x + y * y
        if (best == null || d < best.third) best = Triple(i, MapPoint(a.lon + t * (b.lon - a.lon), a.lat + t * (b.lat - a.lat)), d)
    }
    return best?.let { it.first to it.second }
}

private fun headingOn(line: List<MapPoint>, p: MapPoint): Int? {
    val (index, _) = project(line, p) ?: return null
    val a = line[index]
    val b = line[index + 1]
    if (a == b) return null
    return bearing(a, b).roundToInt()
}

private fun round(p: MapPoint) = MapPoint(Math.round(p.lon * 1e6) / 1e6, Math.round(p.lat * 1e6) / 1e6)

/** The approaching train's run as a leg, so its position comes from the same progress as on board. */
private fun ApproachRun.asLeg(): Leg {
    val first = stops.first()
    val last = stops.last()
    return Leg(
        from = StopTime(first.id, first.name, first.lat, first.lon, first.plannedDeparture, first.departure),
        to = StopTime(last.id, last.name, last.lat, last.lon, last.plannedArrival, last.arrival),
        stopovers = stops.subList(1, stops.size - 1),
        polyline = polyline,
    )
}

private fun StopTime.point(): MapPoint? = lat?.let { la -> lon?.let { MapPoint(it, la) } }

fun tripMap(
    legs: List<Leg>,
    moment: MapMoment,
    legIndex: Int?,
    now: Instant,
    marker: MapMarkerInput?,
    approach: ApproachRun? = null,
): MapScene {
    val live = moment != MapMoment.Overview && moment != MapMoment.Arrived
    val rides = legs.indices.filter { !legs[it].isWalk }
    val focus = legIndex?.takeIf { legs.getOrNull(it)?.isWalk == false }
    val focusLeg = focus?.let { legs[it] }
    val onBoard = moment == MapMoment.OnBoard && focusLeg != null
    val progress = if (onBoard) rideProgress(focusLeg!!, now) else null

    // Where the traveller is on the ride in focus: the marker, else the timetable's estimate.
    val here: MapPoint? = marker?.let { MapPoint(it.lon, it.lat) } ?: progress?.estimate?.let { MapPoint(it.lon, it.lat) }

    // ── Lines
    val lines = mutableListOf<MapLine>()
    legs.forEachIndexed { i, leg ->
        val points = legPoints(leg)
        if (points.size < 2) return@forEachIndexed
        val estimated = leg.estimatedLine()
        when {
            leg.isWalk -> lines += MapLine(LineKind.Walk, points, false)
            leg.cancelled -> lines += MapLine(LineKind.Cancelled, points, estimated)
            !live || focus == null -> lines += MapLine(LineKind.Route, points, estimated)
            i < focus -> lines += MapLine(LineKind.Travelled, points, estimated)
            i > focus -> lines += MapLine(LineKind.Later, points, estimated)
            else -> {
                val at = if (onBoard && here != null) project(points, here) else null
                if (at != null) {
                    val cut = round(at.second)
                    val travelled = points.subList(0, at.first + 1) + cut
                    val ahead = listOf(cut) + points.subList(at.first + 1, points.size)
                    if (travelled.size >= 2) lines += MapLine(LineKind.Travelled, travelled, estimated)
                    if (ahead.size >= 2) lines += MapLine(LineKind.Ahead, ahead, estimated)
                } else {
                    lines += MapLine(LineKind.Ahead, points, estimated)
                }
            }
        }
    }

    // The way between two rides that end and start at different stops, where no walk is saved.
    rides.forEachIndexed { k, r ->
        val next = rides.getOrNull(k + 1) ?: return@forEachIndexed
        if (next != r + 1) return@forEachIndexed
        val a = legs[r].to.point() ?: return@forEachIndexed
        val b = legs[next].from.point() ?: return@forEachIndexed
        if (distanceMetres(a.lat, a.lon, b.lat, b.lon) < SAME_PLACE_METRES) return@forEachIndexed
        lines += MapLine(LineKind.Walk, listOf(a, b), false)
    }

    // ── The train on its way to the boarding stop
    var train: MapTrain? = null
    val waiting = moment == MapMoment.BeforeLeaving || moment == MapMoment.AtStation || moment == MapMoment.Changing
    if (waiting && approach != null && approach.stops.size >= 2) {
        val run = approach.asLeg()
        rideProgress(run, now)?.estimate?.let { e ->
            val line = legPoints(run)
            val at = round(MapPoint(e.lon, e.lat))
            train = MapTrain(at.lat, at.lon, headingOn(line, MapPoint(e.lon, e.lat)))
            if (line.size >= 2) lines.add(0, MapLine(LineKind.Approach, line, run.estimatedLine()))
        }
    }

    // ── Stops
    val stops = mutableListOf<MapStop>()
    val seen = mutableMapOf<String, Int>()
    // One dot per place: a change at one stop is the arrival's dot, named and highlighted as either asks.
    fun add(stop: MapStop) {
        val key = "${stop.name}|${"%.4f".format(java.util.Locale.ROOT, stop.lat)}|${"%.4f".format(java.util.Locale.ROOT, stop.lon)}"
        val known = seen[key]
        if (known == null) {
            seen[key] = stops.size
            stops += stop
        } else {
            val k = stops[known]
            stops[known] = k.copy(named = k.named || stop.named, highlight = k.highlight ?: stop.highlight, passed = k.passed && stop.passed)
        }
    }
    fun key(id: String?, name: String) = "${id.orEmpty()}|$name"
    val passedOnRide = progress?.stops?.associate { key(it.id, it.name) to it.passed }.orEmpty()
    val next = progress?.next
    val stopsAway = if (progress != null && next != null) {
        progress.stops.withIndex().filter { it.index >= next }.associate { key(it.value.id, it.value.name) to it.index - next + 1 }
    } else {
        emptyMap()
    }
    val nextStop = if (progress != null && next != null) progress.stops[next] else null
    val lastRide = rides.lastOrNull()
    val previousRide = focus?.let { f -> rides.lastOrNull { it < f } }

    rides.forEachIndexed { k, r ->
        val leg = legs[r]
        val before = live && focus != null && r < focus
        val isFocus = r == focus
        // Where the ride starts: the trip's start, or the boarding stop of a change.
        leg.from.point()?.let { p ->
            val board = live && isFocus && !onBoard
            add(
                MapStop(
                    leg.from.name, p.lat, p.lon, if (k == 0) StopRole.Start else StopRole.Change,
                    passed = before || (isFocus && onBoard),
                    named = !live || board,
                    highlight = if (board) StopHighlight.Board else null,
                    planned = leg.from.planned, current = leg.from.current,
                    plannedPlatform = leg.from.plannedPlatform, platform = leg.from.platform,
                    stopsAway = null,
                ),
            )
        }
        // The stops it passes.
        leg.stopovers.forEach { s ->
            if (s.cancelled || s.lat == null || s.lon == null) return@forEach
            val isNext = onBoard && isFocus && nextStop != null && key(s.id, s.name) == key(nextStop.id, nextStop.name)
            add(
                MapStop(
                    s.name, s.lat, s.lon, StopRole.Stop,
                    passed = before || (isFocus && (passedOnRide[key(s.id, s.name)] ?: false)),
                    named = isNext,
                    highlight = if (isNext) StopHighlight.Next else null,
                    planned = s.plannedArrival ?: s.plannedDeparture, current = s.arrival ?: s.departure,
                    plannedPlatform = null, platform = null,
                    stopsAway = if (isFocus) stopsAway[key(s.id, s.name)] else null,
                ),
            )
        }
        // Where it ends: a change, or the destination.
        leg.to.point()?.let { p ->
            val end = r == lastRide
            val exit = onBoard && isFocus
            val isNext = exit && nextStop != null && key(leg.to.id, leg.to.name) == key(nextStop.id, nextStop.name)
            add(
                MapStop(
                    leg.to.name, p.lat, p.lon, if (end) StopRole.End else StopRole.Change,
                    passed = before,
                    // Named: off the travel day every change and the end; on it the destination, and where to get off.
                    named = !live || end || exit || (moment == MapMoment.Changing && r == previousRide),
                    highlight = if (exit) (if (isNext) StopHighlight.Next else StopHighlight.Exit) else null,
                    planned = leg.to.planned, current = leg.to.current,
                    plannedPlatform = leg.to.plannedPlatform, platform = leg.to.platform,
                    stopsAway = if (exit) stopsAway[key(leg.to.id, leg.to.name)] else null,
                ),
            )
        }
    }

    // ── The traveller
    val shown = marker?.let { m ->
        val line = if (onBoard) legPoints(focusLeg!!) else null
        MapMarker(
            m.lat, m.lon, m.kind, m.accuracy,
            heading = line?.let { headingOn(it, MapPoint(m.lon, m.lat)) },
            stale = m.kind != MarkerKind.Timetable && m.at != null && Duration.between(m.at, now) > STALE_MARKER,
        )
    }

    // ── The camera
    val whole = lines.filter { it.kind != LineKind.Approach }.flatMap { it.points }
    val ride = focusLeg?.let(::legPoints) ?: whole
    val me = listOfNotNull(marker?.takeIf { it.kind != MarkerKind.Timetable }?.let { MapPoint(it.lon, it.lat) })
    val trainAt = listOfNotNull(train?.let { MapPoint(it.lon, it.lat) })
    val frame: List<MapPoint> = when (moment) {
        MapMoment.BeforeLeaving, MapMoment.AtStation -> listOfNotNull(focusLeg?.from?.point()) + trainAt + me
        // The small map shows the whole ride; full screen "Now" follows close up (below).
        MapMoment.OnBoard -> ride
        MapMoment.Changing -> listOfNotNull(previousRide?.let { legs[it].to.point() }, focusLeg?.from?.point()) + trainAt + me
        else -> whole
    }.ifEmpty { whole }.distinct()
    val nextAt = nextStop?.let { s -> s.lat?.let { la -> s.lon?.let { MapPoint(it, la) } } }
    val close = if (moment == MapMoment.OnBoard && here != null && nextAt != null) {
        val exitAt = focusLeg?.to?.let { it.current.toInstantOrNull() ?: it.planned.toInstantOrNull() }
        val exit = if (exitAt != null && Duration.between(now, exitAt) <= EXIT_FRAME) listOfNotNull(focusLeg?.to?.point()) else emptyList()
        (listOf(here, nextAt) + exit).distinct()
    } else {
        frame
    }

    return MapScene(lines, stops, shown, train, frame, close, ride, whole)
}
