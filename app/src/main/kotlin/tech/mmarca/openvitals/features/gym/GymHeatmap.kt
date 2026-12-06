package tech.mmarca.openvitals.features.gym

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.OpenVitalsCard

/** Diario Palestra: how hard each day of the last weeks was, for the "Costanza" grid. */
object GymHeatmap {
    const val WEEKS = 16

    /** 0 rest, 1 a class only, 2 weights under 45 minutes, 3 under 75, 4 longer. */
    fun levels(sessions: List<GymSession>, today: LocalDate = LocalDate.now()): Map<LocalDate, Int> {
        val from = firstDay(today)
        return sessions.filter { !it.date.isBefore(from) && !it.date.isAfter(today) }
            .groupBy { it.date }
            .mapValues { (_, day) ->
                val minutes = day.sumOf { it.durationMinutes ?: 0L }
                when {
                    day.all { it.isClass } -> 1
                    minutes in 1..44 -> 2
                    minutes in 45..74 -> 3
                    minutes >= 75 -> 4
                    else -> 2
                }
            }
    }

    /** Monday of the first column. */
    fun firstDay(today: LocalDate): LocalDate =
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(WEEKS - 1L)
}

@Composable
internal fun GymHeatmapCard(sessions: List<GymSession>, today: LocalDate = LocalDate.now()) {
    val levels = remember(sessions, today) { GymHeatmap.levels(sessions, today) }
    val first = GymHeatmap.firstDay(today)
    val accent = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val shades = listOf(empty, accent.copy(alpha = 0.3f), accent.copy(alpha = 0.5f), accent.copy(alpha = 0.75f), accent)
    val locale = Locale.getDefault()
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            // Month names over the week where each month starts.
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(13.dp))
                (0 until GymHeatmap.WEEKS).forEach { w ->
                    val monday = first.plusWeeks(w.toLong())
                    val label = if (w == 0 || monday.month != monday.minusWeeks(1).month) {
                        monday.plusDays(6).month.getDisplayName(TextStyle.SHORT, locale)
                    } else {
                        ""
                    }
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, modifier = Modifier.weight(1f))
                }
            }
            DayOfWeek.entries.forEach { dow ->
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        dow.getDisplayName(TextStyle.NARROW, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(13.dp),
                    )
                    (0 until GymHeatmap.WEEKS).forEach { w ->
                        val day = first.plusWeeks(w.toLong()).plusDays((dow.value - 1).toLong())
                        val color = if (day.isAfter(today)) Color.Transparent else shades[levels[day] ?: 0]
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(3.dp))
                                .background(color),
                        )
                    }
                }
            }
            Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val trained = levels.count { it.value > 0 }
                Text(
                    stringResource(R.string.gym_heatmap_days, trained, GymHeatmap.WEEKS),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(stringResource(R.string.gym_heatmap_less), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                shades.forEach { c -> Box(Modifier.padding(horizontal = 1.dp).size(10.dp).clip(RoundedCornerShape(2.dp)).background(c)) }
                Text(stringResource(R.string.gym_heatmap_more), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
