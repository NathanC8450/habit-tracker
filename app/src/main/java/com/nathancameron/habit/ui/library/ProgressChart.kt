package com.nathancameron.habit.ui.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nathancameron.habit.domain.workout.Measure
import com.nathancameron.habit.domain.workout.ProgressPoint
import com.nathancameron.habit.ui.session.formatKg
import com.nathancameron.habit.ui.theme.Accent
import com.nathancameron.habit.ui.theme.Block
import com.nathancameron.habit.ui.theme.Blocks
import com.nathancameron.habit.ui.theme.mutedText
import java.time.format.DateTimeFormatter

private val SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM")

/**
 * Best set per day as a line, with records as larger dots; a second line for weight when the
 * exercise has one. Screen readers get a one-sentence summary instead of the drawing.
 */
@Composable
fun ProgressChart(points: List<ProgressPoint>, measure: Measure) {
    val unit = if (measure == Measure.SECONDS) " s" else " reps"
    Block(Blocks.neutral, padding = 0.dp) {
        Column(Modifier.padding(16.dp)) {
            Text("Your progress", fontWeight = FontWeight.Bold)
            if (points.size < 2) {
                Text(
                    if (points.isEmpty()) "Log this exercise and your best sets will show here." else "One day logged. Log it again to see a trend.",
                    style = MaterialTheme.typography.bodySmall, color = mutedText,
                )
                return@Column
            }
            val records = points.count { it.record }
            val last = points.last()
            val weights = points.mapNotNull { it.topWeightKg }
            val summary = buildString {
                append("${points.size} days logged since ${points.first().date.format(SHORT)}. ")
                append("Best set went from ${points.first().best}$unit to ${last.best}$unit. ")
                if (weights.size >= 2) append("Weight from ${formatKg(weights.first())} to ${formatKg(weights.last())} kg. ")
                append(if (records == 1) "1 personal record." else "$records personal records.")
            }
            val ink = LocalContentColor.current
            val reps = Accent.violet
            val kg = Accent.coral
            val gold = Accent.sun
            Canvas(
                Modifier.fillMaxWidth().height(140.dp).padding(vertical = 8.dp).semantics { contentDescription = summary },
            ) {
                fun line(values: List<Float?>, color: Color, dots: Boolean) {
                    val present = values.filterNotNull()
                    if (present.isEmpty()) return
                    val lo = present.min()
                    val hi = present.max().let { if (it == lo) lo + 1f else it }
                    val step = size.width / (values.size - 1).coerceAtLeast(1)
                    val path = Path()
                    var started = false
                    values.forEachIndexed { i, v ->
                        v ?: return@forEachIndexed
                        val o = Offset(i * step, size.height - (v - lo) / (hi - lo) * size.height)
                        if (!started) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                        started = true
                        if (dots) {
                            val rec = points[i].record
                            drawCircle(if (rec) gold else color, radius = if (rec) 7.dp.toPx() else 3.dp.toPx(), center = o)
                        }
                    }
                    drawPath(path, color, style = Stroke(width = 2.5.dp.toPx()))
                }
                drawLine(ink.copy(alpha = 0.2f), Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
                line(points.map { it.best.toFloat() }, reps, dots = true)
                if (weights.size >= 2) line(points.map { it.topWeightKg?.toFloat() }, kg, dots = false)
            }
            Text(
                "Best set, last ${last.best}$unit" + if (weights.size >= 2) ". Weight, last ${formatKg(weights.last())} kg" else "",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Purple line: best set. " + (if (weights.size >= 2) "Red line: heaviest weight. " else "") + "Large gold dots: personal records ($records).",
                style = MaterialTheme.typography.bodySmall, color = mutedText,
            )
        }
    }
}
