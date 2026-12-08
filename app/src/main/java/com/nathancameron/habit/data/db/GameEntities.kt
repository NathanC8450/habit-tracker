package com.nathancameron.habit.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// Game tables, added in DB v3. Same sync-ready conventions: UUIDs, updatedAt, soft deletes.

@Entity(tableName = "habit")
data class HabitEntity(
    @PrimaryKey val id: String,
    val name: String,
    val emoji: String,
    /** Tier enum name: LIGHT / MEDIUM / HEAVY. */
    val tier: String,
    val sortOrder: Int,
    val updatedAt: Long = now(),
    val deletedAt: Long? = null,
    // v4: flexible habits. Defaults match MIGRATION_3_4's ALTER TABLE so Room's schema check passes.
    @ColumnInfo(defaultValue = "7") val perWeek: Int = 7,
    @ColumnInfo(defaultValue = "1") val target: Int = 1,
    val reminderMinute: Int? = null,
)

@Entity(tableName = "habit_check", indices = [Index(value = ["habitId", "dateEpochDay"])])
data class HabitCheckEntity(
    @PrimaryKey val id: String,
    val habitId: String,
    val dateEpochDay: Long,
    val updatedAt: Long = now(),
    val deletedAt: Long? = null,
)

/** Every XP/coin movement that isn't a workout or walk row: habits, chests, word, check-ins, achievements, rewards. */
@Entity(tableName = "ledger", indices = [Index(value = ["sourceId"])])
data class LedgerEntity(
    @PrimaryKey val id: String,
    val dateEpochDay: Long,
    val source: String,
    val sourceId: String?,
    val xp: Int,
    val coins: Int,
    val note: String?,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val deletedAt: Long? = null,
)

@Entity(tableName = "reward")
data class RewardEntity(
    @PrimaryKey val id: String,
    val name: String,
    val emoji: String,
    val cost: Int,
    val updatedAt: Long = now(),
    val deletedAt: Long? = null,
)

@Entity(tableName = "word_day")
data class WordDayEntity(
    @PrimaryKey val dateEpochDay: Long,
    /** Comma-separated guesses, e.g. "CRANE,PLANT". */
    val guesses: String,
    val updatedAt: Long = now(),
)

@Entity(tableName = "check_in")
data class CheckInEntity(
    @PrimaryKey val dateEpochDay: Long,
    val mood: Int,
    val text: String,
    val updatedAt: Long = now(),
)

@Entity(tableName = "achievement_unlock")
data class AchievementUnlockEntity(
    @PrimaryKey val achievementId: String,
    val unlockedAt: Long = now(),
)

/** Small key-value store for flags (seeded, last celebrated level…). */
@Entity(tableName = "kv")
data class KvEntity(
    @PrimaryKey val key: String,
    val value: String,
    val updatedAt: Long = now(),
)

@Dao
interface GameDao {
    @Query("SELECT * FROM habit WHERE deletedAt IS NULL ORDER BY sortOrder")
    fun observeHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habit WHERE deletedAt IS NULL ORDER BY sortOrder")
    suspend fun habits(): List<HabitEntity>

    @Upsert
    suspend fun upsertHabit(habit: HabitEntity)

    @Query("UPDATE habit SET deletedAt = :at, updatedAt = :at WHERE id = :id")
    suspend fun deleteHabit(id: String, at: Long)

    @Query("SELECT * FROM habit_check WHERE deletedAt IS NULL")
    fun observeChecks(): Flow<List<HabitCheckEntity>>

    @Query("SELECT * FROM habit_check WHERE deletedAt IS NULL")
    suspend fun checks(): List<HabitCheckEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCheck(check: HabitCheckEntity)

    @Query("UPDATE habit_check SET deletedAt = :at, updatedAt = :at WHERE id = :id")
    suspend fun deleteCheck(id: String, at: Long)

    @Query("SELECT * FROM ledger WHERE deletedAt IS NULL ORDER BY createdAt")
    fun observeLedger(): Flow<List<LedgerEntity>>

    @Query("SELECT * FROM ledger WHERE deletedAt IS NULL ORDER BY createdAt")
    suspend fun ledger(): List<LedgerEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLedger(entries: List<LedgerEntity>)

    @Query("UPDATE ledger SET deletedAt = :at, updatedAt = :at WHERE source = :source AND sourceId = :sourceId")
    suspend fun deleteLedgerFor(source: String, sourceId: String, at: Long)

    @Query("SELECT * FROM reward WHERE deletedAt IS NULL ORDER BY cost")
    fun observeRewards(): Flow<List<RewardEntity>>

    @Query("SELECT * FROM reward WHERE deletedAt IS NULL ORDER BY cost")
    suspend fun rewards(): List<RewardEntity>

    @Upsert
    suspend fun upsertReward(reward: RewardEntity)

    @Query("UPDATE reward SET deletedAt = :at, updatedAt = :at WHERE id = :id")
    suspend fun deleteReward(id: String, at: Long)

    @Query("SELECT * FROM word_day")
    fun observeWordDays(): Flow<List<WordDayEntity>>

    @Query("SELECT * FROM word_day")
    suspend fun wordDays(): List<WordDayEntity>

    @Upsert
    suspend fun upsertWordDay(day: WordDayEntity)

    @Query("SELECT * FROM check_in ORDER BY dateEpochDay DESC")
    fun observeCheckIns(): Flow<List<CheckInEntity>>

    @Query("SELECT * FROM check_in ORDER BY dateEpochDay DESC")
    suspend fun checkIns(): List<CheckInEntity>

    @Upsert
    suspend fun upsertCheckIn(checkIn: CheckInEntity)

    @Query("SELECT * FROM achievement_unlock")
    fun observeUnlocks(): Flow<List<AchievementUnlockEntity>>

    @Query("SELECT * FROM achievement_unlock")
    suspend fun unlocks(): List<AchievementUnlockEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUnlocks(unlocks: List<AchievementUnlockEntity>)

    @Query("SELECT value FROM kv WHERE `key` = :key")
    suspend fun kv(key: String): String?

    @Upsert
    suspend fun upsertKv(kv: KvEntity)
}
