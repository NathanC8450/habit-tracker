package com.nathancameron.habit.ui.theme

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathancameron.habit.domain.input.RulerScale
import com.nathancameron.habit.domain.input.Rulers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private val TICK_GAP = 12.dp

/**
 * Gravl-style ruler slider: drag the ruler for a quick, rough value (it snaps to whole ticks and
 * ticks lightly under your thumb), use − / + for one step, or tap the big number to type an exact
 * value. [unitStep] is how many ticks make one typed unit (2 for half-kilos, 12 for inches in a
 * foot, 14 for pounds in a stone, else 1); [twoPart] shows two boxes when typing (ft + in, st + lb).
 */
@Composable
fun RulerPicker(
    label: String,
    scale: RulerScale,
    tick: Int,
    onTick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    unitStep: Int = 1,
    twoPart: Boolean = false,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val latestOnTick by rememberUpdatedState(onTick)
    val latestTick by rememberUpdatedState(tick)
    var pos by remember(scale) { mutableFloatStateOf(scale.clamp(tick).toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    var settle by remember { mutableStateOf<Job?>(null) }
    var typing by remember { mutableStateOf(false) }
    val tickPx = with(LocalDensity.current) { TICK_GAP.toPx() }

    // Outside changes (unit switch, Health Connect import) move the ruler too.
    LaunchedEffect(tick, scale) {
        if (!dragging && pos.roundToInt() != scale.clamp(tick)) pos = scale.clamp(tick).toFloat()
    }
    // Report each whole tick once, with a light tick like the system time picker.
    LaunchedEffect(scale) {
        snapshotFlow { pos.roundToInt() }.distinctUntilChanged().collect { t ->
            if (t != latestTick) {
                latestOnTick(t)
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }

    fun settleTo(target: Int) {
        settle?.cancel()
        settle = scope.launch {
            animate(pos, scale.clamp(target).toFloat(), animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { v, _ -> pos = v }
        }
    }

    val shown = pos.roundToInt()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = mutedText)
        // The readout doubles as the "type an exact value" button.
        Row(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = "Type an exact $label") { typing = true }
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            scale.parts(shown).forEach { (n, u) ->
                Text(n, style = MaterialTheme.typography.displayMedium)
                Text(" $u  ", style = MaterialTheme.typography.titleMedium, color = mutedText, modifier = Modifier.padding(bottom = 4.dp))
            }
            Icon(Icons.Filled.Edit, contentDescription = null, tint = mutedText, modifier = Modifier.padding(bottom = 8.dp).size(18.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { settleTo(shown - 1) }) { Text("−", style = MaterialTheme.typography.titleLarge) }
            RulerTrack(
                scale = scale,
                pos = pos,
                tickPx = tickPx,
                modifier = Modifier
                    .weight(1f)
                    .height(72.dp)
                    .semantics {
                        contentDescription = label
                        stateDescription = scale.format(shown)
                        progressBarRangeInfo = ProgressBarRangeInfo(shown.toFloat(), scale.min.toFloat()..scale.max.toFloat())
                        setProgress { v -> settleTo(v.roundToInt()); true }
                    }
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta ->
                            pos = (pos - delta / tickPx).coerceIn(scale.min.toFloat(), scale.max.toFloat())
                        },
                        onDragStarted = { settle?.cancel(); dragging = true },
                        onDragStopped = { velocity ->
                            dragging = false
                            // A flick carries on a little, then snaps to the nearest tick.
                            val coast = (-velocity / tickPx) * 0.12f
                            settleTo((pos + coast).roundToInt())
                        },
                    ),
            )
            FilledTonalIconButton(onClick = { settleTo(shown + 1) }) { Text("+", style = MaterialTheme.typography.titleLarge) }
        }
    }

    if (typing) {
        FineTuneDialog(label, scale, shown, unitStep, twoPart, onDismiss = { typing = false }) { t ->
            typing = false
            settle?.cancel()
            pos = t.toFloat()
        }
    }
}

@Composable
private fun RulerTrack(scale: RulerScale, pos: Float, tickPx: Float, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val ink = androidx.compose.material3.LocalContentColor.current
    val minor = mutedText
    val accent = MaterialTheme.colorScheme.primary
    val labelStyle = TextStyle(fontSize = 12.sp, color = minor)
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val cx = size.width / 2f
            val half = size.width / 2f / tickPx
            val first = ceil(pos - half).toInt().coerceAtLeast(scale.min)
            val last = floor(pos + half).toInt().coerceAtMost(scale.max)
            for (i in first..last) {
                val x = cx + (i - pos) * tickPx
                val major = i % scale.majorEvery == 0
                val h = if (major) size.height * 0.42f else size.height * 0.24f
                val fade = 1f - (abs(x - cx) / cx).coerceIn(0f, 1f) * 0.6f
                drawLine(
                    color = (if (major) ink else minor).copy(alpha = fade),
                    start = Offset(x, 0f), end = Offset(x, h),
                    strokeWidth = if (major) 2.dp.toPx() else 1.dp.toPx(), cap = StrokeCap.Round,
                )
                if (i % scale.labelEvery == 0) {
                    val text = measurer.measure(scale.tickLabel(i), labelStyle)
                    drawText(text, topLeft = Offset(x - text.size.width / 2f, size.height * 0.5f), alpha = fade)
                }
            }
            // The reading line.
            drawLine(accent, Offset(cx, 0f), Offset(cx, size.height * 0.62f), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun FineTuneDialog(
    label: String,
    scale: RulerScale,
    current: Int,
    unitStep: Int,
    twoPart: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val parts = scale.parts(current)
    var first by remember { mutableStateOf(parts[0].first) }
    var second by remember { mutableStateOf(parts.getOrNull(1)?.first ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    val decimal = unitStep == 2
    fun submit() {
        val t = Rulers.parse(scale, unitStep, first, if (twoPart) second else null)
        if (t == null) error = "Enter a value between ${scale.format(scale.min)} and ${scale.format(scale.max)}"
        else onConfirm(t)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(
                    value = first,
                    onValueChange = { first = it.take(6); error = null },
                    label = { Text(parts[0].second) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
                        imeAction = if (twoPart) ImeAction.Next else ImeAction.Done,
                    ),
                    onImeAction = if (twoPart) null else ::submit,
                    error = if (twoPart) null else error,
                    modifier = Modifier.weight(1f),
                )
                if (twoPart) {
                    AppTextField(
                        value = second,
                        onValueChange = { second = it.take(2); error = null },
                        label = { Text(parts.getOrNull(1)?.second ?: "") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        onImeAction = ::submit,
                        error = error,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = { Button(onClick = ::submit) { Text("Set $label".lowercase().replaceFirstChar { it.uppercase() }) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
