package tech.mmarca.openvitals.features.gym

import android.content.Context
import androidx.compose.runtime.Immutable
import java.time.DayOfWeek
import java.time.LocalDate
import org.json.JSONObject

/** Diario Palestra: what is usually done on each day of the week ("Corso", "Pesi – Gambe"). Blank: nothing. */
@Immutable
data class WeekPlan(
    val days: Map<DayOfWeek, String> = emptyMap(),
    /** One-off changes: on this date the plan says this instead (blank: nothing). */
    val overrides: Map<LocalDate, String> = emptyMap(),
) {
    operator fun get(day: DayOfWeek): String = days[day].orEmpty().trim()

    /** What is planned on [date]: the one-off change if there is one, else the usual weekday. */
    fun forDate(date: LocalDate): String = overrides[date]?.trim() ?: get(date.dayOfWeek)

    /** Sets (or with null clears) the one-off change for [date]; changes in the past are dropped. */
    fun withOverride(date: LocalDate, text: String?, today: LocalDate = LocalDate.now()): WeekPlan =
        copy(overrides = (if (text == null) overrides - date else overrides + (date to text)).filterKeys { !it.isBefore(today) })

    fun with(day: DayOfWeek, text: String): WeekPlan = copy(days = days + (day to text))

    companion object {
        /** The week Carmine described: classes Monday, Tuesday and Friday, weights Wednesday and Sunday. */
        val DEFAULT = WeekPlan(
            mapOf(
                DayOfWeek.MONDAY to "Corso",
                DayOfWeek.TUESDAY to "Corso",
                DayOfWeek.WEDNESDAY to "Pesi – Gambe",
                DayOfWeek.THURSDAY to "Riposo",
                DayOfWeek.FRIDAY to "Corso",
                DayOfWeek.SATURDAY to "Dinamico con trainer",
                DayOfWeek.SUNDAY to "Pesi – Parte alta",
            ),
        )
    }
}

internal object WeekPlanPrefs {
    private const val KEY = "week_plan"
    private const val OVERRIDES = "overrides"

