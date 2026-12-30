package tech.mmarca.openvitals.features.gym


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

/** The emoji the calendar and next week show: easier to tell apart than line icons. */
internal val DayKind.emoji: String
    get() = when (this) {
        DayKind.TRAINER -> "\uD83E\uDDD1\u200D\uD83C\uDFEB" // person teacher
        DayKind.LEGS -> "\uD83E\uDDB5" // leg
        DayKind.UPPER -> "\uD83D\uDCAA" // flexed biceps
        DayKind.CLASS -> "\uD83D\uDC65" // people
    }

internal const val REST_EMOJI = "\uD83D\uDE34" // sleeping face
internal const val OTHER_EMOJI = "\uD83D\uDCC5" // calendar
