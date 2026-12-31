package io.github.numynox.nexus.noctua.ui.feed.owl

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * What the owl's year looks like (OwlYear.kt says when): the shapes of the
 * visitors and the marked days as SVG path data in the scene's units, and
 * the seeded positions of the rain, snow and fireflies. The web's
 * lib/owlArt.ts holds the same paths and the same seeds — the strings are
 * identical on purpose, so they can be copied across.
 *
 * A colour is a hex string, or a token starting with "$" for one that
 * follows the theme ([SkyColors]).
 */

/** One shape: SVG path data, filled and/or stroked. */
class ArtShape(
    val d: String,
    val fill: String? = null,
    val stroke: String? = null,
    val width: Float = 1f,
    val opacity: Float = 1f,
) {
    val path: Path by lazy { PathParser().parsePathString(d).toPath() }
}

/** A group of shapes that moves as one: a squirrel's tail, a bird's whole body. */
class ArtPart(val name: String, val shapes: List<ArtShape>)

private fun Float.n(): String = "%.2f".format(java.util.Locale.ROOT, this).trimEnd('0').trimEnd('.')

/** An ellipse as path data, so every shape is a path in both clients. */
fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float = rx): String =
    "M ${(cx - rx).n()} ${cy.n()} A ${rx.n()} ${ry.n()} 0 1 0 ${(cx + rx).n()} ${cy.n()} A ${rx.n()} ${ry.n()} 0 1 0 ${(cx - rx).n()} ${cy.n()} Z"

/** The twig hanging off to the left of the owl joins the branch here. */
const val TwigX = 58f

/** How far the branch at [x] moves for each unit it bends under the owl. */
fun sag(x: Float): Float {
    val t = (x + 220f) / 800f
    return 4f * t * (1f - t)
}

fun topOf(x: Float, bend: Float = 0f) = branchY(x, bend) - branchWidth(x) / 2f
fun underOf(x: Float, bend: Float = 0f) = branchY(x, bend) + branchWidth(x) / 2f

/** The end of the twig, where the bauble hangs. */
fun twigEndX() = TwigX - 32f
fun twigEndY(bend: Float = 0f) = branchY(TwigX, bend) + 22f

/** Where the stalk of a leaf in [slot] meets the wood. */
fun slotX(slot: LeafSlot) = slot.twigDx?.let { TwigX + it } ?: slot.x
fun slotY(slot: LeafSlot, bend: Float): Float {
    if (slot.twigDx != null) return branchY(TwigX, bend) + slot.twigDy
    val half = branchWidth(slot.x) / 2f - 1.5f
    return branchY(slot.x, bend) + if (slot.below) half else -half
}

/** Where visitors perch, and the marked days' things stand. */
const val SquirrelX = 50f
const val BirdX = 300f
const val BootX = 74f
const val PumpkinX = 62f
val AcornXs = listOf(238f, 272f)

/** Where the ladybird walks: its middle, and which way it heads in degrees. */
class LadybirdPlace(val x: Float, val y: Float, val angle: Float)

/** The leaf the ladybird walks on, once it has grown big enough to carry it. */
private val LadybirdLeaf = LeafSlots[2]

/** On the upper leaf right of the owl; in early spring, before that leaf is out, along the bark left of the owl. */
fun ladybirdPlace(day: OwlDay): LadybirdPlace {
    val growth = leafGrowth(LadybirdLeaf, day.dayOfYear)
    if (day.leaves > LadybirdLeaf.order && growth >= 0.75f) {
        val a = LadybirdLeaf.angle * PI.toFloat() / 180f
        return LadybirdPlace(LadybirdLeaf.x + 11.5f * growth * cos(a), slotY(LadybirdLeaf, 0f) + 11.5f * growth * sin(a), LadybirdLeaf.angle)
    }
    return LadybirdPlace(70f, branchY(70f, 0f), -2.4f)
}

/** The snail crawls along the branch right of the owl, a little further each hour of the day, always short of its tip. */
fun snailX(hour: Int) = 240f + hour / 24f * 56f

/** Where the butterfly wanders at [t] seconds, around the left of the owl. */
fun butterflyX(t: Float) = 110f + 70f * sin(2f * PI.toFloat() * t / 14.6f)
fun butterflyY(t: Float) = 240f + 24f * sin(2f * PI.toFloat() * t / 6.2f)
/** Where it settles when tapped: on the owl's head. */
const val ButterflyRestX = 196f
const val ButterflyRestY = 236f

