package tech.mmarca.openvitals.features.gym

import android.content.Context
import java.time.Duration
import java.time.Instant
import org.json.JSONObject
import tech.mmarca.openvitals.data.repository.contract.ActivityRepository
import tech.mmarca.openvitals.domain.model.ExerciseData

/**
 * Diario Palestra: the calories of each session.
 *
 * The list of sessions comes from Health Connect without calories (Garmin writes them as
 * separate records), so each session is asked once on its own and the answer is kept.
 * A session younger than [RETRY_HOURS] without calories is asked again next time,
 * because the watch may not have synced yet.
 */
internal class GymCalories(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    suspend fun fill(
        workouts: List<ExerciseData>,
        rules: SourceRules,
        repository: ActivityRepository,
        now: Instant = Instant.now(),
    ): List<ExerciseData> {
        val cache = runCatching { JSONObject(prefs.getString(KEY, "{}") ?: "{}") }.getOrDefault(JSONObject())
        var changed = false
        val filled = workouts.map { w ->
            if (w.totalCaloriesKcal != null || rules.isIgnored(w.source)) return@map w
            if (cache.has(w.id)) {
                val kcal = cache.getDouble(w.id)
                return@map if (kcal > 0) w.copy(totalCaloriesKcal = kcal) else w
            }
            val loaded = runCatching { repository.loadWorkout(w.id) }.getOrNull()
            val kcal = loaded?.totalCaloriesKcal
            val settled = loaded != null && Duration.between(w.endTime, now).toHours() >= RETRY_HOURS
            if (kcal != null && kcal > 0) {
                cache.put(w.id, kcal)
                changed = true
                w.copy(totalCaloriesKcal = kcal)
            } else {
                if (settled) {
                    cache.put(w.id, 0.0)
                    changed = true
                }
                w
            }
        }
        if (changed) prefs.edit().putString(KEY, cache.toString()).apply()
        return filled
    }

    private companion object {
        const val PREFS = "diario_palestra_kcal"
        const val KEY = "by_session"
        const val RETRY_HOURS = 48L
    }
}
