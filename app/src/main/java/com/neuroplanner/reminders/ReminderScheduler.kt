package com.neuroplanner.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.getSystemService
import com.neuroplanner.data.Reminder
import com.neuroplanner.data.TaskFull
import java.time.ZoneId

class ReminderScheduler(private val context: Context) {

    private val alarms = context.getSystemService<AlarmManager>()!!

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    /** Schedules every future reminder of [full]; completed tasks or tasks without a deadline get none. */
    fun schedule(full: TaskFull) {
        cancel(full.reminders)
        val task = full.task
        if (task.completed) return
        val moment = task.deadlineMoment() ?: return
        val deadlineMillis = moment.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        for (reminder in full.reminders) {
            val at = deadlineMillis - reminder.minutesBefore * 60_000L
            if (at <= now) continue
            val pi = pendingIntent(reminder, create = true)!!
            if (canScheduleExact()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }

    fun cancel(reminders: List<Reminder>) {
        reminders.forEach { r -> pendingIntent(r, create = false)?.let(alarms::cancel) }
    }

    private fun pendingIntent(reminder: Reminder, create: Boolean): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java)
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, reminder.taskId)
            .putExtra(ReminderReceiver.EXTRA_MINUTES_BEFORE, reminder.minutesBefore)
        val flags = PendingIntent.FLAG_IMMUTABLE or
            if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, reminder.id.toInt(), intent, flags)
    }

    companion object {
        /** v2 channels are silent: the app plays the chosen sound itself (see AlertSound). */
        const val CHANNEL_ID = "task_reminders_v2"

        fun createChannel(context: Context) {
            val nm = context.getSystemService<NotificationManager>()!!
            nm.deleteNotificationChannel("task_reminders")
            val channel = NotificationChannel(
                CHANNEL_ID, "Task reminders", NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Reminders before task deadlines (sound is set in the app's Settings)"
                setSound(null, null)
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }
    }
}