/** A bat crossing the sky, [phase] of the way, from the right to beyond the left edge. */
fun batX(phase: Float) = 420f - 500f * phase
fun batY(phase: Float, y: Float) = y - 60f * sin(PI.toFloat() * phase) + 10f * phase
/** How much of a bat shows, [phase] of the way: on a wide panel it starts and ends in mid-air, so it fades in and out there. */
fun batShown(phase: Float) = (minOf(phase, 1f - phase) / 0.08f).coerceIn(0f, 1f)
/** Where in its crossing a bat is when the scene appears, so it is in sight from the start. */
const val BatStart = 0.45f

/**
 * The one bat of a bat night, and Halloween's three: y, scale, phase offset.
 * Low enough that the arc of their crossing stays below the panel's top.
 */
val Bats = listOf(Triple(84f, 1.3f, 0f), Triple(118f, 1.05f, 0.33f), Triple(136f, 0.9f, 0.69f))

/**
 * The web is strung in a fork: a bare shoot leaves the branch right of the owl
 * and runs under it, so wood holds the threads above and below, and one long
 * thread closes the open side. The shoot is there on every day with a web, by
 * day and by night, and rides the branch with it.
 */
const val WebShoot = "M 234 416 C 247 444 282 462 326 465"
const val WebCentreX = 291f
const val WebCentreY = 438.5f
/** Where the threads end, clockwise: on the branch, on the closing thread, on the shoot. */
val WebAnchors = listOf(
    256f to underOf(256f) - 1f,
    279f to underOf(279f) - 1f,
    302f to underOf(302f) - 1f,
    323f to underOf(323f) - 1f,
    321f to 440f,
    323.4f to 464.8f,
    297.2f to 460.6f,
    271.3f to 451.3f,
    249.8f to 437.1f,
)
/** How far out the rings are, of the way from the middle to where the threads end. */
val WebRings = listOf(0.2f, 0.38f, 0.56f, 0.74f)
/** Whether the web's shoot is on the branch on [day]. */
fun webShoot(day: OwlDay) = day.dayVisitor == Visitor.Web || day.nightVisitor == Visitor.Web

/** The threads, with the middle at [cy]; the rings sag inwards between them. */
fun webPath(cy: Float): Path = Path().apply {
    val cx = WebCentreX
    WebAnchors.forEach { (x, y) -> moveTo(cx, cy); lineTo(x, y) }
    val (from, mid, to) = WebAnchors.subList(3, 6)
    moveTo(from.first, from.second)
    quadraticTo(2 * mid.first - (from.first + to.first) / 2f, 2 * mid.second - (from.second + to.second) / 2f, to.first, to.second)
    for (ring in WebRings) {
        val at = WebAnchors.map { (x, y) -> cx + (x - cx) * ring to cy + (y - cy) * ring }
        moveTo(at[0].first, at[0].second)
        at.indices.forEach { i ->
            val (x, y) = at[(i + 1) % at.size]
            quadraticTo(cx + ((at[i].first + x) / 2f - cx) * 0.84f, cy + ((at[i].second + y) / 2f - cy) * 0.84f, x, y)
        }
    }
}

/** Where blossom opens: x, y, size; the first three on the twig. */
fun blossoms(bend: Float = 0f): List<Triple<Float, Float, Float>> {
    val endY = twigEndY(bend)
    val join = branchY(TwigX, bend)
    return listOf(
        Triple(twigEndX() + 2f, endY + 3f, 1f),
        Triple(twigEndX() - 8f, endY - 5f, 0.85f),
        Triple(TwigX - 10f, join + 14f, 0.8f),
        Triple(316f, topOf(316f, bend) - 6f, 0.95f),
        Triple(302f, topOf(302f, bend) - 5f, 0.8f),
        Triple(86f, topOf(86f, bend) - 6f, 0.9f),
        Triple(268f, branchY(268f, bend) + 8f, 0.8f),
    )
}

/** Five petals around a pink heart, at the origin, [rotation] degrees turned. */
fun flower(rotation: Float): List<ArtShape> {
    val petals = (0 until 5).joinToString(" ") {
        val a = ((it * 72 + rotation) * PI / 180).toFloat()
        ellipse(cos(a) * 3.3f, sin(a) * 3.3f, 3.1f)
    }
    return listOf(
        ArtShape(petals, fill = "\$petal", stroke = "\$petalEdge", width = 0.6f),
        ArtShape(ellipse(0f, 0f, 1.7f), fill = "#eba0b6"),
        ArtShape(ellipse(0f, 0f, 0.7f), fill = "#e7b43a"),
    )
}

