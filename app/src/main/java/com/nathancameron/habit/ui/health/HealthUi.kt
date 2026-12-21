package com.nathancameron.habit.ui.health

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.nathancameron.habit.data.health.HealthData
import com.nathancameron.habit.ui.theme.mutedText
import kotlinx.coroutines.launch

/** Asks Health Connect for our permissions; [onResult] gets whether anything was granted. */
@Composable
private fun rememberHealthPermissionRequest(health: HealthData, onResult: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        onResult(granted.isNotEmpty())
    }
    return { launcher.launch(health.permissions) }
}

/** Settings section: connect, see what's shared, manage it in Health Connect. */
@Composable
fun HealthConnectCard(health: HealthData) {
    val context = LocalContext.current
    val status = remember { health.status() }
    var granted by remember { mutableStateOf<Set<String>?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(refresh) { granted = health.granted() }
    val request = rememberHealthPermissionRequest(health) { refresh++ }

    com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.neutral, padding = 0.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Health Connect", fontWeight = FontWeight.Bold)
            Text(
                "Reads your weight, height and steps from Samsung Health, Google Health, Fitbit or your Pixel, " +
                    "and adds finished workouts to them. Everything stays on this phone.",
                style = MaterialTheme.typography.bodySmall,
            )
            when {
                status == HealthData.Status.UNAVAILABLE -> Text("Health Connect isn't available on this phone.", style = MaterialTheme.typography.bodySmall)
                status == HealthData.Status.NEEDS_INSTALL -> Button(onClick = { runCatching { context.startActivity(health.installIntent()) } }) {
                    Text("Get Health Connect")
                }
                granted.isNullOrEmpty() -> Button(onClick = request) { Text("Connect") }
                else -> {
                    Text("Connected: ${describe(health, granted!!)}", style = MaterialTheme.typography.bodySmall, color = mutedText)
                    OutlinedButton(onClick = { runCatching { context.startActivity(health.manageIntent()) } }) { Text("Manage in Health Connect") }
                    if (granted!!.size < health.permissions.size) TextButton(onClick = request) { Text("Allow the rest") }
                }
            }
        }
    }
}

private fun describe(health: HealthData, granted: Set<String>): String {
    val names = listOf("weight", "height", "steps", "workouts", "saving workouts")
    return health.permissions.toList().zip(names).filter { it.first in granted }.joinToString(", ") { it.second }
}

/** "Fill from Health Connect" for the setup questionnaire. Hidden when Health Connect isn't there. */
@Composable
fun HealthImportButton(health: HealthData, onValues: (heightCm: Int?, weightKg: Double?) -> Unit) {
    if (remember { health.status() } != HealthData.Status.READY) return
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    fun pull() = scope.launch {
        val (h, w) = health.latestBody()
        if (h == null && w == null) note = "No height or weight in Health Connect yet."
        else { note = "Filled from Health Connect."; onValues(h, w) }
    }
    val request = rememberHealthPermissionRequest(health) { ok -> if (ok) pull() else note = "Not connected. You can connect later in Settings." }
    Column {
        OutlinedButton(onClick = { scope.launch { if (health.isConnected()) pull() else request() } }) {
            Text("Fill from Health Connect")
        }
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = mutedText) }
    }
}

/** Today's steps, or nothing if Health Connect isn't connected. */
@Composable
fun rememberStepsToday(health: HealthData, key: Any? = Unit): Long? {
    var steps by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(key) { steps = health.stepsToday() }
    return steps
}
