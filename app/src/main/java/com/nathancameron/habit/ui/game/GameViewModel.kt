package com.nathancameron.habit.ui.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nathancameron.habit.data.CheckIn
import com.nathancameron.habit.data.GameRepository
import com.nathancameron.habit.data.WorkoutRepository
import com.nathancameron.habit.domain.GameService
import com.nathancameron.habit.domain.FreezeResult
import com.nathancameron.habit.domain.RedeemResult
import com.nathancameron.habit.domain.game.Freezes
import com.nathancameron.habit.domain.game.Achievement
import com.nathancameron.habit.domain.game.Achievements
import com.nathancameron.habit.domain.game.Economy
import com.nathancameron.habit.domain.game.GuessResult
import com.nathancameron.habit.domain.game.Habit
import com.nathancameron.habit.domain.game.Insights
import com.nathancameron.habit.domain.game.HabitProgress
import com.nathancameron.habit.domain.game.QuestProgress
import com.nathancameron.habit.domain.game.Reward
import com.nathancameron.habit.domain.game.Stats
import com.nathancameron.habit.domain.game.Streaks
import com.nathancameron.habit.domain.game.Tier
import com.nathancameron.habit.domain.game.Wallet
import com.nathancameron.habit.domain.game.WordDay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class HabitRow(val progress: HabitProgress) {
    val habit: Habit get() = progress.habit
    val checkedToday: Boolean get() = progress.doneToday
}

data class AchievementRow(val achievement: Achievement, val unlockedAt: Long?)

data class GameUiState(
    val today: LocalDate,
    val wallet: Wallet,
    val streak: Int,
    val freezeTokens: Int,
    val quests: List<QuestProgress>,
    val chestClaimed: Boolean,
    val habits: List<HabitRow>,
    val rewards: List<Reward>,
    val word: WordDay,
    val checkIn: CheckIn?,
    val achievements: List<AchievementRow>,
    val stats: Stats,
) {
    val allQuestsDone: Boolean get() = quests.all { it.done }
}

