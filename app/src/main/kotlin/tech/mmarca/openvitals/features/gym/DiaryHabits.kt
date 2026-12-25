package tech.mmarca.openvitals.features.gym

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.model.SleepData

/** One night's main sleep, filed under the morning it ended. */
@Immutable
data class Night(val wake: LocalDate, val bed: LocalDateTime, val hours: Double)

/** "In bed by 23": [night] of 7 in the current round, [completed] rounds behind it. */
@Immutable
data class BedChallenge(
    val night: Int,
    val completed: Int,
    /** The last 7 mornings, oldest first: true on time, false late, null no data (watch off). */
    val week: List<Boolean?>,
    val lastNightOnTime: Boolean?,
)

enum class HabitKind { PROTEIN, STEPS, TRAINING }

@Immutable
data class Habit(
    val kind: HabitKind,
    val done: Boolean,
    val value: Double? = null,
    val target: Double? = null,
    /** Ticked by hand: the data alone did not reach the target. */
    val manual: Boolean = false,
)

object DiaryNights {

    val BED_BY: LocalTime = LocalTime.of(23, 0)
    private val EVENING: LocalTime = LocalTime.of(18, 0)
    private const val MIN_HOURS = 3.0

    /** The longest sleep ending on each morning, naps (under 3 h) left out. */
    fun nights(sleeps: List<SleepData>, zone: ZoneId = ZoneId.systemDefault()): List<Night> =
        sleeps.asSequence()
            .map { s ->
                val end = s.endTime.atZone(zone)
                Night(end.toLocalDate(), s.startTime.atZone(zone).toLocalDateTime(), s.durationMs / 3_600_000.0)
            }
            .filter { it.hours >= MIN_HOURS }
            .groupBy { it.wake }
            .map { (_, list) -> list.maxBy { it.hours } }
            .sortedBy { it.wake }
            .toList()

    /** In bed between 18:00 and 23:00 of the evening before; after midnight is late. */
    fun onTime(night: Night, by: LocalTime = BED_BY): Boolean {
        val t = night.bed.toLocalTime()
        return night.bed.toLocalDate().isBefore(night.wake) && !t.isBefore(EVENING) && !t.isAfter(by)
    }

    /**
     * Rounds of 7 on-time nights since [start]. A late night or a night without the watch
     * does not move the count: you stay put, you never slide back.
     */
    fun challenge(nights: List<Night>, start: LocalDate, today: LocalDate): BedChallenge {
        val byWake = nights.associateBy { it.wake }
        val total = nights.count { !it.wake.isBefore(start) && !it.wake.isAfter(today) && onTime(it) }
        val week = (6 downTo 0).map { back -> byWake[today.minusDays(back.toLong())]?.let(::onTime) }
        return BedChallenge(total % 7, total / 7, week, byWake[today]?.let(::onTime))
    }
}

object DiaryHabits {

    /** On a rough day the step target halves (to the 500 below); protein and training stay. */
    fun stepsTarget(target: Double, rough: Boolean): Double =
        if (rough) (target / 2 / 500).toInt().coerceAtLeast(1) * 500.0 else target

    fun build(
        proteinG: Double?,
        proteinTarget: Double?,
        steps: Long?,
        stepsTarget: Double,
        trainedToday: Boolean,
        restDay: Boolean,
        manual: Set<HabitKind>,
        rough: Boolean,
    ): List<Habit> {
        val stepGoal = stepsTarget(stepsTarget, rough)
        fun habit(kind: HabitKind, reached: Boolean, value: Double?, target: Double?) =
            Habit(kind, reached || kind in manual, value, target, manual = !reached && kind in manual)
        return listOf(
            habit(HabitKind.PROTEIN, proteinTarget != null && (proteinG ?: 0.0) >= proteinTarget, proteinG, proteinTarget),
            habit(HabitKind.STEPS, (steps ?: 0L) >= stepGoal, steps?.toDouble(), stepGoal),
            habit(HabitKind.TRAINING, trainedToday || restDay, null, null),
        )
    }
}

