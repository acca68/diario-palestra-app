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

@Immutable
data class DiaryTodayUiState(
    val plan: WeekPlan = WeekPlan(),
    val health: HealthData = HealthData(),
    val day: LocalDate = LocalDate.now(),
    val cycleStart: LocalDate? = null,
    val bodyBattery: Map<LocalDate, Int> = emptyMap(),
) {
    val todayBattery: Int? get() = bodyBattery[day]
    val upNext: List<UpNext> by lazy { UpNextList.build(plan, health, day) }
    val cycle: CyclePosition? by lazy { DiaryCoach.cycle(cycleStart, day) }
}

/** Diario Palestra: the week plan and the Salute dates behind "Prossimamente". */
@HiltViewModel
class DiaryTodayViewModel @Inject constructor(
    private val healthStore: HealthStore,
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

    /** Reads the Salute file again (cheap), e.g. back from the Salute tab or on a new day. */
    fun reload() {
        viewModelScope.launch {
            val health = runCatching { healthStore.load() }.getOrDefault(HealthData())
            _uiState.update { it.copy(health = health, day = LocalDate.now()) }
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

    fun savePlan(plan: WeekPlan, cycleStart: LocalDate?) {
        WeekPlanPrefs.save(context, plan)
        WeekPlanPrefs.saveCycleStart(context, cycleStart)
        _uiState.update { it.copy(plan = plan, cycleStart = cycleStart) }
    }
}
