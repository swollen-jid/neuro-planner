package com.neuroplanner.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.glance.appwidget.updateAll
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider
import com.neuroplanner.MainActivity

/** Intents fired by widget taps. Each gets a distinct data URI so their PendingIntents never collide. */
object WidgetIntents {
    private fun base(context: Context, uri: String) =
        Intent(context, MainActivity::class.java)
            .setData(Uri.parse(uri))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    fun openTask(context: Context, taskId: Long) =
        base(context, "neuroplanner://task/$taskId").putExtra(MainActivity.EXTRA_OPEN_TASK, taskId)

    fun openSubtask(context: Context, taskId: Long, subtaskId: Long) =
        base(context, "neuroplanner://subtask/$subtaskId")
            .putExtra(MainActivity.EXTRA_OPEN_TASK, taskId)
            .putExtra(MainActivity.EXTRA_OPEN_SUBTASK, subtaskId)

    fun openDate(context: Context, epochDay: Long) =
        base(context, "neuroplanner://date/$epochDay").putExtra(MainActivity.EXTRA_OPEN_DATE, epochDay)

    fun openTaskList(context: Context) =
        base(context, "neuroplanner://tasks").putExtra(MainActivity.EXTRA_OPEN_TASK_LIST, true)

    fun newTask(context: Context) =
        base(context, "neuroplanner://new").putExtra(MainActivity.EXTRA_NEW_TASK, true)
}

object WidgetUpdater {
    /** Publishes generated previews for the launcher's widget picker (Android 15+). The system rate-limits this. */
    suspend fun publishPreviews(context: Context) {
        if (android.os.Build.VERSION.SDK_INT < 35) return
        runCatching {
            val manager = androidx.glance.appwidget.GlanceAppWidgetManager(context)
            manager.setWidgetPreviews(CalendarWidgetReceiver::class)
            manager.setWidgetPreviews(TasksWidgetReceiver::class)
        }
    }

    suspend fun updateAll(context: Context) {
        CalendarWidget().updateAll(context)
        TasksWidget().updateAll(context)
    }
}

internal fun fixedColor(argb: Int): ColorProvider = Color(argb).let { ColorProvider(day = it, night = it) }

/** The colour at 35% strength over the widget background, for subtask bars. */
internal fun tintedColor(argb: Int): ColorProvider = Color(argb).copy(alpha = 0.35f).let { ColorProvider(day = it, night = it) }

internal fun contrastOn(argb: Int): ColorProvider =
    fixedColor(if (Color(argb).luminance() > 0.5f) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
