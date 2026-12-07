package com.nathancameron.habit.ui.settings

import android.app.TimePickerDialog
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
fun SettingsScreen(settings: SettingsRepository, onBack: () -> Unit) {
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
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Evening reminder", fontWeight = FontWeight.Bold)
                        Text(
                            "One nudge a day if you haven't trained yet. On Sundays it's the week-planning prompt.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                            Text(time.format(DateTimeFormatter.ofPattern("HH:mm")), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                            FilledTonalButton(onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, h, m -> vm.setReminderTime(context, LocalTime.of(h, m)) },
                                    time.hour, time.minute,
                                    DateFormat.is24HourFormat(context),
                                ).show()
                            }) { Text("Change") }
                        }
                    }
                }
            }
        }
    }
}
