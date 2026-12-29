package com.nathancameron.habit.rest

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nathancameron.habit.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Which signals mark the end of a rest. Each can be switched off in Settings. */
object RestPrefs {
    private fun prefs(c: Context) = c.getSharedPreferences("rest_timer", Context.MODE_PRIVATE)
    fun sound(c: Context) = prefs(c).getBoolean("sound", true)
    fun vibrate(c: Context) = prefs(c).getBoolean("vibrate", true)
    fun popup(c: Context) = prefs(c).getBoolean("popup", true)
    fun setSound(c: Context, on: Boolean) = prefs(c).edit().putBoolean("sound", on).apply()
    fun setVibrate(c: Context, on: Boolean) = prefs(c).edit().putBoolean("vibrate", on).apply()
    fun setPopup(c: Context, on: Boolean) = prefs(c).edit().putBoolean("popup", on).apply()
    /** Off by default: reads "Rest over" aloud, for training with the phone out of reach. */
    fun speak(c: Context) = prefs(c).getBoolean("speak", false)
    fun setSpeak(c: Context, on: Boolean) = prefs(c).edit().putBoolean("speak", on).apply()
}

/** Text-to-speech for spoken cues. Starts on first use and stays ready while the app runs. */
object Voice {
    private var tts: android.speech.tts.TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    fun say(context: Context, text: String) {
        val t = tts
        if (t != null && ready) {
            t.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "cue")
            return
        }
        pending = text
        if (t == null) {
            tts = android.speech.tts.TextToSpeech(context.applicationContext) { status ->
                ready = status == android.speech.tts.TextToSpeech.SUCCESS
                if (ready) pending?.let { p -> tts?.speak(p, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "cue") }
                pending = null
            }
        }
    }
}

/**
 * The one rest timer, shared by the workout screen and a foreground service, so it keeps counting
 * and still alerts with the screen off or the app in the background. Times are on the
 * elapsed-realtime clock, which keeps running through sleep.
 */
object RestTimer {
    private val _endsAt = MutableStateFlow<Long?>(null)
    /** When the current rest ends (SystemClock.elapsedRealtime), or null when not resting. */
    val endsAt: StateFlow<Long?> = _endsAt.asStateFlow()

    private val _finished = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits once each time a rest runs out (not when skipped). */
    val finished: SharedFlow<Unit> = _finished.asSharedFlow()

    fun secondsLeft(now: Long = SystemClock.elapsedRealtime()): Int =
        _endsAt.value?.let { ((it - now + 999) / 1000).toInt().coerceAtLeast(0) } ?: 0

    fun start(context: Context, seconds: Int) {
        _endsAt.value = SystemClock.elapsedRealtime() + seconds * 1000L
        runCatching { ContextCompat.startForegroundService(context, Intent(context, RestTimerService::class.java)) }
    }

    fun add(seconds: Int) {
        _endsAt.value = _endsAt.value?.plus(seconds * 1000L)
    }

    fun skip() {
        _endsAt.value = null
    }

    /**
     * Ends the rest if its time is up, and plays the end-of-rest signals once. Called by the
     * service and by the open workout screen, so the alert still comes if either is missing.
     */
    fun checkDone(context: Context, force: Boolean = false): Boolean {
        val end = _endsAt.value ?: return false
        if (!force && SystemClock.elapsedRealtime() < end) return false
        _endsAt.value = null
        _finished.tryEmit(Unit)
        RestTimerService.alert(context.applicationContext)
        return true
    }
}

/**
 * Keeps the rest timer alive in the background. Shows a countdown notification with "+15 s" and
 * "Skip", and at the end plays the signals the person chose: sound, vibration, a pop-up notice.
 * Uses the short-service type (Android 14+), which is meant for jobs like this of a few minutes.
 */
class RestTimerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ADD -> RestTimer.add(15)
            ACTION_SKIP -> RestTimer.skip()
        }
        ensureChannels(this)
        val end = RestTimer.endsAt.value
        if (end == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this, ONGOING_ID, countdown(end),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE else 0,
        )
        if (!started) {
            started = true
            scope.launch { run() }
        }
        return START_NOT_STICKY
    }

    private suspend fun run() {
        var shownEnd: Long? = null
        while (true) {
            val end = RestTimer.endsAt.value ?: break // skipped
            if (end != shownEnd) {
                getSystemService(NotificationManager::class.java).notify(ONGOING_ID, countdown(end))
                shownEnd = end
            }
            val left = end - SystemClock.elapsedRealtime()
            if (left <= 0) {
                RestTimer.checkDone(this)
                break
            }
            delay(minOf(left, 250L))
        }
        stopSelf()
    }

    // Android 14+ ends short services after about 3 minutes; finish cleanly if a rest runs that long.
    override fun onTimeout(startId: Int) {
        RestTimer.checkDone(this, force = true)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun countdown(end: Long): Notification {
        // The chronometer counts down by itself, so the notification needs no per-second updates.
        val wallEnd = System.currentTimeMillis() + (end - SystemClock.elapsedRealtime())
        return NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Resting")
            .setContentText("Next set when the timer ends")
            .setWhen(wallEnd)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openApp(this))
            .addAction(0, "+15 s", action(ACTION_ADD, 1))
            .addAction(0, "Skip", action(ACTION_SKIP, 2))
            .build()
    }

    private fun action(name: String, code: Int): PendingIntent = PendingIntent.getService(
        this, code, Intent(this, RestTimerService::class.java).setAction(name),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION_ADD = "rest.add"
        const val ACTION_SKIP = "rest.skip"
        private const val CHANNEL_ONGOING = "rest_ongoing"
        private const val CHANNEL_DONE = "rest_done"
        private const val ONGOING_ID = 4101
        private const val DONE_ID = 4102

        private fun openApp(c: Context): PendingIntent = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        fun ensureChannels(c: Context) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ONGOING, "Rest timer", NotificationManager.IMPORTANCE_LOW))
            // Sound and vibration are played by the app (each switchable), so the channel itself stays quiet.
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, "Rest over", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null)
                    enableVibration(false)
                },
            )
        }

        /** The end-of-rest signals, each only if switched on. */
        fun alert(c: Context) {
            if (RestPrefs.vibrate(c)) {
                val vibrator = if (Build.VERSION.SDK_INT >= 31) {
                    c.getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION") c.getSystemService(Vibrator::class.java)
                }
                runCatching { vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 150, 250), -1)) }
            }
            if (RestPrefs.speak(c)) runCatching { Voice.say(c, "Rest over. Time for your next set.") }
            if (RestPrefs.sound(c)) {
                runCatching { RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play() }
            }
            if (RestPrefs.popup(c)) {
                ensureChannels(c)
                val n = NotificationCompat.Builder(c, CHANNEL_DONE)
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("Rest over")
                    .setContentText("Time for your next set")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setAutoCancel(true)
                    .setTimeoutAfter(30_000)
                    .setContentIntent(openApp(c))
                    .build()
                runCatching { c.getSystemService(NotificationManager::class.java).notify(DONE_ID, n) }
            }
        }
    }
}
