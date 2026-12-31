package io.github.numynox.nexus.noctua.ui

import io.github.numynox.nexus.noctua.ui.feed.owl.Bats
import io.github.numynox.nexus.noctua.ui.feed.owl.Bursts
import io.github.numynox.nexus.noctua.ui.feed.owl.CloudsFair
import io.github.numynox.nexus.noctua.ui.feed.owl.CloudsWet
import io.github.numynox.nexus.noctua.ui.feed.owl.LeafSlots
import io.github.numynox.nexus.noctua.ui.feed.owl.Marked
import io.github.numynox.nexus.noctua.ui.feed.owl.Mulberry32
import io.github.numynox.nexus.noctua.ui.feed.owl.Visitor
import io.github.numynox.nexus.noctua.ui.feed.owl.Weather
import io.github.numynox.nexus.noctua.ui.feed.owl.batY
import io.github.numynox.nexus.noctua.ui.feed.owl.branchY
import io.github.numynox.nexus.noctua.ui.feed.owl.easterSunday
import io.github.numynox.nexus.noctua.ui.feed.owl.ladybirdPlace
import io.github.numynox.nexus.noctua.ui.feed.owl.leafColor
import io.github.numynox.nexus.noctua.ui.feed.owl.leafGrowth
import io.github.numynox.nexus.noctua.ui.feed.owl.spiderAt
import io.github.numynox.nexus.noctua.ui.feed.owl.leafOut
import io.github.numynox.nexus.noctua.ui.feed.owl.markedDay
import io.github.numynox.nexus.noctua.ui.feed.owl.owlDate
import io.github.numynox.nexus.noctua.ui.feed.owl.owlDay
import io.github.numynox.nexus.noctua.ui.feed.owl.season
import io.github.numynox.nexus.noctua.ui.feed.owl.slotX
import io.github.numynox.nexus.noctua.ui.feed.owl.slotY
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The web's owlYear.test.ts: the same numbers, so both clients roll the same day. */
class OwlYearTest {
    @Test
    fun mulberry32MatchesTheWeb() {
        val random = Mulberry32(20261129)
        assertEquals(
            listOf("0.5282446686", "0.8922686258", "0.7637745398"),
            List(3) { "%.10f".format(Locale.ROOT, random.next()) },
        )
    }

    private class Roll(
        val date: String, val weather: Weather, val day: Visitor?, val night: Visitor?,
        val snowLies: Boolean, val frost: Boolean, val marked: Marked?, val leaves: String,
    )

    // The same table as owlYear.test.ts's ROLLS.
    private val rolls = listOf(
        Roll("2026-11-29", Weather.Cloudy, null, null, false, false, null, "0.0492"),
        Roll("2026-11-30", Weather.Cloudy, Visitor.Robin, Visitor.Bat, false, false, null, "0.0328"),
        Roll("2026-12-01", Weather.Cloudy, Visitor.Squirrel, null, false, false, null, "0.0164"),
        Roll("2027-01-14", Weather.Cloudy, Visitor.BlueTit, null, true, false, null, "0.0000"),
        Roll("2027-04-26", Weather.Fog, Visitor.BlueTit, null, false, false, null, "0.6200"),
        Roll("2027-06-24", Weather.Clear, null, Visitor.Moth, false, false, null, "1.0000"),
        Roll("2027-07-19", Weather.Clear, null, null, false, false, null, "1.0000"),
        Roll("2027-09-21", Weather.Fog, Visitor.Web, null, false, false, null, "1.0000"),
        Roll("2027-10-14", Weather.Rain, Visitor.Snail, null, false, false, null, "0.8033"),
        Roll("2027-12-24", Weather.Fog, null, null, false, true, Marked.Christmas, "0.0000"),
        Roll("2028-02-29", Weather.Fog, null, Visitor.Web, true, false, null, "0.0000"),
        Roll("2030-08-12", Weather.Clear, null, null, false, false, Marked.Perseids, "1.0000"),
    )

