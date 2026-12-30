package tech.mmarca.openvitals.features.gym

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.mmarca.openvitals.domain.model.ExerciseData

class GymTest {

    private val zone = ZoneId.of("Europe/Zurich")

    private val csv = GymTestData.CSV

    @Test
    fun parsesItalianAndEnglishDatesAndGroupsSets() {
        val result = HevyCsvParser.parse(csv)
        assertEquals(2, result.workouts.size)
        assertEquals(5, result.setCount)
        val upper = result.workouts.last()
        assertEquals(LocalDateTime.of(2026, 11, 2, 19, 15), upper.start)
        assertEquals(3, upper.exercises.size)
        assertEquals(2, upper.exercises.first().sets.size)
        assertTrue(upper.exercises[1].isAssisted)
        assertTrue(upper.exercises[2].isCardio)
        val legs = result.workouts.first()
        assertEquals(LocalDateTime.of(2026, 10, 28, 19, 57), legs.start)
        assertEquals("warmup", legs.exercises.single().sets.single().type)
    }

    @Test
    fun joinsHevySessionWithImportAndWatch() {
        val imported = HevyCsvParser.parse(csv).workouts
        fun at(h: Int, m: Int): Instant = LocalDateTime.of(2026, 11, 2, h, m).atZone(zone).toInstant()
        val hevy = exercise("1", "com.hevy", at(19, 16), at(20, 15), kcal = 300.0)
        val garmin = exercise("2", "com.garmin.android.apps.connectmobile", at(19, 10), at(20, 20), kcal = 520.0, hr = 118)
        val mfp = exercise("3", "com.myfitnesspal.android", at(19, 10), at(20, 20), kcal = 999.0)
        val sessions = GymSessions.build(listOf(hevy, garmin, mfp), imported, zone)

        assertEquals(2, sessions.size)
        val upper = sessions.first()
        assertEquals("Upper Body", upper.title)
        assertEquals(3, upper.exercises.size)
        assertEquals(520.0, upper.caloriesKcal!!, 0.01)
        assertEquals(118L, upper.averageHeartRateBpm)
        // Assisted pull-ups do not count: 35×12 + 40×10.
        assertEquals(820.0, upper.volumeKg, 0.01)
        assertNull(sessions.last().caloriesKcal)
    }

    @Test
    fun hevyFilledInLaterJoinsTheWatchSessionOfTheSameDay() {
        val imported = HevyCsvParser.parse(csv).workouts
        fun at(h: Int, m: Int): Instant = LocalDateTime.of(2026, 11, 2, h, m).atZone(zone).toInstant()
        val walk = exercise("w", "com.garmin.android.apps.connectmobile", at(13, 50), at(13, 56), kcal = 30.0)
            .copy(exerciseType = androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_WALKING)
        val hiit = exercise("h", "com.garmin.android.apps.connectmobile", at(17, 36), at(18, 56), kcal = 588.0, hr = 112)
        val upper = GymSessions.build(listOf(walk, hiit), imported, zone).first()

        assertEquals(588.0, upper.caloriesKcal!!, 0.01)
        assertEquals(112L, upper.averageHeartRateBpm)
        assertEquals(LocalDateTime.of(2026, 11, 2, 17, 36), upper.start)
        assertEquals(80L, upper.durationMinutes)
        assertEquals(LocalDate.of(2026, 11, 2), upper.date)
    }

    @Test
    fun strengthGoesWithHevyAndCoursesStandAlone() {
        val imported = HevyCsvParser.parse(csv).workouts
        fun at(h: Int, m: Int): Instant = LocalDateTime.of(2026, 11, 2, h, m).atZone(zone).toInstant()
        val strength = exercise("s", "com.garmin.android.apps.connectmobile", at(17, 36), at(18, 56), kcal = 500.0, hr = 110)
            .copy(exerciseType = androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING)
        // A yoga class overlapping the time Hevy was filled in must not be taken for the weights.
        val yoga = exercise("y", "com.garmin.android.apps.connectmobile", at(19, 20), at(20, 20), kcal = 200.0, hr = 90)
            .copy(exerciseType = androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_YOGA, title = "Yoga serale")
        val walk = exercise("w", "com.garmin.android.apps.connectmobile", at(12, 0), at(12, 40), kcal = 120.0)
            .copy(exerciseType = androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_WALKING)
        val sessions = GymSessions.build(listOf(strength, yoga, walk), imported, zone)
            .filter { it.date == LocalDate.of(2026, 11, 2) }

        val upper = sessions.single { !it.isClass }
        assertEquals(500.0, upper.caloriesKcal!!, 0.01)
        val course = sessions.single { it.isClass }
        assertEquals("Yoga serale", course.title)
        assertEquals(60L, course.durationMinutes)
        assertEquals(2, sessions.size)

        // Any other indoor watch activity (an unlisted type) on a day without Hevy is a course.
        val other = exercise("x", "com.garmin.android.apps.connectmobile",
            LocalDateTime.of(2026, 11, 7, 10, 45).atZone(zone).toInstant(),
            LocalDateTime.of(2026, 11, 7, 12, 0).atZone(zone).toInstant(), kcal = 600.0)
            .copy(exerciseType = androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_GYMNASTICS)
        val saturday = GymSessions.build(listOf(other, walk), imported, zone).filter { it.date == LocalDate.of(2026, 11, 7) }
        assertEquals(75L, saturday.single().durationMinutes)
    }

