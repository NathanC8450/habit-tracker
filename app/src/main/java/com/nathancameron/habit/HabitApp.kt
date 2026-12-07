package com.nathancameron.habit

import android.app.Application
import com.nathancameron.habit.data.LocalSettingsRepository
import com.nathancameron.habit.data.LocalWorkoutRepository
import com.nathancameron.habit.data.SettingsRepository
import com.nathancameron.habit.data.WorkoutRepository
import com.nathancameron.habit.data.db.AppDatabase
import com.nathancameron.habit.domain.WorkoutService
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
    val workoutService = WorkoutService(workoutRepository)
}

class HabitApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.appScope.launch {
            ReminderScheduler.schedule(this@HabitApp, container.settingsRepository.reminderTime(), replace = false)
        }
    }
}
