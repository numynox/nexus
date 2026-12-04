package io.github.numynox.nexus.abeona.domain

import io.github.numynox.nexus.abeona.data.Leg
import io.github.numynox.nexus.abeona.data.LegMode
import io.github.numynox.nexus.abeona.data.StopTime
import io.github.numynox.nexus.abeona.data.Stopover
import java.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

private val FixtureJson = Json { ignoreUnknownKeys = true }

/**
 * The trip's map against app/abeona/src/lib/tripmap.fixtures.json — the same
 * file the web's tripmap.test.ts runs, copied into the test resources by
 * Gradle. Add cases there, not here.
 */
class TripMapFixturesTest {
    @Serializable
    private data class FixtureLeg(
        val mode: LegMode,
        @SerialName("line_name") val lineName: String? = null,
        val from: StopTime,
        val to: StopTime,
        val stopovers: List<Stopover> = emptyList(),
        val polyline: List<List<Double>>? = null,
    ) {
        fun toLeg() = Leg(mode = mode, lineName = lineName, from = from, to = to, stopovers = stopovers, polyline = polyline)
    }

    @Serializable
    private data class Marker(val lat: Double, val lon: Double, val kind: String, val accuracy: Double? = null, val at: String? = null)

    @Serializable
    private data class ExpectedStop(
        val name: String,
        val role: String,
        val named: Boolean,
        val passed: Boolean,
        val highlight: String?,
        val stopsAway: Int?,
    )

    @Serializable
    private data class ExpectedMarker(val heading: Int?, val stale: Boolean)

    @Serializable
    private data class ExpectedTrain(val lat: Double, val lon: Double, val heading: Int?)

    @Serializable
    private data class Expected(
        val lines: List<List<kotlinx.serialization.json.JsonPrimitive>>,
        val stops: List<ExpectedStop>,
        val marker: ExpectedMarker?,
        val train: ExpectedTrain?,
        val frame: List<List<Double>>,
        val close: List<List<Double>>? = null,
    )

    @Serializable
    private data class Case(
        val name: String,
        val moment: String,
        val legIndex: Int?,
        val now: String,
        val marker: Marker?,
        val approach: Boolean,
        val cancelFirst: Boolean = false,
        val expect: Expected,
    )

    @Serializable
    private data class Fixtures(val legs: List<FixtureLeg>, val approach: ApproachRun, val cases: List<Case>, val turns: List<Turns>)

    @Serializable
    private data class Turns(val name: String, val moment: String, val legIndex: Int?, val now: String, val expect: Boolean)

    @Test
    fun theViewsTakeTurnsOnlyFarFromAChange() = fixtures.turns.forEach { t ->
        val legs = fixtures.legs.map { it.toLeg() }
        assertEquals(t.name, t.expect, viewsTakeTurns(MapMoment.valueOf(camel(t.moment)), legs, t.legIndex, Instant.parse(t.now)))
    }

    private val fixtures: Fixtures = FixtureJson.decodeFromString(
        checkNotNull(javaClass.getResource("/tripmap.fixtures.json")) { "tripmap.fixtures.json is not on the test classpath" }.readText(),
    )

    private fun camel(value: String) = value.split("_").joinToString("") { it.replaceFirstChar(Char::uppercase) }

    @Test
    fun tripMap() = fixtures.cases.forEach { c ->
        val legs = fixtures.legs.map { it.toLeg() }.toMutableList()
        if (c.cancelFirst) legs[0] = legs[0].copy(cancelled = true)
        val scene = tripMap(
            legs,
            MapMoment.valueOf(camel(c.moment)),
            c.legIndex,
            Instant.parse(c.now),
            c.marker?.let { MapMarkerInput(it.lat, it.lon, MarkerKind.valueOf(camel(it.kind)), it.accuracy, it.at?.let(Instant::parse)) },
            if (c.approach) fixtures.approach else null,
        )
        assertEquals(c.name, c.expect.lines.map { camel(it[0].content) to it[1].content.toInt() }, scene.lines.map { it.kind.name to it.points.size })
        assertEquals(
            c.name,
            c.expect.stops.map { it.copy(role = camel(it.role), highlight = it.highlight?.let(::camel)) },
            scene.stops.map { ExpectedStop(it.name, it.role.name, it.named, it.passed, it.highlight?.name, it.stopsAway) },
        )
        assertEquals(c.name, c.expect.marker, scene.marker?.let { ExpectedMarker(it.heading, it.stale) })
        val train = c.expect.train
        if (train == null) {
            assertNull(c.name, scene.train)
        } else {
            assertNotNull(c.name, scene.train)
            assertEquals(c.name, train.lat, scene.train!!.lat, 1e-4)
            assertEquals(c.name, train.lon, scene.train.lon, 1e-4)
            assertEquals(c.name, train.heading, scene.train.heading)
        }
        assertEquals(c.name, c.expect.frame.size, scene.frame.size)
        scene.frame.forEachIndexed { i, p ->
            assertEquals(c.name, c.expect.frame[i][0], p.lon, 1e-4)
            assertEquals(c.name, c.expect.frame[i][1], p.lat, 1e-4)
        }
        val close = c.expect.close ?: c.expect.frame
        assertEquals(c.name, close.size, scene.close.size)
        scene.close.forEachIndexed { i, p ->
            assertEquals(c.name, close[i][0], p.lon, 1e-4)
            assertEquals(c.name, close[i][1], p.lat, 1e-4)
        }
    }
}
