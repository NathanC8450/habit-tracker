package com.nathancameron.habit.domain

import com.nathancameron.habit.data.LoggedExercise
import com.nathancameron.habit.data.LoggedSession
import com.nathancameron.habit.data.LoggedWalk
import com.nathancameron.habit.data.SessionDetail
import com.nathancameron.habit.data.WorkoutRepository
import com.nathancameron.habit.domain.game.Activity
import com.nathancameron.habit.domain.game.ActivityType
import com.nathancameron.habit.domain.game.activityType
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.SessionKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import java.time.DayOfWeek
import java.time.LocalDate

/** In-memory stand-in for Room, with the same soft-delete semantics. */
class FakeRepo : WorkoutRepository {
    private var clock = 0L
    val sessions = mutableListOf<LoggedSession>()
    val deleted = mutableSetOf<String>()
    val exercises = mutableListOf<LoggedExercise>()
    val walks = mutableSetOf<LocalDate>()
    val levels = mutableMapOf<String, Int>()
    val plans = mutableMapOf<LocalDate, Set<DayOfWeek>>()

    private fun live() = sessions.filter { it.id !in deleted }

    override fun observeSessions(): Flow<List<LoggedSession>> = emptyFlow()
    override fun observeSessionDetails(): Flow<List<SessionDetail>> = emptyFlow()
    override fun observeWalks(): Flow<List<LoggedWalk>> = emptyFlow()
    override fun observeLevels(): Flow<Map<String, Int>> = emptyFlow()
    override fun observeWeekPlan(weekStart: LocalDate): Flow<Set<DayOfWeek>> = emptyFlow()

    override suspend fun activities(): List<Activity> =
        live().map { Activity(it.date, it.kind.activityType()) } +
            walks.map { Activity(it, ActivityType.DOG_WALK) }

    override suspend fun sessionDetails(): List<SessionDetail> =
        live().map { s -> SessionDetail(s, exercises.filter { it.sessionId == s.id }) }

    override suspend fun levels(): Map<String, Int> = levels.toMap()

    override suspend fun lastMainTemplateId(): String? =
        live().filter { it.kind == SessionKind.MAIN }.maxWithOrNull(compareBy({ it.date }, { it.createdAt }))?.templateId

    override suspend fun lastValuesAtLevel(exerciseId: String, level: Int): List<Int>? {
        val mains = live().filter { it.kind != SessionKind.KEEPER }.sortedWith(compareBy({ it.date }, { it.createdAt }))
        return mains.flatMap { s -> exercises.filter { it.sessionId == s.id } }
            .lastOrNull { it.exerciseId == exerciseId && it.level == level && it.status != com.nathancameron.habit.domain.workout.ExerciseStatus.SKIPPED }?.setValues
    }

    override suspend fun weekPlan(weekStart: LocalDate): Set<DayOfWeek> = plans[weekStart] ?: emptySet()

    override suspend fun saveSession(
        templateId: String, kind: SessionKind, date: LocalDate, xp: Int, multiplier: Double, results: List<ExerciseResult>,
    ): String {
        val id = "s${sessions.size + 1}"
        sessions += LoggedSession(id, templateId, kind, date, xp, multiplier, createdAt = ++clock)
        results.forEachIndexed { i, r ->
            exercises += LoggedExercise(
                "$id-e$i", id, r.exerciseId, r.level, r.setValues, r.effort, r.jointPain, r.formScore,
                status = r.status, skipReason = r.skipReason, weightKg = r.topWeightKg,
                customName = r.customName, customGroup = r.customGroup, customMeasure = r.customMeasure,
                setWeights = r.setWeights, pain = r.pain, setTypes = r.setTypes,
            )
        }
        return id
    }

    override suspend fun updateExerciseLog(logId: String, setValues: List<Int>, effort: Effort, jointPain: Boolean) {
        val i = exercises.indexOfFirst { it.id == logId }
        exercises[i] = exercises[i].copy(setValues = setValues, effort = effort, jointPain = jointPain)
    }

    override suspend fun lastLog(exerciseId: String): LoggedExercise? =
        live().sortedWith(compareBy({ it.date }, { it.createdAt }))
            .flatMap { s -> exercises.filter { it.sessionId == s.id } }
            .lastOrNull { it.exerciseId == exerciseId && it.status != com.nathancameron.habit.domain.workout.ExerciseStatus.SKIPPED }

    override suspend fun replaceExerciseLog(logId: String, result: ExerciseResult) {
        val i = exercises.indexOfFirst { it.id == logId }
        val old = exercises[i]
        exercises[i] = LoggedExercise(
            old.id, old.sessionId, result.exerciseId, result.level, result.setValues, result.effort, result.jointPain, result.formScore,
            status = result.status, skipReason = result.skipReason, weightKg = result.topWeightKg,
            customName = result.customName, customGroup = result.customGroup, customMeasure = result.customMeasure,
            setWeights = result.setWeights,
        )
    }

    override suspend fun deleteExerciseLog(logId: String) {
        exercises.removeAll { it.id == logId }
    }

    override suspend fun addExerciseLog(sessionId: String, kind: SessionKind, result: ExerciseResult) {
        exercises += LoggedExercise(
            "$sessionId-e${exercises.size}", sessionId, result.exerciseId, result.level, result.setValues, result.effort, result.jointPain,
            status = result.status, weightKg = result.topWeightKg, setWeights = result.setWeights,
        )
    }

    override suspend fun deleteSession(sessionId: String) {
        deleted += sessionId
    }

    override suspend fun replaceLevels(levels: Map<String, Int>) {
        this.levels.clear()
        this.levels.putAll(levels)
    }

    override suspend fun setWalk(date: LocalDate, done: Boolean, xp: Int) {
        if (done) walks += date else walks -= date
    }

    override suspend fun setWeekPlan(weekStart: LocalDate, days: Set<DayOfWeek>) {
        plans[weekStart] = days
    }
}
