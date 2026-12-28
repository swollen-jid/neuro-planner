package com.neuroplanner.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neuroplanner.data.Task
import com.neuroplanner.data.TaskFull
import com.neuroplanner.ui.components.relativeDay
import com.neuroplanner.ui.components.shortLabel
import java.time.LocalDate

val UrgentColor = Color(0xFFD32F2F)
val ImportantColor = Color(0xFFEF6C00)

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun TaskCard(
    full: TaskFull,
    onClick: () -> Unit,
    onToggleDone: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val task = full.task
    Card(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .alpha(if (task.completed) 0.55f else 1f),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
                Modifier
                    .width(8.dp)
                    .fillMaxHeight()
                    .background(Color(task.colorArgb))
            )
            Row(
                Modifier
                    .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 10.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Checkbox(checked = task.completed, onCheckedChange = onToggleDone)
                Column(Modifier.weight(1f).padding(top = 10.dp)) {
                    Text(
                        task.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                    )
                    if (task.description.isNotBlank()) {
                        Text(
                            task.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FlowRow(
                        Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        PriorityBadges(task)
                        task.deadlineDate?.let { date ->
                            val overdue = !task.completed && date.isBefore(LocalDate.now())
                            Meta(Icons.Default.Event, relativeDay(date), if (overdue) UrgentColor else null)
                        }
                        task.recurrence?.let { Meta(Icons.Default.Repeat, it.shortLabel()) }
                        if (full.subtasks.isNotEmpty()) {
                            Meta(Icons.Default.Checklist, "${full.subtasks.count { it.done }}/${full.subtasks.size}")
                        }
                        if (full.attachments.isNotEmpty()) Meta(Icons.Default.AttachFile, "${full.attachments.size}")
                        if (full.taskReminders.isNotEmpty() && task.deadlineDate != null) {
                            Meta(Icons.Default.NotificationsActive, "${full.taskReminders.size}")
                        }
                        full.tags.forEach {
                            Text("#${it.name}", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PriorityBadges(task: Task) {
    if (task.urgent) Badge("URGENT", UrgentColor)
    if (task.important) Badge("IMPORTANT", ImportantColor)
}

@Composable
fun Badge(text: String, color: Color) {
    Text(
        text,
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .background(color, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun Meta(icon: ImageVector, text: String, tint: Color? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val c = tint ?: MaterialTheme.colorScheme.onSurfaceVariant
        Icon(icon, null, Modifier.size(14.dp), tint = c)
        Text(" $text", style = MaterialTheme.typography.labelMedium, color = c)
    }
}
