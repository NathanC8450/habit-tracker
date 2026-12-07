package com.nathancameron.habit.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nathancameron.habit.HabitApp
import com.nathancameron.habit.MainActivity
import com.nathancameron.habit.domain.workout.TodayKind
import com.nathancameron.habit.widget.TonightWidget
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * One evening check a day (19:30 by default, changeable in Settings), because forgetting is one of the main ways a routine dies.
 * - Sunday with next week unplanned → "pick your two evenings".
 * - Otherwise, if nothing's logged yet tonight → main or keeper nudge.
 * - Already trained → stay quiet.
 */
object ReminderScheduler {
    private const val WORK_NAME = "evening-reminder"

    /**
     * Schedule the daily check at [time]. On app start use replace = false (keeps the existing
     * schedule); when the user changes the time use replace = true so the new time takes effect.
     */
    fun schedule(context: Context, time: LocalTime, replace: Boolean) {
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(time)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next)

        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay.toMinutes(), TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            if (replace) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as HabitApp).container
        val service = container.workoutService
        val repo = container.workoutRepository
        val today = service.currentDate()

        val message: Pair<String, String>? = run {
            if (today.dayOfWeek == DayOfWeek.SUNDAY && repo.weekPlan(service.planningWeekStart(today)).isEmpty()) {
                return@run "Plan next week" to "Pick your 2 main evenings, with a day between them. Takes 30 seconds."
            }
            val tonight = service.tonight(today)
            when (tonight.plan.kind) {
                TodayKind.DONE -> null
                TodayKind.MAIN -> "Main session tonight 💪" to tonight.plan.reason
                TodayKind.KEEPER -> "8-minute keeper tonight 🔥" to "Change into your gym clothes; that's the whole first step."
            }
        }

        message?.let { (title, body) -> notify(applicationContext, title, body) }
        TonightWidget.refresh(applicationContext) // keep the widget's "tonight" current too
        return Result.success()
    }

    private fun notify(context: Context, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Workout reminders", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private companion object {
        const val CHANNEL_ID = "workout"
        const val NOTIFICATION_ID = 1001
    }
}