    @Test
    fun theRollsBothClientsAgreeOn() {
        for (r in rolls) {
            val o = owlDay(LocalDate.parse(r.date))
            assertEquals(r.date, listOf(r.weather, r.day, r.night, r.snowLies, r.frost, r.marked, r.leaves),
                listOf(o.weather, o.dayVisitor, o.nightVisitor, o.snowLies, o.frost, o.marked, "%.4f".format(Locale.ROOT, o.leaves)))
        }
    }

    private fun everyDay(from: Int, until: Int) = generateSequence(LocalDate.of(from, 1, 1)) { it.plusDays(1) }.takeWhile { it.year < until }

    @Test
    fun rainIsTheExceptionNotTheRule() {
        val november = (2027 until 2047).flatMap { y -> (1..30).map { LocalDate.of(y, 11, it) } }
        val rain = november.count { owlDay(it).weather == Weather.Rain }
        // Even November, the wettest month, rains on fewer than one day in six.
        assertTrue("$rain of ${november.size}", rain.toFloat() / november.size < 1f / 6f)
    }

    @Test
    fun theWeatherFollowsTheSeasons() {
        val days = everyDay(2027, 2037).map { owlDay(it) }.toList()
        assertTrue(days.none { it.date.monthValue in 5..10 && it.weather == Weather.Snow })
        assertTrue(days.none { (it.date.monthValue >= 11 || it.date.monthValue <= 3) && it.weather == Weather.Storm })
        assertTrue(days.count { it.weather == Weather.Snow } > 100)
    }

    @Test
    fun visitorsFitTheSeasonAndAMarkedDayReplacesThem() {
        for (o in everyDay(2027, 2031).map { owlDay(it) }) {
            val m = o.date.monthValue
            val winter = m == 12 || m <= 2
            if (o.nightVisitor == Visitor.Fireflies) assertTrue(m == 6 || m == 7)
            if (o.dayVisitor == Visitor.Snail || o.nightVisitor == Visitor.Snail) assertTrue(o.weather == Weather.Rain && !winter)
            if (o.nightVisitor == Visitor.Bat) assertTrue("bats hibernate in deep winter", !winter)
            if (o.dayVisitor == Visitor.Butterfly) assertTrue(m in 2..10)
            if (o.nightVisitor == Visitor.Moth) assertTrue(o.weather !in setOf(Weather.Rain, Weather.Storm, Weather.Fog, Weather.Snow))
            assertTrue(o.dayVisitor !in setOf(Visitor.Fireflies, Visitor.Moth, Visitor.Bat))
            if (o.marked != null) assertNull(o.nightVisitor)
            if (o.marked == Marked.Christmas) assertNull(o.dayVisitor)
        }
    }

    @Test
    fun winterNightsGetVisitorsToo() {
        val nights = generateSequence(LocalDate.of(2027, 1, 1)) { it.plusDays(1) }.takeWhile { it.year < 2037 }
            .filter { (it.monthValue == 12 || it.monthValue <= 2) && it.dayOfMonth <= 28 }.toList()
        val visited = nights.count { owlDay(it).nightVisitor != null }
        assertTrue("$visited of ${nights.size}", visited.toFloat() / nights.size > 0.2f)
    }

    @Test
    fun theSkyClearsOnTheNightsWithSomethingToWatch() {
        val wet = setOf(Weather.Rain, Weather.Storm, Weather.Fog)
        for (y in 2020 until 2060) {
            assertTrue(owlDay(LocalDate.of(y, 12, 31)).weather !in wet)
            for (d in 11..13) assertTrue(owlDay(LocalDate.of(y, 8, d)).weather !in wet)
        }
    }

    @Test
    fun easterAndTheOtherMarkedDays() {
        assertEquals(LocalDate.of(2026, 4, 5), easterSunday(2026))
        assertEquals(LocalDate.of(2027, 3, 28), easterSunday(2027))
        assertEquals(LocalDate.of(2030, 4, 21), easterSunday(2030))
        assertEquals(Marked.Easter, markedDay(LocalDate.of(2027, 3, 26)))
        assertEquals(Marked.Easter, markedDay(LocalDate.of(2027, 3, 29)))
        assertNull(markedDay(LocalDate.of(2027, 3, 30)))
        assertEquals(Marked.Nikolaus, markedDay(LocalDate.of(2026, 12, 6)))
        assertEquals(Marked.Christmas, markedDay(LocalDate.of(2026, 12, 24)))
        assertEquals(Marked.NewYear, markedDay(LocalDate.of(2026, 12, 31)))
        assertEquals(Marked.Halloween, markedDay(LocalDate.of(2026, 10, 31)))
        assertEquals(Marked.Perseids, markedDay(LocalDate.of(2026, 8, 13)))
        assertNull(markedDay(LocalDate.of(2026, 11, 11)))
    }

