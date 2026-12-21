package com.nathancameron.habit.domain.workout

import kotlin.math.cos
import kotlin.math.sin

/**
 * Stick-figure exercise demos, drawn from joint angles (our own illustrations, side view, facing right).
 *
 * Angles are absolute directions in degrees: 0 = pointing down, 90 = forward (right), 180 = up,
 * 270 = backward (left). Values may go past 360 so an animation can sweep the long way round
 * (e.g. 180 → 330 swings a forearm back behind the head rather than forward past the face).
 */
data class DemoPose(
    val torso: Double = 180.0,      // hip → shoulder
    val thigh: Double = 0.0,        // hip → knee (front leg)
    val shin: Double = 0.0,         // knee → ankle
    val thigh2: Double? = null,     // back leg; null = same as the front leg
    val shin2: Double? = null,
    val foot: Double = 90.0,        // ankle → toe (90 = flat)
    val upperArm: Double = 0.0,     // shoulder → elbow
    val forearm: Double = 0.0,      // elbow → wrist
)

enum class DemoPart { HEAD, SHOULDER, ELBOW, WRIST, HIP, KNEE, ANKLE, TOE, KNEE2, ANKLE2, TOE2 }

enum class Prop { DUMBBELLS, CHAIR, WALL, BAND, STEP }

data class Demo(
    val start: DemoPose,
    val end: DemoPose,
    /** Milliseconds: hold at start, move to end, hold at end, move back. */
    val holdStartMs: Int = 600,
    val toEndMs: Int = 1500,
    val holdEndMs: Int = 400,
    val backMs: Int = 1500,
    val props: Set<Prop> = emptySet(),
    /** The joint doing the work; drawn highlighted. */
    val focus: DemoPart,
) {
    val cycleMs: Int get() = holdStartMs + toEndMs + holdEndMs + backMs

    /** Pose at [timeMs] into the loop, eased so it moves like a person, not a metronome. */
    fun poseAt(timeMs: Long): DemoPose {
        val t = Math.floorMod(timeMs, cycleMs.toLong()).toInt()
        val f = when {
            t < holdStartMs -> 0.0
            t < holdStartMs + toEndMs -> ease((t - holdStartMs).toDouble() / toEndMs)
            t < holdStartMs + toEndMs + holdEndMs -> 1.0
            else -> 1 - ease((t - holdStartMs - toEndMs - holdEndMs).toDouble() / backMs)
        }
        return lerp(start, end, f)
    }

    companion object {
        fun ease(x: Double) = x * x * (3 - 2 * x) // smoothstep
        private fun mix(a: Double, b: Double, f: Double) = a + (b - a) * f
        private fun mix(a: Double?, b: Double?, f: Double, fa: Double, fb: Double) = mix(a ?: fa, b ?: fb, f)
        fun lerp(a: DemoPose, b: DemoPose, f: Double) = DemoPose(
            torso = mix(a.torso, b.torso, f), thigh = mix(a.thigh, b.thigh, f), shin = mix(a.shin, b.shin, f),
            thigh2 = if (a.thigh2 == null && b.thigh2 == null) null else mix(a.thigh2, b.thigh2, f, a.thigh, b.thigh),
            shin2 = if (a.shin2 == null && b.shin2 == null) null else mix(a.shin2, b.shin2, f, a.shin, b.shin),
            foot = mix(a.foot, b.foot, f), upperArm = mix(a.upperArm, b.upperArm, f), forearm = mix(a.forearm, b.forearm, f),
        )
    }
}

/** Segment lengths as fractions of standing height, roughly human proportions. */
object Body {
    const val TORSO = 0.30; const val NECK = 0.06; const val HEAD_R = 0.06
    const val THIGH = 0.245; const val SHIN = 0.245; const val FOOT = 0.08
    const val UPPER_ARM = 0.17; const val FOREARM = 0.16

    private fun step(x: Double, y: Double, angle: Double, len: Double): Pair<Double, Double> {
        val r = Math.toRadians(angle)
        return (x + sin(r) * len) to (y + cos(r) * len)
    }

