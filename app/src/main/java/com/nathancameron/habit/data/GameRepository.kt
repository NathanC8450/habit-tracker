package com.nathancameron.habit.data

import com.nathancameron.habit.domain.game.Habit
import com.nathancameron.habit.domain.game.LedgerEntry
import com.nathancameron.habit.domain.game.Reward
import com.nathancameron.habit.domain.game.WordDay
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class HabitCheck(val id: String, val habitId: String, val date: LocalDate)

/** Evening check-in: mood 1 (rough) … 5 (great), plus what you did today. */
data class CheckIn(val date: LocalDate, val mood: Int, val text: String)

/** Everything game-side: habits, the XP/coin ledger, word game, check-ins, rewards, achievements. */
interface GameRepository {
    fun observeHabits(): Flow<List<Habit>>
    fun observeChecks(): Flow<List<HabitCheck>>
    fun observeLedger(): Flow<List<LedgerEntry>>
    fun observeRewards(): Flow<List<Reward>>
    fun observeWordDays(): Flow<List<WordDay>>
    fun observeCheckIns(): Flow<List<CheckIn>>
    /** Achievement id → unlock time (epoch ms). */
    fun observeUnlocked(): Flow<Map<String, Long>>

    suspend fun habits(): List<Habit>
    suspend fun checks(): List<HabitCheck>
    suspend fun ledger(): List<LedgerEntry>
    suspend fun rewards(): List<Reward>
    suspend fun wordDays(): List<WordDay>
    suspend fun checkIns(): List<CheckIn>
    suspend fun unlocked(): Set<String> = unlockTimes().keys
    suspend fun unlockTimes(): Map<String, Long>

    suspend fun upsertHabit(habit: Habit)
    suspend fun deleteHabit(habitId: String)
    /** Check + its ledger entry (null for a tap that doesn't complete a count habit), atomically. */
    suspend fun checkHabit(check: HabitCheck, entry: LedgerEntry?)
    /** Soft-deletes the check and the ledger entry that paid for it. */
    suspend fun uncheckHabit(checkId: String)

    suspend fun addLedger(entries: List<LedgerEntry>)
    suspend fun saveWordDay(day: WordDay, reward: LedgerEntry?)
    suspend fun saveCheckIn(checkIn: CheckIn, reward: LedgerEntry?)

    suspend fun upsertReward(reward: Reward)
    suspend fun deleteReward(rewardId: String)

    suspend fun unlock(achievementIds: List<String>, rewards: List<LedgerEntry>)

    suspend fun flag(key: String): String?
    suspend fun setFlag(key: String, value: String)
}
