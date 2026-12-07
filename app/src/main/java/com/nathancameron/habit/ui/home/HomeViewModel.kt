package com.nathancameron.habit.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nathancameron.habit.data.LoggedSession
import com.nathancameron.habit.data.WorkoutRepository
import com.nathancameron.habit.domain.Tonight
import com.nathancameron.habit.domain.WorkoutService
import com.nathancameron.habit.domain.game.Activity
import com.nathancameron.habit.domain.game.ActivityType
import com.nathancameron.habit.domain.game.Gamification
import com.nathancameron.habit.domain.game.LevelProgress
import com.nathancameron.habit.domain.workout.SessionKind
import com.nathancameron.habit.domain.workout.WeekRules
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate

data class HomeUiState(
    val today: LocalDate,
    val level: LevelProgress,
    val totalXp: Int,
    val dayStreak: Int,
    val weekStreak: Int,
    val tonight: Tonight,
    val walkedToday: Boolean,
    val mainsThisWeek: Int,
    val planningNextWeek: Boolean,
    val planWeekStart: LocalDate,
    val plannedDays: Set<DayOfWeek>,
    val recent: List<LoggedSession>,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repo: WorkoutRepository,
    private val service: WorkoutService,
) : ViewModel() {

    private val date = MutableStateFlow(service.currentDate())

    private val plan = date.flatMapLatest { repo.observeWeekPlan(service.planningWeekStart(it)) }

    val state: StateFlow<HomeUiState?> =
        combine(repo.observeSessions(), repo.observeWalks(), plan, date) { sessions, walks, plannedDays, today ->
            val activities = sessions.map {
                Activity(it.date, if (it.kind == SessionKind.MAIN) ActivityType.MAIN_SESSION else ActivityType.KEEPER)
            } + walks.map { Activity(it.date, ActivityType.DOG_WALK) }
            val totalXp = sessions.sumOf { it.xp } + walks.sumOf { it.xp }
            val weekStart = WeekRules.weekStart(today)
            HomeUiState(
                today = today,
                level = Gamification.levelProgress(totalXp),
                totalXp = totalXp,
                dayStreak = Gamification.dayStreak(activities, today),
                weekStreak = Gamification.weekStreak(activities, today),
                tonight = service.tonight(today),
                walkedToday = walks.any { it.date == today },
                mainsThisWeek = sessions.count { it.kind == SessionKind.MAIN && WeekRules.weekStart(it.date) == weekStart },
                planningNextWeek = today.dayOfWeek == DayOfWeek.SUNDAY,
                planWeekStart = service.planningWeekStart(today),
                plannedDays = plannedDays,
                recent = sessions.take(5),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Call when the screen resumes, so the date and the "tonight" card roll over after midnight. */
    fun refresh() {
        date.value = service.currentDate()
    }

    fun setWalked(done: Boolean) = viewModelScope.launch { service.setWalk(done) }

    /** Tap a day: toggles it; a third pick is ignored (the UI shows the limit). */
    fun toggleDay(weekStart: LocalDate, current: Set<DayOfWeek>, day: DayOfWeek) = viewModelScope.launch {
        val next = if (day in current) current - day else current + day
        if (next.size <= WeekRules.MAINS_PER_WEEK) service.setWeekPlan(weekStart, next)
    }
}