    /**
     * Joint positions (y grows downwards, floor at y = 0) with the front foot's ankle at x = 0, so the
     * feet stay planted while the body moves, and whatever is lowest rests on the floor.
     */
    fun positions(p: DemoPose): Map<DemoPart, Pair<Double, Double>> {
        val hip = 0.0 to 0.0
        val shoulder = step(hip.first, hip.second, p.torso, TORSO)
        val head = step(shoulder.first, shoulder.second, p.torso, NECK + HEAD_R)
        val elbow = step(shoulder.first, shoulder.second, p.upperArm, UPPER_ARM)
        val wrist = step(elbow.first, elbow.second, p.forearm, FOREARM)
        val knee = step(hip.first, hip.second, p.thigh, THIGH)
        val ankle = step(knee.first, knee.second, p.shin, SHIN)
        val toe = step(ankle.first, ankle.second, p.foot, FOOT)
        val knee2 = step(hip.first, hip.second, p.thigh2 ?: p.thigh, THIGH)
        val ankle2 = step(knee2.first, knee2.second, p.shin2 ?: p.shin, SHIN)
        val toe2 = step(ankle2.first, ankle2.second, p.foot, FOOT)
        val raw = mapOf(
            DemoPart.HEAD to head, DemoPart.SHOULDER to shoulder, DemoPart.ELBOW to elbow, DemoPart.WRIST to wrist,
            DemoPart.HIP to hip, DemoPart.KNEE to knee, DemoPart.ANKLE to ankle, DemoPart.TOE to toe,
            DemoPart.KNEE2 to knee2, DemoPart.ANKLE2 to ankle2, DemoPart.TOE2 to toe2,
        )
        // The head counts as resting on the floor at its edge, not its centre.
        val lowest = raw.entries.maxOf { (k, v) -> v.second + if (k == DemoPart.HEAD) HEAD_R else 0.0 }
        val ax = ankle.first
        return raw.mapValues { (_, v) -> (v.first - ax) to (v.second - lowest) }
    }
}

object Demos {
    private val STAND = DemoPose()
    private val GOBLET = DemoPose(torso = 178.0, upperArm = 15.0, forearm = 170.0) // weight held at the chest