    @Test
    fun progressAndStats() {
        val sessions = GymSessions.build(emptyList(), HevyCsvParser.parse(csv).workouts, zone)
        assertEquals(listOf("Leg Extension (Macchina)", "Panca Piana (Multipower)"), GymSessions.progressExercises(sessions))
        val points = GymSessions.progress(sessions, "Panca Piana (Multipower)")
        assertEquals(1, points.size)
        assertEquals(40 * (1 + 10 / 30.0), points.single().oneRepMaxKg, 0.01)

        val stats = GymSessions.stats(sessions, today = LocalDate.of(2026, 11, 4))
        assertEquals(2, stats.weekStreak)
        assertEquals(1, stats.restDays)
        assertEquals(1, stats.sessionsThisMonth)
    }

    private fun exercise(id: String, source: String, start: Instant, end: Instant, kcal: Double, hr: Long? = null) =
        ExerciseData(
            id = id,
            title = if (source.contains("hevy")) "Upper Body" else null,
            exerciseType = 0,
            startTime = start,
            endTime = end,
            durationMs = end.toEpochMilli() - start.toEpochMilli(),
            source = source,
            totalCaloriesKcal = kcal,
            averageHeartRateBpm = hr,
        )
}

class GymMusclesTest {

    @Test
    fun matchesHevyExerciseNames() {
        fun primary(name: String) = GymMuscles.musclesOf(name)?.primary
        assertEquals(listOf(MuscleGroup.HAMSTRINGS), primary("Leg Curl Seduto (Macchina)"))
        assertEquals(listOf(MuscleGroup.BICEPS), primary("Bicipiti Martello (Cavo)"))
        assertEquals(listOf(MuscleGroup.TRICEPS), primary("Dip Tricipiti (Assistito)"))
        assertEquals(listOf(MuscleGroup.SHOULDERS), primary("Croci Inverse Deltoide Posteriore (Macchina)"))
        assertEquals(listOf(MuscleGroup.CHEST), primary("Butterfly (Pec Deck)"))
        assertEquals(listOf(MuscleGroup.LATS), primary("Lat Pulldown Braccia Dritte (Cavo)"))
        assertEquals(listOf(MuscleGroup.OBLIQUES), primary("Russian Twist (Con Peso Aggiunto)"))
        assertEquals(listOf(MuscleGroup.ADDUCTORS), primary("Adduzione Anche (Macchina)"))
        assertEquals(listOf(MuscleGroup.GLUTES), primary("Abduzione Anche (Macchina)"))
        assertNull(GymMuscles.musclesOf("Tapis Roulant"))
        assertNull(GymMuscles.musclesOf("Vogatore"))
    }

    @Test
    fun countsSetsInPeriod() {
        val sessions = GymSessions.build(emptyList(), HevyCsvParser.parse(GymTestData.CSV).workouts, java.time.ZoneId.of("Europe/Zurich"))
        val sets = GymMuscles.setsPerMuscle(sessions, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 7))
        // Two bench sets: chest 2, triceps and shoulders half each; the assisted pull-up counts for the lats.
        assertEquals(2.0, sets[MuscleGroup.CHEST]!!, 0.01)
        assertEquals(1.0, sets[MuscleGroup.TRICEPS]!!, 0.01)
        assertEquals(1.0, sets[MuscleGroup.LATS]!!, 0.01)
        assertNull(sets[MuscleGroup.QUADS])
    }
}

object GymTestData {
    val CSV = """
        "title","start_time","end_time","description","exercise_title","superset_id","exercise_notes","set_index","set_type","weight_kg","reps","distance_km","duration_seconds","rpe"
        "Upper Body","2 nov 2026, 19:15","2 nov 2026, 20:15","","Panca Piana (Multipower)",,"",0,"normal",35,12,,,
        "Upper Body","2 nov 2026, 19:15","2 nov 2026, 20:15","","Panca Piana (Multipower)",,"",1,"normal",40,10,,,
        "Upper Body","2 nov 2026, 19:15","2 nov 2026, 20:15","","Trazione Supina (Assistita)",,"",0,"normal",35,10,,,
        "Upper Body","2 nov 2026, 19:15","2 nov 2026, 20:15","","Tapis Roulant",,"",0,"normal",,,1.5,911,
        "Gambe","Oct 28, 2026, 7:57 PM","Oct 28, 2026, 8:52 PM","","Leg Extension (Macchina)",,"",0,"warmup",63,12,,,
    """.trimIndent()
}

class BodyReportTest {

