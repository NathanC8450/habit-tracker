package com.nathancameron.habit.ui.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nathancameron.habit.domain.PlannedExercise
import com.nathancameron.habit.domain.PlannedSession
import com.nathancameron.habit.domain.SessionOutcome
import com.nathancameron.habit.domain.WorkoutService
import com.nathancameron.habit.domain.workout.Effort
import com.nathancameron.habit.domain.workout.ExerciseResult
import com.nathancameron.habit.domain.workout.Program
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

class EntryState(val planned: PlannedExercise) {
    val values: SnapshotStateList<Int> = mutableStateListOf<Int>().apply { addAll(planned.targets) }
    var effort by mutableStateOf(Effort.GOOD)
    var jointPain by mutableStateOf(false)
    /** Camera form scores by set index (only sets you checked). */
    val formScores = androidx.compose.runtime.mutableStateMapOf<Int, Int>()

    fun toResult() = ExerciseResult(
        planned.exercise.id, planned.level, values.toList(), effort, jointPain,
        formScore = if (formScores.isEmpty()) null else formScores.values.average().toInt(),
    )
}

class SessionViewModel(
    private val templateId: String,
    private val service: WorkoutService,
    /** Saves finished workouts to Health Connect when allowed. Null in tests. */
    private val health: com.nathancameron.habit.data.health.HealthData? = null,
) : ViewModel() {

    private val startedAt: java.time.Instant = java.time.Instant.now()

    var session by mutableStateOf<PlannedSession?>(null)
        private set
    var entries by mutableStateOf<List<EntryState>>(emptyList())
        private set
    var outcome by mutableStateOf<SessionOutcome?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    // ---- date (backfill from paper notes) ----
    val today: LocalDate = service.currentDate()
    val earliestDate: LocalDate = today.minusDays(Program.BACKFILL_DAYS)
    var date by mutableStateOf(today)
        private set

    fun chooseDate(d: LocalDate) {
        date = d.coerceIn(earliestDate, today)
    }

    // ---- rest timer ----
    var restRemaining by mutableIntStateOf(0)
        private set
    /** Bumped each time a rest finishes, so the screen can beep once per rest. */
    var restFinishedCount by mutableIntStateOf(0)
        private set
    private var restJob: Job? = null

    fun startRest(seconds: Int) {
        restJob?.cancel()
        restRemaining = seconds
        restJob = viewModelScope.launch {
            while (restRemaining > 0) {
                delay(1_000)
                restRemaining--
            }
            restFinishedCount++
        }
    }

    fun addRest(seconds: Int) {
        if (restRemaining > 0) restRemaining += seconds
    }

    fun skipRest() {
        restJob?.cancel()
        restRemaining = 0
    }

    init {
        viewModelScope.launch {
            val planned = service.planSession(templateId)
            session = planned
            entries = planned.exercises.map(::EntryState)
        }
    }

    /** Replaces an exercise for this workout only (missing kit, a grumbling joint, no space). */
    fun swap(entry: EntryState, newExerciseId: String) {
        val s = session ?: return
        viewModelScope.launch {
            val planned = service.planExercise(s.template, newExerciseId)
            entries = entries.map { if (it === entry) EntryState(planned) else it }
        }
    }

    fun finish() {
        val s = session ?: return
        if (saving || outcome != null) return
        saving = true
        error = null
        skipRest()
        viewModelScope.launch {
            try {
                outcome = service.logSession(s.template, entries.map { it.toResult() }, date)
                // Only live workouts go to Health Connect; backfilled ones have no real start time.
                if (date == today) health?.writeWorkout(s.template.name, startedAt, java.time.Instant.now())
            } catch (e: IllegalArgumentException) {
                error = e.message
            } finally {
                saving = false
            }
        }
    }
}
