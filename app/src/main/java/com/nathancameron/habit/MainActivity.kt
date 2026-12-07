package com.nathancameron.habit

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.nathancameron.habit.ui.history.HistoryScreen
import com.nathancameron.habit.ui.home.HomeScreen
import com.nathancameron.habit.ui.session.SessionScreen
import com.nathancameron.habit.ui.settings.SettingsScreen
import com.nathancameron.habit.ui.theme.HabitTheme

private const val HOME = "home"
private const val HISTORY = "history"
private const val SETTINGS = "settings"
private const val SESSION_PREFIX = "session:"

class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* reminders just stay quiet if denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val container = (application as HabitApp).container

        setContent {
            HabitTheme {
                // A handful of screens, so a saveable route string is all the navigation this needs.
                var route by rememberSaveable { mutableStateOf(HOME) }
                var sessionCount by rememberSaveable { mutableIntStateOf(0) }
                val goHome = { route = HOME }

                if (route != HOME) BackHandler(onBack = goHome)

                when {
                    route.startsWith(SESSION_PREFIX) -> SessionScreen(
                        templateId = route.removePrefix(SESSION_PREFIX),
                        instanceKey = sessionCount,
                        service = container.workoutService,
                        onClose = goHome,
                    )
                    route == HISTORY -> HistoryScreen(
                        repo = container.workoutRepository,
                        service = container.workoutService,
                        onLogSession = {
                            sessionCount++
                            route = SESSION_PREFIX + it
                        },
                        onBack = goHome,
                    )
                    route == SETTINGS -> SettingsScreen(container.settingsRepository, onBack = goHome)
                    else -> HomeScreen(
                        repo = container.workoutRepository,
                        service = container.workoutService,
                        onStart = {
                            sessionCount++
                            route = SESSION_PREFIX + it
                        },
                        onHistory = { route = HISTORY },
                        onSettings = { route = SETTINGS },
                    )
                }
            }
        }
    }
}
