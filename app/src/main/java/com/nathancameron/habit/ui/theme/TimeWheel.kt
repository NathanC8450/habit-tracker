package com.nathancameron.habit.ui.theme

import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathancameron.habit.domain.TimeOfDay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

private val ROW_HEIGHT = 52.dp
private const val VISIBLE_ROWS = 5
private const val LOOPS = 400 // "infinite" wheel: the list repeats; we start in the middle

/**
 * A scroll wheel of [values]. Flings snap to the centre row, which grows and darkens; neighbours
 * shrink and fade. Wraps around (59 → 00). Screen readers get a label, the current value and
 * increase/decrease actions instead of having to scroll.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WheelPicker(
    values: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    wrap: Boolean = true,
) {
    val count = values.size
    val total = if (wrap) count * LOOPS else count
    val base = if (wrap) (LOOPS / 2) * count else 0
    // The list is padded by two rows top and bottom (non-wrapping case), so index i centres at i.
    val pad = if (wrap) 0 else VISIBLE_ROWS / 2
    val state = rememberLazyListState(initialFirstVisibleItemIndex = base + selectedIndex - (VISIBLE_ROWS / 2) + pad)
    val fling = rememberSnapFlingBehavior(lazyListState = state, snapPosition = SnapPosition.Center)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val rowPx = with(LocalDensity.current) { ROW_HEIGHT.toPx() }

    /** Item whose centre is nearest the viewport centre. */
    val centred by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - mid) }?.index ?: (base + selectedIndex + pad)
        }
    }
    fun valueIndex(listIndex: Int) = Math.floorMod(listIndex - pad, count)

    // The effect outlives recompositions, so read the latest callback (it closes over the other wheels' values).
    val latestOnSelected by rememberUpdatedState(onSelected)
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(state) {
        var first = true
        snapshotFlow { valueIndex(centred) }.distinctUntilChanged().collect {
            if (!first) view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) // same tick as the system time picker
            first = false
            latestOnSelected(it)
        }
    }

    fun step(by: Int) {
        scope.launch { state.animateScrollToItem((centred + by - VISIBLE_ROWS / 2).coerceAtLeast(0)) }
    }

    Box(
        modifier
            .height(ROW_HEIGHT * VISIBLE_ROWS)
            .semantics {
                contentDescription = accessibilityLabel
                stateDescription = values[valueIndex(centred)]
                customActions = listOf(
                    CustomAccessibilityAction("Increase") { step(1); true },
                    CustomAccessibilityAction("Decrease") { step(-1); true },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        // The selection band sits behind the centre row.
        Box(
            Modifier
                .fillMaxWidth()
                .height(ROW_HEIGHT)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
        )
        LazyColumn(state = state, flingBehavior = fling, horizontalAlignment = Alignment.CenterHorizontally) {
            items(total + pad * 2) { i ->
                val real = i - pad
                val inRange = wrap || real in 0 until count
                // Distance from centre in rows (fractional while scrolling) drives size and fade.
                val distance by remember {
                    derivedStateOf {
                        val info = state.layoutInfo
                        val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                        val item = info.visibleItemsInfo.firstOrNull { it.index == i }
                        if (item == null) 2f else abs(item.offset + item.size / 2f - mid) / rowPx
                    }
                }
                Box(
                    Modifier
                        .height(ROW_HEIGHT)
                        .fillMaxWidth()
                        .clickable(enabled = inRange) { scope.launch { state.animateScrollToItem((i - VISIBLE_ROWS / 2).coerceAtLeast(0)) } },
                    contentAlignment = Alignment.Center,
                ) {
                    if (inRange) {
                        val t = distance.coerceIn(0f, 2.2f)
                        Text(
                            values[Math.floorMod(real, count)],
                            modifier = Modifier.graphicsLayer {
                                val scale = 1f - 0.18f * t
                                scaleX = scale
                                scaleY = scale
                                alpha = (1f - 0.38f * t).coerceAtLeast(0.15f)
                            },
                            style = TextStyle(
                                fontSize = 30.sp,
                                fontWeight = if (t < 0.5f) FontWeight.Black else FontWeight.SemiBold,
                                fontFeatureSettings = "tnum", // tabular digits: no jiggle while scrolling
                                textAlign = TextAlign.Center,
                                color = if (t < 0.5f) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Bottom sheet with hour and minute wheels (plus am/pm when the phone uses a 12-hour clock).
 * The confirm button names the exact time it will set.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeWheelSheet(
    title: String,
    initialMinuteOfDay: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val use24h = DateFormat.is24HourFormat(LocalContext.current)
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var value by remember { mutableIntStateOf(TimeOfDay.of(0, initialMinuteOfDay)) }
    val (h12, _, pm) = TimeOfDay.to12h(value)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (use24h) {
                    WheelPicker(
                        values = (0..23).map { "%02d".format(it) },
                        selectedIndex = TimeOfDay.hour(value),
                        onSelected = { h -> value = TimeOfDay.of(h, TimeOfDay.minute(value)) },
                        accessibilityLabel = "Hour",
                        modifier = Modifier.width(88.dp),
                    )
                } else {
                    WheelPicker(
                        values = (1..12).map { it.toString() },
                        selectedIndex = h12 - 1,
                        onSelected = { i -> value = TimeOfDay.from12h(i + 1, TimeOfDay.minute(value), TimeOfDay.to12h(value).third) },
                        accessibilityLabel = "Hour",
                        modifier = Modifier.width(80.dp),
                    )
                }
                Text(":", fontSize = 30.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 6.dp))
                WheelPicker(
                    values = (0..59).map { "%02d".format(it) },
                    selectedIndex = TimeOfDay.minute(value),
                    onSelected = { m -> value = TimeOfDay.of(TimeOfDay.hour(value), m) },
                    accessibilityLabel = "Minutes",
                    modifier = Modifier.width(88.dp),
                )
                if (!use24h) {
                    Spacer(Modifier.width(10.dp))
                    WheelPicker(
                        values = listOf("am", "pm"),
                        selectedIndex = if (pm) 1 else 0,
                        onSelected = { i -> value = TimeOfDay.to12h(value).let { (h, m, _) -> TimeOfDay.from12h(h, m, i == 1) } },
                        accessibilityLabel = "Morning or afternoon",
                        modifier = Modifier.width(80.dp),
                        wrap = false,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(onClick = { onConfirm(value) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Set ${TimeOfDay.format(value, use24h)}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** A time shown big and tappable; tapping opens the wheels. */
@Composable
fun TimeField(
    minuteOfDay: Int,
    onChange: (Int) -> Unit,
    sheetTitle: String,
    modifier: Modifier = Modifier,
    large: Boolean = true,
) {
    val use24h = DateFormat.is24HourFormat(LocalContext.current)
    var open by remember { mutableStateOf(false) }
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClickLabel = "Change time") { open = true }
            .padding(horizontal = 18.dp, vertical = if (large) 10.dp else 6.dp),
    ) {
        Text(
            TimeOfDay.format(minuteOfDay, use24h),
            style = TextStyle(
                fontSize = if (large) 34.sp else 20.sp,
                fontWeight = FontWeight.Black,
                fontFeatureSettings = "tnum",
                color = MaterialTheme.colorScheme.onSurface,
            ),
        )
    }
    if (open) {
        TimeWheelSheet(
            title = sheetTitle,
            initialMinuteOfDay = minuteOfDay,
            onDismiss = { open = false },
            onConfirm = { onChange(it); open = false },
        )
    }
}
