package tech.mmarca.openvitals.features.gym

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.ui.components.OpenVitalsCard

internal fun Double.kg(): String {
    val rounded = (this * 10).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString().replace('.', ',')
}

@Composable
internal fun GymCalendarCard(
    month: YearMonth,
    sessionsByDay: Map<LocalDate, List<GymSession>>,
    selectedDay: LocalDate?,
    trainerDays: Set<LocalDate>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (LocalDate) -> Unit,
) {
    val locale = Locale.getDefault()
    val today = LocalDate.now()
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPreviousMonth) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = stringResource(R.string.gym_previous_month))
                }
                Text(
                    text = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
                        .replaceFirstChar { it.titlecase(locale) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onNextMonth, enabled = month < YearMonth.now()) {
                    Icon(Icons.Outlined.ChevronRight, contentDescription = stringResource(R.string.gym_next_month))
                }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                DayOfWeek.values().forEach { day ->
                    Text(
                        text = day.getDisplayName(TextStyle.SHORT, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            val offset = month.atDay(1).dayOfWeek.value - 1
            val cells = offset + month.lengthOfMonth()
            val rows = (cells + 6) / 7
            for (r in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (c in 0 until 7) {
                        val dayNumber = r * 7 + c - offset + 1
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                            if (dayNumber in 1..month.lengthOfMonth()) {
                                val date = month.atDay(dayNumber)
                                GymCalendarDay(
                                    date = date,
                                    sessions = sessionsByDay[date].orEmpty(),
                                    isToday = date == today,
                                    isSelected = date == selectedDay,
                                    withTrainer = date in trainerDays,
                                    isFuture = date.isAfter(today),
                                    onClick = { onSelectDay(date) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GymCalendarDay(
    date: LocalDate,
    sessions: List<GymSession>,
    isToday: Boolean,
    isSelected: Boolean,
    isFuture: Boolean,
    withTrainer: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val trained = sessions.isNotEmpty()
    val gym = sessions.any { !it.isClass }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .then(if (trained) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 3.dp),
    ) {
        var circle = Modifier.size(34.dp).clip(CircleShape)
        circle = when {
            gym -> circle.background(colors.primary)
            trained -> circle.background(colors.primaryContainer)
            isToday -> circle.border(1.5.dp, colors.primary, CircleShape)
            else -> circle
        }
        if (withTrainer) circle = circle.border(2.5.dp, colors.tertiary, CircleShape)
        if (isSelected) circle = circle.border(2.dp, colors.onSurface, CircleShape)
        Box(modifier = circle, contentAlignment = Alignment.Center) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (trained || isToday) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    gym -> colors.onPrimary
                    trained -> colors.onPrimaryContainer
                    isToday -> colors.primary
                    isFuture -> colors.onSurface.copy(alpha = 0.35f)
                    else -> colors.onSurface
                },
            )
        }
        // An icon for the kind of day (legs, upper body, course, trainer) instead of a cut title.
        val kind = DiaryDayKind.of(sessions, withTrainer)
        Box(modifier = Modifier.padding(top = 3.dp).size(16.dp), contentAlignment = Alignment.Center) {
            if (kind != null) {
                Icon(
                    imageVector = kind.icon,
                    contentDescription = (sessions.firstOrNull { !it.isClass } ?: sessions.first()).displayTitle(),
                    tint = if (withTrainer) colors.tertiary else colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** The session's name: its own title, else the watch activity (Yoga, HIIT…) for a course. */
@Composable
internal fun GymSession.displayTitle(): String = title.ifBlank {
    activityType?.let { tech.mmarca.openvitals.features.activity.exerciseTypeLabel(it) }
        ?: stringResource(R.string.gym_session_untitled)
}

/**
 * A session as one compact row: date badge, title, minutes, sets and kcal, the trainer chip on top.
 * A tap opens it on the exercises.
 */
@Composable
internal fun GymSessionCard(
    session: GymSession,
    withTrainer: Boolean = false,
    trainerName: String = "",
    onToggleTrainer: (() -> Unit)? = null,
    startExpanded: Boolean = false,
) {
    val locale = Locale.getDefault()
    var expanded by androidx.compose.runtime.saveable.rememberSaveable(session.key) { mutableStateOf(startExpanded) }
    val colors = MaterialTheme.colorScheme
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Date badge: day and month.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(colors.primaryContainer)
                        .padding(top = 6.dp),
                ) {
                    Text(
                        text = session.date.dayOfMonth.toString(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.onPrimaryContainer,
                    )
                    Text(
                        text = session.date.format(DateTimeFormatter.ofPattern("MMM", locale)).trimEnd('.'),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onPrimaryContainer,
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = session.displayTitle(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    val sets = session.exercises.sumOf { it.sets.size }
                    val meta = buildList {
                        add(session.start.format(DateTimeFormatter.ofPattern("EEE HH:mm", locale)))
                        session.durationMinutes?.let { add(stringResource(R.string.gym_minutes, it)) }
                        if (sets > 0) add(stringResource(R.string.gym_sets_count, sets))
                        session.caloriesKcal?.let { add(stringResource(R.string.gym_kcal, it.roundToInt())) }
                    }
                    Text(
                        text = meta.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
                if (onToggleTrainer != null && !session.isClass) {
                    FilterChip(
                        selected = withTrainer,
                        onClick = onToggleTrainer,
                        label = { Text(if (withTrainer) trainerName.ifBlank { stringResource(R.string.trainer_title) } else stringResource(R.string.gym_trainer_chip)) },
                        leadingIcon = if (withTrainer) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else {
                            null
                        },
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = stringResource(if (expanded) R.string.gym_session_close else R.string.gym_session_open),
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            if (expanded) {
                session.activityType?.let { type ->
                    Text(
                        text = tech.mmarca.openvitals.features.activity.exerciseTypeLabel(type).uppercase(),
                        style = DiaryType.smallLabel,
                        color = colors.tertiary,
                    )
                }
                val extra = buildList {
                    session.averageHeartRateBpm?.let { add(stringResource(R.string.gym_bpm, it)) }
                    if (session.volumeKg > 0) add(stringResource(R.string.gym_volume, session.volumeKg.roundToInt()))
                }
                if (extra.isNotEmpty()) {
                    Text(text = extra.joinToString("  ·  "), style = MaterialTheme.typography.labelMedium, color = colors.primary)
                }
                if (session.exercises.isEmpty() && !session.isClass) {
                    Text(
                        text = stringResource(R.string.gym_session_no_sets),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                session.exercises.forEach { exercise -> ExerciseLine(exercise) }
            }
        }
    }
}

@Composable
private fun ExerciseLine(exercise: ImportedExercise) {
    val label = exercise.setsLabel()
    if (label.length <= SHORT_SETS_LABEL) {
        Row {
            Text(text = exercise.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(end = 8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
        }
    } else {
        // A long list of sets goes under the name, or it squeezes the name into a column.
        Column {
            Text(text = exercise.name, style = MaterialTheme.typography.bodyMedium)
            Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Up to this many characters the sets fit beside the exercise name. */
private const val SHORT_SETS_LABEL = 18

internal fun ImportedExercise.setsLabel(): String {
    if (isCardio) {
        return sets.joinToString(", ") { set ->
            listOfNotNull(
                set.seconds?.let { if (it >= 60) "${(it + 30) / 60} min" else "$it s" },
                set.km?.let { "${it.kg()} km" },
            ).joinToString(" · ")
        }
    }
    if (sets.isEmpty()) return ""
    // Sets in a row with the same weight go together: "43 kg: 12, 10, 10, 10 · 4×10 @ 50 kg".
    val groups = mutableListOf<MutableList<ImportedSet>>()
    sets.forEach { set ->
        val last = groups.lastOrNull()
        if (last != null && last.first().kg == set.kg) last += set else groups += mutableListOf(set)
    }
    return groups.joinToString(" · ") { group ->
        val kg = group.first().kg?.takeIf { it > 0 }?.kg()
        val reps = group.map { it.reps?.toString() ?: "?" }
        when {
            reps.distinct().size == 1 -> "${group.size}×${reps.first()}" + (kg?.let { " @ $it kg" } ?: "")
            kg != null -> "$kg kg: " + reps.joinToString(", ")
            else -> reps.joinToString(", ")
        }
    }
}

@Composable
internal fun GymProgressCard(
    exercises: List<String>,
    selected: String?,
    points: List<GymProgressPoint>,
    onSelect: (String) -> Unit,
) {
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (exercises.isEmpty()) {
                Text(
                    text = stringResource(R.string.gym_progress_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                exercises.forEach { name ->
                    FilterChip(
                        selected = name == selected,
                        onClick = { onSelect(name) },
                        label = { Text(name, maxLines = 1) },
                    )
                }
            }
            Text(
                text = stringResource(R.string.gym_progress_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (points.isNotEmpty()) {
                val best = points.maxBy { it.oneRepMaxKg }
                val dateFormat = remember { DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()) }
                Text(
                    text = stringResource(R.string.gym_progress_best, best.oneRepMaxKg.kg(), best.date.format(dateFormat)),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                GymProgressChart(points)
                Row {
                    Text(
                        text = points.first().date.format(dateFormat),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = points.last().date.format(dateFormat),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun GymProgressChart(points: List<GymProgressPoint>, unit: String = "kg") {
    val line = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val minValue = points.minOf { it.oneRepMaxKg }
    val maxValue = points.maxOf { it.oneRepMaxKg }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier.height(160.dp).padding(end = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("${maxValue.kg()} $unit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${minValue.kg()} $unit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Canvas(modifier = Modifier.weight(1f).height(160.dp)) {
            val pad = 8.dp.toPx()
            val first = points.first().date.toEpochDay().toFloat()
            val span = (points.last().date.toEpochDay() - points.first().date.toEpochDay()).toFloat().coerceAtLeast(1f)
            val range = (maxValue - minValue).toFloat().coerceAtLeast(1f)
            fun x(p: GymProgressPoint) =
                if (points.size == 1) size.width / 2 else pad + (p.date.toEpochDay() - first) / span * (size.width - 2 * pad)
            fun y(p: GymProgressPoint) = pad + (1f - ((p.oneRepMaxKg - minValue).toFloat() / range)) * (size.height - 2 * pad)
            drawLine(grid, Offset(0f, pad), Offset(size.width, pad), strokeWidth = 1f)
            drawLine(grid, Offset(0f, size.height - pad), Offset(size.width, size.height - pad), strokeWidth = 1f)
            val path = Path()
            points.forEachIndexed { i, p ->
                if (i == 0) path.moveTo(x(p), y(p)) else path.lineTo(x(p), y(p))
            }
            if (points.size > 1) drawPath(path, line, style = Stroke(width = 2.5.dp.toPx()))
            points.forEachIndexed { i, p ->
                drawCircle(line, radius = if (i == points.lastIndex) 5.dp.toPx() else 3.dp.toPx(), center = Offset(x(p), y(p)))
            }
        }
    }
}
