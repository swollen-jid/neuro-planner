package com.neuroplanner.focus

import android.Manifest
import android.app.AlarmManager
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
import androidx.core.content.edit
import androidx.core.content.getSystemService
import com.neuroplanner.MainActivity
import com.neuroplanner.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

enum class FocusPhase { WORK, BREAK }

data class PomodoroState(
    val phase: FocusPhase = FocusPhase.WORK,
    val running: Boolean = false,
    /** Wall-clock end of the current phase while running. */
    val endAt: Long = 0,
    /** Time left while paused. */
    val remainingMs: Long = 25 * 60_000L,
    val workMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val sessionsCount: Int = 0,
    val sessionsDay: Long = LocalDate.now().toEpochDay(),
) {
    fun durationMs(p: FocusPhase = phase) = (if (p == FocusPhase.WORK) workMinutes else breakMinutes) * 60_000L
    fun remaining(now: Long) = if (running) (endAt - now).coerceAtLeast(0) else remainingMs
    fun sessionsToday() = if (sessionsDay == LocalDate.now().toEpochDay()) sessionsCount else 0
}

/**
 * Pomodoro timer that survives the app being closed: state (including the phase's end time) is persisted,
 * an exact alarm fires at the end, and an ongoing notification shows a live countdown meanwhile.
 */
class PomodoroController(private val context: Context) {
    private val prefs = context.getSharedPreferences("pomodoro", Context.MODE_PRIVATE)
    private val alarms = context.getSystemService<AlarmManager>()!!
    private val _state = MutableStateFlow(load())
    val state: StateFlow<PomodoroState> = _state

    private val s get() = _state.value
    private fun now() = System.currentTimeMillis()

    fun start() {
        if (s.running) return
        val end = now() + s.remainingMs
        update(s.copy(running = true, endAt = end))
        scheduleAlarm(end)
        notifications().cancel(FINISHED_ID)
        showOngoing()
    }

    fun pause() {
        if (!s.running) return
        update(s.copy(running = false, remainingMs = s.remaining(now())))
        cancelAlarm()
        notifications().cancel(ONGOING_ID)
    }

    fun reset() {
        stopEverything()
        update(s.copy(running = false, remainingMs = s.durationMs()))
    }

    /** Switches to [phase] (or the other phase if null), stopped with a full timer. */
    fun switchTo(phase: FocusPhase? = null) {
        val next = phase ?: s.phase.other()
        stopEverything()
        update(s.copy(phase = next, running = false, remainingMs = s.durationMs(next)))
    }

    fun setDurations(workMinutes: Int, breakMinutes: Int) {
        val updated = s.copy(workMinutes = workMinutes.coerceIn(1, 180), breakMinutes = breakMinutes.coerceIn(1, 60))
        update(if (updated.running) updated else updated.copy(remainingMs = updated.durationMs()))
    }

    /** Called by the alarm (or the UI when the countdown hits zero). Returns true if a phase just ended. */
    fun onPhaseFinished(): Boolean {
        val cur = s
        if (!cur.running) return false
        if (now() < cur.endAt - 1_000) { scheduleAlarm(cur.endAt); return false } // early/spurious: re-arm
        cancelAlarm()
        val today = LocalDate.now().toEpochDay()
        val sessions = if (cur.phase == FocusPhase.WORK) cur.sessionsToday() + 1 else cur.sessionsToday()
        val next = cur.phase.other()
        update(cur.copy(phase = next, running = false, remainingMs = cur.durationMs(next), sessionsCount = sessions, sessionsDay = today))
        notifications().cancel(ONGOING_ID)
        showFinished(finished = cur.phase)
        return true
    }

    /** Re-arms after reboot/app restart; finishes the phase if its end passed meanwhile. */
    fun restore() {
        if (!s.running) return
        if (s.endAt <= now()) onPhaseFinished() else { scheduleAlarm(s.endAt); showOngoing() }
        Unit
    }

    private fun stopEverything() {
        cancelAlarm()
        notifications().cancel(ONGOING_ID)
        notifications().cancel(FINISHED_ID)
    }

    private fun FocusPhase.other() = if (this == FocusPhase.WORK) FocusPhase.BREAK else FocusPhase.WORK