    @Test
    fun parsesImportFileAndComputesChanges() {
        val reports = BodyReportStore.parse(
            """
            {"reports":[
              {"date":"2026-08-29","time":"12:58","values":{"WEIGHT":93.0,"ARM_RIGHT":39.49,"ARM_LEFT":38.97,"UNKNOWN":1}},
              {"date":"2026-11-01","values":{"WEIGHT":91.4,"FAT_PERCENT":24.9}}
            ]}
            """.trimIndent(),
        )
        assertEquals(2, reports.size)
        assertEquals(java.time.LocalTime.of(12, 58), reports.first().time)
        assertEquals(39.49, reports.first()[BodyField.ARM_RIGHT]!!, 0.001)
        val weight = BodyReports.change(reports, BodyField.WEIGHT)!!
        assertEquals(91.4, weight.value, 0.001)
        assertEquals(-1.6, weight.delta!!, 0.001)
        assertEquals(LocalDate.of(2026, 8, 29), weight.previousDate)
        // Only one report has body fat: no previous value to compare with.
        assertNull(BodyReports.change(reports, BodyField.FAT_PERCENT)!!.delta)
    }
}

class TrainerDataTest {

    @Test
    fun countsRemainingLessonsAndSpending() {
        val data = TrainerData(
            packages = listOf(TrainerPackage("p", LocalDate.of(2026, 10, 1), lessons = 10, amountChf = 600.0)),
            lessons = listOf(
                TrainerLesson("a", LocalDate.of(2026, 10, 11)),
                TrainerLesson("b", LocalDate.of(2026, 10, 18)),
                TrainerLesson("c", LocalDate.of(2026, 10, 25), costChf = 70.0, extra = true),
            ),
        )
        assertEquals(10, data.bought)
        assertEquals(2, data.used)
        assertEquals(8, data.remaining)
        assertEquals(670.0, data.spentChf, 0.01)
        assertNull(TrainerData().remaining)
    }

    @Test
    fun conEddySwitchAddsThenRemovesTheLesson() {
        val session = GymSession(
            key = "k", title = "Gambe", date = LocalDate.of(2026, 11, 8),
            start = LocalDateTime.of(2026, 11, 8, 18, 4, 33), durationMinutes = 55,
            caloriesKcal = null, averageHeartRateBpm = null, watchSource = null, exercises = emptyList(),
        )
        val other = TrainerLesson("old", LocalDate.of(2026, 11, 1))
        val on = TrainerData(lessons = listOf(other)).toggleLessonFor(session, "new")
        val added = on.lessons.single { it.id == "new" }
        assertEquals(LocalDate.of(2026, 11, 8), added.date)
        assertEquals(java.time.LocalTime.of(18, 4), added.time)
        assertEquals("Gambe", added.topic)
        assertEquals(55, added.durationMinutes)
        val off = on.toggleLessonFor(session, "unused")
        assertEquals(listOf(other), off.lessons)
    }

    @Test
    fun readsDatesAsTyped() {
        assertEquals(LocalDate.of(2026, 11, 6), FormValues.date("6.11.2026"))
        assertEquals(LocalDate.of(2026, 11, 6), FormValues.date("06/11/2026"))
        assertEquals(java.time.LocalTime.of(9, 5), FormValues.time("9.05"))
        assertEquals(12.5, FormValues.number("12,5")!!, 0.001)
    }
}

class TrainersAndHealthTest {

    @Test
    fun eachTrainerHasItsOwnAccount() {
        val data = TrainerData(
            trainers = listOf("Eddy", "Marco"),
            packages = listOf(
                TrainerPackage("p1", LocalDate.of(2026, 10, 1), lessons = 10, amountChf = 600.0),
                TrainerPackage("p2", LocalDate.of(2026, 11, 1), lessons = 5, amountChf = 300.0, trainer = "Marco"),
            ),
            lessons = listOf(
                TrainerLesson("l1", LocalDate.of(2026, 10, 2)),
                TrainerLesson("l2", LocalDate.of(2026, 11, 3), trainer = "Marco"),
                TrainerLesson("l3", LocalDate.of(2026, 11, 4), trainer = "Marco"),
            ),
        )
        assertEquals(9, data.account("Eddy").remaining)
        assertEquals(3, data.account("Marco").remaining)
        assertEquals(900.0, data.account(null).spentChf, 0.01)
        assertEquals("Marco", data.trainerByDay[LocalDate.of(2026, 11, 3)])

        val renamed = data.rename("Marco", "Marco R.")
        assertEquals(listOf("Eddy", "Marco R."), renamed.trainers)
        assertEquals(3, renamed.account("Marco R.").remaining)
        assertEquals(false, renamed.isUnused("Marco R."))
    }

