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
import androidx.work.workDataOf
import com.nathancameron.habit.HabitApp
import com.nathancameron.habit.MainActivity
import com.nathancameron.habit.domain.game.Habit
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** One daily worker per habit that has a reminder time. */
object HabitReminders {
    private const val TAG = "habit-reminder"
    private fun workName(habitId: String) = "habit-reminder-$habitId"

    /** Cancel everything, then schedule one worker per habit with a reminder. Cheap: a handful of habits. */
    fun sync(context: Context, habits: List<Habit>) {
        val wm = WorkManager.getInstance(context)
        wm.cancelAllWorkByTag(TAG)
        habits.forEach { h ->
            val minute = h.reminderMinute ?: return@forEach
            val now = LocalDateTime.now()
            var next = now.toLocalDate().atTime(LocalTime.of(minute / 60, minute % 60))
            if (!next.isAfter(now)) next = next.plusDays(1)
            val request = PeriodicWorkRequestBuilder<HabitReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
                .setInputData(workDataOf(HabitReminderWorker.KEY_HABIT to h.id))
                .addTag(TAG)
                .build()
            wm.enqueueUniquePeriodicWork(workName(h.id), ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
        }
    }
}

class HabitReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val habitId = inputData.getString(KEY_HABIT) ?: return Result.success()
        val game = (applicationContext as HabitApp).container.gameService
        val p = game.habitProgress().firstOrNull { it.habit.id == habitId } ?: return Result.success() // deleted
        val h = p.habit
        val outstanding = if (h.isDaily) !p.doneToday else !p.weekGoalMet && !p.doneToday
        if (!outstanding) return Result.success()
        val body = when {
            h.target > 1 -> "${p.countToday}/${h.target} so far today. +${h.tier.xp} XP when you finish."
            !h.isDaily -> "${p.daysThisWeek}/${h.perWeek} this week. Today would be a good one!"
            else -> "Still to do today: +${h.tier.xp} XP, +${h.tier.coins} 🪙"
        }
        notify(applicationContext, h.id.hashCode(), "${h.emoji} ${h.name}", body)
        return Result.success()
    }

    private fun notify(context: Context, id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Habit reminders", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        NotificationManagerCompat.from(context).notify(
            id,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }

    companion object {
        const val KEY_HABIT = "habitId"
        private const val CHANNEL_ID = "habits"
    }
}
