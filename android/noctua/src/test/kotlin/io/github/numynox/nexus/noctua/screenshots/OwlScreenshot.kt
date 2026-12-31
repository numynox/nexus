package io.github.numynox.nexus.noctua.screenshots

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.numynox.nexus.core.ui.theme.NexusTheme
import io.github.numynox.nexus.core.ui.theme.ThemeMode
import io.github.numynox.nexus.noctua.ui.NoctuaPalette
import io.github.numynox.nexus.noctua.ui.feed.EndOfFeed
import io.github.numynox.nexus.noctua.ui.feed.EndPull
import io.github.numynox.nexus.noctua.ui.feed.owl.OwlDay
import io.github.numynox.nexus.noctua.ui.feed.owl.Visitor
import io.github.numynox.nexus.noctua.ui.feed.owl.Weather
import io.github.numynox.nexus.noctua.ui.feed.owl.owlDay
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The owl at the end of the feed at a fixed time, by night and by day, in
 * both themes: it is drawn on the app's own background, so each of the four
 * has to work. The app's own run only ever sees the evening
 * (ScreenshotApplication's clock).
 *
 * Then the owl's year (owl/OwlYear.kt), each with its day pinned to show one
 * thing: the seasons, the weather, the visitors, the marked days. The dark
 * theme gets most of them, as it matters most; it is the harder case too,
 * with everything drawn on a dark background.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = ScreenshotApplication::class, qualifiers = "w412dp-h915dp-xxhdpi")
class OwlScreenshot {
    @get:Rule
    val compose = createComposeRule()

    private val zone = ZoneId.of("Europe/Berlin")
    private val day = LocalDate.of(2026, 10, 27)