    @Test
    fun regularChecksFollowTheLastVisit() {
        val today = LocalDate.of(2026, 11, 22)
        val data = HealthData(
            visits = listOf(
                HealthVisit("v1", LocalDate.of(2026, 4, 10), HealthType.HYGIENIST),
                HealthVisit("v2", LocalDate.of(2025, 12, 10), HealthType.SPECIALIST, provider = "Dermatologo Rossi", costChf = 150.0),
                HealthVisit("v3", LocalDate.of(2026, 3, 1), HealthType.LAB, costChf = 80.0),
                HealthVisit("v4", LocalDate.of(2026, 12, 5), HealthType.DENTIST),
            ),
        )
        val hygiene = data.state(HealthCheck("c1", HealthType.HYGIENIST, everyMonths = 6), today)
        assertEquals(LocalDate.of(2026, 10, 10), hygiene.next)
        assertEquals(CheckStatus.OVERDUE, hygiene.status)

        val derma = data.state(HealthCheck("c2", HealthType.SPECIALIST, 12, match = "dermatologo"), today)
        assertEquals(CheckStatus.SOON, derma.status)
        assertEquals(CheckStatus.NEVER, data.state(HealthCheck("c3", HealthType.SPECIALIST, 12, match = "cardiologo"), today).status)
        // An appointment already booked means the check is in order.
        assertEquals(CheckStatus.OK, data.state(HealthCheck("c4", HealthType.DENTIST, 12), today).status)

        assertEquals(listOf(HealthType.LAB to 80.0), data.costs(2026, today))
        assertEquals(1, data.upcoming(today).size)
    }
}

class GymInsightsTest {

    private fun session(date: LocalDate, exercises: List<ImportedExercise> = emptyList(), minutes: Long = 60) = GymSession(
        key = date.toString(), title = "Upper", date = date, start = date.atTime(18, 0), durationMinutes = minutes,
        caloriesKcal = 400.0, averageHeartRateBpm = null, watchSource = null, exercises = exercises,
    )

    private val bench = ImportedExercise("Bench Press (Barbell)", listOf(ImportedSet(kg = 100.0, reps = 10), ImportedSet(kg = 100.0, reps = 10)))
    private val squat = ImportedExercise("Squat (Barbell)", listOf(ImportedSet(kg = 120.0, reps = 5)))

    @Test
    fun summaryStreakAndMilestones() {
        val today = LocalDate.of(2026, 11, 24) // a Tuesday
        val sessions = listOf(
            session(LocalDate.of(2026, 11, 23), listOf(bench)),
            session(LocalDate.of(2026, 11, 17)),
            session(LocalDate.of(2026, 11, 10)),
            session(LocalDate.of(2026, 10, 15)),
            session(LocalDate.of(2026, 9, 1)),
            session(LocalDate.of(2026, 9, 8)),
            session(LocalDate.of(2026, 9, 15)),
            session(LocalDate.of(2026, 9, 22)),
        )
        val month = GymInsights.summary(sessions, GymPeriod.MONTH, today)
        assertEquals(3, month.sessions)
        assertEquals(180L, month.minutes)
        assertEquals(2000.0, month.volumeKg, 0.01)
        assertEquals(1, GymInsights.summary(sessions, GymPeriod.WEEK, today).sessions)
        assertEquals(8, GymInsights.summary(sessions, GymPeriod.ALL, today).sessions)
        // September: four weeks in a row.
        assertEquals(4, GymInsights.bestStreak(sessions))
        val milestone = GymInsights.sessionMilestone(sessions, today)
        assertEquals(10, milestone.next)
        assertEquals(0.8f, milestone.progress, 0.001f)
        assertEquals(R_WHALE_TIMES, GymInsights.comparison(300_000.0)!!.times, 0.001)
    }

    @Test
    fun challengesAndRecovery() {
        val today = LocalDate.of(2026, 11, 24)
        val sessions = listOf(
            session(LocalDate.of(2026, 11, 20), listOf(bench)),
            session(LocalDate.of(2026, 11, 2), listOf(squat)),
            session(LocalDate.of(2026, 10, 5), listOf(bench)),
        )
        val challenges = GymInsights.challenges(sessions, listOf(LocalDate.of(2026, 11, 7), LocalDate.of(2026, 11, 14)), today)
        assertEquals(3, challenges.size)
        assertEquals(2.0, challenges[0].current, 0.01)
        // 2.6 t this month against 2 t in October: done.
        assertTrue(challenges[1].done)
        assertEquals(2.0, challenges[2].current, 0.01)

        val hints = GymInsights.recovery(sessions, today)
        // Legs last trained on 2 November: 22 days; chest on 20 November is too recent.
        assertTrue(hints.any { it.group == MuscleGroup.QUADS && it.days == 22L })
        assertTrue(hints.none { it.group == MuscleGroup.CHEST })
    }

    @Test
    fun searchFindsByExerciseAndDate() {
        val sessions = listOf(session(LocalDate.of(2026, 11, 20), listOf(bench)), session(LocalDate.of(2026, 11, 2), listOf(squat)))
        assertEquals(1, GymInsights.search(sessions, "squat").size)
        assertEquals(1, GymInsights.search(sessions, "20.11.2026").size)
        assertEquals(2, GymInsights.search(sessions, "  ").size)
    }

