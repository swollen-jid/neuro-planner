package com.neuroplanner.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.neuroplanner.NeuroPlannerApp
import com.neuroplanner.data.CalendarEntry
import com.neuroplanner.data.calendarEntries
import com.neuroplanner.data.TaskFull
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as JavaTextStyle

private val MonthOffsetKey = intPreferencesKey("month_offset")
private val DeltaParam = ActionParameters.Key<Int>("delta")

class CalendarWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = (context.applicationContext as NeuroPlannerApp).repository
        val initial = repo.allTasks()
        provideContent {
            val all by repo.tasks.collectAsState(initial)
            val offset = currentState<Preferences>()[MonthOffsetKey] ?: 0
            GlanceTheme {
                CalendarContent(
                    tasks = all.filter { !it.task.completed },
                    month = YearMonth.now().plusMonths(offset.toLong()),
                    offset = offset,
                )
            }
        }
    }
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val tasks = (context.applicationContext as NeuroPlannerApp).repository.allTasks()
        provideContent {
            GlanceTheme {
                CalendarContent(
                    tasks.filter { !it.task.completed },
                    YearMonth.now(), 0,
                )
            }
        }
    }
}

class CalendarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CalendarWidget()
}

/** Moves the widget's month by `delta`; a delta of 0 jumps back to the current month. */
class ChangeMonthAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val delta = parameters[DeltaParam] ?: 0
        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[MonthOffsetKey] = if (delta == 0) 0 else (prefs[MonthOffsetKey] ?: 0) + delta
        }
        CalendarWidget().update(context, glanceId)
    }
}

private val HeaderHeight = 32.dp
private val WeekdayHeight = 16.dp
private val OuterPadding = 6.dp

@Composable
private fun CalendarContent(tasks: List<TaskFull>, month: YearMonth, offset: Int) {
    val context = LocalContext.current
    val size = LocalSize.current
    val colors = GlanceTheme.colors
    val today = LocalDate.now()

    val first = month.atDay(1)
    val leading = (first.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
    val gridStart = first.minusDays(leading.toLong())
    val weeks = (leading + month.lengthOfMonth() + 6) / 7
    val cellHeight: Dp = ((size.height - HeaderHeight - WeekdayHeight - OuterPadding * 2) / weeks)
        .coerceAtLeast(18.dp)
    // How many task titles fit under the day number in each cell.
    val titleRows = ((cellHeight.value - 16f) / 12f).toInt().coerceIn(0, 3)

    val gridEnd = gridStart.plusDays(weeks * 7L - 1)
    // Tasks first (most pressing first), then subtasks.
    val byDay = calendarEntries(tasks, gridStart, gridEnd, includeDoneSubtasks = false)
        .mapKeys { it.key.toEpochDay() }
        .mapValues { (_, list) ->
            list.sortedWith(compareBy<CalendarEntry>(
                { it is CalendarEntry.SubtaskItem },
                { !(it.full.task.urgent && it.full.task.important) }, { !it.full.task.urgent }, { !it.full.task.important },
                { it.full.task.deadlineMinutes ?: Int.MAX_VALUE },
            ))
        }

    Column(
        GlanceModifier.fillMaxSize().background(colors.widgetBackground).cornerRadius(16.dp).padding(OuterPadding)
    ) {
        Row(GlanceModifier.fillMaxWidth().height(HeaderHeight), verticalAlignment = Alignment.CenterVertically) {
            NavButton("‹", actionRunCallback<ChangeMonthAction>(actionParametersOf(DeltaParam to -1)))
            Text(
                month.month.getDisplayName(JavaTextStyle.FULL_STANDALONE, LocalContext.current.resources.configuration.locales[0])
                    .replaceFirstChar { it.titlecase() } + " ${month.year}",
                style = TextStyle(color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(WidgetIntents.openTaskList(context))),
            )
            if (offset != 0) {
                Text(
                    "Today",
                    style = TextStyle(color = colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    modifier = GlanceModifier.padding(horizontal = 6.dp, vertical = 6.dp)
                        .clickable(actionRunCallback<ChangeMonthAction>(actionParametersOf(DeltaParam to 0))),
                )
            }
            NavButton("›", actionRunCallback<ChangeMonthAction>(actionParametersOf(DeltaParam to 1)))
        }
        Row(GlanceModifier.fillMaxWidth().height(WeekdayHeight)) {
            DayOfWeek.entries.forEach { d ->
                Text(
                    d.getDisplayName(JavaTextStyle.NARROW_STANDALONE, LocalContext.current.resources.configuration.locales[0]),
                    style = TextStyle(color = colors.onSurfaceVariant, fontSize = 10.sp, textAlign = TextAlign.Center),
                    modifier = GlanceModifier.defaultWeight(),
                )
            }
        }
        repeat(weeks) { w ->
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                repeat(7) { d ->
                    val date = gridStart.plusDays((w * 7L) + d)
                    DayCell(
                        date = date,
                        inMonth = date.month == month.month,
                        isToday = date == today,
                        tasks = byDay[date.toEpochDay()].orEmpty(),
                        titleRows = titleRows,
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun NavButton(label: String, action: androidx.glance.action.Action) {
    Text(
        label,
        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 22.sp, textAlign = TextAlign.Center),
        modifier = GlanceModifier.width(36.dp).clickable(action),
    )
}

@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    tasks: List<CalendarEntry>,
    titleRows: Int,
    modifier: GlanceModifier,
) {
    val context = LocalContext.current
    val colors = GlanceTheme.colors
    Box(modifier.padding(1.dp)) {
        Column(
            GlanceModifier
                .fillMaxSize()
                .background(if (isToday) colors.primaryContainer else colors.surfaceVariant)
                .cornerRadius(4.dp)
                .clickable(actionStartActivity(WidgetIntents.openDate(context, date.toEpochDay())))
                .padding(1.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "${date.dayOfMonth}",
                style = TextStyle(
                    color = when {
                        isToday -> colors.onPrimaryContainer
                        inMonth -> colors.onSurface
                        else -> colors.outline
                    },
                    fontSize = 11.sp,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                ),
                modifier = GlanceModifier.fillMaxWidth(),
            )
            if (titleRows > 0) {
                val shown = tasks.take(titleRows)
                shown.forEach { entry ->
                    Spacer(GlanceModifier.height(1.dp))
                    val sub = (entry as? CalendarEntry.SubtaskItem)?.subtask
                    Text(
                        if (sub != null) "↳${entry.title}" else entry.title,
                        maxLines = 1,
                        style = TextStyle(
                            color = if (sub != null) colors.onSurface else contrastOn(entry.colorArgb),
                            fontSize = 9.sp,
                        ),
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .background(if (sub != null) tintedColor(entry.colorArgb) else fixedColor(entry.colorArgb))
                            .cornerRadius(2.dp)
                            .padding(horizontal = 2.dp)
                            .clickable(actionStartActivity(
                                if (sub != null) WidgetIntents.openSubtask(context, entry.full.task.id, sub.id)
                                else WidgetIntents.openTask(context, entry.full.task.id)
                            )),
                    )
                }
                if (tasks.size > shown.size) {
                    Text("+${tasks.size - shown.size}", style = TextStyle(color = colors.onSurfaceVariant, fontSize = 8.sp))
                }
            } else if (tasks.isNotEmpty()) {
                // Too small for titles: show up to three colour dots.
                Row {
                    tasks.take(3).forEach { entry ->
                        Box(GlanceModifier.size(5.dp).background(fixedColor(entry.colorArgb)).cornerRadius(3.dp)) {}
                        Spacer(GlanceModifier.width(1.dp))
                    }
                }
            }
        }
    }
}