/** The day in one or two sentences, like a headline. */
object DiaryHeadline {

    fun build(
        plan: String,
        done: List<String>,
        restDay: Boolean,
        habits: List<Habit>,
        rough: Boolean,
        sleepHours: Double?,
    ): List<Reason> {
        if (rough) return listOf(Reason(R.string.headline_rough))
        val left = habits.count { !it.done }
        if (left == 0) return listOf(Reason(R.string.headline_all_done))
        val first = when {
            done.isNotEmpty() -> Reason(R.string.headline_done, listOf(done.joinToString(" + ")))
            restDay -> Reason(R.string.headline_rest)
            else -> Reason(R.string.headline_today, listOf(plan))
        }
        val second = when {
            sleepHours != null && sleepHours < SHORT_NIGHT -> Reason(R.string.headline_short_night)
            left == 1 -> Reason(R.string.headline_left_one, listOf(habits.size))
            else -> Reason(R.string.headline_left_many, listOf(left, habits.size))
        }
        return listOf(first, second)
    }

    private const val SHORT_NIGHT = 6.0
}

/** Sentences drawn from your own data: what sleep and Body Battery change in your sessions. */
object DiaryInsights {

    private const val MIN_EACH = 3
    private const val GOOD_SLEEP = 7.0

    fun build(
        sessions: List<GymSession>,
        nights: List<Night>,
        battery: Map<LocalDate, Int>,
        today: LocalDate,
    ): List<Reason> {
        val out = mutableListOf<Reason>()
        val byWake = nights.associateBy { it.wake }

        // 1. Sleep and the kilograms lifted in weight sessions.
        val lifts = sessions.filter { it.hasSets && it.volumeKg > 0 }
        val good = lifts.filter { s -> byWake[s.date]?.let { it.hours >= GOOD_SLEEP } == true }
        val short = lifts.filter { s -> byWake[s.date]?.let { it.hours < GOOD_SLEEP } == true }
        if (good.size >= MIN_EACH && short.size >= MIN_EACH) {
            val pct = percent(good.map { it.volumeKg }.average(), short.map { it.volumeKg }.average())
            if (abs(pct) >= 5) {
                out += Reason(
                    if (pct > 0) R.string.insight_sleep_volume_more else R.string.insight_sleep_volume_less,
                    listOf(abs(pct), good.size + short.size),
                )
            }
        }

        // 2. Going to bed on time and how long you sleep (last 90 nights).
        val recent = nights.filter { ChronoUnit.DAYS.between(it.wake, today) in 0..90 }
        val early = recent.filter { DiaryNights.onTime(it) }
        val late = recent.filterNot { DiaryNights.onTime(it) }
        if (early.size >= MIN_EACH && late.size >= MIN_EACH) {
            val diff = early.map { it.hours }.average() - late.map { it.hours }.average()
            if (diff >= 0.2) out += Reason(R.string.insight_bed_hours, listOf(diff.diaryDecimal()))
        }

        // 3. Body Battery on waking and how long you train.
        val timed = sessions.filter { (it.durationMinutes ?: 0) > 0 && battery[it.date] != null }
        val charged = timed.filter { battery.getValue(it.date) >= DiaryCoach.BATTERY_GOOD }
        val low = timed.filter { battery.getValue(it.date) < DiaryCoach.BATTERY_GOOD }
        if (charged.size >= MIN_EACH && low.size >= MIN_EACH) {
            val diff = charged.map { it.durationMinutes!!.toDouble() }.average() -
                low.map { it.durationMinutes!!.toDouble() }.average()
            if (abs(diff) >= 5) {
                out += Reason(
                    if (diff > 0) R.string.insight_battery_longer else R.string.insight_battery_shorter,
                    listOf(DiaryCoach.BATTERY_GOOD, abs(diff).roundToInt()),
                )
            }
        }

        return out
    }

    private fun percent(a: Double, b: Double): Int = if (b <= 0) 0 else ((a / b - 1) * 100).roundToInt()
}