    @Test
    fun sourceRulesDecideTheGymApp() {
        val rules = SourceRules(gymApps = setOf("hevy", "fitactive"), ignored = setOf("myfitnesspal"))
        assertTrue(rules.isGymApp("com.fitactive.official"))
        assertTrue(rules.isIgnored("com.myfitnesspal.android"))
        assertEquals(false, rules.isGymApp("com.garmin.android.apps.connectmobile"))
    }

    private companion object {
        const val R_WHALE_TIMES = 2.0
    }
}

class DiaryTodayTest {

    @Test
    fun decimalsUseTheComma() {
        assertEquals("12,8", 12.8.diaryDecimal())
        assertEquals("32,5", (32_456.0 / 1000.0).diaryDecimal())
    }

    @Test
    fun upNextJoinsPlanVisitsAndChecks() {
        // Friday 4 December 2026.
        val today = LocalDate.of(2026, 12, 4)
        val health = HealthData(
            visits = listOf(
                HealthVisit("v1", LocalDate.of(2026, 12, 10), HealthType.DENTIST, provider = "Dr. Rossi"),
                HealthVisit("v2", LocalDate.of(2027, 2, 1), HealthType.GP),
                HealthVisit("old", LocalDate.of(2026, 1, 15), HealthType.HYGIENIST),
            ),
            checks = listOf(
                HealthCheck("c1", HealthType.HYGIENIST, everyMonths = 6),
                HealthCheck("c2", HealthType.DENTIST, everyMonths = 12),
            ),
        )
        val items = UpNextList.build(WeekPlan.DEFAULT, health, today)
        val planned = items.filterIsInstance<UpNext.Planned>()
        // Friday, Saturday, Sunday from the usual week.
        assertEquals(listOf("Corso", "Dinamico con trainer", "Pesi – Parte alta"), planned.map { it.text })
        // The dentist on the 10th is listed; February is too far.
        assertEquals(listOf("v1"), items.filterIsInstance<UpNext.Visit>().map { it.visit.id })
        // Hygiene from January is overdue; the dentist check is already booked.
        val checks = items.filterIsInstance<UpNext.Check>()
        assertEquals(listOf(HealthType.HYGIENIST), checks.map { it.state.check.type })
        // Dated items in order, checks at the end.
        assertTrue(items.last() is UpNext.Check)
    }

    @Test
    fun blankDaysAreSkipped() {
        val plan = WeekPlan.DEFAULT.with(java.time.DayOfWeek.SATURDAY, "  ")
        val items = UpNextList.build(plan, HealthData(), LocalDate.of(2026, 12, 4))
        assertEquals(2, items.size)
    }
}

class SetsLabelTest {

    @Test
    fun setsWithTheSameWeightGoTogether() {
        val sets = listOf(ImportedSet(43.0, 12)) + List(3) { ImportedSet(43.0, 10) } + List(4) { ImportedSet(50.0, 10) }
        assertEquals("43 kg: 12, 10, 10, 10 · 4×10 @ 50 kg", ImportedExercise("Adduzione", sets).setsLabel())
        assertEquals("3×10 @ 150 kg", ImportedExercise("Leg press", List(3) { ImportedSet(150.0, 10) }).setsLabel())
        assertEquals("3×12", ImportedExercise("Crunch", List(3) { ImportedSet(reps = 12) }).setsLabel())
    }
}

class GymDuplicatesTest {

    private fun w(id: String, source: String, from: String, to: String) = ExerciseData(
        id = id,
        title = null,
        exerciseType = 0,
        startTime = Instant.parse(from),
        endTime = Instant.parse(to),
        durationMs = Instant.parse(to).toEpochMilli() - Instant.parse(from).toEpochMilli(),
        source = source,
    )

    @Test
    fun hevyOverlappingTheWatchIsDropped() {
        val garmin = w("g", "com.garmin.android.apps.connectmobile", "2026-12-08T09:43:00Z", "2026-12-08T10:54:00Z")
        val hevy = w("h", "com.hevy", "2026-12-08T09:24:00Z", "2026-12-08T10:39:00Z")
        val lateHevy = w("h2", "com.hevy", "2026-12-08T18:00:00Z", "2026-12-08T19:00:00Z")
        val mfp = w("m", "com.myfitnesspal.android", "2026-12-08T07:00:00Z", "2026-12-08T07:30:00Z")
        val kept = listOf(garmin, hevy, lateHevy, mfp).withoutGymDuplicates(SourceRules())
        assertEquals(listOf("g", "h2"), kept.map { it.id })
    }
}

class DiaryCoachTest {

    private val today = LocalDate.of(2026, 12, 16) // a Wednesday

    @Test
    fun cycleRunsFourWeeksThenStartsAgain() {
        val start = LocalDate.of(2026, 11, 30)
        assertEquals(CyclePosition(CycleWeek.ADAPT, 1), DiaryCoach.cycle(start, start))
        assertEquals(CyclePosition(CycleWeek.PUSH_HARD, 3), DiaryCoach.cycle(start, today))
        assertEquals(CyclePosition(CycleWeek.DELOAD, 4), DiaryCoach.cycle(start, LocalDate.of(2026, 12, 27)))
        assertEquals(CyclePosition(CycleWeek.ADAPT, 1), DiaryCoach.cycle(start, LocalDate.of(2026, 12, 28)))
        assertNull(DiaryCoach.cycle(null, today))
    }

