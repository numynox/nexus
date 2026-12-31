package io.github.numynox.nexus.noctua.ui.feed.owl

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/*
 * The owl's year drawn into the scene (OwlYear.kt says what comes when,
 * OwlArt.kt what it looks like): the weather behind and in front of the owl,
 * the things on its branch and the visitors. Everything moves by the owl's
 * clock, [OwlMotion.time], so with animations off, and in the screenshot
 * tests, it is a still picture. The web's owl/ components draw the same.
 */

/** What a tap on a visitor or a marked day's thing set off, and when, in the owl's time; and where that found the web's spider. */
class Reaction(val kind: String, val start: Float, val spider: SpiderPose = SpiderHome)

/** The web's spider at [time], on its rounds or answering this tap. */
fun Reaction?.spider(time: Float): SpiderPose {
    val tap = this?.takeIf { it.kind == "web" } ?: return spiderAt(time)
    return spiderAt(time, time - tap.start, tap.spider)
}

/** The scene units the panel shows, for the weather to fade out at its edges: no box ever shows. */
class SceneView(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    /** How much of something at ([x], [y]) shows: fading out over the outer tenth on each side and at the top, and below the branch. */
    fun fade(x: Float, y: Float): Float {
        val w = (right - left) * 0.1f
        val h = (bottom - top) * 0.1f
        val fx = min((x - left) / w, (right - x) / w)
        val fy = min((y - top) / h, (bottom - y) / (h * 0.8f))
        return min(fx, fy).coerceIn(0f, 1f)
    }
}

private const val Tau = 2f * PI.toFloat()

/** A value through keyframes ([at] from 0 to 1, value), straight between them. */
internal fun keyframes(f: Float, vararg points: Pair<Float, Float>): Float {
    if (f <= points.first().first) return points.first().second
    for (i in 1 until points.size) {
        val (a, va) = points[i - 1]
        val (b, vb) = points[i]
        if (f <= b) return va + (vb - va) * ((f - a) / (b - a)).coerceIn(0f, 1f)
    }
    return points.last().second
}

/** Ease-in-out back and forth between 0 and 1, [period] seconds there and back. */
private fun swing(t: Float, period: Float, phase: Float = 0f) = 0.5f - 0.5f * cos(Tau * (t / period + phase))

/** How long ago [kind] was tapped, or null if it was not (or too long ago to matter). */
private fun Reaction?.since(kind: String, time: Float, lasts: Float): Float? {
    if (this == null || this.kind != kind) return null
    val e = time - start
    return if (e in 0f..lasts) e else null
}

private val hexColours = HashMap<String, Color>()

/** A shape's colour: a "$token" from the theme, or a hex colour. */
private fun paint(colour: String, colors: SkyColors): Color = when (colour) {
    "\$rim" -> colors.rim ?: Color.Transparent
    "\$text" -> colors.text
    "\$snow" -> colors.year.snow
    "\$snowEdge" -> colors.year.snowEdge
    "\$bat" -> colors.year.bat
    "\$petal" -> colors.year.petal
    "\$petalEdge" -> colors.year.petalEdge
    "\$web" -> colors.year.web
    else -> hexColours.getOrPut(colour) { Color(("FF" + colour.removePrefix("#")).toLong(16)) }
}

