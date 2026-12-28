package com.neuroplanner.ui.tasks

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.neuroplanner.data.Attachment
import com.neuroplanner.data.Subtask
import com.neuroplanner.ui.PlannerViewModel
import com.neuroplanner.ui.components.ConfirmDialog
import com.neuroplanner.ui.components.DatePickerModal
import com.neuroplanner.ui.components.formatDate
import com.neuroplanner.ui.components.formatDateTime
import com.neuroplanner.ui.components.formatDeadline
import com.neuroplanner.ui.components.formatSize
import com.neuroplanner.ui.components.describe
import com.neuroplanner.ui.components.relativeDay
import com.neuroplanner.ui.components.reminderLabel
import java.io.File
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailScreen(
    vm: PlannerViewModel,
    taskId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenSubtask: (subtaskId: Long) -> Unit,
) {
    val full by remember(taskId) { vm.observeTask(taskId) }.collectAsState(initial = null)
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var deletingAttachment by remember { mutableStateOf<Attachment?>(null) }
    var postponing by remember { mutableStateOf(false) }
    var postponingSubtask by remember { mutableStateOf<Subtask?>(null) }

    val current = full
    val task = current?.task
    val color = task?.let { Color(it.colorArgb) } ?: MaterialTheme.colorScheme.primary
    val onColor = if (color.luminance() > 0.5f) Color.Black else Color.White

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(task?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit task") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete task") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = color, titleContentColor = onColor,
                    navigationIconContentColor = onColor, actionIconContentColor = onColor,
                ),
            )
        },
    ) { padding ->
        if (current == null || task == null) {
            Box(Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PriorityBadges(task)
                    if (!task.urgent && !task.important) {
                        Text("Not urgent · not important", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    current.tags.forEach {
                        Text("#${it.name}", color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            task.deadlineDate?.let { date ->
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Event, null, Modifier.size(18.dp))
                        Text("  ${formatDeadline(task)}  ·  ${relativeDay(date)}",
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            task.recurrence?.let { rule ->
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Repeat, null, Modifier.size(18.dp))
                        Text("  ${rule.describe()}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (current.taskReminders.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.NotificationsActive, null, Modifier.size(18.dp))
                        Text(
                            "  " + current.taskReminders.sortedBy { it.minutesBefore }
                                .joinToString { reminderLabel(it.minutesBefore) } +
                                if (task.deadlineDate == null) " (needs a deadline)" else "",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            if (task.description.isNotBlank()) {
                item { Text(task.description, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp)) }
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalButton(onClick = { vm.setCompleted(task.id, !task.completed) }) {
                        Text(when {
                            task.completed -> "Mark as not done"
                            task.recurrence != null -> "Done — move to next occurrence"
                            else -> "Mark task as done"
                        })
                    }
                    if (!task.completed && task.deadlineDate != null) {
                        OutlinedButton(onClick = { postponing = true }) {
                            Icon(Icons.Default.Snooze, null); Text(" Postpone")
                        }
                    }
                }
            }

            // Subtasks
            item {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SectionHeader("Subtasks (${current.subtasks.count { it.done }}/${current.subtasks.size})") {
                    TextButton(onClick = { onOpenSubtask(0) }) {
                        Icon(Icons.Default.Add, null); Text("Add")
                    }
                }
            }
            items(current.sortedSubtasks, key = { "s${it.id}" }) { sub ->
                SubtaskRowContent(
                    sub,
                    attachmentCount = current.attachmentsOf(sub.id).size,
                    reminderCount = if (sub.deadlineDate != null) current.remindersOf(sub.id).size else 0,
                    onToggle = { vm.saveSubtask(sub.copy(done = it)) },
                    onClick = { onOpenSubtask(sub.id) },
                    onLongClick = { if (!sub.done && sub.deadlineDate != null) postponingSubtask = sub },
                )
            }

            // Attachments
            item {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SectionHeader("Attachments (${current.taskAttachments.size})") {}
                AttachmentButtons(vm) { AttachTarget(task.id) }
            }
            items(current.taskAttachments.sortedBy { it.addedAt }, key = { "a${it.id}" }) { a ->
                AttachmentRow(
                    a,
                    file = vm.storage.fileFor(a),
                    onOpen = { openAttachment(context, vm, a) },
                    onDelete = { deletingAttachment = a },
                )
            }
            item { Spacer(Modifier.height(48.dp)) }
        }
    }

    if (confirmDelete && task != null) {
        ConfirmDialog(
            title = "Delete task?",
            text = "\"${task.title}\" with its subtasks, attachments and reminders will be deleted.",
            onDismiss = { confirmDelete = false },
            onConfirm = { vm.deleteTask(task.id); onBack() },
        )
    }
    postponingSubtask?.let { sub ->
        PostponeSubtaskDialog(sub, onDismiss = { postponingSubtask = null }) { vm.postponeSubtask(sub.id, it) }
    }
    if (postponing && task != null) {
        PostponeDialog(task, onDismiss = { postponing = false }) { vm.postpone(task.id, it) }
    }
    deletingAttachment?.let { a ->
        ConfirmDialog(
            title = "Remove attachment?",
            text = a.displayName,
            onDismiss = { deletingAttachment = null },
            onConfirm = { vm.deleteAttachment(a) },
        )
    }
}

@Composable
private fun SectionHeader(title: String, action: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f))
        action()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SubtaskRowContent(
    sub: Subtask, attachmentCount: Int, reminderCount: Int,
    onToggle: (Boolean) -> Unit, onClick: () -> Unit, onLongClick: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Row(Modifier.padding(end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.Top) {
            Checkbox(checked = sub.done, onCheckedChange = onToggle)
            Column(Modifier.weight(1f).padding(top = 12.dp)) {
                Text(sub.title, style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (sub.done) TextDecoration.LineThrough else null)
                if (sub.description.isNotBlank()) {
                    Text(sub.description, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (attachmentCount > 0 || reminderCount > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (attachmentCount > 0) {
                            Icon(Icons.Default.AttachFile, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(" $attachmentCount   ", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (reminderCount > 0) {
                            Icon(Icons.Default.NotificationsActive, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(" $reminderCount", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                sub.deadlineDate?.let { d ->
                    val overdue = !sub.done && d.isBefore(LocalDate.now())
                    Text("${formatDateTime(d, sub.deadlineMinutes)} · ${relativeDay(d)}", style = MaterialTheme.typography.labelMedium,
                        color = if (overdue) UrgentColor else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                sub.recurrence?.let { rule ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Repeat, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(" ${rule.describe()}", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
