package com.nathancameron.habit.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/*
 * Sync-ready by design: every row has a client-generated UUID, an updatedAt timestamp
 * (epoch millis) and a soft-delete marker. When the Spring Boot backend arrives, sync is
 * "push rows with updatedAt > lastSync, pull server rows, last-write-wins on updatedAt".
 * Dates are stored as epoch days (LocalDate.toEpochDay()) in the phone's local calendar.
 */

fun newId(): String = UUID.randomUUID().toString()
fun now(): Long = System.currentTimeMillis()

@Entity(tableName = "session_log", indices = [Index("dateEpochDay")])
data class SessionLogEntity(
    @PrimaryKey val id: String = newId(),
    val templateId: String,
    /** "MAIN" or "KEEPER". */
    val kind: String,
    val dateEpochDay: Long,
    val xp: Int,
    val multiplier: Double,
    val note: String? = null,
    val updatedAt: Long = now(),
    val deletedAt: Long? = null,
    /** Insert time; orders same-day sessions when levels are replayed. Added in DB v2. */
    @ColumnInfo(defaultValue = "0") val createdAt: Long = now(),
)

@Entity(
    tableName = "exercise_log",
    foreignKeys = [ForeignKey(
        entity = SessionLogEntity::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("sessionId"), Index(value = ["exerciseId", "level"])],
)
data class ExerciseLogEntity(
    @PrimaryKey val id: String = newId(),
    val sessionId: String,
    val exerciseId: String,
    val level: Int,
    /** Reps/seconds per set, e.g. [10, 9, 8]. */
    val setValues: List<Int>,
    /** "EASY" / "GOOD" / "HARD". */
    val effort: String,
    val jointPain: Boolean,
    /** True when logged in a main session; only these drive progression. */
    val countsForProgression: Boolean,
    val updatedAt: Long = now(),
    val deletedAt: Long? = null,
    /** v5: average camera form score for the checked sets (null if none were checked). */
    val formScore: Int? = null,
    /** v6: "DONE" / "MISSED" / "SKIPPED". Older rows are all done. */
    @ColumnInfo(defaultValue = "DONE") val status: String = "DONE",
    /** v6: why a skipped exercise was skipped (SkipReason name). */
    val skipReason: String? = null,
    /** v6: weight used per dumbbell, kg. */
    val weightKg: Double? = null,
    /** v6: custom exercises ("custom:…" ids) keep their own name, muscle group and measure. */
    val customName: String? = null,
    val customGroup: String? = null,
    val customMeasure: String? = null,
    /** v7: weight per set, comma-separated kg, empty for a bodyweight set ("8,8,10" or ",,"). */
    val setWeights: String? = null,
    /** v8: joint pain 0–10 (null on older logs). */
    val pain: Int? = null,
    /** v8: set types as text, "W,N,N,D" (null = all normal working sets). */
    val setTypes: String? = null,
)

/** Current working level per exercise. */
@Entity(tableName = "exercise_level")
data class ExerciseLevelEntity(
    @PrimaryKey val exerciseId: String,
    val level: Int,
    val updatedAt: Long = now(),
)

@Entity(tableName = "walk_log", indices = [Index(value = ["dateEpochDay"], unique = true)])
data class WalkLogEntity(
    @PrimaryKey val id: String = newId(),
    val dateEpochDay: Long,
    val minutes: Int = 20,
    val xp: Int,
    val updatedAt: Long = now(),
    val deletedAt: Long? = null,
)

/** The main-session evenings chosen for a week (keyed by that week's Monday). */
@Entity(tableName = "week_plan")
data class WeekPlanEntity(
    @PrimaryKey val weekStartEpochDay: Long,
    /** ISO day numbers, 1 = Monday … 7 = Sunday. */
    val days: List<Int>,
    val updatedAt: Long = now(),
)

/** Single-row app settings (id is always 1). Added in DB v2. */
@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    /** Minutes after midnight, e.g. 19:30 → 1170. */
    val reminderMinuteOfDay: Int,
    val updatedAt: Long = now(),
)
