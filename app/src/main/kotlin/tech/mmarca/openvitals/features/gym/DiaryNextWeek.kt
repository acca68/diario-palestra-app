package tech.mmarca.openvitals.features.gym

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.max

enum class Change { UP, SAME, DOWN }

/** One exercise of next week: last time's sets and weight, and where to go from there. */
@Immutable
data class NextExercise(
    val name: String,
    val sets: Int,
    val reps: Int?,
    val kg: Double?,
    val nextKg: Double?,
    val nextSets: Int,
    val change: Change,
)

/** A day of next week: the plan, the session it starts from, the exercises. */
@Immutable
data class NextDay(
    val date: LocalDate,
    val plan: String,
    val rest: Boolean,
    /** A weights day: muscles in the plan. Courses and the trainer's sessions have none. */
    val weights: Boolean,
    val from: GymSession?,
    val exercises: List<NextExercise>,
)

/** Why next week is lighter, when it is. */
enum class LightReason { DELOAD, SLEEP, BATTERY }

/**
 * "Next week" in the way of double progression: heavier where every set reached
 * [TOP_REPS], lighter where a set stayed under [LOW_REPS], the same otherwise (one rep more).
 * A deload week, short nights or a low Body Battery take one set off and hold the weights.
 */
object DiaryNextWeek {

    const val TOP_REPS = 12
    const val LOW_REPS = 6

    /** Dumbbells go up 2 kg (1 a hand), everything else 2.5 kg. */
    fun step(name: String): Double {
        val n = name.lowercase(Locale.ROOT)
        return if ("manubri" in n || "dumbbell" in n) 2.0 else 2.5
    }

    fun suggest(exercise: ImportedExercise, light: Boolean): NextExercise? {
        if (exercise.isCardio) return null
        val work = exercise.sets.filter { it.reps != null && it.type?.lowercase(Locale.ROOT) != "warmup" }
        if (work.isEmpty()) return null
        val nextSets = max(1, work.size - if (light) 1 else 0)
        val top = work.mapNotNull { it.kg }.filter { it > 0 }.maxOrNull()
        if (top == null) {
            // Bodyweight: same sets, one rep more.
            return NextExercise(exercise.name, work.size, work.maxOf { it.reps!! }, null, null, nextSets, Change.SAME)
        }
        val atTop = work.filter { it.kg == top }
        val minReps = atTop.minOf { it.reps!! }
        val step = step(exercise.name)
        // Assisted machines: more kilograms is the easier set, so the step goes the other way.
        val sign = if (exercise.isAssisted) -1 else 1
        val change = when {
            light -> Change.SAME
            minReps >= TOP_REPS -> Change.UP
            minReps < LOW_REPS -> Change.DOWN
            else -> Change.SAME
        }
        val next = when (change) {
            Change.UP -> top + sign * step
            Change.DOWN -> max(step, top - sign * step)
            Change.SAME -> top
        }
        return NextExercise(exercise.name, atTop.size, atTop.first().reps, top, next, nextSets, change)
    }

    /** Short nights (under 6 h on average) or a low Body Battery (under 40) over the last week. */
    fun lightReason(nights: List<Night>, battery: Map<LocalDate, Int>, cycle: CyclePosition?, today: LocalDate): LightReason? {
        if (cycle?.week == CycleWeek.DELOAD) return LightReason.DELOAD
        val week = nights.filter { ChronoUnit.DAYS.between(it.wake, today) in 0..6 }
        if (week.size >= 3 && week.map { it.hours }.average() < 6.0) return LightReason.SLEEP
        val bb = battery.filterKeys { ChronoUnit.DAYS.between(it, today) in 0..6 }.values
        if (bb.size >= 3 && bb.average() < 40) return LightReason.BATTERY
        return null
    }

    /**
     * The seven days from next Monday. A weights day starts from the latest session with sets
     * on the same weekday (Wednesday legs from last Wednesday's legs).
     */
    fun build(plan: WeekPlan, sessions: List<GymSession>, today: LocalDate, light: Boolean): List<NextDay> {
        val monday = DiaryCoach.weekStart(today).plusWeeks(1)
        val withSets = sessions.filter { it.hasSets }.sortedByDescending { it.start }
        return (0L..6L).map { i ->
            val date = monday.plusDays(i)
            val text = plan.forDate(date)
            val rest = DiaryCoach.isRest(text)
            val weights = !rest && DiaryCoach.musclesOf(text).isNotEmpty()
            val from = if (weights) withSets.firstOrNull { it.date.dayOfWeek == date.dayOfWeek } else null
            NextDay(date, text, rest, weights, from, from?.exercises.orEmpty().mapNotNull { suggest(it, light) })
        }
    }

    /** The week as plain text, to paste to Claude and ask for the plan. */
    fun copyText(
        days: List<NextDay>,
        sessions: List<GymSession>,
        nights: List<Night>,
        battery: Map<LocalDate, Int>,
        today: LocalDate,
        light: LightReason?,
    ): String = buildString {
        val from = today.minusDays(6)
        val week = sessions.filter { !it.date.isBefore(from) && !it.date.isAfter(today) }
        val sets = week.sumOf { s -> s.exercises.sumOf { it.sets.size } }
        val sleep = nights.filter { !it.wake.isBefore(from) && !it.wake.isAfter(today) }.map { it.hours }
        val bb = battery.filterKeys { !it.isBefore(from) && !it.isAfter(today) }.values
        appendLine("Diario Palestra · settimana fino al ${today.it()}")
        append("${week.size} sedute, $sets serie")
        if (sleep.isNotEmpty()) append(", sonno medio ${sleep.average().diaryDecimal()} h")
        if (bb.isNotEmpty()) append(", Body Battery media ${bb.average().toInt()}")
        appendLine()
        week.sortedBy { it.start }.forEach { s ->
            appendLine("- ${s.date.it()} ${s.displayTitleText()}${s.durationMinutes?.let { " ($it min)" } ?: ""}")
        }
        appendLine()
        appendLine("Proposta per la prossima settimana" + (light?.let { " (settimana leggera: ${it.it()})" } ?: "") + ":")
        days.forEach { d ->
            append("${d.date.it()} ${d.plan.ifBlank { "—" }}")
            if (d.weights && d.from == null) append(" · nessuna seduta di riferimento")
            appendLine()
            d.exercises.forEach { e ->
                append("  ${e.name}: ${e.nextSets}×${e.reps ?: "?"}")
                if (e.kg != null) {
                    append(" @ ${e.nextKg?.kg()} kg")
                    if (e.change != Change.SAME) append(" (era ${e.kg.kg()})")
                }
                appendLine()
            }
        }
        append("Rivedi e scrivimi le schede Hevy.")
    }

    private fun LocalDate.it(): String =
        format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALIAN))

    private fun LightReason.it(): String = when (this) {
        LightReason.DELOAD -> "settimana di scarico"
        LightReason.SLEEP -> "poco sonno"
        LightReason.BATTERY -> "Body Battery bassa"
    }

    private fun GymSession.displayTitleText(): String = title.ifBlank { activityType?.let { "Attività" } ?: "Seduta" }
}
