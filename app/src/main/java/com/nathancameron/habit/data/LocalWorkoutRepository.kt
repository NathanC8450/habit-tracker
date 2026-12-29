package com.nathancameron.habit.data

import androidx.room.withTransaction
import com.nathancameron.habit.data.db.AppDatabase
import com.nathancameron.habit.data.db.ExerciseLevelEntity
import com.nathancameron.habit.data.db.ExerciseLogEntity
import com.nathancameron.habit.data.db.SessionLogEntity
import com.nathancameron.habit.data.db.SettingsEntity
import com.nathancameron.habit.data.db.WalkLogEntity
import com.nathancameron.habit.data.db.WeekPlanEntity
import com.nathancameron.habit.data.db.newId
import com.nathancameron.habit.data.db.now
import com.nathancameron.habit.domain.game.Activity
import com.nathancameron.habit.domain.game.ActivityType
import com.nathancameron.habit.domain.game.activityType
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.SessionKind
import com.nathancameron.habit.domain.workout.Measure
import com.nathancameron.habit.domain.workout.MuscleGroup
import com.nathancameron.habit.data.db.SetWeights
import com.nathancameron.habit.domain.workout.SkipReason
import com.nathancameron.habit.domain.workout.ExerciseStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class LocalWorkoutRepository(private val db: AppDatabase) : WorkoutRepository {

    private val dao = db.workoutDao()

    override fun observeSessions(): Flow<List<LoggedSession>> =
        dao.observeSessions().map { rows -> rows.map { it.toDomain() } }

    override fun observeSessionDetails(): Flow<List<SessionDetail>> =
        combine(dao.observeSessions(), dao.observeExerciseLogs()) { sessions, logs -> join(sessions, logs) }

    override fun observeWalks(): Flow<List<LoggedWalk>> =
        dao.observeWalks().map { rows -> rows.map { LoggedWalk(LocalDate.ofEpochDay(it.dateEpochDay), it.xp) } }

    override fun observeLevels(): Flow<Map<String, Int>> =
        dao.observeLevels().map { rows -> rows.associate { it.exerciseId to it.level } }

    override fun observeWeekPlan(weekStart: LocalDate): Flow<Set<DayOfWeek>> =
        dao.observeWeekPlan(weekStart.toEpochDay()).map { it.toDays() }

    override suspend fun activities(): List<Activity> {
        val sessions = dao.allSessions().map {
            Activity(
                LocalDate.ofEpochDay(it.dateEpochDay),
                SessionKind.valueOf(it.kind).activityType(),
            )
        }
        val walks = dao.allWalks().map { Activity(LocalDate.ofEpochDay(it.dateEpochDay), ActivityType.DOG_WALK) }
        return sessions + walks
    }

    override suspend fun sessionDetails(): List<SessionDetail> = join(dao.allSessions(), dao.allExerciseLogs())

    override suspend fun levels(): Map<String, Int> = dao.levels().associate { it.exerciseId to it.level }

    override suspend fun lastMainTemplateId(): String? = dao.lastMainTemplateId()

    override suspend fun lastValuesAtLevel(exerciseId: String, level: Int): List<Int>? =
        dao.lastLogAtLevel(exerciseId, level)?.setValues

    override suspend fun lastWeightKg(exerciseId: String): Double? = dao.lastWeightKg(exerciseId)

    override suspend fun weekPlan(weekStart: LocalDate): Set<DayOfWeek> =
        dao.weekPlan(weekStart.toEpochDay()).toDays()

    override suspend fun saveSession(
        templateId: String,
        kind: SessionKind,
        date: LocalDate,
        xp: Int,
        multiplier: Double,
        results: List<ExerciseResult>,
    ): String {
        val session = SessionLogEntity(
            templateId = templateId,
            kind = kind.name,
            dateEpochDay = date.toEpochDay(),
            xp = xp,
            multiplier = multiplier,
        )
        val logs = results.map { it.toEntity(session.id, kind) }
        db.withTransaction {
            dao.insertSession(session)
            dao.insertExerciseLogs(logs)
        }
        return session.id
    }

    override suspend fun updateExerciseLog(logId: String, setValues: List<Int>, effort: Effort, jointPain: Boolean) {
        val existing = dao.exerciseLog(logId) ?: return
        dao.updateExerciseLog(
            existing.copy(setValues = setValues, effort = effort.name, jointPain = jointPain, updatedAt = now())
        )
    }

    override suspend fun deleteSession(sessionId: String) {
        val at = now()
        db.withTransaction {
            dao.softDeleteSession(sessionId, at)
            dao.softDeleteExerciseLogs(sessionId, at)
        }
    }

    override suspend fun replaceLevels(levels: Map<String, Int>) {
        db.withTransaction {
            dao.clearLevels()
            dao.upsertLevels(levels.map { (id, level) -> ExerciseLevelEntity(id, level) })
        }
    }

    override suspend fun setWalk(date: LocalDate, done: Boolean, xp: Int) {
        val day = date.toEpochDay()
        val existing = dao.walkOn(day)
        val row = existing?.copy(
            deletedAt = if (done) null else now(),
            xp = xp,
            updatedAt = now(),
        ) ?: WalkLogEntity(id = newId(), dateEpochDay = day, xp = xp, deletedAt = if (done) null else now())
        dao.upsertWalk(row)
    }

    override suspend fun setWeekPlan(weekStart: LocalDate, days: Set<DayOfWeek>) {
        dao.upsertWeekPlan(WeekPlanEntity(weekStart.toEpochDay(), days.map { it.value }.sorted()))
    }

    private fun join(sessions: List<SessionLogEntity>, logs: List<ExerciseLogEntity>): List<SessionDetail> {
        val bySession = logs.groupBy { it.sessionId }
        return sessions.map { s ->
            SessionDetail(
                s.toDomain(),
                bySession[s.id].orEmpty().map { it.toLogged() },
            )
        }
    }

    private fun ExerciseResult.toEntity(sessionId: String, kind: SessionKind, id: String? = null): ExerciseLogEntity {
        val e = ExerciseLogEntity(
            sessionId = sessionId,
            exerciseId = exerciseId,
            level = level,
            setValues = setValues,
            effort = effort.name,
            jointPain = jointPain,
            countsForProgression = kind != SessionKind.KEEPER && kind != SessionKind.EXTRA && !isCustom,
            formScore = formScore,
            status = status.name,
            skipReason = skipReason?.name,
            weightKg = topWeightKg,
            customName = customName,
            customGroup = customGroup?.name,
            customMeasure = customMeasure?.name,
            setWeights = SetWeights.encode(setWeights),
            pain = pain,
            setTypes = com.nathancameron.habit.domain.workout.SetType.encode(setTypes),
        )
        return if (id == null) e else e.copy(id = id)
    }

    private fun ExerciseLogEntity.toLogged() = LoggedExercise(
        id, sessionId, exerciseId, level, setValues, Effort.valueOf(effort), jointPain, formScore,
        status = runCatching { ExerciseStatus.valueOf(status) }.getOrDefault(ExerciseStatus.DONE),
        skipReason = skipReason?.let { r -> runCatching { SkipReason.valueOf(r) }.getOrNull() },
        weightKg = weightKg,
        customName = customName,
        customGroup = customGroup?.let { g -> runCatching { MuscleGroup.valueOf(g) }.getOrNull() },
        customMeasure = customMeasure?.let { m -> runCatching { Measure.valueOf(m) }.getOrNull() },
        setWeights = SetWeights.decode(setWeights, setValues.size, weightKg),
        pain = pain,
        setTypes = com.nathancameron.habit.domain.workout.SetType.decode(setTypes),
    )

    override suspend fun lastLog(exerciseId: String): LoggedExercise? = dao.lastLog(exerciseId)?.toLogged()

    override suspend fun replaceExerciseLog(logId: String, result: ExerciseResult) {
        val existing = dao.exerciseLog(logId) ?: return
        val kind = dao.allSessions().firstOrNull { it.id == existing.sessionId }?.kind?.let { SessionKind.valueOf(it) } ?: SessionKind.MAIN
        dao.updateExerciseLog(result.toEntity(existing.sessionId, kind, logId).copy(updatedAt = now()))
    }

    override suspend fun deleteExerciseLog(logId: String) = dao.softDeleteExerciseLog(logId, now())

    override suspend fun addExerciseLog(sessionId: String, kind: SessionKind, result: ExerciseResult) =
        dao.insertExerciseLogs(listOf(result.toEntity(sessionId, kind)))

    private fun SessionLogEntity.toDomain() = LoggedSession(
        id = id,
        templateId = templateId,
        kind = SessionKind.valueOf(kind),
        date = LocalDate.ofEpochDay(dateEpochDay),
        xp = xp,
        multiplier = multiplier,
        createdAt = createdAt,
    )

    private fun WeekPlanEntity?.toDays(): Set<DayOfWeek> =
        this?.days?.map { DayOfWeek.of(it) }?.toSet() ?: emptySet()
}

class LocalSettingsRepository(db: AppDatabase) : SettingsRepository {
    private val dao = db.settingsDao()

    override fun observeReminderTime(): Flow<LocalTime> = dao.observe().map { it.toTime() }

    override suspend fun reminderTime(): LocalTime = dao.get().toTime()

    override suspend fun setReminderTime(time: LocalTime) {
        dao.upsert(SettingsEntity(reminderMinuteOfDay = time.hour * 60 + time.minute))
    }

    private fun SettingsEntity?.toTime(): LocalTime =
        this?.let { LocalTime.of(it.reminderMinuteOfDay / 60, it.reminderMinuteOfDay % 60) }
            ?: SettingsRepository.DEFAULT_REMINDER
}
