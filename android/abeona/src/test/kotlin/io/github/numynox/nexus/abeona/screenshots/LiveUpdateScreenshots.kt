package io.github.numynox.nexus.abeona.screenshots

import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.numynox.nexus.abeona.data.Trip
import io.github.numynox.nexus.abeona.domain.Position
import io.github.numynox.nexus.abeona.domain.TravelSignals
import io.github.numynox.nexus.abeona.live.LiveCompanion
import io.github.numynox.nexus.abeona.live.OnboardStatus
import io.github.numynox.nexus.abeona.live.companionStatus
import io.github.numynox.nexus.core.testing.shotWidget
import java.time.Instant
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Android 16's Live Update on the trip to grandma's: the journey as the
 * notification's progress bar (ProgressStyle), rides and the change as long
 * as they take, with fewer lines.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = ScreenshotApplication::class, qualifiers = "w412dp-h915dp-xxhdpi", sdk = [36])
class LiveUpdateScreenshots {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val t0 = Instant.now().truncatedTo(ChronoUnit.HOURS)
    private fun at(m: Long) = t0.plus(m, ChronoUnit.MINUTES)
    private val trip = grandmaTrip(t0).let { t -> t.copy(ticketPath = "h/t/ticket.pdf", legs = listOf(t.legs[0].copy(coach = "24", seats = "66"), t.legs[1])) }

    private fun ongoing(minutes: Long, signals: TravelSignals = TravelSignals(), onboard: OnboardStatus? = null, journey: Trip = trip): Notification {
        LiveCompanion.createChannels(context)
        val now = at(minutes)
        return LiveCompanion.ongoing(context, journey.id, companionStatus(journey, now, 15, signals, onboard), now.minusSeconds(40), now, ticket = true)
    }

    private fun shot(name: String, minutes: Long, signals: TravelSignals = TravelSignals(), onboard: OnboardStatus? = null, background: Int = android.graphics.Color.WHITE, journey: Trip = trip) =
        shotWidget(notificationViews(context, ongoing(minutes, signals, onboard, journey), background), 380, 200, name)

    /** The ICE 16 min late into Würzburg, after the RE 10 has left; the RE itself on time. */
    private val impossible = trip.copy(
        legs = listOf(
            trip.legs[0].copy(to = trip.legs[0].to.copy(current = at(84).toString())),
            trip.legs[1].copy(to = trip.legs[1].to.copy(current = trip.legs[1].to.planned)),
        ),
    )

    @Test
    fun theJourneyIsTheBar() {
        val notification = ongoing(46)
        assertEquals(Notification.ProgressStyle::class.java.name, notification.extras.getString(Notification.EXTRA_TEMPLATE))
        assertTrue("promotion requested", notification.extras.getBoolean("android.requestPromotedOngoing"))
        assertEquals(listOf("Ticket", "Stop"), notification.actions.map { it.title.toString() })
    }

    @Test fun atTheStation() = shot("44i-live-update-at-the-station", 2, TravelSignals(position = Position(50.1068, 8.6630, 0.0, 10.0)))

    @Test fun onBoard() = shot(
        "44j-live-update-on-board", 46, TravelSignals(onboardLegIndex = 0),
        OnboardStatus("ICE Portal", "ICE", "25", 247.0, 49.94, 9.50, "Würzburg Hbf", at(75), "4", at(46)),
    )

    @Test fun missed() = shot("44k-live-update-missed", 86, TravelSignals(position = Position(49.8018, 9.9355, 0.0, 10.0)))

    /** Changing at Würzburg, a tight change: the station's badge in the change's gap instead of the train's. */
    @Test fun changing() = shot("44l-live-update-changing", 77)

    /** Before leaving: the station's badge waits at the start; the way to the station is not on the bar. */
    @Test fun beforeLeaving() = shot("44m-live-update-before-leaving", -25)

    /** An impossible change: the late ICE in watch, no gap before the RE, a red point on the boundary. */
    @Test fun impossibleChange() = shot("44o-live-update-impossible", 46, TravelSignals(onboardLegIndex = 0), journey = impossible)

    @Test
    @Config(qualifiers = "w412dp-h915dp-night-xxhdpi")
    fun impossibleChangeDark() = shot("44p-live-update-impossible-dark", 46, TravelSignals(onboardLegIndex = 0), background = 0xFF2B2B2B.toInt(), journey = impossible)

    /** The dark shade: the badges in the night colours, still clear of the bar. */
    @Test
    @Config(qualifiers = "w412dp-h915dp-night-xxhdpi")
    fun onBoardDark() = shot(
        "44n-live-update-on-board-dark", 46, TravelSignals(onboardLegIndex = 0),
        OnboardStatus("ICE Portal", "ICE", "25", 247.0, 49.94, 9.50, "Würzburg Hbf", at(75), "4", at(46)),
        background = 0xFF2B2B2B.toInt(),
    )
}
