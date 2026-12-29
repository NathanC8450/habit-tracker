package com.nathancameron.habit.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nathancameron.habit.data.SessionDetail
import com.nathancameron.habit.data.WorkoutRepository
import com.nathancameron.habit.domain.WorkoutService
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.data.LoggedSession
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class HistoryViewModel(repo: WorkoutRepository, private val service: WorkoutService) : ViewModel() {

    val sessions: StateFlow<List<SessionDetail>?> =
        repo.observeSessionDetails().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val walkDates: StateFlow<Set<LocalDate>> =
        repo.observeWalks().map { walks -> walks.map { it.date }.toSet() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Today first, back through the backfill window. */
    val loggableDates: List<LocalDate> = service.loggableDates()

    fun setWalk(date: LocalDate, done: Boolean) = viewModelScope.launch { service.setWalk(done, date) }

    fun delete(sessionId: String) = viewModelScope.launch { service.deleteSession(sessionId) }

    fun saveEdit(logId: String, result: ExerciseResult) = viewModelScope.launch {
        service.replaceExercise(logId, result.copy(setValues = result.setValues.map { it.coerceAtLeast(0) }))
    }

    fun removeExercise(logId: String) = viewModelScope.launch { service.removeExercise(logId) }

    fun addExercise(session: LoggedSession, exerciseId: String) =
        viewModelScope.launch { service.addExerciseToSession(session.id, session.kind, exerciseId) }
}
