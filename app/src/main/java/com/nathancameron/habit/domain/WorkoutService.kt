package com.nathancameron.habit.domain

import com.nathancameron.habit.data.WorkoutRepository
import com.nathancameron.habit.domain.game.ActivityType
import com.nathancameron.habit.domain.game.Gamification
import com.nathancameron.habit.domain.game.activityType
import com.nathancameron.habit.domain.workout.Advice
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.LevelReplay
import com.nathancameron.habit.domain.workout.ReplayEntry
import com.nathancameron.habit.domain.workout.Exercise
import com.nathancameron.habit.domain.workout.RecoveryNote
import com.nathancameron.habit.domain.workout.Recovery
import com.nathancameron.habit.domain.workout.MuscleGroup
import com.nathancameron.habit.domain.workout.Measure
import com.nathancameron.habit.domain.workout.LoadEntry
import com.nathancameron.habit.domain.workout.Level
import com.nathancameron.habit.domain.workout.ExerciseStatus
import com.nathancameron.habit.domain.workout.ExerciseCatalog
import com.nathancameron.habit.domain.workout.CustomExercises
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.domain.workout.ProgressionEngine
import com.nathancameron.habit.domain.workout.SessionKind
import com.nathancameron.habit.domain.workout.SessionTemplate
import com.nathancameron.habit.domain.workout.TodayKind
import com.nathancameron.habit.domain.workout.TodayPlan
import com.nathancameron.habit.domain.workout.WeekRules
import com.nathancameron.habit.domain.workout.WeekState
import java.time.DayOfWeek
import java.time.LocalDate

data class PlannedExercise(
    val exercise: Exercise,
    val level: Int,
    val sets: Int,
    val targets: List<Int>,
    /** Weight to start from, per dumbbell: what you used last time, else what the level is written for. */
    val weightKg: Double? = null,
    /** Custom exercises carry their own muscle group. */
    val customGroup: MuscleGroup? = null,
) {
    val isCustom: Boolean get() = customGroup != null
    val group: MuscleGroup get() = customGroup ?: ExerciseCatalog.groupOf(exercise.id)
}
data class PlannedSession(val template: SessionTemplate, val exercises: List<PlannedExercise>)

data class ExerciseOutcome(val exercise: Exercise, val advice: Advice?)
data class SessionOutcome(val xp: Int, val multiplier: Double, val outcomes: List<ExerciseOutcome>)

data class Tonight(val plan: TodayPlan, val template: SessionTemplate?)

data class WidgetSnapshot(val tonight: Tonight, val dayStreak: Int, val weekStreak: Int)

