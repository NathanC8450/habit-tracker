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
import com.nathancameron.habit.domain.workout.SetType
import com.nathancameron.habit.domain.workout.PainScale
import com.nathancameron.habit.domain.workout.SetMath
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
    /** Joint pain 0–10 (not muscle burn). 6 or more counts as joint pain for levels. */
    var pain by mutableIntStateOf(0)
    /** One per set; warm-ups and drop sets are extras around the planned working sets. */
    val types: SnapshotStateList<SetType> = mutableStateListOf<SetType>().apply { addAll(List(planned.targets.size) { SetType.WORKING }) }
    var status by mutableStateOf<ExerciseStatus?>(null)
    var skipReason by mutableStateOf<SkipReason?>(null)
    /** When it was marked, for Health Connect's per-exercise timings. */
    var markedAt: java.time.Instant? = null
        private set
    /** Do this exercise's sets back to back with the next one's, resting once per pair. */
    var supersetWithNext by mutableStateOf(false)
    /** Weight per set, per dumbbell. Starts from last time's sets when the set count matches. */
    val weights: SnapshotStateList<Double?> = mutableStateListOf<Double?>().apply {
        val last = planned.last?.weights
        if (last != null && last.size == planned.sets && last.any { it != null }) addAll(last)
        else addAll(List(planned.sets) { planned.weightKg })
    }

    /** The heaviest set's weight (what history and records show). */
    val weightKg: Double? get() = weights.filterNotNull().maxOrNull()

    /** Sets [index] to [kg], and with [rest] every later set too. */
    fun setWeight(index: Int, kg: Double?, rest: Boolean) {
        for (i in index until weights.size) {
            weights[i] = kg
            if (!rest) break
        }
    }
    /** A lighter set before the first working set: same reps, about half the weight. */
    fun addWarmUp() {
        val first = weights.firstOrNull()
        values.add(0, values.firstOrNull() ?: planned.targets.firstOrNull() ?: 0)
        weights.add(0, first?.let { com.nathancameron.habit.domain.workout.Dumbbells.snap(SetMath.warmUpKg(it), planned.ownedKg) })
        types.add(0, SetType.WARM_UP)
        shiftFormScores(from = 0, by = 1)
    }

    /** One more set straight after the last, about 20% lighter, to near failure. */
    fun addDropSet() {
        val last = weights.lastOrNull()
        values.add(values.lastOrNull() ?: 0)
        weights.add(last?.let { com.nathancameron.habit.domain.workout.Dumbbells.snap(SetMath.dropKg(it), planned.ownedKg) })
        types.add(SetType.DROP)
    }

    /** Removes an added warm-up or drop set (planned working sets stay). */
    fun removeSet(index: Int) {
        if (types.getOrNull(index) == SetType.WORKING) return
        values.removeAt(index); weights.removeAt(index); types.removeAt(index)
        formScores.remove(index)
        shiftFormScores(from = index + 1, by = -1)
    }

    private fun shiftFormScores(from: Int, by: Int) {
        val moved = formScores.filterKeys { it >= from }
        moved.keys.forEach { formScores.remove(it) }
        moved.forEach { (k, v) -> formScores[k + by] = v }
    }

    /** Camera form scores by set index (only sets you checked). */
    val formScores = androidx.compose.runtime.mutableStateMapOf<Int, Int>()

    /** "Done" with any set under the level's range is logged as "Fell short", which is what it was. */
    fun markDone() {
        val min = planned.exercise.level(planned.level).min
        val working = values.filterIndexed { i, _ -> types.getOrNull(i) != SetType.WARM_UP && types.getOrNull(i) != SetType.DROP }
        status = if (working.any { it < min }) ExerciseStatus.MISSED else ExerciseStatus.DONE
        skipReason = null
        markedAt = java.time.Instant.now()
    }

    fun markSkipped(reason: SkipReason) {
        status = ExerciseStatus.SKIPPED
        skipReason = reason
        markedAt = java.time.Instant.now()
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
            jointPain = (!skipped && pain >= PainScale.RED_FROM) || (skipped && skipReason == SkipReason.JOINT_PAIN),
            pain = if (skipped) null else pain,
            setTypes = if (skipped) emptyList() else types.toList(),
            formScore = if (formScores.isEmpty() || skipped) null else formScores.values.average().toInt(),
            status = s,
            skipReason = if (skipped) (skipReason ?: SkipReason.OTHER) else null,
            weightKg = if (skipped) null else weightKg,
            setWeights = if (skipped) emptyList() else weights.toList(),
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
    // The countdown lives in RestTimer (shared with a foreground service), so it survives the
    // screen turning off. This just mirrors it for the screen, once a second.
    var restRemaining by mutableIntStateOf(com.nathancameron.habit.rest.RestTimer.secondsLeft())
        private set
    /** Bumped each time a rest runs out, so the screen can show "Rest over" once per rest. */
    var restFinishedCount by mutableIntStateOf(0)
        private set

    private var appContext: android.content.Context? = null

    fun startRest(context: android.content.Context, seconds: Int) {
        appContext = context.applicationContext
        com.nathancameron.habit.rest.RestTimer.start(context.applicationContext, seconds)
        restRemaining = seconds
        tick()
    }

    private var tickJob: Job? = null

    /** Mirrors the shared timer while a rest runs; stops when it ends or is skipped. */
    private fun tick() {
        tickJob?.cancel()
        tickJob = viewModelScope.launch {
            while (com.nathancameron.habit.rest.RestTimer.endsAt.value != null) {
                restRemaining = com.nathancameron.habit.rest.RestTimer.secondsLeft()
                appContext?.let { com.nathancameron.habit.rest.RestTimer.checkDone(it) }
                delay(250)
            }
            restRemaining = 0
        }
    }

    fun addRest(seconds: Int) {
        com.nathancameron.habit.rest.RestTimer.add(seconds)
        restRemaining = com.nathancameron.habit.rest.RestTimer.secondsLeft()
    }

    fun skipRest() {
        com.nathancameron.habit.rest.RestTimer.skip()
        restRemaining = 0
    }

    // ---- adapt before you start ----
    var adapt by mutableStateOf(com.nathancameron.habit.domain.workout.Adapt.AS_PLANNED)
        private set

    /** Shrinks (or restores) every exercise you haven't marked yet. Your plan isn't changed. */
    fun adapt(mode: com.nathancameron.habit.domain.workout.Adapt) {
        adapt = mode
        entries = entries.map { e ->
            if (e.status != null || e.planned.isCustom) return@map e
            val base = basePlans[e.planned.exercise.id] ?: e.planned
            val (sets, targets) = com.nathancameron.habit.domain.workout.Adapting.apply(mode, base.exercise, base.level, base.sets, base.targets)
            EntryState(base.copy(sets = sets, targets = targets), added = e.added)
        }
    }

    private var basePlans: Map<String, PlannedExercise> = emptyMap()

    /** Pairs [entry] with the one after it (or unpairs). */
    fun toggleSuperset(entry: EntryState) {
        entry.supersetWithNext = !entry.supersetWithNext
    }

    /** Moves an exercise up (-1) or down (+1) the list. */
    fun move(entry: EntryState, delta: Int) {
        val i = entries.indexOf(entry)
        val j = i + delta
        if (i < 0 || j !in entries.indices) return
        entries = entries.toMutableList().apply { add(j, removeAt(i)) }
    }

    /** Replaces any exercise (planned or added) with another program exercise. */
    fun replace(entry: EntryState, exerciseId: String) {
        val s = session ?: return
        viewModelScope.launch {
            val planned = service.planExercise(s.template, exerciseId)
            entries = entries.map { if (it === entry) EntryState(planned, added = true) else it }
        }
    }

    init {
        if (com.nathancameron.habit.rest.RestTimer.endsAt.value != null) tick()
        viewModelScope.launch {
            com.nathancameron.habit.rest.RestTimer.finished.collect { restFinishedCount++ }
        }
        viewModelScope.launch {
            val planned = service.planSession(templateId)
            session = planned
            basePlans = planned.exercises.associateBy { it.exercise.id }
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
                if (date == today) {
                    val end = java.time.Instant.now()
                    var from = startedAt
                    val segments = entries.filter { it.status != ExerciseStatus.SKIPPED && !it.planned.isCustom }
                        .sortedBy { it.markedAt ?: end }
                        .map { e ->
                            val to = e.markedAt ?: end
                            com.nathancameron.habit.data.health.HealthData.Segment(e.planned.exercise.id, from, to, e.values.sum()).also { from = to }
                        }
                    health?.writeWorkout(s.template.name, startedAt, end, segments)
                }
            } catch (e: IllegalArgumentException) {
                error = e.message
            } finally {
                saving = false
            }
        }
    }
}
