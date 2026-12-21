package com.nathancameron.habit.domain.form

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** Synthetic movements: angles over time at 30 fps, like a camera would produce. */
private class Mover(private val metric: Metric, private val extra: (Double, Long) -> Map<Metric, Double> = { _, _ -> emptyMap() }) {
    var t = 0L
    val samples = mutableListOf<FormSample>()
    private fun emit(angle: Double) {
        samples += FormSample(t, mapOf(metric to angle) + extra(angle, t))
        t += 33
    }
    fun hold(angle: Double, ms: Long) { repeat((ms / 33).toInt().coerceAtLeast(1)) { emit(angle) } }
    fun move(from: Double, to: Double, ms: Long) {
        val n = (ms / 33).toInt().coerceAtLeast(2)
        for (i in 0..n) emit(from + (to - from) * i / n)
    }
    fun rep(top: Double, bottom: Double, downMs: Long, holdMs: Long, upMs: Long) {
        move(top, bottom, downMs); hold(bottom, holdMs); move(bottom, top, upMs); hold(top, 400)
    }
}

private fun run(spec: FormSpec, samples: List<FormSample>): FormEngine = FormEngine(spec).also { e -> samples.forEach { e.onSample(it) } }

class FormEngineTest {
    private val squat = FormSpecs.forExercise("goblet_box_squat")!!
    private val curl = FormSpecs.forExercise("db_curl")!!
    private val bridge = FormSpecs.forExercise("glute_bridge")!!
    private val pushUp = FormSpecs.forExercise("push_up")!!

    private fun uprightSquat() = Mover(Metric.KNEE) { _, _ -> mapOf(Metric.TORSO_LEAN to 25.0) }

    @Test fun cleanSlowSquatsScore100() {
        val m = uprightSquat(); m.hold(172.0, 600)
        repeat(3) { m.rep(172.0, 95.0, downMs = 3000, holdMs = 300, upMs = 1200) }
        val e = run(squat, m.samples)
        assertEquals(3, e.results.size)
        e.results.forEach { assertTrue(it.full); assertEquals(100, it.score); assertTrue(it.faults.isEmpty()) }
        assertEquals(100, e.summary().score)
        assertTrue(e.summary().tip.startsWith("Clean set"))
    }

    @Test fun shallowSquatIsAHalfRepScoringZero() {
        val m = uprightSquat(); m.hold(172.0, 600); m.rep(172.0, 125.0, 3000, 200, 1200)
        val r = run(squat, m.samples).results.single()
        assertFalse(r.full)
        assertEquals(0, r.score)
        assertEquals("Sit back until you touch the chair", r.faults.single().cue)
    }

    @Test fun tinyWobblesAreIgnored() {
        val m = uprightSquat(); m.hold(172.0, 600); m.rep(172.0, 145.0, 800, 100, 800)
        assertTrue(run(squat, m.samples).results.isEmpty())
    }

    @Test fun droppingFastAndLeaningAreFlagged() {
        val m = Mover(Metric.KNEE) { a, _ -> mapOf(Metric.TORSO_LEAN to if (a < 110) 60.0 else 25.0) }
        m.hold(172.0, 600); m.rep(172.0, 95.0, downMs = 500, holdMs = 200, upMs = 800)
        val r = run(squat, m.samples).results.single()
        assertEquals(setOf("torso_lean", "fast_lowering"), r.faults.map { it.id }.toSet())
        assertEquals(100 - 25 - 15, r.score)
    }

    @Test fun snappingKneesStraightIsFlaggedForHypermobility() {
        val m = uprightSquat(); m.hold(179.5, 600)
        m.rep(179.5, 95.0, 3000, 200, 1200)
        val r = run(squat, m.samples).results.single()
        assertTrue(r.faults.any { it.id == "lockout_knee" })
        assertEquals(85, r.score)
    }

    @Test fun nothingCountsUntilYouStartInPosition() {
        val m = uprightSquat(); m.hold(120.0, 500) // walked into frame half-squatting
        m.move(120.0, 172.0, 600); m.hold(172.0, 300)
        m.rep(172.0, 95.0, 3000, 200, 1200)
        assertEquals(1, run(squat, m.samples).results.size)
    }

    @Test fun curlTempoIsJudgedOnTheWayDown() {
        val fast = Mover(Metric.ELBOW); fast.hold(165.0, 600); fast.rep(165.0, 45.0, downMs = 700, holdMs = 300, upMs = 500)
        assertTrue(run(curl, fast.samples).results.single().faults.any { it.id == "fast_lowering" })
        // In a curl "rep(top=165, bottom=45)" the lowering is the return (45 → 165), here 3 s.
        val slow = Mover(Metric.ELBOW); slow.hold(165.0, 600); slow.rep(165.0, 45.0, downMs = 700, holdMs = 300, upMs = 3000)
        assertTrue(run(curl, slow.samples).results.single().faults.none { it.id == "fast_lowering" })
    }

    @Test fun swingingAndElbowDriftOnCurls() {
        val m = Mover(Metric.ELBOW) { a, _ -> mapOf(Metric.TORSO_LEAN to (165 - a) / 6, Metric.UPPER_ARM to if (a < 80) 45.0 else 10.0) }
        m.hold(165.0, 600); m.rep(165.0, 45.0, 700, 300, 3000)
        val ids = run(curl, m.samples).results.single().faults.map { it.id }.toSet()
        assertEquals(setOf("swing", "elbow_drift"), ids)
    }

