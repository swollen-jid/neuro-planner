package com.neuroplanner.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.ui.text.style.TextDecoration
import com.neuroplanner.ui.components.describe
import com.neuroplanner.ui.components.formatTime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neuroplanner.data.CalendarEntry
import com.neuroplanner.data.Subtask
import com.neuroplanner.data.Task
import com.neuroplanner.ui.tasks.PostponeSubtaskDialog
import androidx.compose.foundation.combinedClickable
import com.neuroplanner.ui.tasks.PostponeDialog
import com.neuroplanner.data.calendarEntries
import com.neuroplanner.ui.PlannerViewModel
import com.neuroplanner.ui.components.FilterBar
import com.neuroplanner.ui.components.formatDate
import com.neuroplanner.ui.tasks.TaskCard
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

@Composable
fun CalendarScreen(
    vm: PlannerViewModel,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onOpenTask: (Long) -> Unit,
    onOpenSubtask: (taskId: Long, subtaskId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tasks by vm.filteredTasks.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    var monthEpoch by rememberSaveable { mutableStateOf(YearMonth.from(selected).let { it.year * 12 + it.monthValue - 1 }) }
    val month = YearMonth.of(monthEpoch / 12, monthEpoch % 12 + 1)
    // Follow the selected day when it changes from outside the grid (e.g. tapped in the widget).
    LaunchedEffect(selected) { monthEpoch = selected.year * 12 + selected.monthValue - 1 }

    // Tasks and subtasks (with future occurrences of repeating ones) across the visible grid plus the selected day.
    val byDay: Map<LocalDate, List<CalendarEntry>> = remember(tasks, month, selected, filter.showCompleted) {
        val from = minOf(month.atDay(1).minusDays(7), selected)
        val to = maxOf(month.atEndOfMonth().plusDays(7), selected)
        calendarEntries(tasks, from, to, includeDoneSubtasks = filter.showCompleted)
    }
    val dayTasks = byDay[selected].orEmpty()
    var postponing by remember { mutableStateOf<Task?>(null) }
    var postponingSubtask by remember { mutableStateOf<Subtask?>(null) }
    postponingSubtask?.let { sub ->
        PostponeSubtaskDialog(sub, onDismiss = { postponingSubtask = null }) { vm.postponeSubtask(sub.id, it) }
    }
    postponing?.let { t ->
        PostponeDialog(t, onDismiss = { postponing = null }) { vm.postpone(t.id, it) }
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            FilterBar(filter, tags, onChange = { vm.filter.value = it }, modifier = Modifier.padding(vertical = 4.dp))
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { monthEpoch-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
                Text(
                    month.month.getDisplayName(TextStyle.FULL_STANDALONE, LocalConfiguration.current.locales[0])
                        .replaceFirstChar { it.titlecase() } + " ${month.year}",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                IconButton(onClick = { monthEpoch++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month") }
                TextButton(onClick = {
                    val today = LocalDate.now()
                    monthEpoch = today.year * 12 + today.monthValue - 1
                    onSelect(today)
                }) { Text("Today") }
            }
        }
        item { MonthGrid(month, byDay, selected, onSelect) }
        item {
            Text(
                formatDate(selected) + if (dayTasks.isEmpty()) " · nothing due" else " · ${dayTasks.size} due",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        items(dayTasks, key = {
            when (it) {
                is CalendarEntry.TaskItem -> "t${it.full.task.id}"
                is CalendarEntry.SubtaskItem -> "s${it.subtask.id}"
            }
        }) { entry ->
            when (entry) {
                is CalendarEntry.TaskItem -> TaskCard(
                    entry.full,
                    onClick = { onOpenTask(entry.full.task.id) },
                    onToggleDone = { vm.setCompleted(entry.full.task.id, it) },
                    modifier = Modifier.padding(horizontal = 12.dp),
                    onLongClick = { if (!entry.full.task.completed) postponing = entry.full.task },
                )
                is CalendarEntry.SubtaskItem -> SubtaskEntryCard(
                    entry,
                    onClick = { onOpenSubtask(entry.full.task.id, entry.subtask.id) },
                    onToggleDone = { vm.saveSubtask(entry.subtask.copy(done = it)) },
                    modifier = Modifier.padding(horizontal = 12.dp),
                    onLongClick = { if (!entry.subtask.done) postponingSubtask = entry.subtask },
                )
            }
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    byDay: Map<LocalDate, List<CalendarEntry>>,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
) {
    val today = LocalDate.now()
    val first = month.atDay(1)
    val leading = (first.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
    val gridStart = first.minusDays(leading.toLong())
    val weeks = (leading + month.lengthOfMonth() + 6) / 7

    Column(Modifier.padding(horizontal = 4.dp)) {
        Row {
            DayOfWeek.entries.forEach { d ->
                Text(
                    d.getDisplayName(TextStyle.SHORT, LocalConfiguration.current.locales[0]),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        repeat(weeks) { w ->
            Row {
                repeat(7) { d ->
                    val date = gridStart.plusDays((w * 7 + d).toLong())
                    DayCell(
                        date = date,
                        inMonth = date.month == month.month,
                        isToday = date == today,
                        isSelected = date == selected,
                        tasks = byDay[date].orEmpty(),
                        onClick = { onSelect(date) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    tasks: List<CalendarEntry>,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .height(84.dp)
            .padding(1.dp)
            .background(
                if (isSelected) scheme.secondaryContainer else scheme.surfaceContainerLow,
                RoundedCornerShape(6.dp),
            )
            .then(if (isToday) Modifier.border(1.5.dp, scheme.primary, RoundedCornerShape(6.dp)) else Modifier)
            .clickable(onClick = onClick)
            .alpha(if (inMonth) 1f else 0.4f)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .then(if (isToday) Modifier.background(scheme.primary, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${date.dayOfMonth}",
                fontSize = 12.sp,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isToday) scheme.onPrimary else scheme.onSurface,
            )
        }
        val shown = tasks.take(3)
        shown.forEach { entry ->
            val c = Color(entry.colorArgb)
            val isSub = entry is CalendarEntry.SubtaskItem
            Text(
                if (isSub) "↳${entry.title}" else entry.title,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                // Subtasks: a lighter tint of the parent's colour.
                color = when {
                    isSub -> scheme.onSurface
                    c.luminance() > 0.5f -> Color.Black
                    else -> Color.White
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 1.dp)
                    .alpha(if (entry.done) 0.5f else 1f)
                    .background(if (isSub) c.copy(alpha = 0.35f) else c, RoundedCornerShape(3.dp))
                    .padding(horizontal = 2.dp),
            )
        }
        if (tasks.size > shown.size) {
            Text("+${tasks.size - shown.size}", fontSize = 9.sp, lineHeight = 10.sp, color = scheme.onSurfaceVariant)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SubtaskEntryCard(
    entry: CalendarEntry.SubtaskItem,
    onClick: () -> Unit,
    onToggleDone: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: () -> Unit = {},
) {
    val c = Color(entry.colorArgb)
    Card(modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).alpha(if (entry.done) 0.55f else 1f)) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(8.dp).fillMaxHeight().background(c.copy(alpha = 0.45f)))
            Row(Modifier.padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.Top) {
                Checkbox(checked = entry.subtask.done, onCheckedChange = onToggleDone)
                Column(Modifier.weight(1f).padding(top = 10.dp)) {
                    Text(entry.subtask.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        textDecoration = if (entry.subtask.done) TextDecoration.LineThrough else null)
                    entry.subtask.deadlineMinutes?.let {
                        Text("🕒 ${formatTime(it)}", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("↳ subtask of ${entry.full.task.title}", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    entry.subtask.recurrence?.let {
                        Text("🔁 ${it.describe()}", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
