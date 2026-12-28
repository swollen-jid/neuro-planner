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
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderScheduler(private val context: Context) {

    private val alarms = context.getSystemService<AlarmManager>()!!

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    /**
     * Schedules every future reminder of [full]: the task's own (relative to its deadline) and each subtask's
     * (relative to the subtask's deadline). Nothing fires for a completed task, a done subtask, or no deadline.
     */
    fun schedule(full: TaskFull) {
        cancel(full.reminders)
        if (full.task.completed) return
        full.task.deadlineMoment()?.let { arm(full.taskReminders, it) }
        full.subtasks.filter { !it.done }.forEach { sub ->
            sub.deadlineMoment()?.let { arm(full.remindersOf(sub.id), it) }
        }
    }

    private fun arm(reminders: List<Reminder>, moment: LocalDateTime) {
        val deadlineMillis = moment.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        for (reminder in reminders) {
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
            .putExtra(ReminderReceiver.EXTRA_SUBTASK_ID, reminder.subtaskId ?: -1L)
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
