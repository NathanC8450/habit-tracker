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
import com.nathancameron.habit.domain.workout.Restart
import com.nathancameron.habit.domain.workout.Dumbbells
import com.nathancameron.habit.domain.workout.Explain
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
    /** What you did last time (any level): shown beside each set. */
    val last: LastTime? = null,
    /** Why these targets and this weight, in plain words (tap a target to see it). */
    val why: String = "",
    /** Flagged joints this exercise loads (from Limitations). */
    val cautions: List<com.nathancameron.habit.domain.game.Joint> = emptyList(),
    /** Dumbbells you own, per dumbbell; weights snap to these. */
    val ownedKg: List<Double> = emptyList(),
) {
    val isCustom: Boolean get() = customGroup != null
    val group: MuscleGroup get() = customGroup ?: ExerciseCatalog.groupOf(exercise.id)
}
data class PlannedSession(
    val template: SessionTemplate,
    val exercises: List<PlannedExercise>,
    /** Days since you last trained, when it's [Restart.AFTER_DAYS] or more: this session is eased. */
    val restartAfterDays: Int? = null,
)

data class ExerciseOutcome(val exercise: Exercise, val advice: Advice?)
data class SessionOutcome(
    val xp: Int,
    val multiplier: Double,
    val outcomes: List<ExerciseOutcome>,
    /** Personal records set in this session, in plain words. */
    val records: List<String> = emptyList(),
)

/** Last time's sets for an exercise. */
data class LastTime(val values: List<Int>, val weights: List<Double?>, val level: Int)

data class Tonight(val plan: TodayPlan, val template: SessionTemplate?)

data class WidgetSnapshot(val tonight: Tonight, val dayStreak: Int, val weekStreak: Int)

