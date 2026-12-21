package com.nathancameron.habit.domain.form

/**
 * Wraps the engine for a live session: what to say after each rep and what the screen shows.
 * Pure Kotlin so the coaching words are tested; the camera code only feeds it frames.
 */
class FormCoach(val spec: FormSpec) {
    private val engine = FormEngine(spec)
    private var lastSpokenFault: String? = null

    @get:Synchronized val ready: Boolean get() = engine.isReady
    @get:Synchronized val reps: List<RepResult> get() = engine.results.toList()

    /** Feeds a frame. Returns the rep that just finished (if any) and what to say about it. */
    @Synchronized
    fun onFrame(frame: PoseFrame): Pair<RepResult, String>? {
        val rep = engine.onSample(Geometry.measure(frame)) ?: return null
        return rep to speechFor(rep)
    }

    /** Short enough to hear mid-set: the rep number, plus one cue if something was off (not repeated every rep). */
    fun speechFor(rep: RepResult): String {
        val fault = rep.faults.firstOrNull()
        return when {
            !rep.full -> "Half rep. ${spec.rangeCue}."
            fault == null -> { lastSpokenFault = null; "${rep.number}" }
            fault.id == lastSpokenFault -> "${rep.number}"
            else -> { lastSpokenFault = fault.id; "${rep.number}. ${fault.cue}." }
        }
    }

    @Synchronized fun summary(): SetSummary = engine.summary()

    /** Whether the frame shows what this exercise needs (so the screen can say "step into view"). */
    fun canSee(frame: PoseFrame): Boolean = Geometry.measure(frame)[spec.primary] != null
}
