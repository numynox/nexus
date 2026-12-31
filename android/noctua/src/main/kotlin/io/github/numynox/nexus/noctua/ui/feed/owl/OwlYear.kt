package io.github.numynox.nexus.noctua.ui.feed.owl

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/*
 * The owl's year: what the scene at the end of the feed shows besides the
 * owl, the moon and the stars — the season on the branch, the day's weather,
 * a visitor on some days and a few marked days. Worked out from the date
 * alone, without drawing anything, so both clients show the same branch on
 * the same day without asking the server. The web's lib/owlYear.ts mirrors
 * this line for line; OwlYearTest and owlYear.test.ts pin the same rolls.
 *
 * Why: decisions/2026-11-29-the-owls-year.md.
 */

/** mulberry32: small, and the web's exactly, with Int arithmetic. Numbers in [0, 1). */
class Mulberry32(seed: Int) {
    private var state = seed

    fun next(): Double {
        state += 0x6D2B79F5
        var t = (state xor (state ushr 15)) * (1 or state)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL).toDouble() / 4294967296.0
    }
}

enum class Weather { Clear, Cloudy, Rain, Snow, Fog, Wind, Storm }

/**
 * How likely each weather is, by month (January first), in the order of
 * [Weather]. Rain is rarer than real days with a drop of rain: a rainy scene
 * is a whole day of it, and it was too often (2026-12-01).
 */
private val WeatherWeights = listOf(
    listOf(24, 30, 6, 24, 14, 2, 0),
    listOf(24, 30, 8, 18, 12, 8, 0),
    listOf(30, 32, 12, 5, 5, 16, 0),
    listOf(34, 36, 14, 2, 2, 10, 2),
    listOf(44, 32, 12, 0, 2, 4, 6),
    listOf(50, 23, 9, 0, 2, 4, 12),
    listOf(54, 18, 8, 0, 1, 4, 15),
    listOf(52, 21, 8, 0, 3, 4, 12),
    listOf(40, 30, 9, 0, 12, 7, 2),
    listOf(26, 32, 12, 0, 18, 12, 0),
    listOf(16, 41, 14, 3, 18, 8, 0),
    listOf(20, 36, 9, 18, 15, 2, 0),
)

enum class Visitor { Squirrel, Robin, BlueTit, Snail, Ladybird, Butterfly, Fireflies, Moth, Bat, Web }

private enum class When { Day, Night, Both }

private class VisitorRule(
    val visitor: Visitor,
    val whenSeen: When,
    val fits: (month: Int, weather: Weather, dayOfYear: Int) -> Boolean,
    val weight: (month: Int, weather: Weather) -> Int,
)

/** Winter in the owl's year: December to February. */
fun isWinter(month: Int) = month == 12 || month <= 2

/**
 * In this order in both clients: the pick walks the list. Each visitor
 * comes in the months it really is about in Central Europe, most often in its
 * own season (decisions/2026-11-29-the-owls-year.md, 2026-11-30).
 */
private val VisitorRules = listOf(
    // Squirrels don't hibernate: out all year, in snow too, busiest in autumn.
    VisitorRule(Visitor.Squirrel, When.Day, { _, w, _ -> w != Weather.Rain && w != Weather.Storm }, { m, _ -> if (m in 9..11) 5 else if (isWinter(m)) 4 else 3 }),
    // Robins and blue tits stay all year, most noticed in winter (and the tits in spring).
    VisitorRule(Visitor.Robin, When.Day, { _, w, _ -> w != Weather.Storm }, { m, _ -> if (m >= 11 || m <= 2) 4 else 1 }),
    VisitorRule(Visitor.BlueTit, When.Day, { _, w, _ -> w != Weather.Rain && w != Weather.Storm }, { m, _ -> if (m in 3..5 || isWinter(m)) 3 else 1 }),
    // Snails come out whenever it is mild and wet.
    VisitorRule(Visitor.Snail, When.Both, { m, w, _ -> m in 3..11 && w == Weather.Rain }, { _, _ -> 7 }),
    // Ladybirds and brimstones overwinter as adults and are out on the first warm days.
    VisitorRule(Visitor.Ladybird, When.Day, { m, w, _ -> m in 3..10 && (w == Weather.Clear || w == Weather.Cloudy) }, { m, _ -> if (m in 4..8) 2 else 1 }),
    VisitorRule(Visitor.Butterfly, When.Day, { m, w, _ -> m in 2..10 && w == Weather.Clear }, { m, _ -> if (m in 4..9) 3 else 1 }),
    VisitorRule(Visitor.Fireflies, When.Night, { _, w, doy -> doy in 160..198 && (w == Weather.Clear || w == Weather.Cloudy) }, { _, _ -> 10 }),
    // Some moth flies all year: winter moths in November and December, early moths from January.
    VisitorRule(Visitor.Moth, When.Night, { _, w, _ -> w !in setOf(Weather.Rain, Weather.Storm, Weather.Fog, Weather.Snow) }, { m, _ -> if (m in 5..9) 3 else 2 }),
    // Bats hibernate in deep winter but fly on mild nights in November and March.
    VisitorRule(Visitor.Bat, When.Night, { m, w, _ -> m in 3..11 && w in setOf(Weather.Clear, Weather.Cloudy, Weather.Wind) }, { m, _ -> if (m in 4..10) 3 else 2 }),
    // Dewy webs in autumn, frosted ones on clear or foggy winter days.
    VisitorRule(
        Visitor.Web,
        When.Both,
        { m, w, _ -> (m in 9..11 && w in setOf(Weather.Fog, Weather.Clear, Weather.Cloudy)) || (isWinter(m) && (w == Weather.Fog || w == Weather.Clear)) },
        { m, w -> if (isWinter(m)) 3 else if (w == Weather.Fog) 8 else 2 },
    ),
)

