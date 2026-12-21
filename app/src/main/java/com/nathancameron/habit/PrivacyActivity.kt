package com.nathancameron.habit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nathancameron.habit.ui.theme.HabitTheme

/** Shown by Health Connect when someone asks why this app wants their health data. */
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HabitTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("How Habit uses your health data", style = MaterialTheme.typography.headlineMedium)
                        Text("Weight and height fill in your profile, so you don't type them twice.")
                        Text("Steps show on the Today screen next to your dog walk.")
                        Text("Finished workouts are saved as strength-training sessions, so Samsung Health, Google Health and Fitbit count them.")
                        Text("Everything stays on this phone. Habit has no server and never uploads or shares your data.")
                        Button(onClick = { finish() }) { Text("Close") }
                    }
                }
            }
        }
    }
}
