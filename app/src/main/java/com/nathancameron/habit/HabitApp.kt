package com.nathancameron.habit

import android.app.Application
import com.nathancameron.habit.data.BackupManager
import com.nathancameron.habit.data.GameRepository
import com.nathancameron.habit.data.LocalGameRepository
import com.nathancameron.habit.data.LocalSettingsRepository
import com.nathancameron.habit.data.LocalWorkoutRepository
import com.nathancameron.habit.data.SettingsRepository
import com.nathancameron.habit.data.WorkoutRepository
import com.nathancameron.habit.data.db.AppDatabase
import com.nathancameron.habit.domain.GameService
import com.nathancameron.habit.domain.WorkoutService
import com.nathancameron.habit.ui.game.Celebrations
import com.nathancameron.habit.reminders.HabitReminders
import com.nathancameron.habit.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual DI: small enough that Hilt would be overkill for now. */
class AppContainer(app: Application) {
    /** For fire-and-forget work that must outlive a screen (widget refresh, rescheduling). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val database: AppDatabase = AppDatabase.create(app)
    val workoutRepository: WorkoutRepository = LocalWorkoutRepository(database)
    val settingsRepository: SettingsRepository = LocalSettingsRepository(database)
    val gameRepository: GameRepository = LocalGameRepository(database)
    val gameService = GameService(gameRepository, workoutRepository)
    /** Replays workout levels from the questionnaire's starting levels rather than level 1. */
    val workoutService = WorkoutService(
        workoutRepository,
        baselineLevels = { gameService.startingLevels() },
        profile = { gameService.profile() },
        outsideLoad = { health.outsideLoad() },
    )
    val celebrations = Celebrations(gameService)
    val backup = BackupManager(app, database, workoutRepository, gameRepository)
    val health = com.nathancameron.habit.data.health.HealthData(app)
}

open class HabitApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        startBackground()
    }

    /** Reminders and widget scheduling. Screenshot tests skip this (no WorkManager there). */
    protected open fun startBackground() {
        container.appScope.launch {
            ReminderScheduler.schedule(this@HabitApp, container.settingsRepository.reminderTime(), replace = false)
            HabitReminders.sync(this@HabitApp, container.gameService.habits())
        }
    }
}
