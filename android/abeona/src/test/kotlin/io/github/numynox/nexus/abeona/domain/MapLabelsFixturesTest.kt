package io.github.numynox.nexus.abeona.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The map's names against app/abeona/src/lib/maplabels.fixtures.json — the
 * same cases the web's maplabels.test.ts runs, so the two placements cannot
 * drift apart.
 */
class MapLabelsFixturesTest {

    @Serializable
    private data class Label(
        val id: Int, val x: Float, val y: Float, val width: Float, val height: Float,
        val gap: Float, val rank: Int, val required: Boolean, val text: String,
    )

    @Serializable
    private data class Space(
        val width: Float, val height: Float, val inset: Float,
        val lines: List<List<JsonArray>>, val dots: List<JsonArray>, val marks: List<JsonArray>,
    )

    @Serializable
    private data class Place(val id: Int, val left: Int, val top: Int)

    @Serializable
    private data class Case(val name: String, val labels: List<Label>, val space: Space, val expect: List<Place>)

    @Serializable
    private data class Name(val name: String, val expect: String)

    @Serializable
    private data class Fixtures(val cases: List<Case>, val names: List<Name>)

    private val fixtures: Fixtures = Json { ignoreUnknownKeys = true }.decodeFromString(
        Fixtures.serializer(),
        checkNotNull(javaClass.getResource("/maplabels.fixtures.json")) { "maplabels.fixtures.json is not on the test classpath" }.readText(),
    )

    private fun f(e: JsonElement) = e.jsonPrimitive.float
    private fun dot(a: JsonArray) = ScreenDot(f(a[0]), f(a[1]), f(a[2]))

    @Test
    fun placesTheNamesAsTheWebDoes() {
        for (c in fixtures.cases) {
            val space = LabelSpace(
                c.space.width, c.space.height, c.space.inset,
                c.space.lines.map { line -> line.map { ScreenPoint(f(it[0]), f(it[1])) } },
                c.space.dots.map(::dot),
                c.space.marks.map(::dot),
            )
            val labels = c.labels.map { LabelInput(it.id, it.x, it.y, it.width, it.height, it.gap, it.rank, it.required, it.text) }
            assertEquals(c.name, c.expect.map { LabelPlace(it.id, it.left, it.top) }, placeLabels(labels, space))
        }
    }

    @Test
    fun shortensTheNamesAsTheWebDoes() {
        for (n in fixtures.names) assertEquals(n.name, n.expect, mapName(n.name))
    }
}