    fun load(context: Context): WeekPlan {
        val raw = context.getSharedPreferences(DIARY_PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return WeekPlan.DEFAULT
        return runCatching {
            val json = JSONObject(raw)
            val extra = json.optJSONObject(OVERRIDES)
            val overrides = extra?.keys()?.asSequence()?.mapNotNull { k ->
                runCatching { LocalDate.parse(k) }.getOrNull()?.let { it to extra.optString(k, "") }
            }?.toMap().orEmpty()
            WeekPlan(DayOfWeek.entries.associateWith { json.optString(it.name, "") }, overrides)
        }.getOrDefault(WeekPlan.DEFAULT)
    }

    fun save(context: Context, plan: WeekPlan) {
        val json = JSONObject()
        DayOfWeek.entries.forEach { json.put(it.name, plan[it]) }
        if (plan.overrides.isNotEmpty()) {
            json.put(OVERRIDES, JSONObject().apply { plan.overrides.forEach { (d, t) -> put(d.toString(), t) } })
        }
        context.getSharedPreferences(DIARY_PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json.toString()).apply()
    }

    private const val CYCLE_START = "cycle_start"

    /** Monday the 4-week block started; null: no block. */
    fun loadCycleStart(context: Context): LocalDate? =
        context.getSharedPreferences(DIARY_PREFS, Context.MODE_PRIVATE).getString(CYCLE_START, null)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun saveCycleStart(context: Context, start: LocalDate?) {
        context.getSharedPreferences(DIARY_PREFS, Context.MODE_PRIVATE).edit().apply {
            if (start == null) remove(CYCLE_START) else putString(CYCLE_START, start.toString())
        }.apply()
    }

    private const val BODY_BATTERY = "body_battery"

    /** Garmin's Body Battery on waking, typed by hand: Health Connect does not get it. */
    fun loadBodyBattery(context: Context): Map<LocalDate, Int> {
        val raw = context.getSharedPreferences(DIARY_PREFS, Context.MODE_PRIVATE).getString(BODY_BATTERY, null)
            ?: return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            json.keys().asSequence().mapNotNull { k ->
                runCatching { LocalDate.parse(k) }.getOrNull()?.let { it to json.getInt(k) }
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    fun saveBodyBattery(context: Context, values: Map<LocalDate, Int>) {
        val json = JSONObject().apply { values.forEach { (d, v) -> put(d.toString(), v) } }
        context.getSharedPreferences(DIARY_PREFS, Context.MODE_PRIVATE).edit().putString(BODY_BATTERY, json.toString()).apply()
    }

    private const val BED_START = "bed_challenge_start"
    private const val ROUGH_DAY = "rough_day"
    private const val HABITS_DONE = "habits_done"

    /** When the "in bed by 23" rounds started; the first time, a week ago so last nights count. */
    fun loadBedStart(context: Context, today: LocalDate): LocalDate {
        val prefs = context.getSharedPreferences(DIARY_PREFS, Context.MODE_PRIVATE)
        prefs.getString(BED_START, null)?.let { s -> runCatching { LocalDate.parse(s) }.getOrNull()?.let { return it } }
        val start = today.minusDays(6)
        prefs.edit().putString(BED_START, start.toString()).apply()
        return start
    }

    /** True when today was marked "rough day". */
    fun loadRoughDay(context: Context, today: LocalDate): Boolean =
        context.getSharedPreferences(DIARY_PREFS, Context.MODE_PRIVATE).getString(ROUGH_DAY, null) == today.toString()

    fun saveRoughDay(context: Context, today: LocalDate, rough: Boolean) {
        context.getSharedPreferences(DIARY_PREFS, Context.MODE_PRIVATE).edit().apply {
            if (rough) putString(ROUGH_DAY, today.toString()) else remove(ROUGH_DAY)
        }.apply()
    }

    /** Habits ticked by hand today (the data alone did not reach the target). */
    fun loadHabitsDone(context: Context, today: LocalDate): Set<HabitKind> {
        val raw = context.getSharedPreferences(DIARY_PREFS, Context.MODE_PRIVATE).getString(HABITS_DONE, null) ?: return emptySet()
        val (day, list) = raw.split("|", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        if (day != today.toString()) return emptySet()
        return list.split(",").mapNotNull { n -> HabitKind.entries.firstOrNull { it.name == n } }.toSet()
    }

    fun saveHabitsDone(context: Context, today: LocalDate, done: Set<HabitKind>) {
        context.getSharedPreferences(DIARY_PREFS, Context.MODE_PRIVATE).edit()
            .putString(HABITS_DONE, "$today|" + done.joinToString(",") { it.name }).apply()
    }

    private const val DIARY_PREFS = "diario_palestra_prefs"
}

/** The typed Body Battery values: one per day, 0..100, only the last [KEEP_DAYS] days kept. */
internal object BodyBatteryLog {
    const val KEEP_DAYS = 120L

    fun with(values: Map<LocalDate, Int>, date: LocalDate, value: Int?, today: LocalDate): Map<LocalDate, Int> {
        val next = values.toMutableMap()
        if (value == null) next.remove(date) else next[date] = value.coerceIn(0, 100)
        val oldest = today.minusDays(KEEP_DAYS)
        return next.filterKeys { !it.isBefore(oldest) }
    }

    /** "63" → 63; blank → null (clears); anything else or out of 0..100 → invalid. */
    fun parse(text: String): Result<Int?> {
        val t = text.trim()
        if (t.isEmpty()) return Result.success(null)
        val n = t.toIntOrNull() ?: return Result.failure(IllegalArgumentException(t))
        return if (n in 0..100) Result.success(n) else Result.failure(IllegalArgumentException(t))
    }
}

/** One line of "Prossimamente". */
@Immutable
sealed interface UpNext {
    val date: LocalDate

    /** From the week plan. */
    data class Planned(override val date: LocalDate, val text: String) : UpNext

    /** A visit already booked in the Salute tab. */
    data class Visit(override val date: LocalDate, val visit: HealthVisit) : UpNext

    /** A periodic check that is due or overdue; [date] is when it falls due. */
    data class Check(override val date: LocalDate, val state: CheckState) : UpNext
}

internal object UpNextList {
    const val PLAN_DAYS = 3L
    const val VISIT_DAYS = 30L

    /** Today and the next two days from the plan, visits in the next month, checks to book. */
    fun build(plan: WeekPlan, health: HealthData, today: LocalDate = LocalDate.now()): List<UpNext> {
        val planned = (0 until PLAN_DAYS).map { today.plusDays(it) }
            .mapNotNull { d -> plan.forDate(d).takeIf { it.isNotEmpty() }?.let { UpNext.Planned(d, it) } }
        val visits = health.visits
            .filter { !it.date.isBefore(today) && !it.date.isAfter(today.plusDays(VISIT_DAYS)) }
            .map { UpNext.Visit(it.date, it) }
        val checks = health.checks.map { health.state(it, today) }
            .filter { it.status == CheckStatus.OVERDUE || it.status == CheckStatus.SOON }
            // Already booked: the visit is listed, the reminder is not needed.
            .filter { s -> visits.none { it.visit.type == s.check.type } }
            .map { UpNext.Check(maxOf(today, it.next ?: today), it) }
        return (planned + visits).sortedBy { it.date } + checks.sortedBy { it.state.next ?: today }
    }
}
