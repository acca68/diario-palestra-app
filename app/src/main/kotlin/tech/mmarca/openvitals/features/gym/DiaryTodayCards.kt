package tech.mmarca.openvitals.features.gym

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.ui.text.font.FontWeight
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
    lastTrained: Map<MuscleGroup, LocalDate> = emptyMap(),
    /** Sessions recorded today (Hevy, the watch, classes): they win over the plan. */
    doneToday: List<GymSession> = emptyList(),
    /** Every session, for the sentences drawn from your data. */
    sessions: List<GymSession> = emptyList(),
    readiness: DailyReadinessViewModel = hiltViewModel(),
    today: DiaryTodayViewModel = hiltViewModel(),
) {
    val readinessState by readiness.uiState.collectAsStateWithLifecycle()
    val todayState by today.uiState.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    var editingDay by remember { mutableStateOf<LocalDate?>(null) }
    var editingBattery by remember { mutableStateOf(false) }
    if (editingBattery) {
        BodyBatteryDialog(
            current = todayState.todayBattery,
            onSave = { value -> today.setBodyBattery(todayState.day, value); editingBattery = false },
            onDismiss = { editingBattery = false },
        )
    }
    editingDay?.let { day ->
        DayChangeDialog(
            day = day,
            current = todayState.plan.forDate(day),
            changed = day in todayState.plan.overrides,
            onSave = { text -> today.setDay(day, text); editingDay = null },
            onDismiss = { editingDay = null },
        )
    }
    // The Salute tab may have changed a visit meanwhile: reading its file is cheap.
    LaunchedEffect(Unit) { today.reload() }
    if (editing) {
        WeekPlanDialog(
            plan = todayState.plan,
            cycleStart = todayState.cycleStart,
            today = todayState.day,
            onSave = { plan, start -> today.savePlan(plan, start); editing = false },
            onDismiss = { editing = false },
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DiarySectionHeader(stringResource(R.string.diary_today_title))
        val sleep = readinessState.data?.sleep
        val verdict = DiaryCoach.verdict(
            plan = todayState.plan.forDate(todayState.day),
            readiness = readinessState.insight?.score,
            readinessLevel = when (readinessState.insight?.state) {
                ReadinessState.READY -> ReadinessLevel.HIGH
                ReadinessState.MODERATE -> ReadinessLevel.MID
                ReadinessState.RECOVER, ReadinessState.REST -> ReadinessLevel.LOW
                else -> null
            },
            sleepHours = sleep?.takeIf { it.durationMs > 0 }?.durationHours,
            lastTrained = lastTrained,
            cycle = todayState.cycle,
            today = todayState.day,
            bodyBattery = todayState.todayBattery,
            rough = todayState.rough,
        )
        val doneTitles = doneToday.map { it.displayTitle() }
        val todayPlan = todayState.plan.forDate(todayState.day)
        val restDay = DiaryCoach.isRest(todayPlan)
        val habits = DiaryHabits.build(
            proteinG = readinessState.data?.proteinGrams,
            proteinTarget = todayState.proteinTarget,
            steps = readinessState.data?.steps,
            stepsTarget = todayState.stepsTarget,
            trainedToday = doneToday.isNotEmpty(),
            restDay = restDay,
            manual = todayState.habitsDone,
            rough = todayState.rough,
        )
        DiaryHeadlineText(
            DiaryHeadline.build(todayPlan, doneTitles, restDay, habits, todayState.rough, sleep?.takeIf { it.durationMs > 0 }?.durationHours),
        )
        VerdictCard(todayState.plan.forDate(todayState.day), doneTitles, verdict, todayState.cycle, onSetCycle = { editing = true }, onChangeToday = { editingDay = todayState.day })
        ReadinessSleepCard(
            state = readinessState.insight?.state,
            score = readinessState.insight?.score,
            sleep = readinessState.data?.sleep,
            sleepScore = readinessState.data?.sleepScore?.score?.takeIf { it > 0 },
            bodyBattery = todayState.todayBattery,
            onEditBattery = { editingBattery = true },
        )
        HabitsCard(habits, todayState.rough, onToggle = today::toggleHabit, onRough = today::setRough)
        BedChallengeCard(todayState.bed)
        val insights = remember(sessions, todayState.nights, todayState.bodyBattery) {
            DiaryInsights.build(sessions, todayState.nights, todayState.bodyBattery, todayState.day)
        }
        InsightsCard(insights)
        DiarySectionHeader(stringResource(R.string.diary_upnext_title)) {
            IconButton(onClick = { editing = true }) {
                Icon(Icons.Outlined.EditCalendar, contentDescription = stringResource(R.string.diary_week_title))
            }
        }
        UpNextCard(todayState.upNext, todayState.day, doneTitles) { editingDay = it }
    }
}

private fun verdictColor(v: Verdict): Color = when (v) {
    Verdict.PUSH -> Color(0xFF3FA66B)
    Verdict.NORMAL -> Color(0xFF4C7BF4)
    Verdict.RECOVER -> Color(0xFFF0A23B)
    Verdict.REST -> Color(0xFF90A4AE)
}

/** "Spingi", "Normale", "Recupera" or "Riposo", with today's plan, the week of the block and the reasons. */
@Composable
private fun VerdictCard(
    plan: String,
    done: List<String>,
    verdict: DailyVerdict,
    cycle: CyclePosition?,
    onSetCycle: () -> Unit,
    onChangeToday: () -> Unit,
) {
    val isDone = done.isNotEmpty()
    val color = if (isDone) Color(0xFF3FA66B) else verdictColor(verdict.verdict)
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.clip(CircleShape).background(color).padding(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    Text(
                        stringResource(if (isDone) R.string.coach_done else verdict.verdict.label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
                Text(
                    text = if (isDone) done.joinToString(" + ") else plan.ifBlank { stringResource(R.string.coach_no_plan) },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(start = 12.dp).clickable(enabled = !isDone, onClick = onChangeToday),
                    maxLines = 2,
                )
            }
            if (isDone && plan.isNotBlank() && done.none { it.equals(plan, ignoreCase = true) }) {
                Text(
                    stringResource(R.string.coach_done_instead, plan),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (cycle != null) {
                Text(
                    stringResource(R.string.coach_cycle_now, cycle.number, stringResource(cycle.week.label)) +
                        " · " + stringResource(cycle.week.advice),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    stringResource(R.string.coach_cycle_offer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable(onClick = onSetCycle).padding(vertical = 4.dp),
                )
            }
            if (verdict.muscles.isNotEmpty()) {
                Text(
                    stringResource(R.string.coach_muscles_today, verdict.muscles.map { stringResource(it.labelRes) }.joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            verdict.reasons.forEach { r ->
                Row(verticalAlignment = Alignment.Top) {
                    Text("•", style = MaterialTheme.typography.bodyMedium, color = color, modifier = Modifier.width(14.dp))
                    Text(stringResource(r.text, *r.args.toTypedArray()), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun ReadinessSleepCard(
    state: ReadinessState?,
    score: Int?,
    sleep: SleepData?,
    sleepScore: Int?,
    bodyBattery: Int?,
    onEditBattery: () -> Unit,
) {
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
                // Garmin's Body Battery, typed by hand: tap to type or change it.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onEditBattery).padding(4.dp),
                ) {
                    DiaryRing(
                        progress = (bodyBattery ?: 0) / 100f,
                        color = batteryColor(bodyBattery),
                        label = bodyBattery?.toString() ?: "+",
                    )
                    Text(
                        stringResource(R.string.diary_battery_short),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (bodyBattery == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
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
private fun UpNextCard(items: List<UpNext>, today: LocalDate, doneToday: List<String>, onChangeDay: (LocalDate) -> Unit) {
    OpenVitalsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (items.isEmpty()) {
                DiaryNote(stringResource(R.string.diary_upnext_empty))
                return@Column
            }
            items.forEach { item ->
                // Today's plan line shows what was actually done, once something is recorded.
                val shown = if (item is UpNext.Planned && item.date == today && doneToday.isNotEmpty()) {
                    item.copy(text = doneToday.joinToString(" + "))
                } else {
                    item
                }
                val done = item is UpNext.Planned && item.date == today && doneToday.isNotEmpty()
                Box(modifier = if (item is UpNext.Planned) Modifier.clickable { onChangeDay(item.date) } else Modifier) {
                    UpNextRow(shown, today, done)
                }
            }
        }
    }
}

@Composable
private fun UpNextRow(item: UpNext, today: LocalDate, done: Boolean = false) {
    val locale = Locale.getDefault()
    val (icon, tint, text) = when (item) {
        is UpNext.Planned -> if (done) {
            Triple(Icons.Outlined.CheckCircle, Color(0xFF3FA66B), item.text)
        } else {
            Triple(Icons.Outlined.FitnessCenter, MaterialTheme.colorScheme.primary, item.text)
        }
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
private fun WeekPlanDialog(
    plan: WeekPlan,
    cycleStart: LocalDate?,
    today: LocalDate,
    onSave: (WeekPlan, LocalDate?) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(plan) }
    var start by remember { mutableStateOf(cycleStart) }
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
                // The 4-week block: Adatta, Spingi, Spingi, Scarica.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.coach_cycle_title), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.coach_cycle_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = start != null,
                        onCheckedChange = { on -> start = if (on) DiaryCoach.weekStart(today) else null },
                    )
                }
                DiaryCoach.cycle(start, today)?.let { pos ->
                    Text(
                        stringResource(R.string.coach_cycle_now, pos.number, stringResource(pos.week.label)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (pos.number != 1) {
                        TextButton(onClick = { start = DiaryCoach.weekStart(today) }) {
                            Text(stringResource(R.string.coach_cycle_restart))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft, start) }) { Text(stringResource(R.string.body_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.body_cancel)) } },
    )
}

/** Changes what is planned on one day only: "today I did classes instead of the trainer". */
@Composable
private fun DayChangeDialog(day: LocalDate, current: String, changed: Boolean, onSave: (String?) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current) }
    val locale = Locale.getDefault()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(day.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale)).replaceFirstChar { it.titlecase(locale) }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.coach_day_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (changed) {
                    TextButton(onClick = { onSave(null) }) { Text(stringResource(R.string.coach_day_reset)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim()) }) { Text(stringResource(R.string.body_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.body_cancel)) } },
    )
}

private fun batteryColor(value: Int?): Color = when {
    value == null -> Color(0xFF90A4AE)
    value < DiaryCoach.BATTERY_LOW -> Color(0xFFF0A23B)
    value < DiaryCoach.BATTERY_GOOD -> Color(0xFF4C7BF4)
    else -> Color(0xFF3FA66B)
}

/** Types this morning's Body Battery from Garmin Connect; blank clears it. */
@Composable
private fun BodyBatteryDialog(current: Int?, onSave: (Int?) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current?.toString().orEmpty()) }
    val parsed = BodyBatteryLog.parse(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.diary_battery_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.diary_battery_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() }.take(3) },
                    singleLine = true,
                    isError = parsed.isFailure,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { parsed.getOrNull().let(onSave) }, enabled = parsed.isSuccess) { Text(stringResource(R.string.body_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.body_cancel)) } },
    )
}
