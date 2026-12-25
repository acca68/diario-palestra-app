package tech.mmarca.openvitals.features.gym

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.OpenVitalsCard

private val DoneGreen = Color(0xFF3FA66B)
private val LateAmber = Color(0xFFF0A23B)

/** "Gambe fatte. Mancano 2 abitudini su 3." at the top of "Oggi". */
@Composable
internal fun DiaryHeadlineText(sentences: List<Reason>) {
    val parts = sentences.map { r -> stringResource(r.text, *r.args.toTypedArray()) }
    Text(
        text = parts.joinToString(" "),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
    )
}

/** The three habits of the day, ticked by the data or by hand, and the "Rough day?" chip. */
@Composable
internal fun HabitsCard(habits: List<Habit>, rough: Boolean, onToggle: (HabitKind) -> Unit, onRough: (Boolean) -> Unit) {
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.habits_title, habits.count { it.done }, habits.size),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = rough,
                    onClick = { onRough(!rough) },
                    label = { Text(stringResource(if (rough) R.string.rough_on else R.string.rough_ask)) },
                )
            }
            habits.forEach { h -> HabitRow(h) { onToggle(h.kind) } }
            Text(
                stringResource(if (rough) R.string.rough_hint_on else R.string.habits_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HabitRow(habit: Habit, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(vertical = 4.dp),
    ) {
        Icon(
            if (habit.done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (habit.done) DoneGreen else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(
                when (habit.kind) {
                    HabitKind.PROTEIN -> R.string.habit_protein
                    HabitKind.STEPS -> R.string.habit_steps
                    HabitKind.TRAINING -> R.string.habit_training
                },
            ),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
        val progress = when {
            habit.manual -> stringResource(R.string.habit_by_hand)
            habit.target != null && habit.kind == HabitKind.PROTEIN ->
                stringResource(R.string.habit_progress_g, (habit.value ?: 0.0).roundToInt(), habit.target.roundToInt())
            habit.target != null && habit.kind == HabitKind.STEPS ->
                stringResource(R.string.habit_progress_steps, (habit.value ?: 0.0).roundToInt(), habit.target.roundToInt())
            habit.kind == HabitKind.PROTEIN -> stringResource(R.string.habit_no_target)
            else -> ""
        }
        if (progress.isNotEmpty()) {
            Text(progress, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "In bed by 23": night X of 7, the last seven mornings as dots, the rounds completed. */
@Composable
internal fun BedChallengeCard(bed: BedChallenge) {
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Bedtime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(stringResource(R.string.bed_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        stringResource(R.string.bed_night_of, bed.night, 7),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = figureWeight(),
                    )
                }
                if (bed.completed > 0) {
                    Text(
                        stringResource(R.string.bed_completed, bed.completed),
                        style = MaterialTheme.typography.bodySmall,
                        color = DoneGreen,
                    )
                }
            }
            // Progress in the round: 7 steps.
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(7) { i ->
                    Box(
                        modifier = Modifier.weight(1f).height(8.dp).clip(CircleShape)
                            .background(if (i < bed.night) DoneGreen else MaterialTheme.colorScheme.surfaceVariant),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.bed_last_week), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                bed.week.forEach { onTime ->
                    val mod = Modifier.size(12.dp).clip(CircleShape)
                    Box(
                        modifier = when (onTime) {
                            true -> mod.background(DoneGreen)
                            false -> mod.background(LateAmber)
                            null -> mod.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        },
                    )
                }
            }
            Text(
                stringResource(
                    when (bed.lastNightOnTime) {
                        true -> R.string.bed_last_on_time
                        false -> R.string.bed_last_late
                        null -> R.string.bed_last_none
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Dai tuoi dati": sentences computed from your own sessions, nights and Body Battery. */
@Composable
internal fun InsightsCard(insights: List<Reason>) {
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.insights_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp))
            }
            if (insights.isEmpty()) {
                Text(stringResource(R.string.insights_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            insights.forEach { r ->
                Row(verticalAlignment = Alignment.Top) {
                    Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(14.dp))
                    Text(stringResource(r.text, *r.args.toTypedArray()), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
