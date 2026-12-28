package com.neuroplanner.reminders

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import com.neuroplanner.NeuroPlannerApp
import com.neuroplanner.data.Postpone
import com.neuroplanner.ui.components.formatDateTime
import com.neuroplanner.ui.components.formatDeadline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Handles the "+1 hour" / "+1 day" buttons on reminder notifications. */
class PostponeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1)
        val amount = intent.getIntExtra(EXTRA_AMOUNT, 1)
        val by = when (intent.getStringExtra(EXTRA_UNIT)) {
            HOURS -> Postpone.Hours(amount)
            else -> Postpone.Days(amount)
        }
        NotificationManagerCompat.from(context).cancel(intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0))
        if (taskId < 0) return
        val subtaskId = intent.getLongExtra(EXTRA_SUBTASK_ID, -1L).takeIf { it > 0 }
        val pending = goAsync()
        val repo = (context.applicationContext as NeuroPlannerApp).repository
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val message = if (subtaskId != null) {
                    repo.postponeSubtask(subtaskId, by)?.let { sub ->
                        "\"${sub.title}\" postponed to ${formatDateTime(sub.deadlineDate!!, sub.deadlineMinutes)}"
                    }
                } else {
                    repo.postponeTask(taskId, by)?.let { task -> "\"${task.title}\" postponed to ${formatDeadline(task)}" }
                }
                if (message != null) withContext(Dispatchers.Main) {
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val HOURS = "hours"
        const val DAYS = "days"
        private const val EXTRA_TASK_ID = "taskId"
        private const val EXTRA_SUBTASK_ID = "subtaskId"
        private const val EXTRA_NOTIFICATION_ID = "notificationId"
        private const val EXTRA_UNIT = "unit"
        private const val EXTRA_AMOUNT = "amount"

        fun intent(context: Context, taskId: Long, subtaskId: Long?, notificationId: Int, unit: String, amount: Int): PendingIntent {
            val i = Intent(context, PostponeReceiver::class.java)
                .setAction("com.neuroplanner.POSTPONE.$unit.$amount")
                .putExtra(EXTRA_TASK_ID, taskId)
                .putExtra(EXTRA_SUBTASK_ID, subtaskId ?: -1L)
                .putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                .putExtra(EXTRA_UNIT, unit)
                .putExtra(EXTRA_AMOUNT, amount)
            // One PendingIntent per notification and button.
            return PendingIntent.getBroadcast(
                context, notificationId * 31 + (if (unit == HOURS) 1 else 2), i,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
    }
}
