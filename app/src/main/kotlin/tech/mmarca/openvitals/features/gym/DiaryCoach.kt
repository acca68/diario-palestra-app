package tech.mmarca.openvitals.features.gym

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import tech.mmarca.openvitals.R

/** Diario Palestra: the four weeks of a training block, Apollo-style. */
enum class CycleWeek(@param:StringRes val label: Int, @param:StringRes val advice: Int) {
    ADAPT(R.string.coach_week_adapt, R.string.coach_week_adapt_advice),
    PUSH(R.string.coach_week_push, R.string.coach_week_push_advice),
    PUSH_HARD(R.string.coach_week_push, R.string.coach_week_push_hard_advice),
    DELOAD(R.string.coach_week_deload, R.string.coach_week_deload_advice),
}

/** Where today falls in the block that started on [start] (a Monday): week 1 to 4. */
@Immutable
data class CyclePosition(val week: CycleWeek, val number: Int)

/** Readiness in three steps: the app's "Meglio recuperare" and "Riposo" are LOW. */
enum class ReadinessLevel { LOW, MID, HIGH }

enum class Verdict(@param:StringRes val label: Int) {
    PUSH(R.string.coach_verdict_push),
    NORMAL(R.string.coach_verdict_normal),
    RECOVER(R.string.coach_verdict_recover),
    REST(R.string.coach_verdict_rest),
}

/** One reason behind the verdict: a string and its arguments. */
@Immutable
data class Reason(@param:StringRes val text: Int, val args: List<Any> = emptyList())

@Immutable
data class DailyVerdict(val verdict: Verdict, val reasons: List<Reason>, val muscles: List<MuscleGroup>)

object DiaryCoach {

    const val BATTERY_LOW = 35
    const val BATTERY_GOOD = 60

    /** Monday of the week that holds [day]. */
    fun weekStart(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun cycle(start: LocalDate?, today: LocalDate): CyclePosition? {
        start ?: return null
        val weeks = ChronoUnit.WEEKS.between(weekStart(start), weekStart(today))
        if (weeks < 0) return null
        val index = (weeks % 4).toInt()
        return CyclePosition(CycleWeek.entries[index], index + 1)
    }

    /** The muscle groups a plan line names: "Pesi – Gambe", "Parte alta", "Petto e tricipiti". */
    fun musclesOf(plan: String): List<MuscleGroup> {
        val text = plan.lowercase()
        val found = linkedSetOf<MuscleGroup>()
        KEYWORDS.forEach { (words, groups) -> if (words.any { it in text }) found += groups }
        return found.toList()
    }

    private val LEGS = listOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES)
    private val UPPER = listOf(MuscleGroup.CHEST, MuscleGroup.LATS, MuscleGroup.SHOULDERS, MuscleGroup.BICEPS, MuscleGroup.TRICEPS)

    private val KEYWORDS = listOf(
        listOf("gamb", "leg", "lower", "inferior") to LEGS,
        listOf("parte alta", "upper", "superior") to UPPER,
        listOf("full", "total body", "tutto il corpo") to (UPPER + LEGS),
        listOf("petto", "chest") to listOf(MuscleGroup.CHEST),
        listOf("schiena", "dorsal", "back") to listOf(MuscleGroup.LATS, MuscleGroup.TRAPS),
        listOf("spall", "shoulder") to listOf(MuscleGroup.SHOULDERS),
        listOf("bicip", "bicep", "braccia", "arms") to listOf(MuscleGroup.BICEPS),
        listOf("tricip", "tricep", "braccia", "arms") to listOf(MuscleGroup.TRICEPS),
        listOf("glute") to listOf(MuscleGroup.GLUTES),
        listOf("addom", "core", "abs") to listOf(MuscleGroup.ABS),
    )

    fun isRest(plan: String): Boolean = plan.isBlank() || plan.lowercase().let { "riposo" in it || "rest" in it }

