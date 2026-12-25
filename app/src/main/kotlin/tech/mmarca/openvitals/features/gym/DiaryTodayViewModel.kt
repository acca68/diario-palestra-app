package tech.mmarca.openvitals.features.gym

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tech.mmarca.openvitals.data.repository.contract.DailyGoalPreferences
import tech.mmarca.openvitals.data.repository.contract.SleepRepository
import tech.mmarca.openvitals.domain.insights.MetricDailyGoalKey

@Immutable
data class DiaryTodayUiState(
    val plan: WeekPlan = WeekPlan(),
    val health: HealthData = HealthData(),
    val day: LocalDate = LocalDate.now(),
    val cycleStart: LocalDate? = null,
    val bodyBattery: Map<LocalDate, Int> = emptyMap(),
    val nights: List<Night> = emptyList(),
    val bedStart: LocalDate = LocalDate.now(),
    val rough: Boolean = false,
    val habitsDone: Set<HabitKind> = emptySet(),
    /** The nutritionist's protein, or the app's daily goal when no plan is set. */
    val proteinTarget: Double? = null,
    val stepsTarget: Double = MetricDailyGoalKey.STEPS.defaultValue,
) {
    val todayBattery: Int? get() = bodyBattery[day]
    val upNext: List<UpNext> by lazy { UpNextList.build(plan, health, day) }
    val cycle: CyclePosition? by lazy { DiaryCoach.cycle(cycleStart, day) }
    val bed: BedChallenge by lazy { DiaryNights.challenge(nights, bedStart, day) }
}

/** Diario Palestra: the week plan, the Salute dates, the nights and the habits behind "Oggi". */
@HiltViewModel
class DiaryTodayViewModel @Inject constructor(
    private val healthStore: HealthStore,
    private val sleepRepository: SleepRepository,
    private val nutritionStore: NutritionStore,
    private val goals: DailyGoalPreferences,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DiaryTodayUiState(
            plan = WeekPlanPrefs.load(context),
            cycleStart = WeekPlanPrefs.loadCycleStart(context),
            bodyBattery = WeekPlanPrefs.loadBodyBattery(context),
        ),
    )
    val uiState: StateFlow<DiaryTodayUiState> = _uiState.asStateFlow()

    init {
        reload()
    }

    /** Reads the Salute file, the nights and the plan targets again, e.g. back from another tab or on a new day. */
    fun reload() {
        viewModelScope.launch {
            val today = LocalDate.now()
            val health = runCatching { healthStore.load() }.getOrDefault(HealthData())
            val sleeps = runCatching { sleepRepository.loadSleepSessions(today.minusDays(NIGHT_DAYS), today) }.getOrDefault(emptyList())
            val plan = runCatching { nutritionStore.load() }.getOrDefault(emptyList())
                .filter { it.proteinG != null }.maxByOrNull { it.date }
            val protein = plan?.proteinG ?: runCatching { goals.dailyGoalFor(MetricDailyGoalKey.PROTEIN_GRAMS) }.getOrNull()
            val steps = runCatching { goals.dailyGoalFor(MetricDailyGoalKey.STEPS) }.getOrDefault(MetricDailyGoalKey.STEPS.defaultValue)
            _uiState.update {
                it.copy(
                    health = health,
                    day = today,
                    nights = DiaryNights.nights(sleeps),
                    bedStart = WeekPlanPrefs.loadBedStart(context, today),
                    rough = WeekPlanPrefs.loadRoughDay(context, today),
                    habitsDone = WeekPlanPrefs.loadHabitsDone(context, today),
                    proteinTarget = protein,
                    stepsTarget = steps,
                )
            }
        }
    }

    /** Changes the plan of one day only; null puts the usual weekday back. */
    fun setDay(date: LocalDate, text: String?) {
        val plan = _uiState.value.plan.withOverride(date, text, LocalDate.now())
        WeekPlanPrefs.save(context, plan)
        _uiState.update { it.copy(plan = plan) }
    }

    /** Today's Body Battery from Garmin; null clears it. */
    fun setBodyBattery(date: LocalDate, value: Int?) {
        val values = BodyBatteryLog.with(_uiState.value.bodyBattery, date, value, LocalDate.now())
        WeekPlanPrefs.saveBodyBattery(context, values)
        _uiState.update { it.copy(bodyBattery = values) }
    }

    fun setRough(rough: Boolean) {
        WeekPlanPrefs.saveRoughDay(context, _uiState.value.day, rough)
        _uiState.update { it.copy(rough = rough) }
    }

    /** Ticks or unticks a habit by hand for today. */
    fun toggleHabit(kind: HabitKind) {
        val done = _uiState.value.habitsDone.let { if (kind in it) it - kind else it + kind }
        WeekPlanPrefs.saveHabitsDone(context, _uiState.value.day, done)
        _uiState.update { it.copy(habitsDone = done) }
    }

    fun savePlan(plan: WeekPlan, cycleStart: LocalDate?) {
        WeekPlanPrefs.save(context, plan)
        WeekPlanPrefs.saveCycleStart(context, cycleStart)
        _uiState.update { it.copy(plan = plan, cycleStart = cycleStart) }
    }

    private companion object {
        const val NIGHT_DAYS = 120L
    }
}