    val all: Map<String, Demo> = mapOf(
        "goblet_box_squat" to Demo(GOBLET, DemoPose(torso = 145.0, thigh = 95.0, shin = -15.0, upperArm = 50.0, forearm = 200.0),
            toEndMs = 3000, props = setOf(Prop.CHAIR, Prop.DUMBBELLS), focus = DemoPart.KNEE),
        "push_up" to Demo(
            DemoPose(torso = 100.0, thigh = 275.0, shin = 275.0, foot = 0.0, upperArm = 0.0, forearm = 0.0),
            DemoPose(torso = 92.0, thigh = 271.0, shin = 271.0, foot = 0.0, upperArm = -55.0, forearm = 30.0),
            toEndMs = 1600, backMs = 1000, focus = DemoPart.ELBOW),
        "close_grip_push_up" to Demo(
            DemoPose(torso = 100.0, thigh = 275.0, shin = 275.0, foot = 0.0, upperArm = 0.0, forearm = 0.0),
            DemoPose(torso = 92.0, thigh = 271.0, shin = 271.0, foot = 0.0, upperArm = -65.0, forearm = 25.0),
            toEndMs = 1600, backMs = 1000, focus = DemoPart.ELBOW),
        "rdl" to Demo(STAND.copy(thigh = 5.0, shin = -5.0), DemoPose(torso = 100.0, thigh = 15.0, shin = -5.0),
            toEndMs = 2500, props = setOf(Prop.DUMBBELLS), focus = DemoPart.HIP),
        "db_row" to Demo(DemoPose(torso = 115.0, thigh = 15.0, shin = -5.0), DemoPose(torso = 115.0, thigh = 15.0, shin = -5.0, upperArm = -70.0, forearm = 0.0),
            toEndMs = 900, backMs = 1800, props = setOf(Prop.DUMBBELLS), focus = DemoPart.ELBOW),
        "dead_bug" to Demo(
            DemoPose(torso = 270.0, thigh = 180.0, shin = 90.0, upperArm = 180.0, forearm = 180.0),
            DemoPose(torso = 270.0, thigh = 180.0, shin = 90.0, thigh2 = 105.0, shin2 = 100.0, upperArm = 260.0, forearm = 260.0),
            toEndMs = 2500, focus = DemoPart.HIP),
        "glute_bridge" to Demo(
            DemoPose(torso = 270.0, thigh = 140.0, shin = 10.0, foot = 90.0, upperArm = 90.0, forearm = 90.0),
            DemoPose(torso = 290.0, thigh = 110.0, shin = 10.0, foot = 90.0, upperArm = 70.0, forearm = 90.0),
            toEndMs = 1000, holdEndMs = 2000, backMs = 1500, focus = DemoPart.HIP),
        "split_squat" to Demo(
            DemoPose(thigh = 15.0, shin = 0.0, thigh2 = -20.0, shin2 = -20.0),
            DemoPose(thigh = 90.0, shin = 5.0, thigh2 = -15.0, shin2 = -100.0),
            toEndMs = 2500, props = setOf(Prop.WALL), focus = DemoPart.KNEE),
        "ohp" to Demo(DemoPose(upperArm = 40.0, forearm = 180.0), DemoPose(upperArm = 178.0, forearm = 180.0),
            toEndMs = 1000, backMs = 2000, props = setOf(Prop.DUMBBELLS), focus = DemoPart.ELBOW),
        "band_row" to Demo(DemoPose(upperArm = 90.0, forearm = 90.0), DemoPose(upperArm = -35.0, forearm = 75.0),
            toEndMs = 900, holdEndMs = 800, backMs = 1500, props = setOf(Prop.BAND), focus = DemoPart.SHOULDER),
        "side_plank" to Demo(
            DemoPose(torso = 98.0, thigh = 278.0, shin = 278.0, foot = 0.0, upperArm = 0.0, forearm = 90.0),
            DemoPose(torso = 98.0, thigh = 278.0, shin = 278.0, foot = 0.0, upperArm = 0.0, forearm = 90.0),
            holdStartMs = 2000, toEndMs = 500, holdEndMs = 2000, backMs = 500, focus = DemoPart.HIP),
        "wall_sit" to Demo(DemoPose(torso = 180.0, thigh = 75.0, shin = 0.0), DemoPose(torso = 180.0, thigh = 88.0, shin = 0.0),
            holdStartMs = 1500, toEndMs = 1500, holdEndMs = 1500, backMs = 1500, props = setOf(Prop.WALL), focus = DemoPart.KNEE),
        "bird_dog" to Demo(
            DemoPose(torso = 90.0, thigh = 0.0, shin = 270.0, foot = 270.0, upperArm = 0.0, forearm = 0.0),
            DemoPose(torso = 90.0, thigh = 0.0, shin = 270.0, thigh2 = -88.0, shin2 = 270.0, foot = 270.0, upperArm = 92.0, forearm = 92.0),
            toEndMs = 1500, holdEndMs = 2000, focus = DemoPart.HIP),
        "calf_raise" to Demo(STAND, STAND.copy(foot = 15.0), toEndMs = 1500, holdEndMs = 800, backMs = 1800, props = setOf(Prop.STEP), focus = DemoPart.ANKLE),
        "db_curl" to Demo(STAND, STAND.copy(forearm = 160.0), toEndMs = 900, holdEndMs = 500, backMs = 3000, props = setOf(Prop.DUMBBELLS), focus = DemoPart.ELBOW),
        "hammer_curl" to Demo(STAND, STAND.copy(forearm = 150.0), toEndMs = 900, holdEndMs = 400, backMs = 3000, props = setOf(Prop.DUMBBELLS), focus = DemoPart.ELBOW),
        "overhead_tri_ext" to Demo(DemoPose(upperArm = 172.0, forearm = 180.0), DemoPose(upperArm = 172.0, forearm = 320.0),
            toEndMs = 2500, backMs = 1200, props = setOf(Prop.DUMBBELLS), focus = DemoPart.ELBOW),
        "floor_tri_ext" to Demo(
            DemoPose(torso = 270.0, thigh = 140.0, shin = 10.0, upperArm = 180.0, forearm = 180.0),
            DemoPose(torso = 270.0, thigh = 140.0, shin = 10.0, upperArm = 180.0, forearm = 255.0),
            toEndMs = 2500, backMs = 1200, props = setOf(Prop.DUMBBELLS), focus = DemoPart.ELBOW),
    )

    fun forExercise(id: String): Demo? = all[id]
}
