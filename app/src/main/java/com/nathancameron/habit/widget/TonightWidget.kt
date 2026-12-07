package com.nathancameron.habit.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.nathancameron.habit.HabitApp
import com.nathancameron.habit.MainActivity
import com.nathancameron.habit.R
import com.nathancameron.habit.domain.WidgetSnapshot
import com.nathancameron.habit.domain.workout.TodayKind
import kotlinx.coroutines.launch

/**
 * Home-screen widget: tonight's job and the streaks. Plain RemoteViews (no Glance dependency).
 * Refreshed by the system (hourly), after logging a session or walk, and by the evening reminder.
 */
class TonightWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        refresh(context) { pending.finish() }
    }

    companion object {
        fun refresh(context: Context, onDone: () -> Unit = {}) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, TonightWidget::class.java))
            if (ids.isEmpty()) {
                onDone()
                return
            }
            val container = (appContext as HabitApp).container
            container.appScope.launch {
                try {
                    val snapshot = container.workoutService.snapshot()
                    manager.updateAppWidget(ids, render(appContext, snapshot))
                } finally {
                    onDone()
                }
            }
        }

        private fun render(context: Context, s: WidgetSnapshot): RemoteViews {
            val title = when (s.tonight.plan.kind) {
                TodayKind.MAIN -> "💪 Main session tonight"
                TodayKind.KEEPER -> "✨ Keeper tonight"
                TodayKind.DONE -> "✅ Done today"
            }
            val detail = s.tonight.template?.let { "${it.name} · ~${it.minutes} min" } ?: "Nice. The dog walk still counts."
            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return RemoteViews(context.packageName, R.layout.widget_tonight).apply {
                setTextViewText(R.id.widget_title, title)
                setTextViewText(R.id.widget_detail, detail)
                setTextViewText(R.id.widget_streak, "🔥 ${s.dayStreak}d   📅 ${s.weekStreak}w")
                setOnClickPendingIntent(R.id.widget_root, open)
            }
        }
    }
}
