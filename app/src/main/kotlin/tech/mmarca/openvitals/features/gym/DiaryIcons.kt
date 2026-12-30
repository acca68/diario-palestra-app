package tech.mmarca.openvitals.features.gym

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.SportsGymnastics
import androidx.compose.ui.graphics.vector.ImageVector

/** Which kind of day the calendar shows, in place of a title cut to "Allena…". */
enum class DayKind { TRAINER, LEGS, UPPER, CLASS }

object DiaryDayKind {

    private val LEGS = setOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.ADDUCTORS, MuscleGroup.CALVES)

    /**
     * With the trainer wins; then a weights session is legs when most of its sets work the legs,
     * upper body otherwise (also a weights session without sets); courses only: class.
     */
    fun of(sessions: List<GymSession>, withTrainer: Boolean): DayKind? {
        if (sessions.isEmpty()) return null
        if (withTrainer) return DayKind.TRAINER
        val gym = sessions.filter { !it.isClass }
        if (gym.isEmpty()) return DayKind.CLASS
        var legs = 0
        var other = 0
        gym.flatMap { it.exercises }.forEach { e ->
            val primary = GymMuscles.musclesOf(e.name)?.primary ?: return@forEach
            if (primary.any { it in LEGS }) legs += e.sets.size else other += e.sets.size
        }
        return if (legs > other) DayKind.LEGS else DayKind.UPPER
    }
}

internal val DayKind.icon: ImageVector
    get() = when (this) {
        DayKind.TRAINER -> Icons.Outlined.SportsGymnastics
        DayKind.LEGS -> Icons.AutoMirrored.Outlined.DirectionsRun
        DayKind.UPPER -> Icons.Outlined.FitnessCenter
        DayKind.CLASS -> Icons.Outlined.Groups
    }