    @Test
    fun theOwlsDayRunsFromSunriseToSunrise() {
        assertEquals(LocalDate.of(2026, 12, 20), owlDate(Instant.parse("2026-12-21T06:00:00Z")))
        assertEquals(LocalDate.of(2026, 12, 21), owlDate(Instant.parse("2026-12-21T09:00:00Z")))
        assertEquals(LocalDate.of(2026, 12, 31), owlDate(Instant.parse("2026-12-31T23:30:00Z")))
    }

    @Test
    fun theBranchThroughTheYear() {
        assertEquals(0f, season(20).fullness)
        assertTrue(season(20).cold)
        assertTrue(season(70).buds > 0f && season(90).blossom > 0f)
        assertEquals(1f, season(200).fullness)
        assertTrue(season(270).acorns)
        assertTrue(season(333).fullness in 0f..0.1f)
        assertEquals(0x5B8A3F, leafColor(200f, false))
        assertEquals(0xE0A22D, leafColor(290f, false))
        assertEquals(0x86A753, leafColor(100f, true))
    }

    /** The panel may show no more than the scene itself (SceneFrame.above is 0 on most phones), so nothing in the sky may reach past it. */
    @Test
    fun nothingInTheSkyIsCutOff() {
        for ((x, y, s) in CloudsFair + CloudsWet) {
            // The cloud reaches 43 left, 42 right and 25 up of its middle, and drifts by -22 to 14.
            assertTrue("cloud at $x, $y: top", y - 25f * s > 5f)
            assertTrue("cloud at $x, $y: sides", x - 43f * s - 22f > 0f && x + 42f * s + 14f < 360f)
        }
        for ((x, y, _) in Bursts) assertTrue("burst at $x, $y", y - 26f > 5f && x - 26f > 0f && x + 26f < 360f)
        for ((y, scale, _) in Bats) for (p in 0..100) assertTrue("bat at $y", batY(p / 100f, y) - 5f * scale > 5f)
    }

    /** From its first days in March to the last in October, the ladybird walks on its leaf or on the bark, never in the air. */
    @Test
    fun theLadybirdAlwaysHasSomethingToWalkOn() {
        val leaf = LeafSlots[2]
        for (doy in 60..304) {
            val day = owlDay(LocalDate.ofYearDay(2027, doy))
            val at = ladybirdPlace(day)
            if (at.x < 180f) {
                assertEquals(branchY(at.x, 0f), at.y)
            } else {
                assertTrue("no leaf on day $doy", leafOut(leaf, day, Visitor.Ladybird))
                // Its head, 2 on in its walk and 7 before its middle, is still on the blade.
                val along = hypot(at.x - slotX(leaf), at.y - slotY(leaf, 0f)) + 9f
                assertTrue("off its leaf on day $doy", along < 20f * leaf.size * 1.35f * leafGrowth(leaf, doy))
            }
        }
    }

    @Test
    fun theSpiderNeverJumpsAndComesAfterEveryTap() {
        val frame = 1f / 60f
        fun calm(until: Float, step: (Float) -> Float) {
            for (i in 0 until (until / frame).toInt()) assertTrue("jump at ${i * frame}", abs(step((i + 1) * frame) - step(i * frame)) < 0.03f)
        }
        calm(90f) { spiderAt(it).out }
        // Tapped at any point of its rounds, and again while it is still about.
        for (i in 0 until 80) {
            val from = spiderAt(i * 0.5f)
            assertEquals(from, spiderAt(0f, 0f, from))
            calm(50f) { spiderAt(0f, it, from).out }
            assertEquals(1f, spiderAt(0f, 2f, from).out)
            assertEquals(0f, spiderAt(0f, 7f, from).out)
        }
    }
}
