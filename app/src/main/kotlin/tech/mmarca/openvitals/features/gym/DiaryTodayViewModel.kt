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
) {
    val upNext: List<UpNext> by lazy { UpNextList.build(plan, health, day) }
}

/** Diario Palestra: the week plan and the Salute dates behind "Prossimamente". */
@HiltViewModel
class DiaryTodayViewModel @Inject constructor(
    private val healthStore: HealthStore,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiaryTodayUiState(plan = WeekPlanPrefs.load(context)))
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

    fun savePlan(plan: WeekPlan) {
        WeekPlanPrefs.save(context, plan)
        _uiState.update { it.copy(plan = plan) }
    }
}
