package com.nathancameron.habit

import com.nathancameron.habit.ui.library.ExerciseLibraryScreen
import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import com.nathancameron.habit.ui.health.HealthImportButton
import com.nathancameron.habit.ui.theme.AppIcons
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nathancameron.habit.domain.game.Profile
import com.nathancameron.habit.reminders.HabitReminders
import com.nathancameron.habit.ui.game.CelebrationHost
import com.nathancameron.habit.ui.game.GameViewModel
import com.nathancameron.habit.ui.game.MeScreen
import com.nathancameron.habit.ui.game.PlayScreen
import com.nathancameron.habit.ui.game.ProgressScreen
import com.nathancameron.habit.ui.game.ShopScreen
import com.nathancameron.habit.ui.game.TodayScreen
import com.nathancameron.habit.ui.history.HistoryScreen
import com.nathancameron.habit.ui.onboarding.OnboardingScreen
import com.nathancameron.habit.ui.session.SessionScreen
import com.nathancameron.habit.ui.settings.SettingsScreen
import com.nathancameron.habit.ui.theme.HabitTheme

private enum class Tab(val icon: ImageVector, val label: String) {
    TODAY(Icons.Filled.Home, "Today"),
    PLAY(Icons.Filled.Star, "Play"),
    PROGRESS(AppIcons.Progress, "Progress"),
    SHOP(Icons.Filled.ShoppingCart, "Shop"),
    ME(Icons.Filled.Person, "Me"),
}

private const val TABS = "tabs"
private const val HISTORY = "history"
private const val SETTINGS = "settings"
private const val SETUP = "setup"
private const val SESSION_PREFIX = "session:"
private const val LIBRARY = "library"
private const val LIBRARY_PREFIX = "library:"

class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* reminders just stay quiet if denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val c = (application as HabitApp).container

        setContent {
            HabitTheme {
                val gameVm: GameViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            GameViewModel(
                                onHabitsChanged = { HabitReminders.sync(applicationContext, c.gameService.habits()) },
                                gameRepo = c.gameRepository, workoutRepo = c.workoutRepository,
                                game = c.gameService, celebrations = c.celebrations,
                            )
                        }
                    },
                )
                var route by rememberSaveable { mutableStateOf<String?>(null) } // null = still checking setup
                var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
                var sessionCount by rememberSaveable { mutableIntStateOf(0) }
                var profile by remember { mutableStateOf<Profile?>(null) }
                val snackbar = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    profile = c.gameService.profile()
                    if (route == null) route = if (c.gameService.needsOnboarding()) SETUP else TABS
                }
                // Coming back to the tabs (e.g. after finishing a workout) is when achievements and level-ups land.
                LaunchedEffect(route) {
                    if (route == TABS) c.celebrations.check()
                }

                val goTabs = { route = TABS }
                val startSession = { templateId: String ->
                    sessionCount++
                    route = SESSION_PREFIX + templateId
                }
                val current = route
                if (current != null && current != TABS && current != SETUP) BackHandler(onBack = goTabs)

                // Paint the theme's background behind every route (setup has no Scaffold of its own).
                androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
                when {
                    current == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    current == SETUP -> OnboardingScreen(
                        initial = profile,
                        game = c.gameService,
                        workout = c.workoutService,
                        settings = c.settingsRepository,
                        onDone = {
                            route = TABS
                            tab = Tab.TODAY
                        },
                        healthImport = { onValues -> HealthImportButton(c.health, onValues) },
                    )
                    // "session:<template>" or "session:extra:<exercise>" (log one exercise from the library).
                    current.startsWith(SESSION_PREFIX) -> SessionScreen(
                        templateId = current.removePrefix(SESSION_PREFIX).substringBefore(':'),
                        instanceKey = sessionCount,
                        service = c.workoutService,
                        onClose = goTabs,
                        health = c.health,
                        initialExerciseId = current.removePrefix(SESSION_PREFIX).substringAfter(':', "").ifEmpty { null },
                    )
                    current == HISTORY -> HistoryScreen(
                        repo = c.workoutRepository,
                        service = c.workoutService,
                        onLogSession = startSession,
                        onBack = goTabs,
                    )
                    current == LIBRARY || current.startsWith(LIBRARY_PREFIX) -> ExerciseLibraryScreen(
                        repo = c.workoutRepository,
                        service = c.workoutService,
                        initialExerciseId = current.removePrefix(LIBRARY_PREFIX).takeIf { current.startsWith(LIBRARY_PREFIX) },
                        onBack = goTabs,
                        onLog = { id -> startSession("extra:$id") },
                    )
                    current == SETTINGS -> SettingsScreen(c.settingsRepository, c.backup, onBack = goTabs, health = c.health, game = c.gameService)
                    else -> Scaffold(
                        snackbarHost = { SnackbarHost(snackbar) },
                        bottomBar = {
                            NavigationBar {
                                Tab.values().forEach { t ->
                                    NavigationBarItem(
                                        selected = tab == t,
                                        onClick = { tab = t },
                                        icon = { Icon(t.icon, contentDescription = null) },
                                        label = { Text(t.label) },
                                    )
                                }
                            }
                        },
                    ) { padding ->
                        Box(Modifier.fillMaxSize().padding(padding)) {
                            when (tab) {
                                Tab.TODAY -> TodayScreen(gameVm, c.workoutRepository, c.workoutService, onStart = startSession, onHistory = { route = HISTORY }, onLibrary = { route = LIBRARY }, health = c.health)
                                Tab.PLAY -> PlayScreen(gameVm)
                                Tab.PROGRESS -> ProgressScreen(gameVm, onOpenExercise = { id -> route = LIBRARY_PREFIX + id })
                                Tab.SHOP -> ShopScreen(gameVm)
                                Tab.ME -> MeScreen(
                                    gameVm = gameVm,
                                    profileName = profile?.name,
                                    onHistory = { route = HISTORY },
                                    onSettings = { route = SETTINGS },
                                    onLibrary = { route = LIBRARY },
                                    onRedoSetup = { route = SETUP },
                                )
                            }
                        }
                    }
                }

                }
                // Over everything: level-ups, achievements and chests as dialogs; small wins as snackbars.
                CelebrationHost(c.celebrations) { text -> snackbar.showSnackbar(text) }
                LaunchedEffect(route) { if (route == TABS) profile = c.gameService.profile() }
            }
        }
    }
}