/** Application logic: everything the screens and the reminder worker need, on top of the repository. */
class WorkoutService(
    private val repo: WorkoutRepository,
    /** Starting levels from the setup questionnaire; the replay starts from these instead of level 1. */
    private val baselineLevels: suspend () -> Map<String, Int> = { emptyMap() },
    /** Setup answers: joints to look after and owned dumbbells. */
    private val profile: suspend () -> com.nathancameron.habit.domain.game.Profile? = { null },
    /** Workouts other apps saved to Health Connect, as recovery load. */
    private val outsideLoad: suspend () -> List<LoadEntry> = { emptyList() },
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
        val p = profile()
        val gap = Restart.daysOff(repo.activities().filter { it.type != ActivityType.DOG_WALK }.map { it.date }, today())
        val easing = gap != null && gap >= Restart.AFTER_DAYS
        val planned = template.exerciseIds.map { id -> plan(template, id, levels, p, easing) }
        return PlannedSession(template, planned, restartAfterDays = gap?.takeIf { easing })
    }

    /** Plans one exercise for a session (used when adding or swapping): your level, sets and targets. */
    suspend fun planExercise(template: SessionTemplate, exerciseId: String): PlannedExercise =
        plan(template, exerciseId, repo.levels(), profile(), easing = false)

    private suspend fun plan(
        template: SessionTemplate,
        id: String,
        levels: Map<String, Int>,
        p: com.nathancameron.habit.domain.game.Profile?,
        easing: Boolean,
    ): PlannedExercise {
        val exercise = Program.exercises.getValue(id)
        val level = (levels[id] ?: 1).coerceIn(1, exercise.maxLevel)
        val fullSets = Program.setsFor(template, exercise)
        val sets = if (easing) Restart.sets(fullSets) else fullSets
        val lastAtLevel = repo.lastValuesAtLevel(id, level)
        val targets = if (easing) List(sets) { exercise.level(level).min } else ProgressionEngine.targetsFor(exercise, level, sets, lastAtLevel)
        val owned = p?.dumbbellsKg.orEmpty()
        val lastKg = repo.lastWeightKg(id)
        val levelKg = Program.levelWeightKg(exercise.level(level))
        val weight = Dumbbells.snap(lastKg ?: levelKg, owned)
        return PlannedExercise(
            exercise, level, sets, targets, weight,
            last = lastTime(id),
            why = Explain.targets(exercise, level, lastAtLevel, easing) + " " + Explain.weight(lastKg, levelKg, weight, owned),
            cautions = p?.let { com.nathancameron.habit.domain.game.Onboarding.jointsFor(id, it.joints) }.orEmpty(),
            ownedKg = owned,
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
                r.jointPain || com.nathancameron.habit.domain.workout.PainScale.zone(r.pain) != com.nathancameron.habit.domain.workout.PainZone.GREEN -> ProgressionEngine.advise(exercise, r)
                else -> null
            }
            ExerciseOutcome(exercise, advice)
        }

        val records = records(results) // before saving, so this session isn't its own baseline
        repo.saveSession(template.id, template.kind, date, xp, multiplier, results)
        recomputeLevels()
        return SessionOutcome(xp, multiplier, outcomes, records)
    }

    private suspend fun lastTime(exerciseId: String): LastTime? =
        repo.lastLog(exerciseId)?.let { LastTime(it.setValues, it.setWeights, it.level) }

    /**
     * Personal records in [results] against everything logged before: more reps (or seconds) in one
     * set at the same level, or a heavier weight than ever for that exercise.
     */
    suspend fun records(results: List<ExerciseResult>): List<String> {
        val history = repo.sessionDetails().flatMap { it.exercises }.filter { it.status != ExerciseStatus.SKIPPED }
        return results.filter { it.status != ExerciseStatus.SKIPPED && it.workingValues.isNotEmpty() }.mapNotNull { r ->
            val past = history.filter { it.exerciseId == r.exerciseId }
            if (past.isEmpty()) return@mapNotNull null // a first time isn't a record
            val name = r.customName ?: Program.exercises[r.exerciseId]?.name ?: return@mapNotNull null
            val unit = if ((r.customMeasure ?: Program.exercises[r.exerciseId]?.measure) == Measure.SECONDS) " s" else " reps"
            val bestAtLevel = past.filter { it.level == r.level }.flatMap { it.toResult().workingValues }.maxOrNull()
            val heaviest = past.mapNotNull { it.toResult().topWeightKg }.maxOrNull()
            val top = r.topWeightKg
            when {
                top != null && heaviest != null && top > heaviest -> "$name: heaviest yet, ${fmtKg(top)} kg"
                bestAtLevel != null && r.workingValues.max() > bestAtLevel -> "$name: best set yet at this level, ${r.workingValues.max()}$unit"
                else -> null
            }
        }
    }

    private fun fmtKg(kg: Double) = if (kg % 1.0 == 0.0) kg.toInt().toString() else "%.1f".format(kg)

    /** History: rewrite one logged exercise (sets, weights, effort, pain, status). */
    suspend fun replaceExercise(logId: String, result: ExerciseResult) {
        require(result.setValues.all { it >= 0 }) { "Reps/seconds can't be negative" }
        repo.replaceExerciseLog(logId, result)
        recomputeLevels()
    }

    /** History: remove one exercise from a logged session. */
    suspend fun removeExercise(logId: String) {
        repo.deleteExerciseLog(logId)
        recomputeLevels()
    }

    /** History: add an exercise to a logged session, pre-filled with its planned sets. */
    suspend fun addExerciseToSession(sessionId: String, kind: SessionKind, exerciseId: String) {
        val template = Program.allTemplates.values.firstOrNull { it.kind == kind } ?: Program.extra
        val p = planExercise(template, exerciseId)
        repo.addExerciseLog(
            sessionId, kind,
            ExerciseResult(exerciseId, p.level, p.targets, Effort.GOOD, jointPain = false, setWeights = List(p.sets) { p.weightKg }, weightKg = p.weightKg),
        )
        recomputeLevels()
    }

    /** An exercise that isn't in the program: one level, your own sets and rep range. */
    fun planCustom(name: String, group: MuscleGroup, measure: Measure, sets: Int, target: Int, weightKg: Double?): PlannedExercise {
        val e = CustomExercises.exercise(name, measure, sets, target, target)
        return PlannedExercise(e, 1, sets, List(sets) { target }, weightKg, customGroup = group)
    }

    /** Recovery nudges for [date], from everything logged (skipped exercises don't count). */
    suspend fun recovery(date: LocalDate = today()): List<RecoveryNote> = Recovery.notes(loadEntries(), date)

    suspend fun loadEntries(): List<LoadEntry> = runCatching { outsideLoad() }.getOrDefault(emptyList()) + repo.sessionDetails().flatMap { d ->
        d.exercises.filter { it.status != ExerciseStatus.SKIPPED }.map { e ->
            LoadEntry(d.session.date, e.customGroup ?: ExerciseCatalog.groupOf(e.exerciseId), e.toResult().workingValues.count { it > 0 }, d.session.kind)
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