    /**
     * Push, normal or recover for today.
     *  - Recover: readiness under 40, under 5 h of sleep, or today's muscles worked yesterday or today.
     *  - Push: readiness 70 or more, 7 h of sleep or more, today's muscles rested 3 days or more,
     *    and not the deload week.
     *  - Normal otherwise. A rest day in the plan is a rest day.
     *  - Body Battery on waking (when typed): under 35 recovers, under 60 does not push.
     */
    fun verdict(
        plan: String,
        readiness: Int?,
        sleepHours: Double?,
        lastTrained: Map<MuscleGroup, LocalDate>,
        cycle: CyclePosition?,
        today: LocalDate,
        /** The app's own reading of the score; when given, it decides (same words as the readiness card). */
        readinessLevel: ReadinessLevel? = null,
        /** Garmin's Body Battery on waking, typed by hand; null when not typed today. */
        bodyBattery: Int? = null,
        /** "Rough day?" pressed: keep it light whatever the numbers say. */
        rough: Boolean = false,
    ): DailyVerdict {
        val muscles = musclesOf(plan)
        if (isRest(plan)) return DailyVerdict(Verdict.REST, listOf(Reason(R.string.coach_reason_rest_day)), emptyList())
        val reasons = mutableListOf<Reason>()
        var recover = rough
        if (rough) reasons += Reason(R.string.coach_reason_rough)
        var pushable = true

        if (readiness == null) {
            pushable = false
        } else {
            val level = readinessLevel ?: when {
                readiness < 40 -> ReadinessLevel.LOW
                readiness >= 70 -> ReadinessLevel.HIGH
                else -> ReadinessLevel.MID
            }
            when (level) {
                ReadinessLevel.LOW -> { recover = true; reasons += Reason(R.string.coach_reason_readiness_low, listOf(readiness)) }
                ReadinessLevel.HIGH -> reasons += Reason(R.string.coach_reason_readiness_high, listOf(readiness))
                ReadinessLevel.MID -> { pushable = false; reasons += Reason(R.string.coach_reason_readiness_mid, listOf(readiness)) }
            }
        }
        if (sleepHours != null) {
            val hours = sleepHours.diaryDecimal()
            when {
                sleepHours < 5 -> { recover = true; reasons += Reason(R.string.coach_reason_sleep_short, listOf(hours)) }
                sleepHours < 7 -> { pushable = false; reasons += Reason(R.string.coach_reason_sleep_mid, listOf(hours)) }
                else -> reasons += Reason(R.string.coach_reason_sleep_good, listOf(hours))
            }
        } else {
            pushable = false
        }
        if (bodyBattery != null) {
            when {
                bodyBattery < BATTERY_LOW -> { recover = true; reasons += Reason(R.string.coach_reason_battery_low, listOf(bodyBattery)) }
                bodyBattery < BATTERY_GOOD -> { pushable = false; reasons += Reason(R.string.coach_reason_battery_mid, listOf(bodyBattery)) }
                else -> reasons += Reason(R.string.coach_reason_battery_good, listOf(bodyBattery))
            }
        }
        val tired = muscles.mapNotNull { g -> lastTrained[g]?.let { g to ChronoUnit.DAYS.between(it, today) } }
        val fresh = tired.filter { it.second <= 1 }
        val recent = tired.filter { it.second in 2..2 }
        when {
            fresh.isNotEmpty() -> { recover = true; reasons += Reason(R.string.coach_reason_muscles_fresh, listOf(fresh.size)) }
            recent.isNotEmpty() -> { pushable = false; reasons += Reason(R.string.coach_reason_muscles_recent, listOf(recent.size)) }
            muscles.isNotEmpty() -> reasons += Reason(R.string.coach_reason_muscles_rested)
        }
        if (cycle?.week == CycleWeek.DELOAD) {
            pushable = false
            reasons += Reason(R.string.coach_reason_deload)
        }
        val verdict = when {
            recover -> Verdict.RECOVER
            pushable -> Verdict.PUSH
            else -> Verdict.NORMAL
        }
        return DailyVerdict(verdict, reasons, muscles)
    }
}