/** One shared ViewModel for all the game tabs (Today, Play, Shop, Me). */
@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModel(
    /** Called after habits change, so per-habit reminders get rescheduled. */
    private val onHabitsChanged: suspend () -> Unit,
    gameRepo: GameRepository,
    workoutRepo: WorkoutRepository,
    private val game: GameService,
    private val celebrations: Celebrations,
) : ViewModel() {

    private val date = MutableStateFlow(game.currentDate())

    /** Any table change (or the date rolling over) rebuilds the whole state; the data is small. */
    private val changes = merge(
        gameRepo.observeHabits().map { },
        gameRepo.observeChecks().map { },
        gameRepo.observeLedger().map { },
        gameRepo.observeRewards().map { },
        gameRepo.observeWordDays().map { },
        gameRepo.observeCheckIns().map { },
        gameRepo.observeUnlocked().map { },
        workoutRepo.observeSessions().map { },
        workoutRepo.observeWalks().map { },
        date.map { },
    ).conflate()

    val state: StateFlow<GameUiState?> = changes.mapLatest { build() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Progress-tab data; only computed while that tab is on screen. */
    val insights: StateFlow<Insights?> = changes.mapLatest { game.insights() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private suspend fun build(): GameUiState {
        val today = game.currentDate()
        val unlocked = game.unlockTimes()
        return GameUiState(
            today = today,
            wallet = game.wallet(),
            streak = game.currentStreak(today),
            freezeTokens = game.freezeTokens(),
            quests = game.quests(today),
            chestClaimed = game.chestClaimed(today),
            habits = game.habitProgress(today).map(::HabitRow),
            rewards = game.rewards(),
            word = game.wordDay(today),
            checkIn = game.checkIn(today),
            achievements = Achievements.all.map { AchievementRow(it, unlocked[it.id]) },
            stats = game.stats(),
        )
    }

    init {
        viewModelScope.launch {
            game.ensureSeeded()
            useFreezes()
            celebrations.check()
        }
    }

    private suspend fun useFreezes() {
        val saved = game.applyFreezes()
        if (saved.isNotEmpty()) {
            val days = saved.joinToString { it.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault()) }
            celebrations.emit(Celebration.Toast("A streak freeze covered $days. Your streak is safe."))
        }
    }

    fun buyFreeze() = viewModelScope.launch {
        when (val r = game.buyFreeze()) {
            is FreezeResult.Bought -> afterAction("Freeze ready (${r.held}/${Freezes.MAX_HELD}). A missed day won't break your streak.")
            is FreezeResult.NotEnough -> celebrations.emit(Celebration.Toast("${r.short} more coins for a freeze"))
            FreezeResult.AtMax -> celebrations.emit(Celebration.Toast("You're holding the max of ${Freezes.MAX_HELD} freezes"))
        }
    }

    fun refresh() {
        date.value = game.currentDate()
        viewModelScope.launch {
            useFreezes()
            celebrations.check()
        }
    }

    private fun afterAction(toast: String? = null) = viewModelScope.launch {
        toast?.let { celebrations.emit(Celebration.Toast(it)) }
        celebrations.check()
    }

    // ---- habits

    /** Tap: a yes/no habit toggles; a count habit adds one (use [undoHabit] to take one back). */
    fun toggleHabit(row: HabitRow) = viewModelScope.launch {
        if (row.habit.target == 1 && row.checkedToday) {
            game.uncheckHabit(row.habit.id)
            return@launch
        }
        val r = game.checkHabit(row.habit.id) ?: return@launch
        when {
            r.xp > 0 -> afterAction("${row.habit.name} done: +${r.xp} XP, +${row.habit.tier.coins} coins")
            !r.completed -> celebrations.emit(Celebration.Toast("${row.habit.emoji} ${r.count}/${r.target}"))
        }
    }

    fun undoHabit(row: HabitRow) = viewModelScope.launch { game.uncheckHabit(row.habit.id) }

    fun saveHabit(id: String?, name: String, emoji: String, tier: Tier, perWeek: Int, target: Int, reminderMinute: Int?) =
        viewModelScope.launch {
            if (name.isNotBlank()) {
                game.saveHabit(id, name, emoji, tier, perWeek, target, reminderMinute)
                onHabitsChanged()
            }
        }

    fun deleteHabit(id: String) = viewModelScope.launch {
        game.deleteHabit(id)
        onHabitsChanged()
    }

    // ---- chest

    fun claimChest() = viewModelScope.launch {
        if (game.claimChest()) {
            celebrations.emit(Celebration.ChestOpened(Economy.CHEST_XP, Economy.CHEST_COINS))
            celebrations.check()
        }
    }

    // ---- word game

    /** Returns an error message for a rejected guess, or null. */
    suspend fun guess(raw: String): String? {
        val result = game.guessWord(raw)
        if (result is GuessResult.Rejected) return result.reason
        val day = (result as GuessResult.Accepted).day
        if (day.finished) {
            afterAction(if (day.solved) "Solved in ${day.guesses.size}!" else "The word was ${day.answer}. Tomorrow's a new one.")
        }
        return null
    }

    // ---- check-in

    fun saveCheckIn(mood: Int, text: String) = viewModelScope.launch {
        val first = game.saveCheckIn(mood, text)
        afterAction(if (first) "Check-in saved  +${Economy.CHECKIN_XP} XP" else "Check-in updated")
    }

    // ---- shop

    fun redeem(reward: Reward) = viewModelScope.launch {
        when (val r = game.redeem(reward.id)) {
            is RedeemResult.Redeemed -> afterAction("${reward.name} redeemed. Enjoy it, you earned it. ${r.coinsLeft} coins left")
            is RedeemResult.NotEnough -> celebrations.emit(Celebration.Toast("${r.short} more coins to go"))
            null -> Unit
        }
    }

    fun saveReward(id: String?, name: String, emoji: String, cost: Int) = viewModelScope.launch {
        if (name.isNotBlank()) game.saveReward(id, name, emoji, cost)
    }

    fun deleteReward(id: String) = viewModelScope.launch { game.deleteReward(id) }
}
