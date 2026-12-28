package com.neuroplanner.reminders

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.neuroplanner.MainActivity
import com.neuroplanner.NeuroPlannerApp
import com.neuroplanner.R
import com.neuroplanner.alerts.AlertKind
import com.neuroplanner.alerts.AlertSound
import com.neuroplanner.ui.components.formatDateTime
import com.neuroplanner.ui.components.formatDeadline
import com.neuroplanner.ui.components.reminderLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1)
        val minutesBefore = intent.getIntExtra(EXTRA_MINUTES_BEFORE, 0)
        val subtaskId = intent.getLongExtra(EXTRA_SUBTASK_ID, -1L).takeIf { it > 0 }
        if (taskId < 0) return
        val pending = goAsync()
        val repo = (context.applicationContext as NeuroPlannerApp).repository
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val full = repo.getTask(taskId) ?: return@launch
                if (full.task.completed) return@launch
                val subtask = subtaskId?.let { id -> full.subtasks.firstOrNull { it.id == id } ?: return@launch }
                if (subtask?.done == true) return@launch
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) return@launch

                // Task and subtask reminders use the same layout; a subtask's opens the subtask.
                val title: String
                val text: String
                val timed: Boolean
                val notificationId: Int
                if (subtask == null) {
                    title = full.task.title
                    text = "Due ${formatDeadline(full.task)} · ${reminderLabel(minutesBefore)}"
                    timed = full.task.deadlineMinutes != null
                    notificationId = (taskId * 100_003 + minutesBefore).toInt()
                } else {
                    title = subtask.title
                    val due = subtask.deadlineDate?.let { formatDateTime(it, subtask.deadlineMinutes) } ?: ""
                    text = "Due $due · ${reminderLabel(minutesBefore)} · in ${full.task.title}"
                    timed = subtask.deadlineMinutes != null
                    notificationId = "subtask-${subtask.id}-$minutesBefore".hashCode()
                }
                val open = Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_OPEN_TASK, taskId)
                    .apply { subtask?.let { putExtra(MainActivity.EXTRA_OPEN_SUBTASK, it.id) } }
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                val contentIntent = PendingIntent.getActivity(
                    context, notificationId, open,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setColor(full.task.colorArgb)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setContentIntent(contentIntent)
                    .setAutoCancel(true)
                    .apply {
                        if (timed) {
                            addAction(0, "+1 hour", PostponeReceiver.intent(context, taskId, subtask?.id, notificationId, PostponeReceiver.HOURS, 1))
                        }
                        addAction(0, "+1 day", PostponeReceiver.intent(context, taskId, subtask?.id, notificationId, PostponeReceiver.DAYS, 1))
                    }
                    .build()
                NotificationManagerCompat.from(context).notify(notificationId, notification)
                AlertSound.play(context, AlertKind.REMINDER)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_TASK_ID = "taskId"
        const val EXTRA_MINUTES_BEFORE = "minutesBefore"
        const val EXTRA_SUBTASK_ID = "subtaskId"
    }
}