    // --- persistence
    private fun update(new: PomodoroState) {
        _state.value = new
        prefs.edit {
            putString("phase", new.phase.name); putBoolean("running", new.running)
            putLong("endAt", new.endAt); putLong("remaining", new.remainingMs)
            putInt("work", new.workMinutes); putInt("break", new.breakMinutes)
            putInt("sessions", new.sessionsCount); putLong("sessionsDay", new.sessionsDay)
        }
    }

    private fun load(): PomodoroState {
        val d = PomodoroState()
        val work = prefs.getInt("work", d.workMinutes)
        return PomodoroState(
            phase = prefs.getString("phase", null)?.let { runCatching { FocusPhase.valueOf(it) }.getOrNull() } ?: d.phase,
            running = prefs.getBoolean("running", false),
            endAt = prefs.getLong("endAt", 0),
            remainingMs = prefs.getLong("remaining", work * 60_000L),
            workMinutes = work,
            breakMinutes = prefs.getInt("break", d.breakMinutes),
            sessionsCount = prefs.getInt("sessions", 0),
            sessionsDay = prefs.getLong("sessionsDay", d.sessionsDay),
        )
    }

    // --- alarm
    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, ALARM_REQUEST, Intent(context, PomodoroReceiver::class.java).setAction(PomodoroReceiver.ACTION_FINISHED),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun scheduleAlarm(at: Long) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent())
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent())
        }
    }

    private fun cancelAlarm() = alarms.cancel(alarmIntent())

    // --- notifications
    private fun notifications() = NotificationManagerCompat.from(context)

    private fun canNotify() = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openFocusIntent() = PendingIntent.getActivity(
        context, OPEN_REQUEST,
        Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_FOCUS, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun actionIntent(action: String, request: Int) = PendingIntent.getBroadcast(
        context, request, Intent(context, PomodoroReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    @Suppress("MissingPermission")
    private fun showOngoing() {
        if (!canNotify()) return
        val work = s.phase == FocusPhase.WORK
        val n = NotificationCompat.Builder(context, CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(if (work) "Focusing" else "On a break")
            .setContentText(if (work) "${s.workMinutes}-minute focus session" else "${s.breakMinutes}-minute break")
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(s.endAt)
            .setShowWhen(true)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(openFocusIntent())
            .addAction(0, "Pause", actionIntent(PomodoroReceiver.ACTION_PAUSE, PAUSE_REQUEST))
            .build()
        notifications().notify(ONGOING_ID, n)
    }

    @Suppress("MissingPermission")
    private fun showFinished(finished: FocusPhase) {
        if (!canNotify()) return
        val wasWork = finished == FocusPhase.WORK
        val n = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(if (wasWork) "Focus session complete 🍅" else "Break is over")
            .setContentText(if (wasWork) "Time for a ${s.breakMinutes}-minute break." else "Ready for the next ${s.workMinutes}-minute focus?")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openFocusIntent())
            .addAction(0, if (wasWork) "Start break" else "Start focus", actionIntent(PomodoroReceiver.ACTION_START, START_REQUEST))
            .build()
        notifications().notify(FINISHED_ID, n)
    }

    companion object {
        const val CHANNEL_TIMER = "focus_timer"
        const val CHANNEL_ALERT = "focus_alerts_v2"
        private const val ONGOING_ID = 2_000_000_001
        private const val FINISHED_ID = 2_000_000_002
        private const val ALARM_REQUEST = -1001
        private const val OPEN_REQUEST = -1002
        private const val PAUSE_REQUEST = -1003
        private const val START_REQUEST = -1004

        fun createChannels(context: Context) {
            val nm = context.getSystemService<NotificationManager>()!!
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_TIMER, "Focus timer (running)", NotificationManager.IMPORTANCE_LOW)
                    .apply { description = "Countdown while a focus session or break is running"; setShowBadge(false) }
            )
            nm.deleteNotificationChannel("focus_alerts")
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ALERT, "Focus timer alerts", NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        description = "When a focus session or break ends (sound is set in the app's Settings)"
                        setSound(null, null)
                        enableVibration(true)
                    }
            )
        }
    }
}