    private fun shot(now: ZonedDateTime, mode: ThemeMode, name: String, owlDay: OwlDay? = null, after: Long = 4_000) {
        compose.setContent {
            NexusTheme(NoctuaPalette, themeMode = mode) {
                Surface {
                    EndOfFeed(
                        empty = true,
                        pull = remember { EndPull(300f) {} },
                        refreshing = false,
                        refreshes = 0,
                        now = now,
                        onRefresh = {},
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        // The 27 October's own roll unless pinned, so the first four stay as they were.
                        owlDay = owlDay ?: owlDay(day).copy(weather = Weather.Clear, dayVisitor = null, nightVisitor = null),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(after)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/app/$name.png")
    }

    @Test
    fun nightLight() = shot(day.atTime(21, 40).atZone(zone), ThemeMode.Light, "41-owl-night-light")

    @Test
    fun nightDark() = shot(day.atTime(21, 40).atZone(zone), ThemeMode.Dark, "42-owl-night-dark")

    @Test
    fun dayLight() = shot(day.atTime(13, 5).atZone(zone), ThemeMode.Light, "43-owl-day-light")

    @Test
    fun dayDark() = shot(day.atTime(13, 5).atZone(zone), ThemeMode.Dark, "44-owl-day-dark")

    // ── The owl's year ──────────────────────────────────────────────────────

    private fun night(date: LocalDate) = date.atTime(21, 40).atZone(zone)
    private fun noon(date: LocalDate) = date.atTime(13, 5).atZone(zone)
    private fun on(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d)

    @Test
    fun snowNightDark() = on(2027, 1, 14).let {
        shot(night(it), ThemeMode.Dark, "45-owl-snow-night-dark", owlDay(it).copy(weather = Weather.Snow, snowLies = true, nightVisitor = null))
    }

    @Test
    fun snowNightLight() = on(2027, 1, 14).let {
        shot(night(it), ThemeMode.Light, "46-owl-snow-night-light", owlDay(it).copy(weather = Weather.Snow, snowLies = true, nightVisitor = null))
    }

    @Test
    fun frostRobinDayDark() = on(2027, 2, 3).let {
        shot(noon(it), ThemeMode.Dark, "47-owl-frost-robin-day-dark", owlDay(it).copy(weather = Weather.Clear, snowLies = false, frost = true, dayVisitor = Visitor.Robin))
    }

    @Test
    fun blossomBlueTitDayDark() = on(2027, 4, 2).let {
        shot(noon(it), ThemeMode.Dark, "48-owl-blossom-bluetit-day-dark", owlDay(it).copy(weather = Weather.Clear, dayVisitor = Visitor.BlueTit))
    }

    @Test
    fun rainSnailNightDark() = on(2027, 4, 26).let {
        shot(night(it), ThemeMode.Dark, "49-owl-rain-snail-night-dark", owlDay(it).copy(weather = Weather.Rain, nightVisitor = Visitor.Snail))
    }

    @Test
    fun firefliesNightDark() = on(2027, 6, 24).let {
        shot(night(it), ThemeMode.Dark, "50-owl-fireflies-night-dark", owlDay(it).copy(weather = Weather.Clear, nightVisitor = Visitor.Fireflies))
    }

    @Test
    fun stormNightDark() = on(2027, 7, 19).let {
        shot(night(it), ThemeMode.Dark, "51-owl-storm-night-dark", owlDay(it).copy(weather = Weather.Storm, nightVisitor = null))
    }

    @Test
    fun butterflyDayLight() = on(2027, 7, 3).let {
        shot(noon(it), ThemeMode.Light, "52-owl-butterfly-day-light", owlDay(it).copy(weather = Weather.Clear, dayVisitor = Visitor.Butterfly))
    }

    @Test
    fun fogWebNightDark() = on(2027, 9, 21).let {
        shot(night(it), ThemeMode.Dark, "53-owl-fog-web-night-dark", owlDay(it).copy(weather = Weather.Fog, nightVisitor = Visitor.Web))
    }

    @Test
    fun windSquirrelDayDark() = on(2027, 10, 14).let {
        shot(noon(it), ThemeMode.Dark, "54-owl-wind-squirrel-day-dark", owlDay(it).copy(weather = Weather.Wind, dayVisitor = Visitor.Squirrel))
    }

    @Test
    fun batNightDark() = on(2027, 10, 2).let {
        shot(night(it), ThemeMode.Dark, "55-owl-bat-night-dark", owlDay(it).copy(weather = Weather.Clear, nightVisitor = Visitor.Bat))
    }

    @Test
    fun halloweenNightDark() = on(2027, 10, 31).let {
        shot(night(it), ThemeMode.Dark, "56-owl-halloween-night-dark", owlDay(it).copy(weather = Weather.Clear))
    }

    @Test
    fun nikolausDayDark() = on(2026, 12, 6).let {
        shot(noon(it), ThemeMode.Dark, "57-owl-nikolaus-day-dark", owlDay(it).copy(weather = Weather.Cloudy, snowLies = false, frost = false))
    }

    @Test
    fun christmasNightDark() = on(2026, 12, 24).let {
        shot(night(it), ThemeMode.Dark, "58-owl-christmas-night-dark", owlDay(it).copy(weather = Weather.Snow, snowLies = true, frost = false))
    }

    @Test
    fun christmasNightLight() = on(2026, 12, 24).let {
        shot(night(it), ThemeMode.Light, "59-owl-christmas-night-light", owlDay(it).copy(weather = Weather.Snow, snowLies = true, frost = false))
    }

    @Test
    fun newYearNightDark() = on(2026, 12, 31).let {
        shot(night(it), ThemeMode.Dark, "60-owl-new-year-night-dark", owlDay(it).copy(weather = Weather.Clear))
    }

    @Test
    fun frostedWebNightDark() = on(2027, 1, 20).let {
        shot(night(it), ThemeMode.Dark, "62-owl-frosted-web-night-dark", owlDay(it).copy(weather = Weather.Fog, snowLies = false, frost = true, nightVisitor = Visitor.Web))
    }

    @Test
    fun easterDayDark() = on(2027, 3, 28).let {
        shot(noon(it), ThemeMode.Dark, "61-owl-easter-day-dark", owlDay(it).copy(weather = Weather.Clear))
    }

    @Test
    fun ladybirdEarlySpringDayDark() = on(2027, 3, 20).let {
        shot(noon(it), ThemeMode.Dark, "63-owl-ladybird-early-spring-day-dark", owlDay(it).copy(weather = Weather.Clear, snowLies = false, dayVisitor = Visitor.Ladybird))
    }

    @Test
    fun mothNightLight() = on(2027, 7, 3).let {
        shot(night(it), ThemeMode.Light, "64-owl-moth-night-light", owlDay(it).copy(weather = Weather.Clear, nightVisitor = Visitor.Moth))
    }

    /** A panel no taller than the scene, as on most phones under the app's bars: the clouds and the bauble must still be whole. */
    @Test
    @Config(qualifiers = "w360dp-h560dp-xxhdpi")
    fun christmasSmallPhoneNightDark() = on(2026, 12, 24).let {
        shot(night(it), ThemeMode.Dark, "65-owl-christmas-small-phone-night-dark", owlDay(it).copy(weather = Weather.Snow, snowLies = true, frost = false))
    }

    /** Late enough for the spider to have come out to the middle of its web. */
    @Test
    fun spiderNightDark() = on(2027, 9, 25).let {
        shot(night(it), ThemeMode.Dark, "66-owl-spider-night-dark", owlDay(it).copy(weather = Weather.Clear, nightVisitor = Visitor.Web), after = 14_000)
    }
}