/** How often a visitor comes, when one fits: 5 in 10 days, 4 in 10 nights, most midsummer nights for the fireflies. */
private const val DayChance = 0.5
private const val NightChance = 0.4
private const val FireflyChance = 0.8

enum class Marked {
    Christmas, Nikolaus, NewYear, Easter, Perseids, Halloween;

    /** Nothing to show by day: the day's visitor stays. */
    val nightOnly: Boolean get() = this == NewYear || this == Perseids
}

/** Easter Sunday in [year] (the anonymous Gregorian computus). */
fun easterSunday(year: Int): LocalDate {
    val a = year % 19
    val b = year / 100
    val c = year % 100
    val d = b / 4
    val e = b % 4
    val f = (b + 8) / 25
    val g = (b - f + 1) / 3
    val h = (19 * a + b - d - g + 15) % 30
    val i = c / 4
    val k = c % 4
    val l = (32 + 2 * e + 2 * i - h - k) % 7
    val m = (a + 11 * h + 22 * l) / 451
    return LocalDate.of(year, (h + l - 7 * m + 114) / 31, (h + l - 7 * m + 114) % 31 + 1)
}

fun markedDay(date: LocalDate): Marked? {
    val fromEaster = ChronoUnit.DAYS.between(easterSunday(date.year), date)
    val m = date.monthValue
    val d = date.dayOfMonth
    return when {
        fromEaster in -2L..1L -> Marked.Easter // Good Friday to Easter Monday
        m == 12 && d in 24..26 -> Marked.Christmas
        m == 12 && d == 31 -> Marked.NewYear
        m == 12 && d == 6 -> Marked.Nikolaus
        m == 10 && d == 31 -> Marked.Halloween
        m == 8 && d in 11..13 -> Marked.Perseids
        else -> null
    }
}

/** The owl's day for a date: one seeded roll, the same on every device. */
data class OwlDay(
    val date: LocalDate,
    val weather: Weather,
    /** Who comes by while the owl sleeps, and while it watches. */
    val dayVisitor: Visitor?,
    val nightVisitor: Visitor?,
    /** Snow on the branch and the owl's head: it snowed today, or yesterday and it stayed cold and dry. */
    val snowLies: Boolean,
    /** Rime on the branch: a cold, clear or foggy day without snow. */
    val frost: Boolean,
    val marked: Marked?,
    /** How much of the summer's leaves are on the branch, 0 to 1; a windy autumn day takes some early. */
    val leaves: Float,
) {
    val dayOfYear: Int get() = date.dayOfYear
    val season: Season get() = season(dayOfYear)
    fun visitor(night: Boolean): Visitor? = if (night) nightVisitor else dayVisitor
}

private fun <T> pick(entries: List<Pair<T, Int>>, u: Double): T? {
    val total = entries.sumOf { it.second }
    if (total <= 0) return null
    var x = u * total
    for ((item, w) in entries) {
        x -= w
        if (x < 0) return item
    }
    return entries.last().first
}

private fun rollWeather(random: Mulberry32, month: Int): Weather =
    pick(Weather.entries.mapIndexed { i, w -> w to WeatherWeights[month - 1][i] }, random.next())!!

private fun seedOf(date: LocalDate) = date.year * 10_000 + date.monthValue * 100 + date.dayOfMonth

