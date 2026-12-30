package tech.mmarca.openvitals.features.gym

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.SportsGymnastics
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.OpenVitalsCard

private val Up = Color(0xFF3FA66B)
private val Down = Color(0xFFF0A23B)

/**
 * "Prossima settimana": the seven days of the plan, and for each weights day the exercises
 * of last time with the weight to use next. A button copies the week to paste to Claude.
 */
@Composable
internal fun DiaryNextWeekCard(sessions: List<GymSession>, today: DiaryTodayViewModel = hiltViewModel()) {
    val state by today.uiState.collectAsStateWithLifecycle()
    val light = remember(state.nights, state.bodyBattery, state.cycle, state.day) {
        DiaryNextWeek.lightReason(state.nights, state.bodyBattery, state.cycle, state.day)
    }
    val days = remember(state.plan, sessions, state.day, light) { DiaryNextWeek.build(state.plan, sessions, state.day, light != null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val day = days.firstOrNull { it.date.toString() == selected }
        ?: days.firstOrNull { it.exercises.isNotEmpty() }
        ?: days.first()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val locale = Locale.getDefault()

    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.next_week_from, days.first().date.format(DateTimeFormatter.ofPattern("d MMM", locale))),
                style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                days.forEach { d -> DayChip(d, d == day, light != null, Modifier.weight(1f)) { selected = d.date.toString() } }
            }
            light?.let {
                Text(
                    stringResource(
                        when (it) {
                            LightReason.DELOAD -> R.string.next_week_light_deload
                            LightReason.SLEEP -> R.string.next_week_light_sleep
                            LightReason.BATTERY -> R.string.next_week_light_battery
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Down,
                )
            }
            DayDetail(day, locale)
            Text(
                stringResource(R.string.next_week_rule, DiaryNextWeek.TOP_REPS, DiaryNextWeek.LOW_REPS),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = {
                    clipboard.setText(
                        AnnotatedString(DiaryNextWeek.copyText(days, sessions, state.nights, state.bodyBattery, state.day, light)),
                    )
                    Toast.makeText(context, R.string.next_week_copied, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.next_week_copy), modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun DayChip(day: NextDay, selected: Boolean, light: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ups = day.exercises.count { it.change == Change.UP }
    val downs = day.exercises.count { it.change == Change.DOWN }
    val badge = when {
        day.rest -> ""
        !day.weights -> ""
        day.exercises.isEmpty() -> "—"
        light -> "−1"
        ups > 0 -> "+$ups"
        downs > 0 -> "−$downs"
        else -> "="
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(if (day.weights) colors.primaryContainer else colors.surfaceVariant)
            .then(if (selected) Modifier.border(BorderStroke(2.dp, colors.primary), MaterialTheme.shapes.medium) else Modifier)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
    ) {
        Text(
            day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
        Icon(
            imageVector = dayIcon(day),
            contentDescription = day.plan.ifBlank { stringResource(R.string.next_week_rest) },
            tint = if (day.weights) colors.onPrimaryContainer else colors.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Text(
            badge,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = when {
                badge.startsWith("+") -> Up
                badge.startsWith("−") -> Down
                else -> colors.onSurfaceVariant
            },
        )
    }
}

/** One icon a day: legs, upper body, course, trainer, rest. */
private fun dayIcon(day: NextDay): androidx.compose.ui.graphics.vector.ImageVector {
    val t = day.plan.lowercase(Locale.ROOT)
    return when {
        day.rest -> Icons.Outlined.Hotel
        "trainer" in t || "dinamic" in t || "pt" in t.split(' ', '–', '-') -> Icons.Outlined.SportsGymnastics
        "corso" in t || "class" in t -> Icons.Outlined.Groups
        "gamb" in t || "leg" in t -> Icons.AutoMirrored.Outlined.DirectionsRun
        day.weights -> Icons.Outlined.FitnessCenter
        else -> Icons.Outlined.Event
    }
}

@Composable
private fun DayDetail(day: NextDay, locale: Locale) {
    val title = day.date.format(DateTimeFormatter.ofPattern("EEEE d MMM", locale)).replaceFirstChar { it.titlecase(locale) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$title · ${day.plan.ifBlank { stringResource(R.string.coach_no_plan) }}", style = MaterialTheme.typography.titleSmall)
        when {
            day.rest -> Note(stringResource(R.string.next_week_rest_note))
            !day.weights -> Note(stringResource(R.string.next_week_not_weights))
            day.from == null -> Note(stringResource(R.string.next_week_no_source))
            else -> {
                Note(
                    stringResource(
                        R.string.next_week_source,
                        day.from.date.format(DateTimeFormatter.ofPattern("d MMM", locale)),
                        day.from.displayTitle(),
                    ),
                )
                day.exercises.forEach { e -> ExerciseRow(e) }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ExerciseRow(e: NextExercise) {
    val color = when (e.change) {
        Change.UP -> Up
        Change.DOWN -> Down
        Change.SAME -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(e.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sets = "${e.nextSets}×${e.reps ?: "?"}" + if (e.nextSets < e.sets) " · " + stringResource(R.string.next_week_one_set_less) else ""
            Text(sets, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val weight = when {
            e.kg == null -> stringResource(R.string.next_week_one_more_rep)
            e.change == Change.SAME -> "${e.kg.kg()} kg"
            else -> "${e.kg.kg()} → ${e.nextKg?.kg()} kg"
        }
        Text(weight, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = color)
    }
}
