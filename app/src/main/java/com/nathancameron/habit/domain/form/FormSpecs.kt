package com.nathancameron.habit.domain.form

/** Where a rep starts: EXTENDED = straight joint (standing squat, arms-straight push-up); FLEXED = bent. */
enum class StartPosition { EXTENDED, FLEXED }

data class Fault(val id: String, val cue: String, val penalty: Int = 25)

/** Everything measured during one rep, for the checks to read. */
class RepData(
    val samples: List<FormSample>,
    /** The sample where the movement went furthest towards the end position. */
    val deepest: FormSample,
    /** How long the lowering (eccentric) half took. */
    val eccentricMs: Long,
    /** How long you stayed at the end position (e.g. the squeeze at the top of a bridge). */
    val timeAtEndMs: Long,
) {
    fun max(m: Metric): Double? = samples.mapNotNull { it[m] }.maxOrNull()
    fun min(m: Metric): Double? = samples.mapNotNull { it[m] }.minOrNull()
    fun range(m: Metric): Double? = samples.mapNotNull { it[m] }.let { if (it.isEmpty()) null else it.max() - it.min() }
    fun atDeepest(m: Metric): Double? = deepest[m]
}

data class FormCheck(val fault: Fault, val failed: (RepData) -> Boolean)

data class FormSpec(
    val exerciseId: String,
    val primary: Metric,
    val start: StartPosition,
    /** Beyond this (in the start direction) you're at the start position. */
    val startThreshold: Double,
    /** You must reach this for the rep to count as full range. */
    val endThreshold: Double,
    /** True if the lowering happens on the way to the end position (squat down), false if on the way back (curl down). */
    val eccentricToEnd: Boolean,
    val checks: List<FormCheck>,
    /** Where to put the phone. */
    val setup: String,
    /** Words for a half rep, e.g. "Sit back until you touch the chair". */
    val rangeCue: String,
)

/**
 * The exercises the camera can score. Thresholds are for a side-on view and deliberately forgiving:
 * pose detection is noisy, and a false "bad rep" is worse than a missed one.
 *
 * Lockout checks are there for hypermobile joints: a straight-but-not-snapped joint reads about
 * 170–176°; above 177° it's being forced past straight.
 */
object FormSpecs {
    private const val LOCKOUT = 177.0

    private fun lockout(metric: Metric, cue: String) =
        FormCheck(Fault("lockout_${metric.name.lowercase()}", cue, penalty = 15)) { (it.max(metric) ?: 0.0) > LOCKOUT }

    private fun slowLowering(minMs: Long, cue: String) =
        FormCheck(Fault("fast_lowering", cue, penalty = 15)) { it.eccentricMs < minMs }

    private val SQUAT = FormSpec(
        exerciseId = "goblet_box_squat", primary = Metric.KNEE, start = StartPosition.EXTENDED,
        startThreshold = 155.0, endThreshold = 110.0, eccentricToEnd = true,
        checks = listOf(
            FormCheck(Fault("torso_lean", "Keep your chest up at the bottom")) { (it.atDeepest(Metric.TORSO_LEAN) ?: 0.0) > 50 },
            lockout(Metric.KNEE, "Soft knees at the top; don't snap them straight"),
            slowLowering(1500, "Slow the lowering: about 3 seconds down"),
        ),
        setup = "Phone side-on at hip height, about 2–3 m away, whole body in view.",
        rangeCue = "Sit back until you touch the chair",
    )

    private fun pushUp(id: String, end: Double) = FormSpec(
        exerciseId = id, primary = Metric.ELBOW, start = StartPosition.EXTENDED,
        startThreshold = 150.0, endThreshold = end, eccentricToEnd = true,
        checks = listOf(
            FormCheck(Fault("body_line", "Keep your body in one straight line: hips level")) { (it.min(Metric.BODY_LINE) ?: 180.0) < 155 },
            lockout(Metric.ELBOW, "Stop just short of locking your elbows"),
            slowLowering(1000, "Lower under control"),
        ),
        setup = "Phone on the floor side-on, about 2 m away, head to heels in view.",
        rangeCue = "Lower your chest further",
    )

    private fun curl(id: String) = FormSpec(
        exerciseId = id, primary = Metric.ELBOW, start = StartPosition.EXTENDED,
        startThreshold = 145.0, endThreshold = 65.0, eccentricToEnd = false,
        checks = listOf(
            FormCheck(Fault("swing", "Don't swing: keep your body still")) { (it.range(Metric.TORSO_LEAN) ?: 0.0) > 12 },
            FormCheck(Fault("elbow_drift", "Pin your elbows to your sides")) { (it.max(Metric.UPPER_ARM) ?: 0.0) > 35 },
            lockout(Metric.ELBOW, "Soft elbows at the bottom; don't snap them straight"),
            slowLowering(1500, "Lower over about 3 seconds"),
        ),
        setup = "Phone side-on at chest height, about 2 m away, hips to head in view.",
        rangeCue = "Curl all the way up",
    )

    private val PRESS = FormSpec(
        exerciseId = "ohp", primary = Metric.ELBOW, start = StartPosition.FLEXED,
        startThreshold = 100.0, endThreshold = 155.0, eccentricToEnd = false,
        checks = listOf(
            FormCheck(Fault("lean_back", "Ribs down: don't lean back to press")) { (it.max(Metric.TORSO_LEAN) ?: 0.0) > 20 },
            lockout(Metric.ELBOW, "Stop just short of locking out overhead"),
            slowLowering(1200, "Lower the weights slowly"),
        ),
        setup = "Phone side-on at shoulder height, about 2 m away, hips to hands in view.",
        rangeCue = "Press all the way up",
    )

    private val BRIDGE = FormSpec(
        exerciseId = "glute_bridge", primary = Metric.HIP, start = StartPosition.FLEXED,
        startThreshold = 140.0, endThreshold = 165.0, eccentricToEnd = false,
        checks = listOf(
            FormCheck(Fault("no_pause", "Hold the squeeze for 2 seconds at the top", penalty = 15)) { it.timeAtEndMs < 1000 },
            slowLowering(800, "Lower your hips slowly"),
        ),
        setup = "Phone on the floor side-on, about 1.5 m away, shoulders to feet in view.",
        rangeCue = "Squeeze your hips higher",
    )

    private val RDL = FormSpec(
        exerciseId = "rdl", primary = Metric.HIP, start = StartPosition.EXTENDED,
        startThreshold = 160.0, endThreshold = 115.0, eccentricToEnd = true,
        checks = listOf(
            FormCheck(Fault("squatting", "Push your hips back; keep the knee bend small")) { (it.min(Metric.KNEE) ?: 180.0) < 140 },
            lockout(Metric.KNEE, "Keep a soft bend in your knees"),
            slowLowering(1200, "Lower slowly, feeling the hamstring stretch"),
        ),
        setup = "Phone side-on at hip height, about 2–3 m away, whole body in view.",
        rangeCue = "Push your hips further back",
    )

    val all: Map<String, FormSpec> = listOf(
        SQUAT, pushUp("push_up", 100.0), pushUp("close_grip_push_up", 100.0),
        curl("db_curl"), curl("hammer_curl"), PRESS, BRIDGE, RDL,
    ).associateBy { it.exerciseId }

    fun forExercise(exerciseId: String): FormSpec? = all[exerciseId]
}
