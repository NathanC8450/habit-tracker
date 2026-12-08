package com.nathancameron.habit.data

import androidx.room.withTransaction
import com.nathancameron.habit.data.db.AchievementUnlockEntity
import com.nathancameron.habit.data.db.AppDatabase
import com.nathancameron.habit.data.db.CheckInEntity
import com.nathancameron.habit.data.db.HabitCheckEntity
import com.nathancameron.habit.data.db.HabitEntity
import com.nathancameron.habit.data.db.KvEntity
import com.nathancameron.habit.data.db.LedgerEntity
import com.nathancameron.habit.data.db.RewardEntity
import com.nathancameron.habit.data.db.WordDayEntity
import com.nathancameron.habit.data.db.now
import com.nathancameron.habit.domain.game.Habit
import com.nathancameron.habit.domain.game.LedgerEntry
import com.nathancameron.habit.domain.game.LedgerSource
import com.nathancameron.habit.domain.game.Reward
import com.nathancameron.habit.domain.game.Tier
import com.nathancameron.habit.domain.game.WordDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class LocalGameRepository(private val db: AppDatabase) : GameRepository {

    private val dao = db.gameDao()

    override fun observeHabits(): Flow<List<Habit>> = dao.observeHabits().map { rows -> rows.map { it.toDomain() } }
    override fun observeChecks(): Flow<List<HabitCheck>> = dao.observeChecks().map { rows -> rows.map { it.toDomain() } }
    override fun observeLedger(): Flow<List<LedgerEntry>> = dao.observeLedger().map { rows -> rows.map { it.toDomain() } }
    override fun observeRewards(): Flow<List<Reward>> = dao.observeRewards().map { rows -> rows.map { it.toDomain() } }
    override fun observeWordDays(): Flow<List<WordDay>> = dao.observeWordDays().map { rows -> rows.map { it.toDomain() } }
    override fun observeCheckIns(): Flow<List<CheckIn>> = dao.observeCheckIns().map { rows -> rows.map { it.toDomain() } }
    override fun observeUnlocked(): Flow<Map<String, Long>> =
        dao.observeUnlocks().map { rows -> rows.associate { it.achievementId to it.unlockedAt } }

    override suspend fun habits() = dao.habits().map { it.toDomain() }
    override suspend fun checks() = dao.checks().map { it.toDomain() }
    override suspend fun ledger() = dao.ledger().map { it.toDomain() }
    override suspend fun rewards() = dao.rewards().map { it.toDomain() }
    override suspend fun wordDays() = dao.wordDays().map { it.toDomain() }
    override suspend fun checkIns() = dao.checkIns().map { it.toDomain() }
    override suspend fun unlockTimes() = dao.unlocks().associate { it.achievementId to it.unlockedAt }

    override suspend fun upsertHabit(habit: Habit) =
        dao.upsertHabit(
            HabitEntity(
                id = habit.id, name = habit.name, emoji = habit.emoji, tier = habit.tier.name, sortOrder = habit.sortOrder,
                perWeek = habit.perWeek, target = habit.target, reminderMinute = habit.reminderMinute,
            )
        )

    override suspend fun deleteHabit(habitId: String) = dao.deleteHabit(habitId, now())

    override suspend fun checkHabit(check: HabitCheck, entry: LedgerEntry?) {
        db.withTransaction {
            dao.insertCheck(HabitCheckEntity(check.id, check.habitId, check.date.toEpochDay()))
            entry?.let { dao.insertLedger(listOf(it.toEntity())) }
        }
    }

    override suspend fun uncheckHabit(checkId: String) {
        val at = now()
        db.withTransaction {
            dao.deleteCheck(checkId, at)
            dao.deleteLedgerFor(LedgerSource.HABIT.name, checkId, at)
        }
    }

    override suspend fun addLedger(entries: List<LedgerEntry>) = dao.insertLedger(entries.map { it.toEntity() })

    override suspend fun saveWordDay(day: WordDay, reward: LedgerEntry?) {
        db.withTransaction {
            dao.upsertWordDay(WordDayEntity(day.date.toEpochDay(), day.guesses.joinToString(",")))
            reward?.let { dao.insertLedger(listOf(it.toEntity())) }
        }
    }

    override suspend fun saveCheckIn(checkIn: CheckIn, reward: LedgerEntry?) {
        db.withTransaction {
            dao.upsertCheckIn(CheckInEntity(checkIn.date.toEpochDay(), checkIn.mood, checkIn.text))
            reward?.let { dao.insertLedger(listOf(it.toEntity())) }
        }
    }

    override suspend fun upsertReward(reward: Reward) =
        dao.upsertReward(RewardEntity(reward.id, reward.name, reward.emoji, reward.cost))

    override suspend fun deleteReward(rewardId: String) = dao.deleteReward(rewardId, now())

    override suspend fun unlock(achievementIds: List<String>, rewards: List<LedgerEntry>) {
        db.withTransaction {
            dao.insertUnlocks(achievementIds.map { AchievementUnlockEntity(it) })
            if (rewards.isNotEmpty()) dao.insertLedger(rewards.map { it.toEntity() })
        }
    }

    override suspend fun flag(key: String): String? = dao.kv(key)
    override suspend fun setFlag(key: String, value: String) = dao.upsertKv(KvEntity(key, value))

    // ---- mapping

    private fun HabitEntity.toDomain() =
        Habit(id, name, emoji, runCatching { Tier.valueOf(tier) }.getOrDefault(Tier.LIGHT), sortOrder, perWeek, target, reminderMinute)

    private fun HabitCheckEntity.toDomain() = HabitCheck(id, habitId, LocalDate.ofEpochDay(dateEpochDay))

    private fun LedgerEntity.toDomain() = LedgerEntry(
        id, LocalDate.ofEpochDay(dateEpochDay), LedgerSource.valueOf(source), sourceId, xp, coins, note,
    )

    private fun LedgerEntry.toEntity() = LedgerEntity(
        id = id, dateEpochDay = date.toEpochDay(), source = source.name, sourceId = sourceId,
        xp = xp, coins = coins, note = note,
    )

    private fun RewardEntity.toDomain() = Reward(id, name, emoji, cost)

    private fun WordDayEntity.toDomain() =
        WordDay(LocalDate.ofEpochDay(dateEpochDay), if (guesses.isBlank()) emptyList() else guesses.split(","))

    private fun CheckInEntity.toDomain() = CheckIn(LocalDate.ofEpochDay(dateEpochDay), mood, text)
}