private fun DrawScope.drawShapes(shapes: List<ArtShape>, colors: SkyColors, alpha: Float = 1f) {
    for (s in shapes) {
        s.fill?.let { drawPath(s.path, paint(it, colors), alpha = (s.opacity * alpha).coerceIn(0f, 1f)) }
        s.stroke?.let {
            drawPath(
                s.path,
                paint(it, colors),
                alpha = (s.opacity * alpha).coerceIn(0f, 1f),
                style = Stroke(s.width, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

private val paths = HashMap<String, Path>()
private fun path(d: String): Path = paths.getOrPut(d) { PathParser().parsePathString(d).toPath() }

private fun ArtPart.draw(scope: DrawScope, colors: SkyColors, alpha: Float = 1f) = scope.drawShapes(shapes, colors, alpha)

// ── Behind the branch, in the sky's layer (lifted with the moon) ───────────

/** Clouds, a far storm, New Year's fireworks, a bat or three, a moth round the moon. */
fun DrawScope.drawSkyOfTheDay(day: OwlDay, night: Boolean, colors: SkyColors, time: Float, reaction: Reaction?) {
    val year = colors.year
    val wet = day.weather in setOf(Weather.Rain, Weather.Storm, Weather.Snow)
    if (day.weather == Weather.Cloudy || wet) {
        val drift = -4f - 18f * sin(Tau * time / 76f)
        val fill = if (wet && day.weather != Weather.Snow) year.cloudRain else year.cloud
        for ((x, y, s) in if (wet) CloudsWet else CloudsFair) {
            withTransform({ translate(x + drift, y); scale(s, s, Offset.Zero) }) { drawPath(path(OwlArt.Cloud), fill) }
        }
    }
    if (day.weather == Weather.Storm) {
        val f = (time / 11f).mod(1f)
        val lit = f in 0.886f..0.896f || f in 0.915f..0.92f
        if (lit) {
            // Wide and flat, so its glow has faded before the panel's top.
            withTransform({ translate(90f, 84f); scale(1f, 80f / 150f, Offset.Zero) }) {
                drawCircle(Brush.radialGradient(listOf(year.bolt.copy(alpha = 0.22f), Color.Transparent), Offset.Zero, 150f), 150f, Offset.Zero)
            }
            drawPath(path(OwlArt.Bolt), year.bolt, style = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    if (night && day.marked == Marked.NewYear) {
        Bursts.forEachIndexed { i, (x, y, colour) ->
            val q = ((time - i * 1.2f) / 4.8f).mod(1f)
            val scale = keyframes(q, 0f to 0.15f, 0.34f to 1f, 0.5f to 1.08f)
            val alpha = keyframes(q, 0f to 0f, 0.04f to 1f, 0.34f to 0.9f, 0.5f to 0f)
            // Held still, each burst shows open.
            val (s, a) = if (time == 0f) 1f to 0.8f else scale to alpha
            val c = Color(colour)
            for (k in 0 until 14) {
                val ang = k / 14f * Tau
                drawLine(c.copy(alpha = a), Offset(x + cos(ang) * 5f * s, y + sin(ang) * 5f * s), Offset(x + cos(ang) * 24f * s, y + sin(ang) * 24f * s), 1.6f, StrokeCap.Round)
            }
            drawCircle(c.copy(alpha = a), 2f, Offset(x, y))
        }
    }
    val visitor = if (night) day.nightVisitor else null
    val bats = when {
        night && day.marked == Marked.Halloween -> Bats
        visitor == Visitor.Bat -> Bats.take(1)
        else -> emptyList()
    }
    val swoop = reaction.since("bat", time, 1.2f)
    for ((y0, scale, phase) in bats) {
        val p = (time / 9f + phase + BatStart).mod(1f)
        var x = batX(p)
        var y = batY(p, y0)
        if (swoop != null) {
            x -= 10f * sin(PI.toFloat() * swoop / 1.2f)
            y += 50f * sin(PI.toFloat() * swoop / 1.2f)
        }
        val flap = 0.25f + 0.75f * cos(PI.toFloat() * time / 0.16f)
        withTransform({ translate(x, y); scale(scale, scale, Offset.Zero) }) {
            withTransform({ scale(1f, flap, Offset(0f, 1.5f)) }) { OwlArt.Bat[0].draw(this, colors, batShown(p)) }
            OwlArt.Bat[1].draw(this, colors, batShown(p))
        }
    }
    if (visitor == Visitor.Moth) {
        val dart = reaction.since("moth", time, 1f)
        val r = 36f + if (dart != null) 34f * sin(PI.toFloat() * dart) else 0f
        val a = Tau * time / 5f
        withTransform({ translate(SkyLightX + cos(a) * r, SkyLightY + sin(a) * r); rotate(a * 180f / PI.toFloat(), Offset.Zero) }) {
            withTransform({ scale(0.25f + 0.75f * abs(cos(PI.toFloat() * time / 0.12f)), 1f, Offset.Zero) }) { OwlArt.Moth[0].draw(this, colors) }
            OwlArt.Moth[1].draw(this, colors)
        }
    }
}

/** Where the flying visitors are, for a tap: in the sky's layer, as the moon is. */
fun flyingVisitorAt(day: OwlDay, night: Boolean, time: Float): List<Pair<String, Offset>> {
    if (!night) return emptyList()
    val out = ArrayList<Pair<String, Offset>>()
    val bats = when {
        day.marked == Marked.Halloween -> Bats
        day.nightVisitor == Visitor.Bat -> Bats.take(1)
        else -> emptyList()
    }
    for ((y0, _, phase) in bats) {
        val p = (time / 9f + phase + BatStart).mod(1f)
        out += "bat" to Offset(batX(p), batY(p, y0))
    }
    if (day.nightVisitor == Visitor.Moth) {
        val a = Tau * time / 5f
        out += "moth" to Offset(SkyLightX + cos(a) * 36f, SkyLightY + sin(a) * 36f)
    }
    return out
}

/** Fog behind the owl: two wide soft bands drifting. */
fun DrawScope.drawFogBehind(day: OwlDay, colors: SkyColors, time: Float) {
    if (day.weather != Weather.Fog) return
    FogBack.forEachIndexed { i, band ->
        drawFogBand(band, 34f * sin(Tau * time / (if (i == 0) 54f else 44f)), colors.year.fog)
    }
}

private fun DrawScope.drawFogBand(band: FloatArray, dx: Float, colour: Color) {
    val (x, y, rx, ry) = band.toList()
    withTransform({ translate(x + dx, y); scale(1f, ry / rx, Offset.Zero) }) {
        drawCircle(Brush.radialGradient(listOf(colour, colour.copy(alpha = 0f)), Offset.Zero, rx), rx, Offset.Zero)
    }
}

// ── On the branch ─────────────────────────────────────────────────────────

/** The leaves out today, coloured by the season, swaying in the wind. */
fun DrawScope.drawSeasonLeaves(day: OwlDay, night: Boolean, bend: Float, time: Float, drawLeaf: DrawScope.(Offset, Float, Float, Color) -> Unit) {
    val windy = day.weather == Weather.Wind || day.weather == Weather.Storm
    LeafSlots.forEach { slot ->
        if (!leafOut(slot, day, day.visitor(night))) return@forEach
        val sway = if (windy) -9f + 20f * swing(time, 3.2f, -(abs(slot.angle) % 7f) / 5f / 3.2f) else 0f
        val colour = Color(0xFF000000 or leafColor(day.dayOfYear + slot.jitter * 10f, slot.dark).toLong())
        drawLeaf(Offset(slotX(slot), slotY(slot, bend)), slot.angle + sway, slot.size * leafGrowth(slot, day.dayOfYear), colour)
    }
}

/** Snow lying on the branch, or rime along its edge. */
fun DrawScope.drawSnowOnBranch(day: OwlDay, bend: Float, colors: SkyColors) {
    if (day.snowLies) {
        val snow = Path()
        SnowBumps.forEachIndexed { i, bump ->
            val x = -220f + i * 6f
            val y = topOf(x, bend) - (bump + if (x < 0f) 1.5f else 0f) * snowDepth(x)
            if (i == 0) snow.moveTo(x, y) else snow.lineTo(x, y)
        }
        for (i in SnowBumps.indices.reversed()) {
            val x = -220f + i * 6f
            snow.lineTo(x, topOf(x, bend) + 2f * snowDepth(x))
        }
        snow.close()
        drawPath(snow, colors.year.snow)
        drawPath(snow, colors.year.snowEdge, style = Stroke(0.8f, join = StrokeJoin.Round))
    } else if (day.frost) {
        val rime = Path()
        var x = -200f
        var first = true
        while (x < 314f) {
            val y = topOf(x, bend) + 0.2f
            if (first) rime.moveTo(x, y) else rime.lineTo(x, y)
            first = false
            x += 12f
        }
        drawPath(rime, colors.year.snow.copy(alpha = 0.7f), style = Stroke(1.6f, cap = StrokeCap.Round))
    }
}

/** The string of the Christmas lights, and the sockets of its bulbs. */
private val LightWire = Color(0xFF3B4A36)

/** Buds, blossom, acorns, a web, a marked day's things, and the visitors that perch. */
fun DrawScope.drawBranchLife(day: OwlDay, night: Boolean, hour: Int, bend: Float, colors: SkyColors, time: Float, reaction: Reaction?) {
    val s = day.season
    val visitor = day.visitor(night)
    val lift = if (day.snowLies) SnowLift else 0f

    if (s.buds > 0f && day.leaves < 0.3f) {
        // A bud is gone once its leaf is out.
        LeafSlots.filter { it.order <= 0.7f && day.leaves <= it.order }.forEach { slot ->
            val g = 0.5f + s.buds * 0.9f
            withTransform({ translate(slotX(slot), slotY(slot, bend)); rotate(slot.angle, Offset.Zero) }) {
                drawOval(Color(0xFF8FAE5A), Offset(-2.2f * g, -1.5f * g), androidx.compose.ui.geometry.Size(4.4f * g, 3f * g))
            }
        }
    }
    if (s.blossom > 0f) {
        val all = blossoms(bend)
        all.forEachIndexed { i, (x, y, size) ->
            if (i.toFloat() / all.size >= s.blossom + 0.15f || (i in 3..4 && tipTaken(visitor))) return@forEachIndexed
            val k = size * (0.6f + 0.4f * s.blossom)
            withTransform({ translate(x, y); scale(k, k, Offset.Zero) }) { drawShapes(flower(i * 23f), colors) }
        }
    }
    if (s.acorns && day.marked == null) {
        AcornXs.filter { !webShoot(day) }.forEach { x -> withTransform({ translate(x, underOf(x, bend) - 1f) }) { drawShapes(OwlArt.Acorn, colors) } }
    }

    if (visitor == Visitor.Web) {
        // Plucked, its middle quivers; the threads stay tied to the wood.
        val plucked = reaction.since("web", time, 1.4f)
        val quiver = if (plucked != null) keyframes(plucked / 1.4f, 0f to 0f, 0.15f to 5f, 0.35f to -4f, 0.6f to 2f, 1f to 0f) else 0f
        val cy = WebCentreY + quiver
        withTransform({ translate(0f, sag(WebCentreX) * bend) }) {
            val web = webPath(cy)
            // In winter the web is rimed with frost instead of dew.
            val frosted = isWinter(day.date.monthValue)
            // An icy edge first, or white frost would vanish on a light theme.
            if (frosted) drawPath(web, colors.year.snowEdge, style = Stroke(1.6f, join = StrokeJoin.Round))
            drawPath(web, if (frosted) colors.year.snow.copy(alpha = 0.85f) else colors.year.web, style = Stroke(if (frosted) 0.9f else 0.6f))
            WebAnchors.forEachIndexed { i, (ax, ay) ->
                listOf(0.38f, 0.74f).forEachIndexed { j, f ->
                    val glint = 0.65f + 0.35f * cos(Tau * (time / 3f + (i * 0.7f + j) / 3f))
                    val dew = if (frosted) colors.year.snow else colors.star
                    if (frosted) drawCircle(colors.year.snowEdge.copy(alpha = colors.year.snowEdge.alpha * glint), 1.8f, Offset(WebCentreX + (ax - WebCentreX) * f, cy + (ay - cy) * f))
                    drawCircle(dew.copy(alpha = glint), if (frosted) 1.3f else 1f, Offset(WebCentreX + (ax - WebCentreX) * f, cy + (ay - cy) * f))
                }
            }
            val spider = reaction.spider(time)
            if (spider.out > 0f) {
                val (hx, hy) = WebAnchors[0]
                // Out from under the bark, rather than there at once.
                val shown = (spider.out * 8f).coerceAtMost(1f)
                withTransform({ translate(hx + (WebCentreX - hx) * spider.out, hy + (cy - hy) * spider.out); rotate(spider.angle, Offset.Zero) }) {
                    SpiderLegs.forEachIndexed { i, legs ->
                        withTransform({ rotate(if (i == 0) spider.stride else -spider.stride, Offset.Zero) }) { drawShapes(listOf(legs), colors, shown) }
                    }
                    drawShapes(SpiderBody, colors, shown)
                }
            }
        }
    }

    // Marked days
    when (day.marked) {
        Marked.Christmas -> {
            val wire = Path()
            val chase = reaction.since("lights", time, 1.6f)
            var b = 0
            for (i in 0 until LightXs.size - 1) {
                val a = LightXs[i]
                val c = LightXs[i + 1]
                val ya = underOf(a, bend) - 1f
                val yc = underOf(c, bend) - 1f
                val mx = (a + c) / 2f
                val my = (ya + yc) / 2f + 12f
                wire.moveTo(a, ya)
                wire.quadraticTo(mx, my, c, yc)
                for ((j, t) in listOf(0.3f, 0.7f).withIndex()) {
                    val x = (1 - t) * (1 - t) * a + 2 * t * (1 - t) * mx + t * t * c
                    val y = (1 - t) * (1 - t) * ya + 2 * t * (1 - t) * my + t * t * yc + 3f
                    val colour = Color(BulbColours[(i * 2 + j) % 4])
                    var alpha = 1f - 0.5f * swing(time, 4.8f, -((b * 0.37f) % 2.4f) / 4.8f)
                    if (chase != null && abs(chase - b * 0.07f - 0.25f) < 0.25f) alpha = 0.1f
                    drawCircle(colour.copy(alpha = 0.25f * alpha), 6f, Offset(x, y))
                    drawLine(LightWire, Offset(x, y - 3.6f), Offset(x, y - 2.4f), 2.4f, StrokeCap.Round)
                    drawOval(colour.copy(alpha = alpha), Offset(x - 2f, y - 2.8f), androidx.compose.ui.geometry.Size(4f, 5.6f))
                    b++
                }
            }
            drawPath(wire, LightWire, style = Stroke(1f))
            val swung = reaction.since("bauble", time, 1.8f)
            withTransform({ translate(twigEndX(), twigEndY(bend)); rotate(hanging(time, 0f, swung), Offset.Zero) }) { drawShapes(OwlArt.Bauble, colors) }
        }
        Marked.Easter -> {
            val swung = reaction.since("eggs", time, 1.8f)
            Eggs.forEachIndexed { i, e ->
                withTransform({ translate(e.x, underOf(e.x, bend) - 1f); rotate(hanging(time, i * 0.7f, swung), Offset.Zero) }) { drawShapes(egg(e), colors) }
            }
        }
        Marked.Nikolaus -> {
            val swung = reaction.since("boot", time, 1.4f)
            withTransform({ translate(BootX, topOf(BootX, bend) + 0.8f - lift); rotate(if (swung != null) damped(swung) else 0f, Offset(5f, 0f)) }) {
                drawShapes(OwlArt.Boot, colors)
            }
        }
        Marked.Halloween -> {
            val flare = reaction.since("pumpkin", time, 1f)
            val up = if (flare != null) sin(PI.toFloat() * flare) else 0f
            withTransform({ translate(PumpkinX, topOf(PumpkinX, bend) + 1f - 6f * up); scale(1f + 0.06f * up, 1f + 0.06f * up, Offset.Zero) }) {
                if (night) {
                    val glow = 0.75f + 0.25f * cos(Tau * time / 9f) + 0.4f * up
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB34D).copy(alpha = (0.45f * glow).coerceIn(0f, 1f)), Color.Transparent), Offset(0f, -12f), 30f), 30f, Offset(0f, -12f))
                }
                drawShapes(OwlArt.Pumpkin, colors)
                drawPath(path(OwlArt.PumpkinFace), if (night) Color(0xFFFFD25A) else Color(0xFF7A3A10))
            }
        }
        else -> Unit
    }

    // Visitors that perch
    when (visitor) {
        Visitor.Squirrel -> {
            val e = reaction.since("squirrel", time, 3.8f)
            val f = (e ?: 0f) / 3.8f
            val dx = if (e == null) 0f else keyframes(f, 0f to 0f, 0.1f to -110f, 0.58f to -110f, 0.68f to -40f, 0.89f to -40f, 1f to 0f)
            // Out of sight before it stops: on a wide panel it is still on the branch there.
            val shown = if (e == null) 1f else keyframes(f, 0.07f to 1f, 0.1f to 0f, 0.58f to 0f, 0.63f to 1f)
            val tailF = (time / 3.4f).mod(1f)
            val tail = keyframes(tailF, 0f to 0f, 0.7f to 0f, 0.76f to -9f, 0.82f to 5f, 0.88f to -5f, 1f to 0f)
            val nibF = (time / 2.8f).mod(1f)
            val nibble = keyframes(nibF, 0f to 0f, 0.6f to 0f, 0.66f to -1.5f, 0.72f to 0f, 0.78f to -1.5f, 0.84f to 0f, 1f to 0f)
            withTransform({ translate(SquirrelX + dx, topOf(SquirrelX, bend) + 1f - lift) }) {
                withTransform({ rotate(tail, Offset(-3f, -5f)) }) {
                    OwlArt.Squirrel[0].draw(this, colors, shown)
                    if (day.snowLies) {
                        drawPath(path(OwlArt.TailSnow), colors.year.snow, alpha = shown)
                        drawPath(path(OwlArt.TailSnow), colors.year.snowEdge, alpha = shown, style = Stroke(0.6f))
                    }
                }
                OwlArt.Squirrel[1].draw(this, colors, shown)
                withTransform({ translate(0f, nibble) }) {
                    OwlArt.Squirrel[2].draw(this, colors, shown)
                    if (day.dayOfYear >= 245) OwlArt.Squirrel[3].draw(this, colors, shown)
                }
                OwlArt.Squirrel[4].draw(this, colors, shown)
            }
        }
        Visitor.Robin, Visitor.BlueTit -> {
            val f = (time / 4.6f).mod(1f)
            var hx = keyframes(f, 0f to 0f, 0.55f to 0f, 0.6f to -5f, 0.65f to -10f, 0.8f to -10f, 0.85f to -5f, 0.9f to 0f, 1f to 0f)
            var hy = keyframes(f, 0f to 0f, 0.55f to 0f, 0.6f to -9f, 0.65f to 0f, 0.8f to 0f, 0.85f to -9f, 0.9f to 0f, 1f to 0f)
            val tiltF = (time / 3.1f).mod(1f)
            val tilt = keyframes(tiltF, 0f to 0f, 0.4f to 0f, 0.5f to -14f, 0.7f to -14f, 1f to 0f)
            reaction.since(if (visitor == Visitor.Robin) "robin" else "bluetit", time, 1.2f)?.let {
                val k = sin(PI.toFloat() * it / 1.2f)
                hx -= 6f * k
                hy -= 28f * k
            }
            withTransform({ translate(BirdX + hx, topOf(BirdX, bend) + 0.5f - lift + hy); rotate(tilt, Offset(0f, 0f)) }) {
                (if (visitor == Visitor.Robin) OwlArt.Robin else OwlArt.BlueTit)[0].draw(this, colors)
            }
        }
        Visitor.Snail -> {
            val x = snailX(hour)
            val trail = Path().apply {
                moveTo(x - 40f, topOf(x - 40f, bend) + 0.8f)
                quadraticTo(x - 24f, topOf(x - 24f, bend) + 0.5f, x - 12f, topOf(x, bend) + 0.4f)
            }
            drawPath(trail, colors.year.trail, style = Stroke(1.4f, cap = StrokeCap.Round))
            val crawl = 12f * (1f - abs((time / 40f).mod(2f) - 1f))
            val tilt = atan2(topOf(x + 6f) - topOf(x - 6f), 12f) * 180f / PI.toFloat()
            val hidden = reaction.since("snail", time, 3f)?.let { e -> keyframes(e / 3f, 0f to 1f, 0.1f to 0f, 0.9f to 0f, 1f to 1f) } ?: 1f
            withTransform({ translate(x, topOf(x, bend) + 0.6f); rotate(tilt, Offset.Zero); translate(crawl, 0f) }) {
                withTransform({ translate(-6f * (1f - hidden), 0f) }) { OwlArt.Snail[0].draw(this, colors, hidden) }
                // Hidden, the shell sinks onto the bark.
                withTransform({ translate(0f, 2.4f * (1f - hidden)) }) { OwlArt.Snail[1].draw(this, colors) }
            }
        }
        Visitor.Ladybird -> {
            val at = ladybirdPlace(day)
            val walk = -2f + 4f * swing(time, 12f)
            val fly = reaction.since("ladybird", time, 2f)?.let { sin(PI.toFloat() * it / 2f) } ?: 0f
            withTransform({ translate(at.x, at.y + sag(at.x) * bend); rotate(at.angle, Offset.Zero); translate(walk + 30f * fly, -14f * fly) }) {
                OwlArt.Ladybird[0].draw(this, colors)
            }
        }
        else -> Unit
    }
}

/** How far a hanging thing is turned: a slow sway, and a swing that dies away when tapped. */
private fun hanging(time: Float, delay: Float, swung: Float?): Float =
    if (swung != null) damped(swung) else -4f * cos(PI.toFloat() * (time + delay) / 3.6f)

private fun damped(e: Float) = 18f * sin(e * 9f) * exp(-e * 2.2f)

/** Where the perching visitors and the marked days' things are, for a tap: kind and centre, in scene units. */
fun perchedAt(day: OwlDay, night: Boolean, hour: Int): List<Pair<String, Offset>> {
    val out = ArrayList<Pair<String, Offset>>()
    when (day.visitor(night)) {
        Visitor.Squirrel -> out += "squirrel" to Offset(SquirrelX, topOf(SquirrelX) - 26f)
        Visitor.Robin -> out += "robin" to Offset(BirdX, topOf(BirdX) - 14f)
        Visitor.BlueTit -> out += "bluetit" to Offset(BirdX, topOf(BirdX) - 14f)
        Visitor.Snail -> out += "snail" to Offset(snailX(hour), topOf(snailX(hour)) - 9f)
        Visitor.Ladybird -> out += "ladybird" to ladybirdPlace(day).let { Offset(it.x, it.y) }
        Visitor.Web -> out += "web" to Offset(WebCentreX, WebCentreY - 4f)
        else -> Unit
    }
    when (day.marked) {
        Marked.Christmas -> {
            out += "bauble" to Offset(twigEndX(), twigEndY() + 20f)
            out += "lights" to Offset(120f, underOf(120f) + 8f)
        }
        Marked.Easter -> Eggs.forEach { out += "eggs" to Offset(it.x, underOf(it.x) + it.thread + 6f) }
        Marked.Nikolaus -> out += "boot" to Offset(BootX + 3f, topOf(BootX) - 16f)
        Marked.Halloween -> out += "pumpkin" to Offset(PumpkinX, topOf(PumpkinX) - 12f)
        else -> Unit
    }
    return out
}

/** The butterfly, for a tap. */
fun butterflyAt(time: Float) = Offset(butterflyX(time), butterflyY(time))

// ── In front of the owl ───────────────────────────────────────────────────

/** Rain, snow, gusts with leaves blown past, low fog, fireflies, a butterfly. */
fun DrawScope.drawWeatherFront(day: OwlDay, night: Boolean, colors: SkyColors, time: Float, view: SceneView, reaction: Reaction?) {
    val year = colors.year
    val windy = day.weather == Weather.Wind || day.weather == Weather.Storm
    val top = view.top - 20f
    val length = 490f - view.top
    if (day.weather == Weather.Rain || day.weather == Weather.Storm) {
        for (d in Rain) {
            val p = (d.phase + time / d.duration).mod(1f)
            val x = d.x - 0.06f * length * p
            val y = top + length * p
            val a = d.opacity * view.fade(x, y)
            if (a > 0.01f) drawLine(year.rain.copy(alpha = a), Offset(x, y), Offset(x - 2.6f, y + 12f), 1.1f, StrokeCap.Round)
        }
    }
    if (day.weather == Weather.Snow) {
        for (f in Snow) {
            val duration = if (windy) 6f else f.duration
            val p = (f.phase + time / duration).mod(1f)
            val x = f.x + (if (windy) -0.4f * length * p else 0f) - 7f + 14f * swing(time, 5.2f, f.sway / 2f)
            val y = top + length * p
            val a = f.opacity * view.fade(x, y)
            if (a > 0.01f) drawCircle(year.flake.copy(alpha = a), f.r, Offset(x, y))
        }
    }
    if (windy) {
        Gusts.forEachIndexed { i, y ->
            val q = (time / 4.2f + i * 1.4f / 4.2f).mod(1f)
            val a = if (q < 0.3f) q / 0.3f else 1f - (q - 0.3f) / 0.7f
            drawPath(
                path(gustPath(y)),
                year.wind.copy(alpha = year.wind.alpha * a),
                style = Stroke(1.4f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(60f, 260f), 320f * (1f - q))),
            )
        }
        if (day.leaves > 0.02f || day.dayOfYear in 271..334) {
            val leaf = path("M 0 0 C 4 -6 12 -7 18 0 C 12 7 4 6 0 0 Z")
            for (b in BlownLeaves) {
                val p = (b.phase + time / 7f).mod(1f)
                val x = 430f - 520f * p
                val y = b.y + 90f * p
                val a = view.fade(x, y)
                if (a < 0.01f) continue
                val colour = Color(0xFF000000 or leafColor(day.dayOfYear + b.jitter * 30f, false).toLong())
                withTransform({ translate(x + 10.8f, y); rotate(360f * (time / 1.4f).mod(1f), Offset.Zero); scale(1.2f, 1.2f, Offset(-9f, 0f)) }) {
                    drawPath(leaf, colour, alpha = a)
                }
            }
        }
    }
    if (day.weather == Weather.Fog) drawFogBand(FogFront, -34f * sin(Tau * time / 62f), year.fog)

    if (night && day.nightVisitor == Visitor.Fireflies) {
        val lit = reaction.since("fireflies", time, 1.5f)
        for (f in Fireflies) {
            val y = f.y - 24f + 46f * swing(time, f.drift * 2f, f.phase / 2f)
            var glow = 0.1f + 0.9f * swing(time, f.blink, f.phase).let { it * it }
            if (lit != null) glow = if (lit < 1.05f) 1f else 1f - 0.9f * (lit - 1.05f) / 0.45f
            val a = glow * view.fade(f.x, y)
            drawCircle(Brush.radialGradient(listOf(year.firefly.copy(alpha = 0.6f * a), year.firefly.copy(alpha = 0f)), Offset(f.x, y), 9f), 9f, Offset(f.x, y))
            drawCircle(year.firefly.copy(alpha = a), 1.7f, Offset(f.x, y))
        }
    }

    if (!night && day.dayVisitor == Visitor.Butterfly) {
        val settle = reaction.since("butterfly", time, 3f)
        var x = butterflyX(time)
        var y = butterflyY(time)
        var flapPeriod = 0.22f
        if (settle != null) {
            val k = keyframes(settle / 3f, 0f to 0f, 0.15f to 1f, 0.85f to 1f, 1f to 0f)
            x += (ButterflyRestX - x) * k
            y += (ButterflyRestY - y) * k
            if (k > 0.99f) flapPeriod = 0.9f
        }
        val flap = 0.25f + 0.75f * abs(cos(PI.toFloat() * time / (flapPeriod * 2f)))
        withTransform({ translate(x, y) }) {
            withTransform({ scale(flap, 1f, Offset.Zero) }) { OwlArt.Butterfly[0].draw(this, colors) }
            OwlArt.Butterfly[1].draw(this, colors)
        }
    }
}

/** Where the fireflies glow, for a tap: one spot is enough. */
val FirefliesCentre = Offset(180f, 335f)

/** The owl's snow cap, in its own units. */
val SnowCapPath: Path by lazy { PathParser().parsePathString(OwlArt.SnowCap).toPath() }

/** Where the owl looks at night when something visits, in scene units (the sky's ones lifted by [skyLift]); null for nothing in particular. */
fun watchPoint(day: OwlDay, night: Boolean, hour: Int, skyLift: Float): Offset? {
    if (!night) return null
    return when {
        day.marked == Marked.NewYear -> Offset(130f, 40f - skyLift)
        day.marked == Marked.Halloween -> Offset(250f, 40f - skyLift)
        else -> when (day.nightVisitor) {
            Visitor.Bat -> Offset(250f, 40f - skyLift)
            Visitor.Moth -> Offset(SkyLightX, SkyLightY - skyLift)
            Visitor.Fireflies -> Offset(90f, 340f)
            Visitor.Snail -> Offset(snailX(hour), 395f)
            Visitor.Web -> Offset(WebCentreX, WebCentreY)
            else -> null
        }
    }
}
