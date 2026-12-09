package io.github.numynox.nexus.vibilia.ui.logbook

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.numynox.nexus.core.ui.NexusFormat
import io.github.numynox.nexus.core.ui.components.SectionHeader
import io.github.numynox.nexus.core.ui.theme.tabular
import io.github.numynox.nexus.vibilia.data.DrivePeriod
import io.github.numynox.nexus.vibilia.ui.common.Tag
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Which drives the logbook lists, as the web log does. */
object RecentDrives {
    /** How far back the logbook asks for drives. */
    const val DAYS = 14L

    /** Fewer than this only when there are not this many drives at all. */
    const val MIN = 3

    /** The start of the oldest drive the logbook can list. */
    fun since(now: Instant): Instant = now.minusSeconds(DAYS * 86_400L)

    /** Newest first: every drive that ended today, and at least the last [MIN]. */
    fun pick(drives: List<DrivePeriod>, today: LocalDate, zone: ZoneId): List<DrivePeriod> {
        val newestFirst = drives.sortedByDescending { it.startedAt }
        val fromToday = newestFirst.count { it.endedAt.atZone(zone).toLocalDate() == today }
        return newestFirst.take(maxOf(MIN, fromToday))
    }
}

/** The last drives, several phones' reports merged into one; under the "Distance driven" graph. */
@Composable
fun RecentDrivesList(drives: List<DrivePeriod>, modifier: Modifier = Modifier) {
    if (drives.isEmpty()) return
    Column(modifier.fillMaxWidth()) {
        SectionHeader("Recent drives")
        drives.forEach { drive ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${NexusFormat.date(drive.startedAt)}, ${NexusFormat.time(drive.startedAt)} – ${NexusFormat.time(drive.endedAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                if (drive.reporterCount > 1) Tag("${drive.reporterCount} phones", MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.size(8.dp))
                Text(NexusFormat.duration(drive.hours), style = MaterialTheme.typography.labelLarge.tabular())
            }
        }
    }
}
