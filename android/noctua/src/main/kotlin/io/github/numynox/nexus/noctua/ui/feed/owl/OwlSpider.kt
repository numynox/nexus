package io.github.numynox.nexus.noctua.ui.feed.owl

/*
 * The tiny spider of the web. It lives under the bark at the web's upper left
 * corner, comes out to sit in the middle for a few seconds every so often,
 * and hurries there when the web is tapped: something may be caught. It looks
 * left and right, finds nothing, and goes home. lib/owlSpider.ts holds the same.
 */

/** Where the spider is: [out] from 0 (hidden) to 1 (the web's middle), heading [angle] degrees. */
data class SpiderPose(val out: Float, val angle: Float) {
    /** How far its legs are swung, in degrees: they step as it moves and rest when it does. */
    val stride: Float get() = 9f * kotlin.math.sin(out * 44f)
}

/** Hidden, heading along its thread for the middle. */
val SpiderHome = SpiderPose(0f, 30f)

/** How long its answer to a tap takes, in seconds. */
private const val SpiderHunt = 6.6f

private fun patrol(time: Float): SpiderPose {
    val t = time.mod(40f)
    return SpiderPose(
        keyframes(t, 0f to 0f, 8f to 0f, 11f to 1f, 17f to 1f, 20.5f to 0f, 40f to 0f),
        keyframes(t, 0f to 30f, 10.6f to 30f, 11.4f to 90f, 16.2f to 90f, 17f to 210f, 20.5f to 210f, 20.6f to 30f, 40f to 30f),
    )
}

/** The spider at [time], [since] seconds after the last tap on its web, which found it at [from]; or never tapped. */
fun spiderAt(time: Float, since: Float? = null, from: SpiderPose = SpiderHome): SpiderPose {
    if (since == null) return patrol(time)
    if (since >= SpiderHunt) return patrol(since - SpiderHunt)
    return SpiderPose(
        keyframes(since, 0.3f to from.out, 0.9f to 1f, 4.6f to 1f, SpiderHunt to 0f),
        keyframes(since, 0f to from.angle, 0.3f to 30f, 1.2f to 30f, 1.5f to -5f, 2.1f to -5f, 2.5f to 65f, 3.1f to 65f, 3.5f to 30f, 4f to 30f, 4.6f to 210f, 6.6f to 210f),
    )
}

/** Its legs, in two sets that swing against each other, and its body; head towards +x. */
val SpiderLegs = listOf(
    ArtShape("M 1.8 1.1 Q 4 3.4 6.6 2.4 M 0.4 1.4 Q -0.6 4.4 -2.2 5.8 M 1.2 -1.4 Q 2.4 -4.6 4.4 -5.4 M -0.2 -1.2 Q -3 -4 -6.2 -4.4", stroke = "#a5683a", width = 0.7f),
    ArtShape("M 1.2 1.4 Q 2.4 4.6 4.4 5.4 M -0.2 1.2 Q -3 4 -6.2 4.4 M 1.8 -1.1 Q 4 -3.4 6.6 -2.4 M 0.4 -1.4 Q -0.6 -4.4 -2.2 -5.8", stroke = "#a5683a", width = 0.7f),
)
val SpiderBody = listOf(
    ArtShape("M -5.9 0 A 3.3 2.7 0 1 0 0.7 0 A 3.3 2.7 0 1 0 -5.9 0 Z", fill = "#b06a35"),
    ArtShape("M -4.6 0 L -0.8 0 M -2.7 -1.3 L -2.7 1.3", stroke = "#f3e4d0", width = 0.7f),
    ArtShape("M -0.5 0 A 2 1.8 0 1 0 3.5 0 A 2 1.8 0 1 0 -0.5 0 Z", fill = "#8a5128"),
    ArtShape("M 1.7 -0.85 A 0.8 0.8 0 1 0 3.3 -0.85 A 0.8 0.8 0 1 0 1.7 -0.85 Z M 1.7 0.85 A 0.8 0.8 0 1 0 3.3 0.85 A 0.8 0.8 0 1 0 1.7 0.85 Z", fill = "#ffffff"),
    ArtShape("M 2.4 -0.8 A 0.4 0.4 0 1 0 3.2 -0.8 A 0.4 0.4 0 1 0 2.4 -0.8 Z M 2.4 0.8 A 0.4 0.4 0 1 0 3.2 0.8 A 0.4 0.4 0 1 0 2.4 0.8 Z", fill = "#141414"),
)
