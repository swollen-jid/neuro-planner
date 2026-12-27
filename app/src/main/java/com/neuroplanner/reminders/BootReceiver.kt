package com.neuroplanner.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.neuroplanner.NeuroPlannerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Alarms are wiped on reboot/app update, so re-register them. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED_ACTIONS) return
        val pending = goAsync()
        val repo = (context.applicationContext as NeuroPlannerApp).repository
        CoroutineScope(Dispatchers.IO).launch {
            try {
                repo.rescheduleAllReminders()
                (context.applicationContext as NeuroPlannerApp).pomodoro.restore()
                // Date may have changed (reboot, clock or timezone change): refresh "today" in widgets.
                com.neuroplanner.widget.WidgetUpdater.updateAll(context)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}