    @Test
    fun planTextNamesTheMuscles() {
        assertTrue(MuscleGroup.QUADS in DiaryCoach.musclesOf("Pesi – Gambe"))
        assertTrue(MuscleGroup.CHEST in DiaryCoach.musclesOf("Pesi – Parte alta"))
        assertTrue(DiaryCoach.musclesOf("Corso").isEmpty())
    }

    @Test
    fun bodyBatteryWeighsOnTheVerdict() {
        val rested = emptyMap<MuscleGroup, LocalDate>()
        fun v(bb: Int?) = DiaryCoach.verdict("Pesi – Gambe", 80, 7.5, rested, null, today, bodyBattery = bb).verdict
        assertEquals(Verdict.PUSH, v(null))
        assertEquals(Verdict.PUSH, v(90))
        assertEquals(Verdict.PUSH, v(DiaryCoach.BATTERY_GOOD))
        assertEquals(Verdict.NORMAL, v(49))
        assertEquals(Verdict.RECOVER, v(20))
    }

    @Test
    fun bodyBatteryLogKeepsOnePerDayAndForgetsOldDays() {
        val log = BodyBatteryLog.with(mapOf(today.minusDays(200) to 50), today, 63, today)
        assertEquals(mapOf(today to 63), log)
        assertEquals(mapOf(today to 100), BodyBatteryLog.with(log, today, 140, today))
        assertTrue(BodyBatteryLog.with(log, today, null, today).isEmpty())
        assertEquals(63, BodyBatteryLog.parse(" 63 ").getOrNull())
        assertNull(BodyBatteryLog.parse("").getOrNull())
        assertTrue(BodyBatteryLog.parse("").isSuccess)
        assertTrue(BodyBatteryLog.parse("101").isFailure)
    }

    @Test
    fun verdicts() {
        val rested = emptyMap<MuscleGroup, LocalDate>()
        assertEquals(Verdict.PUSH, DiaryCoach.verdict("Pesi – Gambe", 80, 7.5, rested, null, today).verdict)
        assertEquals(Verdict.NORMAL, DiaryCoach.verdict("Pesi – Gambe", 60, 7.5, rested, null, today).verdict)
        assertEquals(Verdict.RECOVER, DiaryCoach.verdict("Pesi – Gambe", 80, 4.5, rested, null, today).verdict)
        val legsYesterday = mapOf(MuscleGroup.QUADS to today.minusDays(1))
        assertEquals(Verdict.RECOVER, DiaryCoach.verdict("Pesi – Gambe", 80, 8.0, legsYesterday, null, today).verdict)
        val deload = CyclePosition(CycleWeek.DELOAD, 4)
        assertEquals(Verdict.NORMAL, DiaryCoach.verdict("Pesi – Gambe", 85, 8.0, rested, deload, today).verdict)
        assertEquals(Verdict.REST, DiaryCoach.verdict("Riposo", 85, 8.0, rested, null, today).verdict)
        // The app reads 56 as "Meglio recuperare": the verdict follows it.
        assertEquals(Verdict.RECOVER, DiaryCoach.verdict("Corso", 56, 6.6, rested, null, today, readinessLevel = ReadinessLevel.LOW).verdict)
    }
}

class WeekPlanOverrideTest {

    @Test
    fun oneDayChangeWinsAndExpires() {
        val sat = LocalDate.of(2026, 12, 12)
        val plan = WeekPlan.DEFAULT.withOverride(sat, "Corsi", today = sat)
        assertEquals("Corsi", plan.forDate(sat))
        assertEquals("Dinamico con trainer", plan.forDate(sat.plusWeeks(1)))
        // A week later the old change is dropped on the next edit.
        val later = plan.withOverride(sat.plusDays(8), "Riposo", today = sat.plusDays(7))
        assertEquals(setOf(sat.plusDays(8)), later.overrides.keys)
        assertEquals("Dinamico con trainer", plan.withOverride(sat, null, today = sat).forDate(sat))
    }
}

class DiaryHabitsTest {

    private val today = LocalDate.of(2026, 12, 25)
    private val zone = ZoneId.of("Europe/Zurich")

    private fun night(wake: LocalDate, bedHour: Int, bedMinute: Int = 0, hours: Double = 7.0): Night {
        val bed = if (bedHour >= 12) wake.minusDays(1).atTime(bedHour, bedMinute) else wake.atTime(bedHour, bedMinute)
        return Night(wake, bed, hours)
    }

