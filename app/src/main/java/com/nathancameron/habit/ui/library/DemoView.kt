package com.nathancameron.habit.ui.library

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nathancameron.habit.domain.workout.Body
import com.nathancameron.habit.domain.workout.Demo
import com.nathancameron.habit.domain.workout.DemoPart
import com.nathancameron.habit.domain.workout.Prop
import com.nathancameron.habit.ui.theme.Coral

private val FRONT = listOf(
    DemoPart.HIP to DemoPart.KNEE, DemoPart.KNEE to DemoPart.ANKLE, DemoPart.ANKLE to DemoPart.TOE,
    DemoPart.HIP to DemoPart.SHOULDER, DemoPart.SHOULDER to DemoPart.ELBOW, DemoPart.ELBOW to DemoPart.WRIST,
)
private val BACK = listOf(DemoPart.HIP to DemoPart.KNEE2, DemoPart.KNEE2 to DemoPart.ANKLE2, DemoPart.ANKLE2 to DemoPart.TOE2)

/**
 * The exercise, moving at its real tempo. Tap to pause. If the phone has animations turned off
 * (an accessibility setting), it shows the end position still instead of looping.
 */
@Composable
fun DemoView(demo: Demo, description: String, height: Dp = 180.dp) {
    val context = LocalContext.current
    val reducedMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    var paused by remember { mutableStateOf(reducedMotion) }
    var time by remember { mutableLongStateOf(if (reducedMotion) (demo.holdStartMs + demo.toEndMs + 1).toLong() else 0L) }
    LaunchedEffect(paused) {
        if (paused) return@LaunchedEffect
        val startAt = withFrameMillis { it } - time
        while (true) withFrameMillis { time = it - startAt }
    }

    // Fit the whole movement (not just this frame), so the figure doesn't zoom as it moves.
    val bounds = remember(demo) {
        val all = (0..demo.cycleMs step 100).flatMap { Body.positions(demo.poseAt(it.toLong())).values }
        val minX = all.minOf { it.first } - Body.HEAD_R; val maxX = all.maxOf { it.first } + Body.HEAD_R
        val minY = all.minOf { it.second } - Body.HEAD_R
        floatArrayOf(minX.toFloat(), maxX.toFloat(), minY.toFloat())
    }
    val figure = MaterialTheme.colorScheme.onPrimaryContainer
    val back = figure.copy(alpha = 0.4f)
    val bg = MaterialTheme.colorScheme.primaryContainer
    val floor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.3f)
    val prop = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)

    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .clickable(onClickLabel = if (paused) "Play demo" else "Pause demo") { paused = !paused }
            .semantics { contentDescription = description },
    ) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val (minX, maxX, minY) = Triple(bounds[0], bounds[1], bounds[2])
            val pad = 18.dp.toPx()
            val floorY = size.height - pad
            val scale = minOf((size.width - pad * 2) / (maxX - minX), (floorY - pad) / -minY)
            val ox = (size.width - (maxX - minX) * scale) / 2 - minX * scale
            fun at(p: Pair<Double, Double>) = Offset(ox + p.first.toFloat() * scale, floorY + p.second.toFloat() * scale)
            val pts = Body.positions(demo.poseAt(time)).mapValues { at(it.value) }
            val limb = Body.THIGH.toFloat() * scale * 0.16f

            drawLine(floor, Offset(pad / 2, floorY), Offset(size.width - pad / 2, floorY), strokeWidth = 3f)
            if (Prop.WALL in demo.props) {
                // Right behind the back, so the back visibly rests on it.
                val end = Body.positions(demo.end)
                val x = minOf(at(end.getValue(DemoPart.HIP)).x, at(end.getValue(DemoPart.SHOULDER)).x) - limb * 1.1f
                drawLine(prop, Offset(x, pad), Offset(x, floorY), strokeWidth = limb * 0.6f)
            }
            if (Prop.CHAIR in demo.props) {
                // Seat just under where the hips end up, so the squat visibly touches it.
                val endHip = at(Body.positions(demo.end).getValue(DemoPart.HIP))
                val seatTop = endHip.y + limb * 0.6f
                drawRoundRect(prop, Offset(endHip.x - limb * 3f, seatTop), Size(limb * 4.5f, floorY - seatTop), CornerRadius(limb / 2))
            }
            if (Prop.STEP in demo.props) {
                val toe = pts.getValue(DemoPart.TOE)
                drawRect(prop, Offset(toe.x - limb * 5, floorY), Size(limb * 7, pad / 2))
            }
            if (Prop.BAND in demo.props) {
                val anchor = Offset(size.width - pad, pts.getValue(DemoPart.SHOULDER).y)
                drawLine(Coral.copy(alpha = 0.7f), pts.getValue(DemoPart.WRIST), anchor, strokeWidth = limb * 0.35f)
            }
            BACK.forEach { (a, b) -> drawLine(back, pts.getValue(a), pts.getValue(b), strokeWidth = limb, cap = StrokeCap.Round) }
            FRONT.forEach { (a, b) -> drawLine(figure, pts.getValue(a), pts.getValue(b), strokeWidth = limb, cap = StrokeCap.Round) }
            drawCircle(figure, radius = Body.HEAD_R.toFloat() * scale, center = pts.getValue(DemoPart.HEAD), style = Stroke(width = limb * 0.8f))
            if (Prop.DUMBBELLS in demo.props) {
                val w = pts.getValue(DemoPart.WRIST)
                drawRoundRect(figure, Offset(w.x - limb * 1.3f, w.y - limb * 0.7f), Size(limb * 2.6f, limb * 1.4f), CornerRadius(limb / 3))
            }
            // The working joint, so you know where to feel it.
            drawCircle(Coral, radius = limb * 0.85f, center = pts.getValue(demo.focus))
        }
    }
}
