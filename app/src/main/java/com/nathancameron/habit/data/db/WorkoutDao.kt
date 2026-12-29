package com.nathancameron.habit.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {

    // ---- sessions ----

    @Query("SELECT * FROM session_log WHERE deletedAt IS NULL ORDER BY dateEpochDay DESC, createdAt DESC")
    fun observeSessions(): Flow<List<SessionLogEntity>>

    @Query("SELECT * FROM session_log WHERE deletedAt IS NULL")
    suspend fun allSessions(): List<SessionLogEntity>

    @Query("SELECT templateId FROM session_log WHERE kind = 'MAIN' AND deletedAt IS NULL ORDER BY dateEpochDay DESC, createdAt DESC LIMIT 1")
    suspend fun lastMainTemplateId(): String?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(session: SessionLogEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExerciseLogs(logs: List<ExerciseLogEntity>)

    @Query(
        """
        SELECT e.* FROM exercise_log e
        JOIN session_log s ON s.id = e.sessionId
        WHERE e.exerciseId = :exerciseId AND e.level = :level
          AND e.countsForProgression = 1 AND e.status != 'SKIPPED' AND e.deletedAt IS NULL AND s.deletedAt IS NULL
        ORDER BY s.dateEpochDay DESC, s.createdAt DESC
        LIMIT 1
        """
    )
    suspend fun lastLogAtLevel(exerciseId: String, level: Int): ExerciseLogEntity?

    /** The weight you last used for an exercise, so the next session starts there. */
    @Query(
        """
        SELECT e.weightKg FROM exercise_log e
        JOIN session_log s ON s.id = e.sessionId
        WHERE e.exerciseId = :exerciseId AND e.weightKg IS NOT NULL AND e.deletedAt IS NULL AND s.deletedAt IS NULL
        ORDER BY s.dateEpochDay DESC, s.createdAt DESC
        LIMIT 1
        """
    )
    suspend fun lastWeightKg(exerciseId: String): Double?

    /** The last time an exercise was actually done (any level), for "last time" beside each set. */
    @Query(
        """
        SELECT e.* FROM exercise_log e
        JOIN session_log s ON s.id = e.sessionId
        WHERE e.exerciseId = :exerciseId AND e.status != 'SKIPPED' AND e.deletedAt IS NULL AND s.deletedAt IS NULL
        ORDER BY s.dateEpochDay DESC, s.createdAt DESC
        LIMIT 1
        """
    )
    suspend fun lastLog(exerciseId: String): ExerciseLogEntity?

    @Query("UPDATE exercise_log SET deletedAt = :at, updatedAt = :at WHERE id = :id")
    suspend fun softDeleteExerciseLog(id: String, at: Long)

    @Query(
        """
        SELECT e.* FROM exercise_log e
        JOIN session_log s ON s.id = e.sessionId
        WHERE e.deletedAt IS NULL AND s.deletedAt IS NULL
        """
    )
    fun observeExerciseLogs(): Flow<List<ExerciseLogEntity>>

    @Query(
        """
        SELECT e.* FROM exercise_log e
        JOIN session_log s ON s.id = e.sessionId
        WHERE e.deletedAt IS NULL AND s.deletedAt IS NULL
        """
    )
    suspend fun allExerciseLogs(): List<ExerciseLogEntity>

    @Query("SELECT * FROM exercise_log WHERE id = :id")
    suspend fun exerciseLog(id: String): ExerciseLogEntity?

    @Update
    suspend fun updateExerciseLog(log: ExerciseLogEntity)

    @Query("UPDATE session_log SET deletedAt = :at, updatedAt = :at WHERE id = :sessionId")
    suspend fun softDeleteSession(sessionId: String, at: Long)

    @Query("UPDATE exercise_log SET deletedAt = :at, updatedAt = :at WHERE sessionId = :sessionId")
    suspend fun softDeleteExerciseLogs(sessionId: String, at: Long)

    // ---- levels ----

    @Query("SELECT * FROM exercise_level")
    fun observeLevels(): Flow<List<ExerciseLevelEntity>>

    @Query("SELECT * FROM exercise_level")
    suspend fun levels(): List<ExerciseLevelEntity>

    @Query("DELETE FROM exercise_level")
    suspend fun clearLevels()

    @Upsert
    suspend fun upsertLevels(levels: List<ExerciseLevelEntity>)

    // ---- walks ----

    @Query("SELECT * FROM walk_log WHERE deletedAt IS NULL ORDER BY dateEpochDay DESC")
    fun observeWalks(): Flow<List<WalkLogEntity>>

    @Query("SELECT * FROM walk_log WHERE deletedAt IS NULL")
    suspend fun allWalks(): List<WalkLogEntity>

    @Query("SELECT * FROM walk_log WHERE dateEpochDay = :day LIMIT 1")
    suspend fun walkOn(day: Long): WalkLogEntity?

    @Upsert
    suspend fun upsertWalk(walk: WalkLogEntity)

    // ---- week plan ----

    @Query("SELECT * FROM week_plan WHERE weekStartEpochDay = :weekStart")
    fun observeWeekPlan(weekStart: Long): Flow<WeekPlanEntity?>

    @Query("SELECT * FROM week_plan WHERE weekStartEpochDay = :weekStart")
    suspend fun weekPlan(weekStart: Long): WeekPlanEntity?

    @Upsert
    suspend fun upsertWeekPlan(plan: WeekPlanEntity)
}
