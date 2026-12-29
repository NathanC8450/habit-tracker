package com.nathancameron.habit.data

import com.nathancameron.habit.domain.game.Activity
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.ExerciseStatus
import com.nathancameron.habit.domain.workout.Measure
import com.nathancameron.habit.domain.workout.MuscleGroup
import com.nathancameron.habit.domain.workout.SkipReason
import com.nathancameron.habit.domain.workout.SessionKind
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

data class LoggedSession(
    val id: String,
    val templateId: String,
    val kind: SessionKind,
    val date: LocalDate,
    val xp: Int,
    val multiplier: Double,
    /** Insert time (epoch ms); orders sessions on the same date for level replay. */
    val createdAt: Long,
)

data class LoggedExercise(
    val id: String,
    val sessionId: String,
    val exerciseId: String,
    val level: Int,
    val setValues: List<Int>,
    val effort: Effort,
    val jointPain: Boolean,
    val formScore: Int? = null,
    val status: ExerciseStatus = ExerciseStatus.DONE,
    val skipReason: SkipReason? = null,
    val weightKg: Double? = null,
    val customName: String? = null,
    val customGroup: MuscleGroup? = null,
    val customMeasure: Measure? = null,
    val setWeights: List<Double?> = emptyList(),
    val pain: Int? = null,
    val setTypes: List<com.nathancameron.habit.domain.workout.SetType> = emptyList(),
) {
    fun toResult() = ExerciseResult(
        exerciseId, level, setValues, effort, jointPain, formScore,
        status = status, skipReason = skipReason, weightKg = weightKg,
        customName = customName, customGroup = customGroup, customMeasure = customMeasure,
        setWeights = setWeights, pain = pain, setTypes = setTypes,
    )

    /** What to call it on screen. */
    val displayName: String get() = customName ?: com.nathancameron.habit.domain.workout.Program.exercises[exerciseId]?.name ?: exerciseId
}

data class SessionDetail(val session: LoggedSession, val exercises: List<LoggedExercise>)

data class LoggedWalk(val date: LocalDate, val xp: Int)

/**
 * The seam for a future backend. Today there's one implementation, [LocalWorkoutRepository]
 * (Room, on-device). Later a SyncingWorkoutRepository can wrap it and push/pull changes to a
 * Spring Boot service on the Pi. Nothing above this interface needs to change.
 */
interface WorkoutRepository {
    fun observeSessions(): Flow<List<LoggedSession>>
    fun observeSessionDetails(): Flow<List<SessionDetail>>
    fun observeWalks(): Flow<List<LoggedWalk>>
    fun observeLevels(): Flow<Map<String, Int>>
    fun observeWeekPlan(weekStart: LocalDate): Flow<Set<DayOfWeek>>

    suspend fun activities(): List<Activity>
    /** All non-deleted sessions with their exercise logs. */
    suspend fun sessionDetails(): List<SessionDetail>
    suspend fun levels(): Map<String, Int>
    suspend fun lastMainTemplateId(): String?
    suspend fun lastValuesAtLevel(exerciseId: String, level: Int): List<Int>?
    /** Last weight logged for an exercise, if it was ever weighed. */
    suspend fun lastWeightKg(exerciseId: String): Double? = null
    /** The last time an exercise was done (not skipped), at any level. */
    suspend fun lastLog(exerciseId: String): LoggedExercise? = null
    /** Rewrite a logged exercise in full (history edits of weight and status too). */
    suspend fun replaceExerciseLog(logId: String, result: ExerciseResult) =
        updateExerciseLog(logId, result.setValues, result.effort, result.jointPain)
    /** Soft-delete one exercise from a logged session. */
    suspend fun deleteExerciseLog(logId: String) {}
    /** Add an exercise to a session already logged. */
    suspend fun addExerciseLog(sessionId: String, kind: SessionKind, result: ExerciseResult) {}
    suspend fun weekPlan(weekStart: LocalDate): Set<DayOfWeek>

    suspend fun saveSession(
        templateId: String,
        kind: SessionKind,
        date: LocalDate,
        xp: Int,
        multiplier: Double,
        results: List<ExerciseResult>,
    ): String

    suspend fun updateExerciseLog(logId: String, setValues: List<Int>, effort: Effort, jointPain: Boolean)
    /** Soft delete: the session and its exercise logs get deletedAt, so a future sync can propagate it. */
    suspend fun deleteSession(sessionId: String)
    /** Replace all working levels (they're derived data, recomputed by replay). */
    suspend fun replaceLevels(levels: Map<String, Int>)

    suspend fun setWalk(date: LocalDate, done: Boolean, xp: Int)
    suspend fun setWeekPlan(weekStart: LocalDate, days: Set<DayOfWeek>)
}

interface SettingsRepository {
    fun observeReminderTime(): Flow<LocalTime>
    suspend fun reminderTime(): LocalTime
    suspend fun setReminderTime(time: LocalTime)

    companion object {
        val DEFAULT_REMINDER: LocalTime = LocalTime.of(19, 30)
    }
}
