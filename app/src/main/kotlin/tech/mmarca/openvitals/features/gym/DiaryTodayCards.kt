package tech.mmarca.openvitals.features.gym

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.insights.ReadinessState
import tech.mmarca.openvitals.domain.model.SleepData
import tech.mmarca.openvitals.domain.model.SleepStage
import tech.mmarca.openvitals.domain.model.sleepSessionHasReliableStages
import tech.mmarca.openvitals.features.readiness.DailyReadinessViewModel
import tech.mmarca.openvitals.features.sleep.sleepStageLabel
import tech.mmarca.openvitals.features.sleep.stageColor
import tech.mmarca.openvitals.ui.components.OpenVitalsCard

/**
 * Diario Palestra: the "Oggi" panel at the top of the gym page and of the soft home.
 * Readiness and last night's sleep come from the app's own readiness screen; "Prossimamente"
 * joins the week plan with the Salute dates.
 */
@Composable
internal fun DiaryTodayPanel(
    readiness: DailyReadinessViewModel = hiltViewModel(),
    today: DiaryTodayViewModel = hiltViewModel(),
) {
    val readinessState by readiness.uiState.collectAsStateWithLifecycle()
    val todayState by today.uiState.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    // The Salute tab may have changed a visit meanwhile: reading its file is cheap.
    LaunchedEffect(Unit) { today.reload() }
    if (editing) {
        WeekPlanDialog(todayState.plan, onSave = { today.savePlan(it); editing = false }, onDismiss = { editing = false })
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DiarySectionHeader(stringResource(R.string.diary_today_title))
        ReadinessSleepCard(
            state = readinessState.insight?.state,
            score = readinessState.insight?.score,
            sleep = readinessState.data?.sleep,
            sleepScore = readinessState.data?.sleepScore?.score?.takeIf { it > 0 },
        )
        DiarySectionHeader(stringResource(R.string.diary_upnext_title)) {
            IconButton(onClick = { editing = true }) {
                Icon(Icons.Outlined.EditCalendar, contentDescription = stringResource(R.string.diary_week_title))
            }
        }
        UpNextCard(todayState.upNext, todayState.day)
    }
}

@Composable
private fun ReadinessSleepCard(state: ReadinessState?, score: Int?, sleep: SleepData?, sleepScore: Int?) {
    val time = remember { DateTimeFormatter.ofPattern("HH:mm") }
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DiaryRing(
                    progress = (score ?: 0) / 100f,
                    color = readinessColor(state),
                    label = score?.toString() ?: "—",
                )
                Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(stringResource(R.string.diary_readiness), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(readinessLabel(state)), style = MaterialTheme.typography.titleMedium, fontWeight = figureWeight())
                }
            }
            if (sleep == null || sleep.durationMs <= 0) {
                DiaryNote(stringResource(R.string.diary_sleep_none))
                return@Column
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.diary_sleep_last), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        stringResource(R.string.diary_sleep_hours, sleep.durationHours.diaryDecimal()),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = figureWeight(),
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    sleepScore?.let {
                        Text(stringResource(R.string.diary_sleep_score, it), style = MaterialTheme.typography.titleSmall)
                    }
                    val zone = ZoneId.systemDefault()
                    Text(
                        sleep.startTime.atZone(zone).format(time) + " → " + sleep.endTime.atZone(zone).format(time),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (sleepSessionHasReliableStages(sleep)) {
                CompactHypnogram(sleep, time)
                StageTiles(sleep.stages)
            }
        }
    }
}

private val STAGE_TILES = listOf(
    setOf(SleepStage.STAGE_DEEP) to SleepStage.STAGE_DEEP,
    setOf(SleepStage.STAGE_LIGHT, SleepStage.STAGE_SLEEPING) to SleepStage.STAGE_LIGHT,
    setOf(SleepStage.STAGE_REM) to SleepStage.STAGE_REM,
    setOf(SleepStage.STAGE_AWAKE, SleepStage.STAGE_AWAKE_IN_BED) to SleepStage.STAGE_AWAKE,
)