/** Application logic: everything the screens and the reminder worker need, on top of the repository. */
class WorkoutService(
    private val repo: WorkoutRepository,
    /** Starting levels from the setup questionnaire; the replay starts from these instead of level 1. */
    private val baselineLevels: suspend () -> Map<String, Int> = { emptyMap() },
    private val today: () -> LocalDate = { LocalDate.now() },
) {

    fun currentDate(): LocalDate = today()

    /** On Sunday you plan next week; on any other day you edit this week. */
    fun planningWeekStart(date: LocalDate = today()): LocalDate =
        if (date.dayOfWeek == DayOfWeek.SUNDAY) WeekRules.weekStart(date).plusWeeks(1) else WeekRules.weekStart(date)

    suspend fun weekState(date: LocalDate = today()): WeekState {
        val activities = repo.activities()
        val mains = activities.filter { it.type == ActivityType.MAIN_SESSION }.map { it.date }
        val thisWeek = WeekRules.weekStart(date)
        return WeekState(
            today = date,
            plannedDays = repo.weekPlan(thisWeek),
            mainDatesThisWeek = mains.filter { WeekRules.weekStart(it) == thisWeek && it <= date },
            lastMainDate = mains.filter { it <= date }.maxOrNull(),
            // Only the plan's own sessions settle tonight; a bonus Arm day doesn't replace a main session.
            trainedToday = activities.any { it.date == date && (it.type == ActivityType.MAIN_SESSION || it.type == ActivityType.KEEPER) },
        )
    }

    suspend fun tonight(date: LocalDate = today()): Tonight {
        val plan = WeekRules.todaysPlan(weekState(date))
        val template = when (plan.kind) {
            TodayKind.MAIN -> Program.nextMain(repo.lastMainTemplateId())
            TodayKind.KEEPER -> Program.keeperFor(date)
            TodayKind.DONE -> null
        }
        return Tonight(plan, template)
    }

    suspend fun planSession(templateId: String): PlannedSession {
        val template = Program.allTemplates.getValue(templateId)
        val levels = repo.levels()
        val planned = template.exerciseIds.map { id ->
            val exercise = Program.exercises.getValue(id)
            val level = (levels[id] ?: 1).coerceIn(1, exercise.maxLevel)
            val sets = Program.setsFor(template, exercise)
            val last = repo.lastValuesAtLevel(id, level)
            PlannedExercise(exercise, level, sets, ProgressionEngine.targetsFor(exercise, level, sets, last), startWeight(id, exercise.level(level)))
        }
        return PlannedSession(template, planned)
    }

    /** Plans one exercise for a session (used when swapping): your level there, sets and targets. */
    suspend fun planExercise(template: SessionTemplate, exerciseId: String): PlannedExercise {
        val exercise = Program.exercises.getValue(exerciseId)
        val level = (repo.levels()[exerciseId] ?: 1).coerceIn(1, exercise.maxLevel)
        val sets = Program.setsFor(template, exercise)
        return PlannedExercise(
            exercise, level, sets, ProgressionEngine.targetsFor(exercise, level, sets, repo.lastValuesAtLevel(exerciseId, level)),
            startWeight(exerciseId, exercise.level(level)),
        )
    }

    /** Today back to [Program.BACKFILL_DAYS] days ago: the dates a session or walk can be logged for. */
    fun loggableDates(date: LocalDate = today()): List<LocalDate> =
        (0..Program.BACKFILL_DAYS).map { date.minusDays(it) }

    private fun requireLoggable(date: LocalDate) {
        val now = today()
        require(!date.isAfter(now)) { "Can't log a future date" }
        require(!date.isBefore(now.minusDays(Program.BACKFILL_DAYS))) { "Can only backfill ${Program.BACKFILL_DAYS} days" }
    }

    /**
     * Log a session for [date] (today, or backfilled from paper notes). XP uses only history
     * before that date, so backfilling never borrows streaks from the future. Levels are then
     * recomputed by replay, so a backfilled session slots into the right place in the history.
     */
    suspend fun logSession(template: SessionTemplate, results: List<ExerciseResult>, date: LocalDate = today()): SessionOutcome {
        requireLoggable(date)
        val type = template.kind.activityType()
        val historyBefore = repo.activities().filter { it.date < date }
        val multiplier = Gamification.multiplier(historyBefore, date)
        val xp = Gamification.xpFor(type, historyBefore, date)

        // (The screen won't finish an empty workout; an empty list here is a quick log from tests.)
        require(results.isEmpty() || results.any { it.status != ExerciseStatus.SKIPPED }) { "Mark at least one exercise as done or fell short to log this workout" }
        val outcomes = results.mapNotNull { logged ->
            val exercise = Program.exercises[logged.exerciseId] ?: return@mapNotNull null // custom: no ladder
            val r = logged.forProgression() ?: return@mapNotNull ExerciseOutcome(exercise, null)
            // Main and bonus sessions drive progression. Keepers and extras: only joint pain counts.
            val light = template.kind == SessionKind.KEEPER || template.kind == SessionKind.EXTRA
            val advice = when {
                !light -> ProgressionEngine.advise(exercise, r)
                r.jointPain -> ProgressionEngine.advise(exercise, r)
                else -> null
            }
            ExerciseOutcome(exercise, advice)
        }

        repo.saveSession(template.id, template.kind, date, xp, multiplier, results)
        recomputeLevels()
        return SessionOutcome(xp, multiplier, outcomes)
    }

    private suspend fun startWeight(exerciseId: String, level: Level): Double? =
        repo.lastWeightKg(exerciseId) ?: Program.levelWeightKg(level)

    /** An exercise that isn't in the program: one level, your own sets and rep range. */
    fun planCustom(name: String, group: MuscleGroup, measure: Measure, sets: Int, target: Int, weightKg: Double?): PlannedExercise {
        val e = CustomExercises.exercise(name, measure, sets, target, target)
        return PlannedExercise(e, 1, sets, List(sets) { target }, weightKg, customGroup = group)
    }

    /** Recovery nudges for [date], from everything logged (skipped exercises don't count). */
    suspend fun recovery(date: LocalDate = today()): List<RecoveryNote> = Recovery.notes(loadEntries(), date)

    suspend fun loadEntries(): List<LoadEntry> = repo.sessionDetails().flatMap { d ->
        d.exercises.filter { it.status != ExerciseStatus.SKIPPED }.map { e ->
            LoadEntry(d.session.date, e.customGroup ?: ExerciseCatalog.groupOf(e.exerciseId), e.setValues.count { it > 0 }, d.session.kind)
        }
    }

    /** Fix a typo in a logged exercise. XP stays as awarded; levels are replayed. */
    suspend fun editExercise(logId: String, setValues: List<Int>, effort: Effort, jointPain: Boolean) {
        require(setValues.all { it >= 0 }) { "Reps/seconds can't be negative" }
        repo.updateExerciseLog(logId, setValues, effort, jointPain)
        recomputeLevels()
    }

    /** Soft-delete a session; its XP drops out of the totals and levels are replayed. */
    suspend fun deleteSession(sessionId: String) {
        repo.deleteSession(sessionId)
        recomputeLevels()
    }

    /** Levels are derived data: replay every non-deleted session in date order. */
    suspend fun recomputeLevels(): Map<String, Int> {
        val entries = repo.sessionDetails().map { d ->
            ReplayEntry(d.session.date, d.session.createdAt, d.session.kind, d.exercises.map { it.toResult() })
        }
        val levels = LevelReplay.replay(entries, baselineLevels())
        repo.replaceLevels(levels)
        return levels
    }

    /** What the widget shows. */
    suspend fun snapshot(date: LocalDate = today()): WidgetSnapshot {
        val activities = repo.activities()
        return WidgetSnapshot(tonight(date), Gamification.dayStreak(activities, date), Gamification.weekStreak(activities, date))
    }

    suspend fun setWalk(done: Boolean, date: LocalDate = today()) {
        requireLoggable(date)
        repo.setWalk(date, done, ActivityType.DOG_WALK.baseXp)
    }

    /** Up to two evenings; picking a third replaces the oldest pick in the UI. */
    suspend fun setWeekPlan(weekStart: LocalDate, days: Set<DayOfWeek>) {
        require(days.size <= WeekRules.MAINS_PER_WEEK) { "Pick at most ${WeekRules.MAINS_PER_WEEK} evenings" }
        repo.setWeekPlan(weekStart, days)
    }
}
