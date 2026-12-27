package com.neuroplanner.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.neuroplanner.NeuroPlannerApp
import com.neuroplanner.data.TaskFull
import com.neuroplanner.ui.PlannerViewModel
import com.neuroplanner.ui.components.relativeDay

class TasksWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = (context.applicationContext as NeuroPlannerApp).repository
        val initial = repo.allTasks()
        provideContent {
            val all by repo.tasks.collectAsState(initial)
            GlanceTheme {
                TasksContent(all.filter { !it.task.completed }.sortedWith(PlannerViewModel.taskOrder))
            }
        }
    }
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val tasks = (context.applicationContext as NeuroPlannerApp).repository.allTasks()
        provideContent {
            GlanceTheme { TasksContent(tasks.filter { !it.task.completed }.sortedWith(PlannerViewModel.taskOrder)) }
        }
    }
}

class TasksWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TasksWidget()
}

@Composable
private fun TasksContent(tasks: List<TaskFull>) {
    val context = LocalContext.current
    val colors = GlanceTheme.colors
    Column(GlanceModifier.fillMaxSize().background(colors.widgetBackground).cornerRadius(16.dp).padding(10.dp)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Tasks",
                style = TextStyle(color = colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(WidgetIntents.openTaskList(context))),
            )
            Text(
                "+",
                style = TextStyle(color = colors.onPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                modifier = GlanceModifier.width(32.dp).background(colors.primary).cornerRadius(16.dp)
                    .clickable(actionStartActivity(WidgetIntents.newTask(context))),
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        if (tasks.isEmpty()) {
            Text(
                "Nothing to do 🎉",
                style = TextStyle(color = colors.onSurfaceVariant, fontSize = 13.sp),
                modifier = GlanceModifier.clickable(actionStartActivity(WidgetIntents.openTaskList(context))),
            )
        } else {
            LazyColumn {
                items(tasks, itemId = { it.task.id }) { full -> TaskRow(full) }
            }
        }
    }
}

@Composable
private fun TaskRow(full: TaskFull) {
    val context = LocalContext.current
    val colors = GlanceTheme.colors
    val task = full.task
    val meta = buildList {
        if (task.urgent) add("URGENT")
        if (task.important) add("IMPORTANT")
        task.deadlineDate?.let { add(relativeDay(it)) }
        if (full.subtasks.isNotEmpty()) add("${full.subtasks.count { it.done }}/${full.subtasks.size}")
    }.joinToString(" · ")
    Box(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            GlanceModifier.fillMaxWidth().background(colors.surfaceVariant).cornerRadius(8.dp)
                .clickable(actionStartActivity(WidgetIntents.openTask(context, task.id)))
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(GlanceModifier.width(5.dp).height(38.dp).background(fixedColor(task.colorArgb))) {}
            Spacer(GlanceModifier.width(8.dp))
            Column(GlanceModifier.defaultWeight().padding(vertical = 4.dp)) {
                Text(task.title, maxLines = 1,
                    style = TextStyle(color = colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Medium))
                if (meta.isNotEmpty()) {
                    Text(meta, maxLines = 1, style = TextStyle(color = colors.onSurfaceVariant, fontSize = 11.sp))
                }
            }
        }
    }
}