/** Deep, light, REM and awake: time and share of the night, two by two so the names fit. */
@Composable
private fun StageTiles(stages: List<SleepStage>) {
    val total = stages.filter { it.stageType != SleepStage.STAGE_OUT_OF_BED }.sumOf { it.durationMs }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        STAGE_TILES.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (types, shown) ->
                    val ms = stages.filter { it.stageType in types }.sumOf { it.durationMs }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(stageColor(shown)))
                        Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(sleepStageLabel(shown), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            Text(minutesText(ms / 60_000), style = MaterialTheme.typography.titleSmall, fontWeight = figureWeight())
                        }
                        Text("${ms * 100 / total} %", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Order of the rows in the small hypnogram, top to bottom. */
private val HYPNO_ROWS = listOf(
    setOf(SleepStage.STAGE_AWAKE, SleepStage.STAGE_AWAKE_IN_BED),
    setOf(SleepStage.STAGE_REM),
    setOf(SleepStage.STAGE_LIGHT, SleepStage.STAGE_SLEEPING),
    setOf(SleepStage.STAGE_DEEP),
)

/** The night in a strip of four rows: a block per stage, start and end time under it. */
@Composable
private fun CompactHypnogram(sleep: SleepData, time: DateTimeFormatter) {
    val stages = remember(sleep) { sleep.stages.filter { it.durationMs > 0 }.sortedBy { it.startTime } }
    val track = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    val start = sleep.startTime.toEpochMilli()
    val span = (sleep.endTime.toEpochMilli() - start).coerceAtLeast(1)
    val zone = ZoneId.systemDefault()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(modifier = Modifier.fillMaxWidth().height(84.dp)) {
            val rowH = size.height / HYPNO_ROWS.size
            val bar = rowH * 0.7f
            val radius = androidx.compose.ui.geometry.CornerRadius(bar / 3, bar / 3)
            HYPNO_ROWS.indices.forEach { i ->
                drawRoundRect(
                    track,
                    topLeft = androidx.compose.ui.geometry.Offset(0f, i * rowH + (rowH - bar) / 2),
                    size = androidx.compose.ui.geometry.Size(size.width, bar),
                    cornerRadius = radius,
                )
            }
            stages.forEach { st ->
                val row = HYPNO_ROWS.indexOfFirst { st.stageType in it }
                if (row < 0) return@forEach
                val x0 = size.width * (st.startTime.toEpochMilli() - start) / span
                val x1 = size.width * (st.endTime.toEpochMilli() - start) / span
                drawRoundRect(
                    stageColor(HYPNO_ROWS[row].first()),
                    topLeft = androidx.compose.ui.geometry.Offset(x0, row * rowH + (rowH - bar) / 2),
                    size = androidx.compose.ui.geometry.Size((x1 - x0).coerceAtLeast(2f), bar),
                    cornerRadius = radius,
                )
            }
        }
        Row {
            Text(sleep.startTime.atZone(zone).format(time), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(sleep.endTime.atZone(zone).format(time), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun minutesText(minutes: Long): String = if (minutes >= 60) "${minutes / 60} h ${minutes % 60}" else "$minutes min"

/** A ring with the number in the middle. */
@Composable
private fun DiaryRing(progress: Float, color: Color, label: String) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(64.dp)) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2
            val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = figureWeight())
    }
}

private fun readinessColor(state: ReadinessState?): Color = when (state) {
    ReadinessState.READY -> Color(0xFF3FA66B)
    ReadinessState.MODERATE -> Color(0xFF4C7BF4)
    ReadinessState.RECOVER -> Color(0xFFF0A23B)
    ReadinessState.REST -> Color(0xFFE0645C)
    else -> Color(0xFF90A4AE)
}

private fun readinessLabel(state: ReadinessState?): Int = when (state) {
    ReadinessState.READY -> R.string.diary_readiness_ready
    ReadinessState.MODERATE -> R.string.diary_readiness_moderate
    ReadinessState.RECOVER -> R.string.diary_readiness_recover
    ReadinessState.REST -> R.string.diary_readiness_rest
    else -> R.string.diary_readiness_unknown
}

@Composable
private fun UpNextCard(items: List<UpNext>, today: LocalDate) {
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (items.isEmpty()) {
                DiaryNote(stringResource(R.string.diary_upnext_empty))
                return@Column
            }
            items.forEach { item -> UpNextRow(item, today) }
        }
    }
}

@Composable
private fun UpNextRow(item: UpNext, today: LocalDate) {
    val locale = Locale.getDefault()
    val (icon, tint, text) = when (item) {
        is UpNext.Planned -> Triple(Icons.Outlined.FitnessCenter, MaterialTheme.colorScheme.primary, item.text)
        is UpNext.Visit -> Triple(
            Icons.Outlined.EventAvailable,
            Color(0xFF3FA66B),
            listOfNotNull(stringResource(item.visit.type.label), item.visit.provider?.takeIf { it.isNotBlank() }).joinToString(" · "),
        )
        is UpNext.Check -> Triple(
            Icons.Outlined.HealthAndSafety,
            if (item.state.status == CheckStatus.OVERDUE) MaterialTheme.colorScheme.error else Color(0xFFF0A23B),
            stringResource(
                if (item.state.status == CheckStatus.OVERDUE) R.string.diary_upnext_check_overdue else R.string.diary_upnext_check_soon,
                item.state.check.name?.takeIf { it.isNotBlank() } ?: stringResource(item.state.check.type.label),
            ),
        )
    }
    val whenText = when (item) {
        is UpNext.Check -> item.state.next?.takeIf { it.isAfter(today) }?.format(DateTimeFormatter.ofPattern("d MMM", locale)).orEmpty()
        else -> when (item.date) {
            today -> stringResource(R.string.diary_upnext_today)
            today.plusDays(1) -> stringResource(R.string.diary_upnext_tomorrow)
            else -> item.date.format(DateTimeFormatter.ofPattern("EEE d MMM", locale))
        } + ((item as? UpNext.Visit)?.visit?.time?.let { " · " + it.format(DateTimeFormatter.ofPattern("HH:mm")) } ?: "")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 12.dp), maxLines = 2)
        Text(whenText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The usual week, one field per day. */
@Composable
private fun WeekPlanDialog(plan: WeekPlan, onSave: (WeekPlan) -> Unit, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(plan) }
    val locale = Locale.getDefault()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.diary_week_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.diary_week_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DayOfWeek.entries.forEach { day ->
                    OutlinedTextField(
                        value = draft.days[day].orEmpty(),
                        onValueChange = { draft = draft.with(day, it) },
                        label = { Text(day.getDisplayName(TextStyle.FULL, locale).replaceFirstChar { it.titlecase(locale) }) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }) { Text(stringResource(R.string.body_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.body_cancel)) } },
    )
}
