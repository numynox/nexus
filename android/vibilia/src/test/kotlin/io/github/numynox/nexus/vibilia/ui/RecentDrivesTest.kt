package io.github.numynox.nexus.vibilia.ui

import io.github.numynox.nexus.vibilia.data.DrivePeriod
import io.github.numynox.nexus.vibilia.ui.logbook.RecentDrives
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentDrivesTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.parse("2026-12-09")

    private fun drive(start: String, minutes: Long = 30) =
        Instant.parse(start).let { DrivePeriod(it, it.plusSeconds(minutes * 60)) }

    @Test
    fun `at least three, newest first, even from earlier days`() {
        val drives = listOf(
            drive("2026-12-05T08:00:00Z"),
            drive("2026-12-09T07:00:00Z"),
            drive("2026-12-07T08:00:00Z"),
            drive("2026-12-06T08:00:00Z"),
        )
        val picked = RecentDrives.pick(drives, today, zone)
        assertEquals(listOf("2026-12-09T07:00:00Z", "2026-12-07T08:00:00Z", "2026-12-06T08:00:00Z"), picked.map { it.startedAt.toString() })
    }

    @Test
    fun `every drive of today, when there are more than three`() {
        val drives = (6..10).map { drive("2026-12-09T%02d:00:00Z".format(it)) } + drive("2026-12-08T08:00:00Z")
        assertEquals(5, RecentDrives.pick(drives, today, zone).size)
    }

    @Test
    fun `a drive that ran past midnight counts as today's`() {
        val drives = listOf(drive("2026-12-08T23:50:00Z", 20)) + (1..3).map { drive("2026-12-09T0$it:00:00Z") }
        assertEquals(4, RecentDrives.pick(drives, today, zone).size)
    }

    @Test
    fun `fewer than three when there are no more`() {
        assertEquals(1, RecentDrives.pick(listOf(drive("2026-12-01T08:00:00Z")), today, zone).size)
    }
}