fun owlDay(date: LocalDate): OwlDay {
    val random = Mulberry32(seedOf(date))
    val month = date.monthValue
    val rolled = rollWeather(random, month)
    val doy = date.dayOfYear
    val marked = markedDay(date)
    // A night with something to watch in the sky gets it: rain, storm and fog clear.
    val weather = if (marked?.nightOnly == true && rolled in setOf(Weather.Rain, Weather.Storm, Weather.Fog)) Weather.Clear else rolled
    fun visitorFor(night: Boolean, chance: Double): Visitor? {
        val u1 = random.next()
        val u2 = random.next()
        val fits = VisitorRules.filter {
            (it.whenSeen == When.Both || it.whenSeen == (if (night) When.Night else When.Day)) && it.fits(month, weather, doy)
        }
        val odds = if (fits.any { it.visitor == Visitor.Fireflies }) FireflyChance else chance
        if (u1 >= odds) return null
        return pick(fits.map { it.visitor to it.weight(month, weather) }, u2)
    }
    val dayVisitor = visitorFor(night = false, DayChance)
    val nightVisitor = visitorFor(night = true, NightChance)

    val before = date.minusDays(1)
    val yesterday = rollWeather(Mulberry32(seedOf(before)), before.monthValue)
    val snowLies = rolled == Weather.Snow ||
        (yesterday == Weather.Snow && rolled in setOf(Weather.Clear, Weather.Cloudy, Weather.Fog, Weather.Wind) && (month >= 11 || month <= 3))
    val s = season(doy)
    return OwlDay(
        date = date,
        weather = weather,
        // A marked day replaces the visitor, so the branch never gets crowded.
        dayVisitor = if (marked != null && !marked.nightOnly) null else dayVisitor,
        nightVisitor = if (marked != null) null else nightVisitor,
        snowLies = snowLies,
        frost = s.cold && (weather == Weather.Clear || weather == Weather.Fog) && !snowLies,
        marked = marked,
        leaves = maxOf(0f, s.fullness - if (weather == Weather.Wind && doy > 260) 0.12f else 0f),
    )
}

/**
 * Which date's roll holds at [at]: the owl's day runs from sunrise to
 * sunrise in Frankfurt, so nothing changes while it is awake. Sunrise there
 * is always after 03:00 UTC and Berlin's midnight before it, so the UTC date
 * of the last sunrise is the day, with no time zones to handle.
 */
fun owlDate(at: Instant): LocalDate {
    val date = at.atZone(ZoneOffset.UTC).toLocalDate()
    val sunrise = sunTimes(at)?.first
    return if (sunrise != null && at.isBefore(sunrise)) date.minusDays(1) else date
}

fun owlDayAt(at: Instant): OwlDay = owlDay(owlDate(at))

// ── The season on the branch ───────────────────────────────────────────────

data class Season(
    /** How much of the summer's leaves are out, 0 to 1. */
    val fullness: Float,
    /** How swollen the buds are, 0 to 1, before the leaves. */
    val buds: Float,
    /** How much blossom, 0 to 1. */
    val blossom: Float,
    val acorns: Boolean,
    /** Deep winter: the owl fluffs up. */
    val cold: Boolean,
)

fun season(doy: Int): Season {
    val fullness = when {
        doy < 85 -> 0f
        doy < 135 -> (doy - 85) / 50f
        doy < 275 -> 1f
        doy < 336 -> 1f - (doy - 275) / 61f
        else -> 0f
    }
    return Season(
        fullness = fullness,
        buds = if (doy in 48 until 100) ((doy - 48) / 30f).coerceIn(0f, 1f) else 0f,
        blossom = if (doy in 76 until 122) minOf(((doy - 76) / 10f).coerceIn(0f, 1f), ((122 - doy) / 12f).coerceIn(0f, 1f)) else 0f,
        acorns = doy in 252 until 318,
        cold = doy < 60 || doy >= 335,
    )
}

/** A leaf's colour through the year, by day of the year: lime in spring, deep green, yellow, orange, rust. */
private val LeafStops = listOf(
    80f to 0xB4D66A, 130f to 0x7AA653, 200f to 0x5B8A3F, 250f to 0x5B8A3F, 268f to 0x9FA83B,
    284f to 0xE0B02E, 300f to 0xDF8A2C, 318f to 0xC4562A, 336f to 0x94452C,
)

