package com.nathancameron.habit.domain.form

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sqrt

/** The body points form checking uses (a subset of what pose detectors report). */
enum class Joint { L_SHOULDER, R_SHOULDER, L_ELBOW, R_ELBOW, L_WRIST, R_WRIST, L_HIP, R_HIP, L_KNEE, R_KNEE, L_ANKLE, R_ANKLE }

/** Image coordinates (y grows downwards) plus how sure the detector is that the point is visible. */
data class Point(val x: Float, val y: Float, val confidence: Float)

data class PoseFrame(val timeMs: Long, val points: Map<Joint, Point>)

/** Measurements form rules read, all in degrees. */
enum class Metric {
    /** Hip–knee–ankle: 180 = straight leg. */
    KNEE,
    /** Shoulder–hip–knee: 180 = standing tall / hips fully extended. */
    HIP,
    /** Shoulder–elbow–wrist: 180 = straight arm. */
    ELBOW,
    /** Shoulder–hip line from vertical: 0 = upright. */
    TORSO_LEAN,
    /** Shoulder–hip–ankle: 180 = plank-straight body. */
    BODY_LINE,
    /** Hip–shoulder–elbow: 0 = upper arm hanging by your side. */
    UPPER_ARM,
}

data class FormSample(val timeMs: Long, val metrics: Map<Metric, Double>) {
    operator fun get(m: Metric): Double? = metrics[m]
}

object Geometry {
    const val MIN_CONFIDENCE = 0.5f

    /** Angle at [b] between b→a and b→c, 0–180°. */
    fun angle(a: Point, b: Point, c: Point): Double {
        val v1x = (a.x - b.x).toDouble(); val v1y = (a.y - b.y).toDouble()
        val v2x = (c.x - b.x).toDouble(); val v2y = (c.y - b.y).toDouble()
        val n = sqrt(v1x * v1x + v1y * v1y) * sqrt(v2x * v2x + v2y * v2y)
        if (n == 0.0) return 0.0
        return Math.toDegrees(acos(((v1x * v2x + v1y * v2y) / n).coerceIn(-1.0, 1.0)))
    }

    /** How far the line from [bottom] up to [top] leans away from vertical, 0–180°. */
    fun leanFromVertical(top: Point, bottom: Point): Double =
        abs(Math.toDegrees(atan2((top.x - bottom.x).toDouble(), (bottom.y - top.y).toDouble())))

    private val LEFT = listOf(Joint.L_SHOULDER, Joint.L_ELBOW, Joint.L_WRIST, Joint.L_HIP, Joint.L_KNEE, Joint.L_ANKLE)
    private val RIGHT = listOf(Joint.R_SHOULDER, Joint.R_ELBOW, Joint.R_WRIST, Joint.R_HIP, Joint.R_KNEE, Joint.R_ANKLE)

    /**
     * Turns one detected pose into measurements, using whichever side of the body faces the camera
     * (the phone is side-on, so the far side is guessed and low-confidence). Measurements whose joints
     * aren't clearly visible are left out rather than guessed.
     */
    fun measure(frame: PoseFrame): FormSample {
        fun side(joints: List<Joint>) = joints.map { frame.points[it]?.confidence ?: 0f }.average()
        val j = if (side(LEFT) >= side(RIGHT)) LEFT else RIGHT
        fun p(i: Int): Point? = frame.points[j[i]]?.takeIf { it.confidence >= MIN_CONFIDENCE }
        val shoulder = p(0); val elbow = p(1); val wrist = p(2); val hip = p(3); val knee = p(4); val ankle = p(5)
        val m = mutableMapOf<Metric, Double>()
        if (hip != null && knee != null && ankle != null) m[Metric.KNEE] = angle(hip, knee, ankle)
        if (shoulder != null && hip != null && knee != null) m[Metric.HIP] = angle(shoulder, hip, knee)
        if (shoulder != null && elbow != null && wrist != null) m[Metric.ELBOW] = angle(shoulder, elbow, wrist)
        if (shoulder != null && hip != null) m[Metric.TORSO_LEAN] = leanFromVertical(shoulder, hip)
        if (shoulder != null && hip != null && ankle != null) m[Metric.BODY_LINE] = angle(shoulder, hip, ankle)
        if (hip != null && shoulder != null && elbow != null) m[Metric.UPPER_ARM] = angle(hip, shoulder, elbow)
        return FormSample(frame.timeMs, m)
    }
}
