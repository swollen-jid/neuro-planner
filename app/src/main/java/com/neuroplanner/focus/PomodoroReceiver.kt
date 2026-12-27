package com.neuroplanner.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.neuroplanner.NeuroPlannerApp
import com.neuroplanner.alerts.AlertKind
import com.neuroplanner.alerts.AlertSound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Handles the phase-end alarm and the notification buttons. */
class PomodoroReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pomodoro = (context.applicationContext as NeuroPlannerApp).pomodoro
        when (intent.action) {
            ACTION_FINISHED -> if (pomodoro.onPhaseFinished()) {
                // Keep the receiver alive while the alert sound plays.
                val pending = goAsync()
                CoroutineScope(Dispatchers.Default).launch {
                    try { AlertSound.play(context, AlertKind.FOCUS) } finally { pending.finish() }
                }
            }
            ACTION_START -> pomodoro.start()
            ACTION_PAUSE -> pomodoro.pause()
        }
    }

    companion object {
        const val ACTION_FINISHED = "com.neuroplanner.focus.FINISHED"
        const val ACTION_START = "com.neuroplanner.focus.START"
        const val ACTION_PAUSE = "com.neuroplanner.focus.PAUSE"
    }
}