    @Test
    fun mainSleepPerMorningAndNapsLeftOut() {
        fun sleep(start: LocalDateTime, hours: Double) = tech.mmarca.openvitals.domain.model.SleepData(
            id = start.toString(),
            startTime = start.atZone(zone).toInstant(),
            endTime = start.plusMinutes((hours * 60).toLong()).atZone(zone).toInstant(),
            durationMs = (hours * 3_600_000).toLong(),
            source = "garmin",
        )
        val nights = DiaryNights.nights(
            listOf(sleep(LocalDateTime.of(2026, 12, 24, 23, 17), 5.9), sleep(LocalDateTime.of(2026, 12, 25, 14, 0), 1.0)),
            zone,
        )
        assertEquals(1, nights.size)
        assertEquals(today, nights[0].wake)
        assertTrue(!DiaryNights.onTime(nights[0]))
    }

    @Test
    fun onTimeMeansTheEveningBeforeUpTo23() {
        assertTrue(DiaryNights.onTime(night(today, 22, 40)))
        assertTrue(DiaryNights.onTime(night(today, 23, 0)))
        assertTrue(!DiaryNights.onTime(night(today, 23, 17)))
        assertTrue(!DiaryNights.onTime(night(today, 0, 30)))
    }

    @Test
    fun aLateNightStaysPutAndSevenMakeARound() {
        val start = today.minusDays(20)
        val nights = (0L..9L).map { back -> night(today.minusDays(back), if (back == 3L) 23 else 22, if (back == 3L) 45 else 30) }
        val bed = DiaryNights.challenge(nights, start, today)
        // 9 on time, 1 late: one round of 7 done, night 2 of the next.
        assertEquals(1, bed.completed)
        assertEquals(2, bed.night)
        assertEquals(false, bed.week[3])
        assertEquals(true, bed.lastNightOnTime)
        assertNull(DiaryNights.challenge(emptyList(), start, today).lastNightOnTime)
    }

    @Test
    fun habitsTickFromDataOrByHandAndRoughHalvesSteps() {
        val habits = DiaryHabits.build(150.0, 140.0, 5_000, 8_000.0, trainedToday = false, restDay = false, manual = setOf(HabitKind.TRAINING), rough = false)
        assertEquals(listOf(true, false, true), habits.map { it.done })
        assertTrue(habits[2].manual)
        assertEquals(4_000.0, DiaryHabits.stepsTarget(8_000.0, rough = true), 0.0)
        val rough = DiaryHabits.build(150.0, 140.0, 5_000, 8_000.0, trainedToday = false, restDay = true, manual = emptySet(), rough = true)
        assertTrue(rough.all { it.done })
    }

    @Test
    fun headline() {
        val open = listOf(Habit(HabitKind.PROTEIN, false), Habit(HabitKind.STEPS, false), Habit(HabitKind.TRAINING, true))
        val h = DiaryHeadline.build("Pesi – Gambe", listOf("Gambe"), false, open, rough = false, sleepHours = 7.5)
        assertEquals(tech.mmarca.openvitals.R.string.headline_done, h[0].text)
        assertEquals(tech.mmarca.openvitals.R.string.headline_left_many, h[1].text)
        assertEquals(tech.mmarca.openvitals.R.string.headline_short_night, DiaryHeadline.build("Corso", emptyList(), false, open, false, 5.0)[1].text)
        assertEquals(tech.mmarca.openvitals.R.string.headline_rough, DiaryHeadline.build("Corso", emptyList(), false, open, true, 5.0).single().text)
        val done = open.map { it.copy(done = true) }
        assertEquals(tech.mmarca.openvitals.R.string.headline_all_done, DiaryHeadline.build("Corso", emptyList(), false, done, false, 5.0).single().text)
    }

    @Test
    fun insightsNeedThreeOfEachAndSayTheDirection() {
        val lift = ImportedExercise("Squat", listOf(ImportedSet(kg = 100.0, reps = 10)))
        fun s(date: LocalDate, kg: Double) = GymSession(
            key = date.toString(), title = "Gambe", date = date, start = date.atTime(18, 0), durationMinutes = 60,
            caloriesKcal = null, averageHeartRateBpm = null, watchSource = null,
            exercises = listOf(lift.copy(sets = listOf(ImportedSet(kg = kg, reps = 10)))),
        )
        val days = (1L..6L).map { today.minusDays(it * 2) }
        val sessions = days.mapIndexed { i, d -> s(d, if (i < 3) 110.0 else 100.0) }
        val nights = days.mapIndexed { i, d -> night(d, if (i < 3) 22 else 0, 30, if (i < 3) 7.5 else 5.5) }
        val out = DiaryInsights.build(sessions, nights, emptyMap(), today)
        assertEquals(tech.mmarca.openvitals.R.string.insight_sleep_volume_more, out[0].text)
        assertEquals(10, out[0].args[0])
        assertEquals(tech.mmarca.openvitals.R.string.insight_bed_hours, out[1].text)
        assertTrue(DiaryInsights.build(sessions.take(4), nights.take(4), emptyMap(), today).isEmpty())
    }

