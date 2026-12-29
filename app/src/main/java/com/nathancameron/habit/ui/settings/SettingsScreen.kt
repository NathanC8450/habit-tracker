package com.nathancameron.habit.ui.settings

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import com.nathancameron.habit.ui.theme.TimeField
import com.nathancameron.habit.data.BackupManager
import java.time.LocalDate
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.net.Uri
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nathancameron.habit.data.SettingsRepository
import com.nathancameron.habit.reminders.ReminderScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class SettingsViewModel(private val settings: SettingsRepository) : ViewModel() {
    val reminderTime: StateFlow<LocalTime> =
        settings.observeReminderTime().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.DEFAULT_REMINDER)

    /** Persist, then reschedule the daily worker so the new time takes effect from today. */
    fun setReminderTime(context: Context, time: LocalTime) = viewModelScope.launch {
        settings.setReminderTime(time)
        ReminderScheduler.schedule(context.applicationContext, time, replace = true)
    }
}

@Composable
fun SettingsScreen(
    settings: SettingsRepository,
    backup: BackupManager,
    onBack: () -> Unit,
    health: com.nathancameron.habit.data.health.HealthData? = null,
    game: com.nathancameron.habit.domain.GameService? = null,
) {
    val vm: SettingsViewModel = viewModel(factory = viewModelFactory { initializer { SettingsViewModel(settings) } })
    val time by vm.reminderTime.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    TextButton(onClick = onBack) { Text("Done") }
                }
            }
            item {
                com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.neutral, padding = 0.dp) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Evening reminder", fontWeight = FontWeight.Bold)
                        Text(
                            "One nudge a day if you haven't trained yet. On Sundays it's the week-planning prompt.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                            TimeField(
                                minuteOfDay = time.hour * 60 + time.minute,
                                onChange = { m -> vm.setReminderTime(context, LocalTime.of(m / 60, m % 60)) },
                                sheetTitle = "Evening reminder",
                            )
                            Spacer(Modifier.weight(1f))
                            Text("Tap to change", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            game?.let { g -> item { LimitationsCard(g) } }
            item { RestTimerCard() }
            health?.let { h -> item { com.nathancameron.habit.ui.health.HealthConnectCard(h) } }
            item { BackupCard(backup) }
        }
    }
}

@Composable
private fun BackupCard(backup: BackupManager) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf<Uri?>(null) }
    val today = LocalDate.now()

    fun run(label: String, block: suspend () -> String?) {
        busy = true
        status = label
        scope.launch {
            status = try { block() } catch (e: Exception) { "Something went wrong: ${e.message}" }
            busy = false
        }
    }

    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let { run("Backing up…") { backup.backupTo(it); "✅ Backup saved. Keep it somewhere safe, like Google Drive." } }
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let { run("Exporting…") { backup.exportCsvTo(it); "✅ Exported a zip of CSV files (opens in Sheets or Excel)." } }
    }
    val pickRestore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        confirmRestore = uri
    }

    com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.neutral, padding = 0.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Backup & export", fontWeight = FontWeight.Bold)
            Text(
                "Everything lives on this phone. Save a backup now and then, so a lost or reset phone doesn't take your progress with it.",
                style = MaterialTheme.typography.bodySmall,
            )
            FilledTonalButton(onClick = { saveBackup.launch("habit-backup-$today.db") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text("💾 Save backup")
            }
            FilledTonalButton(onClick = { pickRestore.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text("♻️ Restore from backup")
            }
            FilledTonalButton(onClick = { exportCsv.launch("habit-export-$today.zip") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text("📊 Export to spreadsheets (CSV)")
            }
            status?.let { Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold) }
        }
    }

    confirmRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text("Restore this backup?") },
            text = { Text("This replaces everything in the app with the backup's data, then restarts the app. Anything since that backup will be lost.") },
            confirmButton = {
                Button(onClick = {
                    confirmRestore = null
                    run("Restoring…") { backup.restoreFrom(uri) }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("Cancel") } },
        )
    }
}


/** End-of-rest signals: each one can be switched off. */
@Composable
private fun RestTimerCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = com.nathancameron.habit.rest.RestPrefs
    com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.neutral, padding = 0.dp) {
        Column(Modifier.padding(16.dp)) {
            Text("When a rest ends", fontWeight = FontWeight.Bold)
            Text(
                "The rest timer keeps going with the screen off. Choose how it tells you it's done.",
                style = MaterialTheme.typography.bodySmall,
            )
            RestToggle("Sound", prefs.sound(context)) { prefs.setSound(context, it) }
            RestToggle("Vibration", prefs.vibrate(context)) { prefs.setVibrate(context, it) }
            RestToggle("On-screen notice", prefs.popup(context)) { prefs.setPopup(context, it) }
            RestToggle("Say it out loud", prefs.speak(context)) { prefs.setSpeak(context, it) }
        }
    }
}

@Composable
private fun RestToggle(label: String, initial: Boolean, onChange: (Boolean) -> Unit) {
    var on by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(initial) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Switch) { on = it; onChange(it) },
    ) {
        Text(label, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(checked = on, onCheckedChange = null)
    }
}
