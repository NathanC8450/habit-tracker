package com.nathancameron.habit.domain.form

data class RepResult(
    /** 1-based, counting full and half reps. */
    val number: Int,
    val full: Boolean,
    /** 0–100. Half reps score 0. */
    val score: Int,
    val faults: List<Fault>,
    val eccentricMs: Long,
)

data class SetSummary(val fullReps: Int, val halfReps: Int, val score: Int?, val topFault: Fault?, val faultCounts: Map<Fault, Int>) {
    val tip: String
        get() = when {
            score == null -> "No reps seen. Check the phone can see your whole body side-on."
            topFault == null && halfReps == 0 -> "Clean set. Every rep was full range with good control."
            topFault != null -> "Main thing to fix: ${topFault.cue.replaceFirstChar { it.lowercase() }}."
            else -> "Go through the full range on every rep."
        }
}

/**
 * Counts reps and scores them from a stream of measurements.
 *
 * A rep: leave the start position, reach the end position, come back. Coming back without reaching
 * the end (but at least halfway) is a half rep. Wobbles under 30% of the way are ignored. The primary
 * angle is lightly smoothed, because pose detection jitters frame to frame.
 */
class FormEngine(private val spec: FormSpec) {

    private enum class State { WAITING_FOR_START, READY, MOVING }

    private var state = State.WAITING_FOR_START
    private var smoothed: Double? = null
    private val buffer = mutableListOf<FormSample>() // everything since the last rep finished
    private var leftStartAt = 0L
    private var bestProgress = 0.0
    private var bestAt = 0L
    private var deepest: FormSample? = null
    private var endEnteredAt: Long? = null
    private var timeAtEnd = 0L
    private val reps = mutableListOf<RepResult>()

    val results: List<RepResult> get() = reps
    val isReady: Boolean get() = state != State.WAITING_FOR_START

    /** 0 at the start position, 1 at the end position (can go beyond). */
    fun progress(angle: Double): Double = when (spec.start) {
        StartPosition.EXTENDED -> (spec.startThreshold - angle) / (spec.startThreshold - spec.endThreshold)
        StartPosition.FLEXED -> (angle - spec.startThreshold) / (spec.endThreshold - spec.startThreshold)
    }

    /** Feed one frame; returns a rep when one finishes. Frames missing the primary angle are skipped. */
    fun onSample(sample: FormSample): RepResult? {
        val raw = sample[spec.primary] ?: return null
        val angle = smoothed?.let { 0.5 * it + 0.5 * raw } ?: raw
        smoothed = angle
        val s = FormSample(sample.timeMs, sample.metrics + (spec.primary to angle))
        val p = progress(angle)
        buffer += s

        when (state) {
            State.WAITING_FOR_START -> if (p <= 0) { state = State.READY; buffer.clear(); buffer += s }
            State.READY -> if (p > 0.3) {
                state = State.MOVING
                leftStartAt = buffer.lastOrNull { progress(it[spec.primary]!!) <= 0 }?.timeMs ?: s.timeMs
                bestProgress = p; bestAt = s.timeMs; deepest = s
                endEnteredAt = null; timeAtEnd = 0
            }
            State.MOVING -> {
                if (p > bestProgress) { bestProgress = p; bestAt = s.timeMs; deepest = s }
                if (p >= 1.0) {
                    if (endEnteredAt == null) endEnteredAt = s.timeMs
                } else endEnteredAt?.let { timeAtEnd += s.timeMs - it; endEnteredAt = null }
                if (p <= 0) return finishRep(s)
            }
        }
        return null
    }

    private fun finishRep(s: FormSample): RepResult? {
        state = State.READY
        val full = bestProgress >= 1.0
        val samples = buffer.toList()
        buffer.clear(); buffer += s
        if (bestProgress < 0.5) return null // a wobble, not a rep
        val eccentric = if (spec.eccentricToEnd) bestAt - leftStartAt else s.timeMs - bestAt
        val rep = if (!full) {
            RepResult(reps.size + 1, full = false, score = 0, faults = listOf(Fault("half_rep", spec.rangeCue, penalty = 100)), eccentricMs = eccentric)
        } else {
            val data = RepData(samples, deepest ?: s, eccentric, timeAtEnd)
            val faults = spec.checks.filter { it.failed(data) }.map { it.fault }
            RepResult(reps.size + 1, full = true, score = (100 - faults.sumOf { it.penalty }).coerceAtLeast(0), faults = faults, eccentricMs = eccentric)
        }
        reps += rep
        return rep
    }

    fun summary(): SetSummary {
        val faultCounts = reps.flatMap { it.faults }.filter { it.id != "half_rep" }.groupingBy { it }.eachCount()
        return SetSummary(
            fullReps = reps.count { it.full },
            halfReps = reps.count { !it.full },
            score = if (reps.isEmpty()) null else reps.map { it.score }.average().toInt(),
            topFault = faultCounts.maxByOrNull { it.value }?.key,
            faultCounts = faultCounts,
        )
    }
}