    @Test fun bridgeNeedsAPauseAtTheTop() {
        val quick = Mover(Metric.HIP); quick.hold(125.0, 600); quick.rep(125.0, 172.0, 800, holdMs = 200, upMs = 1200)
        assertTrue(run(bridge, quick.samples).results.single().faults.any { it.id == "no_pause" })
        val held = Mover(Metric.HIP); held.hold(125.0, 600); held.rep(125.0, 172.0, 800, holdMs = 2000, upMs = 1200)
        assertTrue(run(bridge, held.samples).results.single().faults.isEmpty())
    }

    @Test fun saggingHipsOnPushUps() {
        val m = Mover(Metric.ELBOW) { a, _ -> mapOf(Metric.BODY_LINE to if (a < 120) 145.0 else 172.0) }
        m.hold(165.0, 600); m.rep(165.0, 85.0, 1500, 200, 1000)
        assertEquals(listOf("body_line"), run(pushUp, m.samples).results.single().faults.map { it.id })
    }

    @Test fun summaryPicksTheMostCommonFault() {
        val m = Mover(Metric.KNEE) { _, _ -> mapOf(Metric.TORSO_LEAN to 25.0) }
        m.hold(172.0, 600)
        m.rep(172.0, 95.0, 500, 200, 800); m.rep(172.0, 95.0, 600, 200, 800); m.rep(172.0, 95.0, 3000, 200, 800)
        val s = run(squat, m.samples).summary()
        assertEquals(3, s.fullReps)
        assertEquals("fast_lowering", s.topFault!!.id)
        assertEquals((85 + 85 + 100) / 3, s.score)
        assertTrue(s.tip.contains("slow the lowering"))
    }

    @Test fun missingPrimaryAngleFramesAreSkipped() {
        val e = FormEngine(squat)
        assertNull(e.onSample(FormSample(0, mapOf(Metric.TORSO_LEAN to 10.0))))
        assertNull(e.summary().score)
    }

    @Test fun everySpecIsWellFormed() {
        FormSpecs.all.values.forEach { s ->
            assertTrue(s.exerciseId, com.nathancameron.habit.domain.workout.Program.exercises.containsKey(s.exerciseId))
            when (s.start) {
                StartPosition.EXTENDED -> assertTrue(s.exerciseId, s.startThreshold > s.endThreshold)
                StartPosition.FLEXED -> assertTrue(s.exerciseId, s.startThreshold < s.endThreshold)
            }
            assertTrue(s.setup.isNotBlank() && s.rangeCue.isNotBlank())
        }
        assertEquals(8, FormSpecs.all.size)
    }
}

class GeometryTest {
    private fun pt(x: Double, y: Double, c: Float = 0.9f) = Point(x.toFloat(), y.toFloat(), c)

    @Test fun anglesFromCoordinates() {
        assertEquals(90.0, Geometry.angle(pt(0.0, 0.0), pt(0.0, 1.0), pt(1.0, 1.0)), 1e-6)
        assertEquals(180.0, Geometry.angle(pt(0.0, 0.0), pt(0.0, 1.0), pt(0.0, 2.0)), 1e-6)
        assertEquals(0.0, Geometry.leanFromVertical(pt(5.0, 0.0), pt(5.0, 10.0)), 1e-6)
        assertEquals(45.0, Geometry.leanFromVertical(pt(10.0, 0.0), pt(0.0, 10.0)), 1e-6)
    }

    /** A side-on body with a given knee bend: hip above knee, shin vertical. */
    private fun squatPose(kneeDeg: Double, leftConf: Float, rightConf: Float): PoseFrame {
        val knee = pt(0.0, 100.0); val ankle = pt(0.0, 200.0)
        val rad = Math.toRadians(kneeDeg)
        val hip = pt(100 * sin(rad), 100 + 100 * cos(rad)) // thigh rotated from the shin direction
        val shoulder = pt(hip.x.toDouble() + 10, hip.y.toDouble() - 100)
        fun side(c: Float, s: List<Joint>) = mapOf(s[0] to shoulder.copy(confidence = c), s[1] to hip.copy(confidence = c), s[2] to knee.copy(confidence = c), s[3] to ankle.copy(confidence = c))
        return PoseFrame(0, side(leftConf, listOf(Joint.L_SHOULDER, Joint.L_HIP, Joint.L_KNEE, Joint.L_ANKLE)) +
            side(rightConf, listOf(Joint.R_SHOULDER, Joint.R_HIP, Joint.R_KNEE, Joint.R_ANKLE)))
    }

    @Test fun measuresTheVisibleSideAndSkipsHiddenJoints() {
        val m = Geometry.measure(squatPose(100.0, leftConf = 0.95f, rightConf = 0.3f))
        assertEquals(100.0, m[Metric.KNEE]!!, 0.5)
        assertTrue(m[Metric.TORSO_LEAN]!! < 10)
        assertNull(m[Metric.ELBOW]) // no arm points given
        val hidden = Geometry.measure(squatPose(100.0, leftConf = 0.2f, rightConf = 0.3f))
        assertNull(hidden[Metric.KNEE])
    }
}
