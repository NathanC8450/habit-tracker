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
import com.nathancameron.habit.domain.workout.ExerciseStatus
import com.nathancameron.habit.domain.workout.Measure
import com.nathancameron.habit.domain.workout.MuscleGroup
import com.nathancameron.habit.domain.workout.RecoveryNote
import com.nathancameron.habit.domain.workout.SkipReason
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * One exercise in a workout. Each is logged on its own: Done, Fell short, or Couldn't do it.
 * [status] is null until you mark it, so the screen can collapse finished exercises and the
 * finish button can point out anything left unmarked.
 */
class EntryState(val planned: PlannedExercise, val added: Boolean = false) {
    /** Unique per card, so the same exercise can be added twice. */
    val key: String = java.util.UUID.randomUUID().toString()
    val values: SnapshotStateList<Int> = mutableStateListOf<Int>().apply { addAll(planned.targets) }
    var effort by mutableStateOf(Effort.GOOD)
    var jointPain by mutableStateOf(false)
    var status by mutableStateOf<ExerciseStatus?>(null)
    var skipReason by mutableStateOf<SkipReason?>(null)
    var weightKg by mutableStateOf(planned.weightKg)
    /** Camera form scores by set index (only sets you checked). */
    val formScores = androidx.compose.runtime.mutableStateMapOf<Int, Int>()

    /** "Done" with any set under the level's range is logged as "Fell short", which is what it was. */
    fun markDone() {
        val min = planned.exercise.level(planned.level).min
        status = if (values.any { it < min }) ExerciseStatus.MISSED else ExerciseStatus.DONE
        skipReason = null
    }

    fun markSkipped(reason: SkipReason) {
        status = ExerciseStatus.SKIPPED
        skipReason = reason
    }

    fun reopen() {
        status = null
        skipReason = null
    }

    fun toResult(fallback: ExerciseStatus = ExerciseStatus.DONE): ExerciseResult {
        val s = status ?: fallback
        val skipped = s == ExerciseStatus.SKIPPED
        return ExerciseResult(
            planned.exercise.id, planned.level,
            setValues = if (skipped) emptyList() else values.toList(),
            effort = effort,
            jointPain = jointPain || skipReason == SkipReason.JOINT_PAIN,
            formScore = if (formScores.isEmpty() || skipped) null else formScores.values.average().toInt(),
            status = s,
            skipReason = if (skipped) (skipReason ?: SkipReason.OTHER) else null,
            weightKg = if (skipped) null else weightKg,
            customName = if (planned.isCustom) planned.exercise.name else null,
            customGroup = planned.customGroup,
            customMeasure = if (planned.isCustom) planned.exercise.measure else null,
        )
    }
}

class SessionViewModel(
    private val templateId: String,
    private val service: WorkoutService,
    /** Saves finished workouts to Health Connect when allowed. Null in tests. */
    private val health: com.nathancameron.habit.data.health.HealthData? = null,
    /** For "Log this exercise" from the library: start the extra session with it already added. */
    private val initialExerciseId: String? = null,
) : ViewModel() {

    /** Recovery nudges for the day being logged (worked hard yesterday, plenty today, no day off). */
    var recovery by mutableStateOf<List<RecoveryNote>>(emptyList())
        private set

    fun recoveryFor(group: MuscleGroup): RecoveryNote? = recovery.firstOrNull { it.group == group }

    /** Exercises not yet marked Done, Fell short or Couldn't do it. */
    val unmarked: Int get() = entries.count { it.status == null }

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
        viewModelScope.launch { recovery = service.recovery(date) }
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
            entries = planned.exercises.map { EntryState(it) }
            initialExerciseId?.let { addExercise(it) }
            recovery = service.recovery(date)
        }
    }

    /** Adds a program exercise to this workout (as an extra, or to replace one you skipped). */
    fun addExercise(exerciseId: String) {
        val s = session ?: return
        viewModelScope.launch {
            entries = entries + EntryState(service.planExercise(s.template, exerciseId), added = true)
        }
    }

    /** Adds something that isn't in the program. */
    fun addCustom(name: String, group: MuscleGroup, measure: Measure, sets: Int, target: Int, weightKg: Double?) {
        entries = entries + EntryState(service.planCustom(name, group, measure, sets, target, weightKg), added = true)
    }

    fun remove(entry: EntryState) {
        entries = entries.filterNot { it === entry }
    }

    /** Replaces an exercise for this workout only (missing kit, a grumbling joint, no space). */
    fun swap(entry: EntryState, newExerciseId: String) {
        val s = session ?: return
        viewModelScope.launch {
            val planned = service.planExercise(s.template, newExerciseId)
            entries = entries.map { if (it === entry) EntryState(planned) else it }
        }
    }

    /**
     * Saves the workout. Anything still unmarked is saved as [unmarkedAs]: "done" with the reps
     * shown, or skipped because you ran out of time.
     */
    fun finish(unmarkedAs: ExerciseStatus = ExerciseStatus.DONE) {
        val s = session ?: return
        if (saving || outcome != null) return
        if (unmarkedAs == ExerciseStatus.SKIPPED) entries.filter { it.status == null }.forEach { it.markSkipped(SkipReason.NO_TIME) }
        else entries.filter { it.status == null }.forEach { it.markDone() }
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
