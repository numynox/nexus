package io.github.numynox.nexus.abeona.domain

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Where the map's names go, mirrored from the web's
// app/abeona/src/lib/maplabels.ts. Change both together; the cases both test
// suites run are in app/abeona/src/lib/maplabels.fixtures.json
// (MapLabelsFixturesTest, decisions/2026-12-04-abeona-map-labels-clear-of-the-route.md).
//
// Each name tries eight places around its stop, and the same a step further
// out, the most important name first; a place past the map's edge is pushed
// back in. A place costs what it covers: route drawn under it, a dot, a name
// already placed, the traveller, its own stop. Above the stop and close to it
// wins when all else is equal. A name that can only be had over another name
// is left out, unless it must be shown (the next stop, where to get off). A
// name already written is not written again.

/** A point on the screen, in px down from the map's top left. */
data class ScreenPoint(val x: Float, val y: Float)

/** A round thing names keep off: a stop's dot, the traveller, the train. */
data class ScreenDot(val x: Float, val y: Float, val radius: Float)

data class LabelInput(
    /** The stop's index in the scene, handed back with its place. */
    val id: Int,
    /** The stop, projected. */
    val x: Float,
    val y: Float,
    /** The name's measured size. */
    val width: Float,
    val height: Float,
    /** Between the stop and the name's nearest edge. */
    val gap: Float,
    /** Lower goes first, and wins a place both want. */
    val rank: Int,
    /** Shown even over another name, when nothing better is free. */
    val required: Boolean,
    /** What it says: a name already on the map is not written twice. */
    val text: String,
)

data class LabelSpace(
    val width: Float,
    val height: Float,
    /** Names keep this far from the map's edges. */
    val inset: Float,
    /** The route as drawn, projected: names keep off it. */
    val lines: List<List<ScreenPoint>>,
    /** The stops' dots. */
    val dots: List<ScreenDot>,
    /** What a name must not hide: the traveller and the train. */
    val marks: List<ScreenDot>,
)

data class LabelPlace(val id: Int, val left: Int, val top: Int)

/**
 * A stop's name as the map writes it, short enough to sit beside the stop:
 * "Rovereto, Stazione di Rovereto" is "Rovereto", "Innsbruck Hauptbahnhof"
 * "Innsbruck Hbf", "Kufstein Bahnhof" "Kufstein", "München Hbf Gl.5-10"
 * "München Hbf", "BRESCIA" "Brescia". The stop's sheet keeps the whole name.
 */
fun mapName(name: String): String {
    var n = name.trim().replace(Regex("""\s+Gl\.\s*[\d\s,-]+$""", RegexOption.IGNORE_CASE), "")
    val comma = n.indexOf(", ")
    if (comma > 0 && n.substring(comma + 2).lowercase().contains(n.substring(0, comma).lowercase())) n = n.substring(0, comma)
    n = n.replace(Regex("""\s+Hauptbahnhof$""", RegexOption.IGNORE_CASE), " Hbf").replace(Regex("""\s+Bahnhof$""", RegexOption.IGNORE_CASE), "")
    // Some timetables shout: "VERONA PORTA NUOVA" is "Verona Porta Nuova".
    if (n == n.uppercase() && n != n.lowercase() && n.length > 4) {
        n = Regex("""(^|[\s(/-])(\p{L})""").replace(n.lowercase()) { it.groupValues[1] + it.groupValues[2].uppercase() }
    }
    return n.ifEmpty { name }
}

/**
 * Which name goes first: the next stop, then where to get off or board, the
 * destination, the changes, the start, the stops passed by.
 */
fun labelRank(stop: MapStop): Int = when {
    stop.highlight == StopHighlight.Next -> 0
    stop.highlight != null -> 1
    stop.role == StopRole.End -> 2
    stop.role == StopRole.Change -> 3
    stop.role == StopRole.Start -> 4
    else -> 5
}

private data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** The eight places around a stop, in order of preference when they cost the same: above, below, the sides, the corners. */
private val PLACES = listOf(0 to -1, 0 to 1, 1 to 0, -1 to 0, 1 to -1, -1 to -1, 1 to 1, -1 to 1)

/** How much further out the outer ring of places is, in px. */
private const val FURTHER = 16f

private const val COST_LINE = 4.0
private const val COST_DOT = 300.0
private const val COST_MARK = 2000.0
private const val COST_LABEL = 5000.0
private const val COST_EDGE = 3000.0
private const val COST_PLACE = 1.0