private fun mixRgb(a: Int, b: Int, t: Float): Int {
    fun mix(shift: Int): Int {
        val ca = (a shr shift) and 0xFF
        val cb = (b shr shift) and 0xFF
        return (ca + (cb - ca) * t).roundHalfUp()
    }
    return (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
}

/** JavaScript's Math.round, so the colours match the web's to the bit. */
private fun Float.roundHalfUp(): Int = kotlin.math.floor(this + 0.5f).toInt()

/** The colour, as 0xRRGGBB, of a leaf whose own clock reads [day] (the day of the year, shifted by the leaf). */
fun leafColor(day: Float, dark: Boolean): Int {
    var color = LeafStops.first().second
    if (day >= LeafStops.last().first) {
        color = LeafStops.last().second
    } else {
        for (i in 1 until LeafStops.size) {
            if (day < LeafStops[i].first) {
                val (d0, c0) = LeafStops[i - 1]
                val (d1, c1) = LeafStops[i]
                color = mixRgb(c0, c1, ((day - d0) / (d1 - d0)).coerceIn(0f, 1f))
                break
            }
        }
    }
    return if (dark) mixRgb(color, 0x1E2A14, 0.18f) else color
}

/**
 * Where a leaf grows: at [x] along the branch on its upper side or ([below])
 * its lower one, or on the twig at [twigDx], [twigDy] from where it joins.
 * Out while the season's fullness is above [order] (low ones bud first and
 * fall last); [jitter] shifts its colour by up to ten days either way, so
 * the branch turns one leaf at a time.
 */
class LeafSlot(
    val x: Float = 0f,
    val below: Boolean = false,
    val twigDx: Float? = null,
    val twigDy: Float = 0f,
    val angle: Float,
    val size: Float,
    val order: Float,
    val jitter: Float,
    val dark: Boolean,
)

/** The first nine are where the summer branch always had its leaves; the rest fill it out. */
val LeafSlots = listOf(
    LeafSlot(x = 324f, angle = -22f, size = 0.9f, order = 0.02f, jitter = -1f, dark = false),
    LeafSlot(x = 92f, angle = -118f, size = 0.9f, order = 0.1f, jitter = 0.4f, dark = false),
    LeafSlot(x = 292f, angle = -58f, size = 0.9f, order = 0.18f, jitter = 0.8f, dark = false),
    LeafSlot(twigDx = -32f, twigDy = 22f, angle = 150f, size = 1f, order = 0.24f, jitter = -0.3f, dark = false),
    LeafSlot(x = 262f, below = true, angle = 112f, size = 0.8f, order = 0.3f, jitter = 0.2f, dark = true),
    LeafSlot(x = 100f, angle = -72f, size = 0.8f, order = 0.36f, jitter = 0.9f, dark = true),
    LeafSlot(twigDx = -11f, twigDy = 12.5f, angle = 58f, size = 0.75f, order = 0.42f, jitter = -0.6f, dark = false),
    LeafSlot(x = 312f, below = true, angle = 64f, size = 0.85f, order = 0.48f, jitter = 0.1f, dark = true),
    LeafSlot(twigDx = -32f, twigDy = 22f, angle = 196f, size = 0.85f, order = 0.54f, jitter = 0.5f, dark = true),
    LeafSlot(x = 20f, angle = -104f, size = 0.85f, order = 0.62f, jitter = -0.8f, dark = false),
    LeafSlot(x = 236f, angle = -112f, size = 0.8f, order = 0.68f, jitter = 0.3f, dark = true),
    LeafSlot(x = 40f, below = true, angle = 118f, size = 0.8f, order = 0.74f, jitter = 0.7f, dark = false),
    LeafSlot(x = -8f, angle = -70f, size = 0.9f, order = 0.8f, jitter = -0.2f, dark = true),
    LeafSlot(x = 250f, angle = -66f, size = 0.85f, order = 0.86f, jitter = -0.5f, dark = false),
    LeafSlot(x = 284f, below = true, angle = 88f, size = 0.75f, order = 0.92f, jitter = 0.6f, dark = true),
)

/**
 * Whether the leaf in [slot] is on the branch while [visitor] is there: out
 * by the season, and not growing through the bird that perches there or the web's fork.
 */
fun leafOut(slot: LeafSlot, day: OwlDay, visitor: Visitor?): Boolean = day.leaves > slot.order && !(slot.below && slot.x > 250f && webShoot(day)) && when (visitor) {
    Visitor.Robin, Visitor.BlueTit -> slot.x != 292f
    else -> true
}

/** Whether the blossom at the branch's tip makes way for [visitor], which perches or passes there. */
fun tipTaken(visitor: Visitor?) = visitor in setOf(Visitor.Robin, Visitor.BlueTit, Visitor.Snail, Visitor.Ladybird)

/** How big a leaf in [slot] is on [doy]: small in early spring, full from June. */
fun leafGrowth(slot: LeafSlot, doy: Int): Float =
    if (doy < 160) ((doy - 85 - slot.order * 30f) / 34f).coerceIn(0.4f, 1f) else 1f