/** Christmas: lights in loops under the branch, all along it for a wide panel. */
val LightXs = listOf(-210f, -160f, -110f, -60f, -10f, 40f, 90f, 140f, 190f, 240f, 290f)
val BulbColours = listOf(0xFFFFCF5A, 0xFFFF6B5A, 0xFF7FD1FF, 0xFF9EF08A)

/** Easter: painted eggs on threads under the branch: x, colour, pattern, thread length. */
class EasterEgg(val x: Float, val colour: String, val pattern: String, val thread: Float)
val Eggs = listOf(
    EasterEgg(76f, "#e8693a", "#f5d04a", 10f),
    EasterEgg(108f, "#5fb3e0", "#fbfbf6", 16f),
    EasterEgg(252f, "#9ad06a", "#e8693a", 9f),
    EasterEgg(290f, "#d77ad0", "#fbfbf6", 15f),
    EasterEgg(316f, "#f5d04a", "#5fb3e0", 8f),
)
/** An egg on its thread from the origin. */
fun egg(e: EasterEgg): List<ArtShape> {
    val y = e.thread + 6f
    return listOf(
        ArtShape("M 0 0 L 0 ${e.thread.n()}", stroke = "\$text", width = 0.7f),
        ArtShape(ellipse(0f, y, 4.6f, 6f), fill = e.colour),
        ArtShape("M -3.6 ${(y - 0.5f).n()} l 1.8 -1.8 l 1.8 1.8 l 1.8 -1.8 l 1.8 1.8", stroke = e.pattern, width = 1.2f),
        ArtShape("${ellipse(-1.6f, y + 3f, 0.9f)} ${ellipse(1.8f, y + 2.6f, 0.9f)}", fill = e.pattern),
    )
}

/** New Year's Eve: bursts far off in the sky: x, y, colour. */
val Bursts = listOf(Triple(70f, 44f, 0xFFFFCF5A), Triple(196f, 36f, 0xFFFF7A8A), Triple(128f, 112f, 0xFF8FD3FF), Triple(322f, 152f, 0xFFB6F08A))

/** Clouds as x, y, scale: a few on a cloudy day, more when it rains or snows. All of each stays inside the scene, as far as it drifts. */
val CloudsFair = listOf(Triple(246f, 96f, 1.25f), Triple(96f, 52f, 0.9f), Triple(178f, 36f, 0.75f))
val CloudsWet = listOf(Triple(262f, 84f, 1.45f), Triple(150f, 48f, 1.25f), Triple(78f, 84f, 1.1f), Triple(214f, 36f, 1.05f))

/** Fog: wide soft bands, x, y, rx, ry; two behind the owl and one low in front. */
val FogBack = listOf(floatArrayOf(160f, 140f, 230f, 26f), floatArrayOf(200f, 330f, 240f, 32f))
val FogFront = floatArrayOf(170f, 438f, 250f, 22f)

/** Something that falls: where, where in its fall it starts (0 to 1), seconds per fall. */
class Drop(val x: Float, val phase: Float, val duration: Float, val opacity: Float, val r: Float = 0f, val sway: Float = 0f)

private fun Mulberry32.f() = next().toFloat()

val Rain: List<Drop> = Mulberry32(101).let { r ->
    List(64) { Drop(x = -20f + r.f() * 420f, phase = r.f(), duration = 0.62f + r.f() * 0.3f, opacity = 0.35f + r.f() * 0.3f) }
}
val Snow: List<Drop> = Mulberry32(202).let { r ->
    List(50) {
        Drop(x = -10f + r.f() * 390f, phase = r.f(), duration = 8f + r.f() * 6f, opacity = 0.6f + r.f() * 0.4f, r = 0.9f + r.f() * 1.8f, sway = r.f())
    }
}
class Firefly(val x: Float, val y: Float, val blink: Float, val drift: Float, val phase: Float)
val Fireflies: List<Firefly> = Mulberry32(303).let { r ->
    List(9) { Firefly(20f + r.f() * 320f, 260f + r.f() * 150f, 2.4f + r.f() * 2f, 4f + r.f() * 4f, r.f()) }
}
/** Leaves blown past on a windy day. */
class Blown(val y: Float, val phase: Float, val jitter: Float)
val BlownLeaves: List<Blown> = Mulberry32(404).let { r -> List(4) { i -> Blown(150f + r.f() * 200f, i / 4f + r.f() * 0.1f, r.f() - 0.5f) } }
/** Gusts drawn as thin curls. */
val Gusts = listOf(130f, 230f, 330f)
fun gustPath(y: Float) = "M 360 $y C 300 ${y - 10} 240 ${y + 10} 170 $y C 140 ${y - 4} 120 ${y - 18} 138 ${y - 22}"