/** How much of the segment a–b lies inside [box] (Liang–Barsky), in px. */
private fun clipped(a: ScreenPoint, b: ScreenPoint, box: Box): Double {
    val dx = (b.x - a.x).toDouble()
    val dy = (b.y - a.y).toDouble()
    var t0 = 0.0
    var t1 = 1.0
    val edges = listOf(-dx to (a.x - box.left).toDouble(), dx to (box.right - a.x).toDouble(), -dy to (a.y - box.top).toDouble(), dy to (box.bottom - a.y).toDouble())
    for ((p, q) in edges) {
        if (p == 0.0) {
            if (q < 0) return 0.0
            continue
        }
        val r = q / p
        if (p < 0) {
            if (r > t1) return 0.0
            if (r > t0) t0 = r
        } else {
            if (r < t0) return 0.0
            if (r < t1) t1 = r
        }
    }
    return (t1 - t0) * hypot(dx, dy)
}

private fun overlap(a: Box, b: Box): Double {
    val w = min(a.right, b.right) - max(a.left, b.left)
    val h = min(a.bottom, b.bottom) - max(a.top, b.top)
    return if (w > 0 && h > 0) w.toDouble() * h else 0.0
}

/** The route's length inside [box]. Segments wholly beside it are skipped first. */
private fun routeIn(lines: List<List<ScreenPoint>>, box: Box): Double {
    var sum = 0.0
    for (line in lines) {
        for (i in 0 until line.size - 1) {
            val a = line[i]
            val b = line[i + 1]
            if (max(a.x, b.x) < box.left || min(a.x, b.x) > box.right) continue
            if (max(a.y, b.y) < box.top || min(a.y, b.y) > box.bottom) continue
            sum += clipped(a, b, box)
        }
    }
    return sum
}

/** [box] pushed in from an edge it crosses, as far as the map has room: a name never leaves the map. */
private fun inside(box: Box, l: LabelInput, space: LabelSpace): Box {
    val dx = min(max(box.left, space.inset), max(space.inset, space.width - space.inset - l.width)) - box.left
    val dy = min(max(box.top, space.inset), max(space.inset, space.height - space.inset - l.height)) - box.top
    return Box(box.left + dx, box.top + dy, box.right + dx, box.bottom + dy)
}

/** A name's box at place [dx], [dy] around its stop. */
private fun boxAt(l: LabelInput, dx: Int, dy: Int, gap: Float): Box {
    val left = if (dx == 0) l.x - l.width / 2 else if (dx > 0) l.x + gap else l.x - gap - l.width
    val top = if (dy == 0) l.y - l.height / 2 else if (dy > 0) l.y + gap else l.y - gap - l.height
    return Box(left, top, left + l.width, top + l.height)
}

/**
 * The names' places, in [labels]' order of rank; a name left out is not
 * returned. A stop out of view gets no name.
 */
fun placeLabels(labels: List<LabelInput>, space: LabelSpace): List<LabelPlace> {
    val placed = mutableListOf<Pair<Int, Box>>()
    val written = mutableSetOf<String>()
    val order = labels.withIndex()
        .filter { (_, l) -> l.x >= 0 && l.x <= space.width && l.y >= 0 && l.y <= space.height }
        .sortedWith(compareBy({ it.value.rank }, { it.index }))
        .map { it.value }
    val frame = Box(space.inset, space.inset, space.width - space.inset, space.height - space.inset)
    for (l in order) {
        if (l.text.lowercase() in written) continue
        var best: Box? = null
        var bestCost = Double.MAX_VALUE
        var bestCovers = false
        // The eight places beside the stop, then the same a step further out, for a stop the traveller stands at.
        val places = listOf(0f, FURTHER).flatMap { extra -> PLACES.map { it to l.gap + extra } }
        val own = ScreenDot(l.x, l.y, max(l.gap - 3f, 1f))
        places.forEachIndexed { k, (place, gap) ->
            val box = inside(boxAt(l, place.first, place.second, gap), l, space)
            // Room around the text, so a line passing just by does not touch it.
            val pad = Box(box.left - 2, box.top - 2, box.right + 2, box.bottom + 2)
            val area = l.width.toDouble() * l.height
            val outside = area - overlap(box, frame)
            val names = placed.sumOf { overlap(pad, it.second) }
            fun hit(d: ScreenDot) = overlap(pad, Box(d.x - d.radius, d.y - d.radius, d.x + d.radius, d.y + d.radius)) > 0
            // The other stops' dots; its own counts as a mark, as pushed in from an edge a name can slide over it.
            val dots = space.dots.count { (it.x != l.x || it.y != l.y) && hit(it) }
            val marks = (space.marks + own).count(::hit)
            val cost = COST_LINE * routeIn(space.lines, pad) +
                COST_DOT * dots +
                COST_MARK * marks +
                COST_LABEL * names / area +
                COST_EDGE * outside / area +
                COST_PLACE * k
            if (cost < bestCost) {
                best = box
                bestCost = cost
                bestCovers = names > 0
            }
        }
        val chosen = best ?: continue
        if (bestCovers && !l.required) continue
        placed += l.id to chosen
        written += l.text.lowercase()
    }
    return placed.map { (id, box) -> LabelPlace(id, box.left.roundToInt(), box.top.roundToInt()) }
}