    @Test
    fun roughDayMeansRecover() {
        val v = DiaryCoach.verdict("Pesi – Gambe", 80, 7.5, emptyMap(), null, today, rough = true)
        assertEquals(Verdict.RECOVER, v.verdict)
    }
}

class DiaryNextWeekTest {

    private val today = LocalDate.of(2026, 12, 27)

    private fun ex(name: String, kg: Double?, vararg reps: Int) = ImportedExercise(name, reps.map { ImportedSet(kg = kg, reps = it) })

    @Test
    fun heavierWhereEverySetHitTheTopLighterUnderTheLow() {
        assertEquals(Change.UP, DiaryNextWeek.suggest(ex("Squat", 60.0, 12, 12, 13), false)!!.change)
        assertEquals(62.5, DiaryNextWeek.suggest(ex("Squat", 60.0, 12, 12, 13), false)!!.nextKg!!, 0.0)
        assertEquals(18.0, DiaryNextWeek.suggest(ex("Panca Inclinata (Manubrio)", 16.0, 12, 12, 12), false)!!.nextKg!!, 0.0)
        val same = DiaryNextWeek.suggest(ex("Squat", 60.0, 12, 11, 10), false)!!
        assertEquals(Change.SAME, same.change)
        assertEquals(60.0, same.nextKg!!, 0.0)
        assertEquals(57.5, DiaryNextWeek.suggest(ex("Squat", 60.0, 8, 5), false)!!.nextKg!!, 0.0)
        // Assisted: lower the help when every rep is there.
        assertEquals(38.5, DiaryNextWeek.suggest(ex("Dip Tricipiti (Assistito)", 41.0, 12, 12), false)!!.nextKg!!, 0.0)
    }

    @Test
    fun aLightWeekHoldsTheWeightAndTakesASetOff() {
        val s = DiaryNextWeek.suggest(ex("Squat", 60.0, 12, 12, 12), light = true)!!
        assertEquals(Change.SAME, s.change)
        assertEquals(2, s.nextSets)
        val nights = (0L..3L).map { Night(today.minusDays(it), today.minusDays(it + 1).atTime(23, 30), 5.2) }
        assertEquals(LightReason.SLEEP, DiaryNextWeek.lightReason(nights, emptyMap(), null, today))
        assertEquals(LightReason.DELOAD, DiaryNextWeek.lightReason(emptyList(), emptyMap(), CyclePosition(CycleWeek.DELOAD, 4), today))
        assertNull(DiaryNextWeek.lightReason(emptyList(), mapOf(today to 30), null, today))
    }

    @Test
    fun weightsDaysStartFromTheSameWeekday() {
        val wed = LocalDate.of(2026, 12, 23)
        val legs = GymSession(
            key = "w", title = "Gambe", date = wed, start = wed.atTime(18, 0), durationMinutes = 70,
            caloriesKcal = null, averageHeartRateBpm = null, watchSource = null,
            exercises = listOf(ex("Leg Press", 120.0, 12, 12, 12), ImportedExercise("Vogatore", listOf(ImportedSet(seconds = 240, km = 1.0)))),
        )
        val days = DiaryNextWeek.build(WeekPlan.DEFAULT, listOf(legs), today, light = false)
        assertEquals(LocalDate.of(2026, 12, 28), days.first().date)
        val wednesday = days[2]
        assertTrue(wednesday.weights)
        assertEquals(legs, wednesday.from)
        assertEquals(listOf("Leg Press"), wednesday.exercises.map { it.name })
        assertTrue(!days[0].weights) // Monday: course
        assertTrue(days[3].rest)
        assertTrue(days[6].weights && days[6].from == null) // Sunday upper body: no Sunday session yet
        val text = DiaryNextWeek.copyText(days, listOf(legs), emptyList(), emptyMap(), today, null)
        assertTrue("Leg Press: 3×12 @ 122,5 kg (era 120)" in text)
    }
}

class DiaryDayKindTest {

    private val day = LocalDate.of(2026, 12, 23)

    private fun session(vararg names: String, title: String = "Allenamento") = GymSession(
        key = title + names.joinToString(), title = title, date = day, start = day.atTime(18, 0), durationMinutes = 60,
        caloriesKcal = null, averageHeartRateBpm = null, watchSource = null,
        exercises = names.map { ImportedExercise(it, listOf(ImportedSet(kg = 40.0, reps = 10), ImportedSet(kg = 40.0, reps = 10))) },
    )

    @Test
    fun legsUpperTrainerOrNothing() {
        assertEquals(DayKind.LEGS, DiaryDayKind.of(listOf(session("Leg Press", "Leg Extension (Macchina)", "Panca Piana")), false))
        assertEquals(DayKind.UPPER, DiaryDayKind.of(listOf(session("Panca Piana", "Alzate Laterali (Manubrio)")), false))
        assertEquals(DayKind.UPPER, DiaryDayKind.of(listOf(session()), false))
        assertEquals(DayKind.TRAINER, DiaryDayKind.of(listOf(session("Leg Press")), true))
        assertNull(DiaryDayKind.of(emptyList(), false))
    }
}