/** The snow lying on the branch's upper side: how high each bump stands. */
val SnowBumps: List<Float> = Mulberry32(505).let { r -> List(92) { 2.2f + r.f() * 2.6f } }

/** How much of its height the snow keeps at [x]: it thins out towards the branch's tip. */
fun snowDepth(x: Float) = ((BranchTipX - x) / 30f).coerceIn(0f, 1f)
/** How far things standing on the branch are raised when snow lies: they stand in it, not under it. */
const val SnowLift = 2f

/** The shapes, unchanged from lib/owlArt.ts. */
object OwlArt {
    val Squirrel = listOf(
        ArtPart("tail", listOf(
            ArtShape("M 0 -3 C -30 -2 -38 -30 -24 -48 C -14 -60 6 -58 3 -44 C -2 -52 -14 -50 -16 -40 C -20 -26 -10 -15 -2 -13 Z", fill = "#a14e27"),
            ArtShape("M -19 -46 C -25.5 -38 -26 -25 -16 -13", stroke = "#c97a45", width = 2f, opacity = 0.6f),
        )),
        ArtPart("body", listOf(
            ArtShape("M -6.5 -14 A 10.5 14 0 1 0 14.5 -14 A 10.5 14 0 1 0 -6.5 -14 Z", fill = "#c0612f"),
            ArtShape("M 3.5 -12 A 5 9 0 1 0 13.5 -12 A 5 9 0 1 0 3.5 -12 Z", fill = "#f0d3a8"),
        )),
        ArtPart("head", listOf(
            ArtShape("M 1.5 -31 A 8.5 8.5 0 1 0 18.5 -31 A 8.5 8.5 0 1 0 1.5 -31 Z", fill = "#c0612f"),
            ArtShape("M 12.9 -29.5 A 4.6 3.6 0 1 0 22.1 -29.5 A 4.6 3.6 0 1 0 12.9 -29.5 Z", fill = "#c0612f"),
            ArtShape("M 5 -37 L 4 -47 L 11 -39.5 Z", fill = "#a14e27"),
            ArtShape("M 11.4 -32.5 A 1.8 1.8 0 1 0 15 -32.5 A 1.8 1.8 0 1 0 11.4 -32.5 Z", fill = "#1a1c45"),
            ArtShape("M 12 -33.2 A 0.6 0.6 0 1 0 13.2 -33.2 A 0.6 0.6 0 1 0 12 -33.2 Z", fill = "#ffffff"),
            ArtShape("M 20.5 -30 A 1.1 1.1 0 1 0 22.7 -30 A 1.1 1.1 0 1 0 20.5 -30 Z", fill = "#3a2016"),
        )),
        ArtPart("acorn", listOf(
            ArtShape("M 12.2 -19.6 A 3.4 4.4 0 1 0 19 -19.6 A 3.4 4.4 0 1 0 12.2 -19.6 Z", fill = "#b8893f"),
            ArtShape("M 12 -21 C 12 -24.8 19.2 -24.8 19.2 -21 Z", fill = "#7a5634"),
        )),
        ArtPart("paw", listOf(
            ArtShape("M 9 -20 A 3 2.2 0 1 0 15 -20 A 3 2.2 0 1 0 9 -20 Z", fill = "#a14e27"),
            ArtShape("M -1 -1.5 A 7 2.6 0 1 0 13 -1.5 A 7 2.6 0 1 0 -1 -1.5 Z", fill = "#a14e27"),
        )),
    )
    val Robin = listOf(
        ArtPart("bird", listOf(
            ArtShape("M 7 -12 L 19 -7 L 17 -3 L 6 -7 Z", fill = "#5f4e3a"),
            ArtShape("M -10.5 -11 A 10.5 9.5 0 1 0 10.5 -11 A 10.5 9.5 0 1 0 -10.5 -11 Z", fill = "#86704f"),
            ArtShape("M -10.8 -9.6 A 6.9 7.6 0 1 0 3 -9.6 A 6.9 7.6 0 1 0 -10.8 -9.6 Z", fill = "#e8693a"),
            ArtShape("M -6 -5 A 5 3.4 0 1 0 4 -5 A 5 3.4 0 1 0 -6 -5 Z", fill = "#f3e4d0"),
            ArtShape("M -11.8 -20 A 6.8 6.8 0 1 0 1.8 -20 A 6.8 6.8 0 1 0 -11.8 -20 Z", fill = "#86704f"),
            ArtShape("M -12 -17.8 A 4.8 4.8 0 1 0 -2.4 -17.8 A 4.8 4.8 0 1 0 -12 -17.8 Z", fill = "#e8693a"),
            ArtShape("M -11.6 -20.4 L -16.4 -19.2 L -11.6 -17.8 Z", fill = "#6b5641"),
            ArtShape("M -9.3 -21.2 A 1.3 1.3 0 1 0 -6.7 -21.2 A 1.3 1.3 0 1 0 -9.3 -21.2 Z", fill = "#141414"),
            ArtShape("M -8.85 -21.6 A 0.45 0.45 0 1 0 -7.95 -21.6 A 0.45 0.45 0 1 0 -8.85 -21.6 Z", fill = "#ffffff"),
            ArtShape("M -0.6 -13.6 C 0.6 -17.4 6.4 -17 10 -12.6 C 12.4 -9.6 14.4 -7.6 17 -5.6 C 11 -4.2 3.4 -4.4 0.6 -8.6 C -0.6 -10.4 -1 -12 -0.6 -13.6 Z", fill = "#6f5c45"),
            ArtShape("M 5.6 -7.6 C 8.4 -6.4 11 -5.9 13.4 -5.8 M 6.6 -10 C 9 -8.4 11 -7.4 13.2 -6.7", stroke = "#5a4a37", width = 0.7f),
            ArtShape("M -3 -2 L -4 1 M 2 -2 L 2 1", stroke = "#4a3a2c", width = 1.2f),
        )),
    )
    val BlueTit = listOf(
        ArtPart("bird", listOf(
            ArtShape("M 7 -12 L 18 -8 L 16 -4 L 6 -7 Z", fill = "#35609c"),
            ArtShape("M -10 -11 A 10 9 0 1 0 10 -11 A 10 9 0 1 0 -10 -11 Z", fill = "#f1cf3e"),
            ArtShape("M -2 -15 C 4 -19 10 -15 9 -8 C 5 -10 1 -12 -2 -15 Z", fill = "#7aa35a"),
            ArtShape("M -5 -12.5 C -5.6 -9 -5.2 -6 -4 -3.8", stroke = "#1f2a4a", width = 1.2f),
            ArtShape("M -11.6 -20 A 6.6 6.6 0 1 0 1.6 -20 A 6.6 6.6 0 1 0 -11.6 -20 Z", fill = "#fbfbf6", stroke = "\$snowEdge", width = 0.6f),
            ArtShape("M -11.5 -21 A 6.6 6.6 0 0 1 1.5 -21 C -3 -23 -8 -23 -11.5 -21 Z", fill = "#3f7fd0"),
            ArtShape("M -10.6 -19.6 L 0.4 -19.6", stroke = "#1f2a4a", width = 1.3f),
            ArtShape("M -6 -14 C -3 -13 0 -14 1 -16", stroke = "#1f2a4a", width = 1.2f),
            ArtShape("M -11.4 -18.4 L -14.6 -17.6 L -11.4 -16.8 Z", fill = "#5a6070"),
            ArtShape("M -9.1 -19.6 A 1.1 1.1 0 1 0 -6.9 -19.6 A 1.1 1.1 0 1 0 -9.1 -19.6 Z", fill = "#141414"),
            ArtShape("M -8.8 -20 A 0.45 0.45 0 1 0 -7.9 -20 A 0.45 0.45 0 1 0 -8.8 -20 Z", fill = "#ffffff"),
            ArtShape("M -0.6 -13.6 C 0.6 -17.4 6.4 -17 10 -12.6 C 12.4 -9.6 14.4 -7.6 17 -5.6 C 11 -4.2 3.4 -4.4 0.6 -8.6 C -0.6 -10.4 -1 -12 -0.6 -13.6 Z", fill = "#4c7fc4"),
            ArtShape("M 2 -9.2 C 4 -10.2 5.4 -11.6 6.4 -13.6", stroke = "#fbfbf6", width = 1.3f),
            ArtShape("M 7 -7.4 C 9.4 -6.4 11.4 -6 13.6 -5.8 M 8.2 -9.6 C 10 -8.2 11.6 -7.3 13.4 -6.7", stroke = "#35609c", width = 0.7f),
            ArtShape("M -3 -2 L -4 1 M 2 -2 L 2 1", stroke = "#5a6070", width = 1.2f),
        )),
    )
    val Snail = listOf(
        ArtPart("body", listOf(
            ArtShape("M 12.6 -9.6 L 11 -16.4 M 15 -9.4 L 16.4 -16", stroke = "#c9b591", width = 1.3f),
            ArtShape("M 9.65 -16.6 A 1.35 1.35 0 1 0 12.35 -16.6 A 1.35 1.35 0 1 0 9.65 -16.6 Z", fill = "#3a2e25"),
            ArtShape("M 15.05 -16.2 A 1.35 1.35 0 1 0 17.75 -16.2 A 1.35 1.35 0 1 0 15.05 -16.2 Z", fill = "#3a2e25"),
            ArtShape("M -15 0 Q -10 -3.4 -2 -3.6 L 8 -3.8 C 10 -4 10.8 -6.4 11.2 -8.6 C 11.8 -11.4 16 -11.4 16.4 -8.4 C 16.8 -5.6 16.4 -2.2 15 0 Z", fill = "#c9b591"),
            ArtShape("M 16 -5 L 18.6 -3.6", stroke = "#c9b591", width = 1.1f),
            ArtShape("M -13 -0.5 L 14.4 -0.5", stroke = "#a8936d", width = 1f),
        )),
        ArtPart("shell", listOf(
            ArtShape("M -9.8 -10.2 A 7.8 7.8 0 1 0 5.8 -10.2 A 7.8 7.8 0 1 0 -9.8 -10.2 Z", fill = "#c4874a"),
            ArtShape("M -1.71 -9.45 L -1.88 -9.25 L -2.14 -9.1 L -2.47 -9.02 L -2.84 -9.05 L -3.21 -9.2 L -3.56 -9.46 L -3.85 -9.84 L -4.04 -10.32 L -4.09 -10.87 L -3.99 -11.45 L -3.73 -12.01 L -3.3 -12.52 L -2.73 -12.92 L -2.04 -13.17 L -1.26 -13.24 L -0.46 -13.1 L 0.31 -12.74 L 1 -12.18 L 1.54 -11.42 L 1.89 -10.52 L 2 -9.53 L 1.85 -8.5 L 1.43 -7.5 L 0.75 -6.61 L -0.16 -5.9 L -1.26 -5.43 L -2.48 -5.24 L -3.74 -5.36 L -4.97 -5.82 L -6.08 -6.59 L -6.99 -7.64 L -7.62 -8.92 L -7.91 -10.35 L -7.84 -11.85 L -7.39 -13.32 L -6.56 -14.67 L -5.39 -15.79 L -3.95 -16.6 L -2.31 -17.04 L -0.58 -17.05 L 1.14 -16.63", stroke = "#7d5129", width = 1.15f),
            ArtShape("M -7.6 -13.4 A 6.4 6.4 0 0 1 -1.4 -17", stroke = "#e2b07a", width = 1.1f, opacity = 0.7f),
        )),
    )
    val Ladybird = listOf(
        ArtPart("bug", listOf(
            ArtShape("M 3.3 0 A 1.9 1.9 0 1 0 7.1 0 A 1.9 1.9 0 1 0 3.3 0 Z", fill = "#1a1a1a"),
            ArtShape("M 5.25 -1.1 A 0.55 0.55 0 1 0 6.35 -1.1 A 0.55 0.55 0 1 0 5.25 -1.1 Z M 5.25 1.1 A 0.55 0.55 0 1 0 6.35 1.1 A 0.55 0.55 0 1 0 5.25 1.1 Z", fill = "#fbfbf6"),
            ArtShape("M -4.1 0 A 4.4 4.2 0 1 0 4.7 0 A 4.4 4.2 0 1 0 -4.1 0 Z", fill = "#d8312b"),
            ArtShape("M -4 0 L 4.6 0", stroke = "#1a1a1a", width = 0.6f),
            ArtShape("M -2.3 -2 A 0.9 0.9 0 1 0 -0.5 -2 A 0.9 0.9 0 1 0 -2.3 -2 Z M -2.3 2 A 0.9 0.9 0 1 0 -0.5 2 A 0.9 0.9 0 1 0 -2.3 2 Z M 1.1 -2.4 A 0.7 0.7 0 1 0 2.5 -2.4 A 0.7 0.7 0 1 0 1.1 -2.4 Z M 1.1 2.4 A 0.7 0.7 0 1 0 2.5 2.4 A 0.7 0.7 0 1 0 1.1 2.4 Z", fill = "#1a1a1a"),
        )),
    )
    val Butterfly = listOf(
        ArtPart("wings", listOf(
            ArtShape("M 0 0 C -4 -12 -16 -14 -15 -5 C -14 1 -6 2 0 0 Z M 0 0 C 4 -12 16 -14 15 -5 C 14 1 6 2 0 0 Z", fill = "#f3df5d"),
            ArtShape("M 0 0 C -3 6 -10.5 9 -11 4 C -11.3 0.5 -5 0 0 0 Z M 0 0 C 3 6 10.5 9 11 4 C 11.3 0.5 5 0 0 0 Z", fill = "#e9cf42"),
            ArtShape("M -9.2 -5 A 1.2 1.2 0 1 0 -6.8 -5 A 1.2 1.2 0 1 0 -9.2 -5 Z M 6.8 -5 A 1.2 1.2 0 1 0 9.2 -5 A 1.2 1.2 0 1 0 6.8 -5 Z", fill = "#e08a2c"),
        )),
        ArtPart("body", listOf(
            ArtShape("M 0 -4 C -0.8 -7 -2 -8.6 -3.6 -9.4 M 0 -4 C 0.8 -7 2 -8.6 3.6 -9.4", stroke = "#8a7a3a", width = 0.7f),
            ArtShape("M 0 -4 L 0 4", stroke = "#5b5020", width = 1.6f),
        )),
    )
    /** Drawn with its head towards +y: the way it flies as it circles the moon. */
    val Moth = listOf(
        ArtPart("wings", listOf(
            ArtShape("M 0 0 C -4 1 -8.5 -1 -7.5 -4.5 C -6 -7 -1.5 -5 0 -2 Z M 0 0 C 4 1 8.5 -1 7.5 -4.5 C 6 -7 1.5 -5 0 -2 Z", fill = "#bfae8a", stroke = "#a08d68", width = 0.5f),
            ArtShape("M 0 2.5 C -3 6 -10 7.5 -11 4.5 C -11 0 -5 -2.5 0 -1 Z M 0 2.5 C 3 6 10 7.5 11 4.5 C 11 0 5 -2.5 0 -1 Z", fill = "#d6c9ae", stroke = "#a08d68", width = 0.5f),
            ArtShape("M -7.6 3 A 1 1 0 1 0 -5.6 3 A 1 1 0 1 0 -7.6 3 Z M 5.6 3 A 1 1 0 1 0 7.6 3 A 1 1 0 1 0 5.6 3 Z", fill = "#8f7d5a"),
        )),
        ArtPart("body", listOf(
            ArtShape("M 0 3 L -2.4 6.6 M 0 3 L 2.4 6.6", stroke = "#a08d68", width = 0.6f),
            ArtShape("M -1.4 0 A 1.4 3.8 0 1 0 1.4 0 A 1.4 3.8 0 1 0 -1.4 0 Z", fill = "#8f7d5a"),
        )),
    )
    val Bat = listOf(
        ArtPart("wings", listOf(
            ArtShape("M 0 2 C -4 -2 -8 -4 -13 -2 C -11 -1 -10 1 -10 3 C -8 1 -6 2 -5 4 C -4 2 -2 2 0 4 C 2 2 4 2 5 4 C 6 2 8 1 10 3 C 10 1 11 -1 13 -2 C 8 -4 4 -2 0 2 Z", fill = "\$bat", stroke = "\$rim", width = 1.1f),
        )),
        ArtPart("body", listOf(
            ArtShape("M -1.9 0 L -1.8 -3 L -0.2 -1.2 Z M 1.9 0 L 1.8 -3 L 0.2 -1.2 Z", fill = "\$bat"),
            ArtShape("M -2 1.6 A 2 3 0 1 0 2 1.6 A 2 3 0 1 0 -2 1.6 Z", fill = "\$bat"),
        )),
    )
    val Acorn = listOf(
        ArtShape("M 0 0 L 1 6", stroke = "#6b4a2f", width = 1.6f),
        ArtShape("M -3.4 15 A 4.6 6.4 0 1 0 5.8 15 A 4.6 6.4 0 1 0 -3.4 15 Z", fill = "#b8893f"),
        ArtShape("M -1.2 13 A 1.2 3 0 1 0 1.2 13 A 1.2 3 0 1 0 -1.2 13 Z", fill = "#e3c27a", opacity = 0.55f),
        ArtShape("M -4.6 10 C -5 5 7 5 7 10 C 5 11.4 -3 11.4 -4.6 10 Z", fill = "#7a5634"),
        ArtShape("M -3 8.6 L 5.6 8.6", stroke = "#5c3e24", width = 0.7f),
    )
    val Bauble = listOf(
        ArtShape("M 0 0 L 0 13", stroke = "\$text", width = 0.8f),
        ArtShape("M -7 20 A 7 7 0 1 0 7 20 A 7 7 0 1 0 -7 20 Z", fill = "#c8323c"),
        ArtShape("M -2.5 11.5 L 2.5 11.5 L 2.5 14.5 L -2.5 14.5 Z", fill = "#d9b44a"),
        ArtShape("M -4.4 17.6 A 2 1.3 0 1 0 -0.4 17.6 A 2 1.3 0 1 0 -4.4 17.6 Z", fill = "#ffffff", opacity = 0.55f),
    )
    val Boot = listOf(
        ArtShape("M 2.5 -26 L 2.5 -36 A 4.5 4.5 0 0 1 11.5 -36 L 11.5 -34.5", stroke = "\$snowEdge", width = 4.4f),
        ArtShape("M 2.5 -26 L 2.5 -36 A 4.5 4.5 0 0 1 11.5 -36 L 11.5 -34.5", stroke = "#fbfbf6", width = 3.2f),
        ArtShape("M 1.7 -29.2 L 3.3 -30.4 M 1.7 -33.2 L 3.3 -34.4 M 4.4 -38.6 L 3.3 -39.7 M 8 -39.6 L 8.4 -41.1 M 10.6 -37 L 12.1 -37.4", stroke = "#d8312b", width = 1.5f),
        ArtShape("M -8.1 0 L -8.1 -21.6 L 6.8 -21.6 L 6.8 -9.5 C 14.9 -9.5 18.9 -6.1 18.9 0 Z", fill = "#c8323c"),
        ArtShape("M -10.5 -27 L 9.2 -27 C 11.1 -27 11.1 -19.7 9.2 -19.7 L -10.5 -19.7 C -12.4 -19.7 -12.4 -27 -10.5 -27 Z", fill = "#fbfbf6", stroke = "\$snowEdge", width = 0.7f),
        ArtShape("M -7.4 -0.8 L 18.2 -0.8", stroke = "#8e1f28", width = 1.5f),
        ArtShape("M -14.8 -23.5 A 3.5 3.5 0 1 0 -7.8 -23.5 A 3.5 3.5 0 1 0 -14.8 -23.5 Z", fill = "#fbfbf6", stroke = "\$snowEdge", width = 0.7f),
    )
    val Pumpkin = listOf(
        ArtShape("M -1.7 -24 C -1.2 -30 2.3 -32 4.6 -31 L 3.5 -28.8 C 1.8 -28.8 1.2 -26.5 1.7 -24 Z", fill = "#5e6a3a"),
        ArtShape("M -17.2 -12.6 A 9.2 12 0 1 0 1.2 -12.6 A 9.2 12 0 1 0 -17.2 -12.6 Z", fill = "#d9731f"),
        ArtShape("M -1.2 -12.6 A 9.2 12 0 1 0 17.2 -12.6 A 9.2 12 0 1 0 -1.2 -12.6 Z", fill = "#d9731f"),
        ArtShape("M -9.8 -13.2 A 9.8 13.2 0 1 0 9.8 -13.2 A 9.8 13.2 0 1 0 -9.8 -13.2 Z", fill = "#ec8a2c"),
    )
    const val PumpkinFace = "M -8 -16 L -3.4 -16 L -5.7 -20.6 Z M 3.4 -16 L 8 -16 L 5.7 -20.6 Z M -8 -9.2 Q 0 -3.4 8 -9.2 Q 3.4 -6.9 1.7 -8.5 L 0 -6.9 L -1.7 -8.5 Q -3.4 -6.9 -8 -9.2 Z"
    const val SnowCap = "M -40 -160 C -34 -186 34 -186 40 -160 C 33 -165 26 -168 18 -167 C 10 -170 -6 -171 -14 -168 C -24 -168 -33 -165 -40 -160 Z"
    /** Snow on the squirrel's tail, in the squirrel's units: it moves with the tail. */
    const val TailSnow = "M -25 -47 C -15 -61.5 6 -60.5 4 -46 C 1 -53 -3 -53.5 -8 -52.5 C -14 -52.5 -19 -50 -25 -47 Z"
    const val Cloud = "M -34 10 C -46 10 -46 -7 -31 -7 C -31 -21 -13 -25 -5 -15 C 1 -30 27 -28 26 -9 C 41 -11 45 10 30 10 Z"
    const val Bolt = "M 96 44 L 84 82 L 96 82 L 80 128"
}
