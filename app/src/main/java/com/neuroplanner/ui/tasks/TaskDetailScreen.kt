package com.neuroplanner.ui.tasks

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.neuroplanner.ui.components.formatDeadline
import com.neuroplanner.ui.components.formatSize
import com.neuroplanner.ui.components.describe
import com.neuroplanner.ui.components.relativeDay
import com.neuroplanner.ui.components.reminderLabel
import java.io.File
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailScreen(vm: PlannerViewModel, taskId: Long, onBack: () -> Unit, onEdit: () -> Unit) {
    val full by remember(taskId) { vm.observeTask(taskId) }.collectAsState(initial = null)
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var editingSubtask by remember { mutableStateOf<Subtask?>(null) }
    var deletingAttachment by remember { mutableStateOf<Attachment?>(null) }
    var pendingPhotoPath by rememberSaveable { mutableStateOf<String?>(null) }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.addAttachments(taskId, uris)
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingPhotoPath?.let(::File)
        if (file != null) { if (ok) vm.addPhoto(taskId, file) else file.delete() }
        pendingPhotoPath = null
    }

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
            if (current.reminders.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.NotificationsActive, null, Modifier.size(18.dp))
                        Text(
                            "  " + current.reminders.sortedBy { it.minutesBefore }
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
                FilledTonalButton(onClick = { vm.setCompleted(task.id, !task.completed) }) {
                    Text(when {
                        task.completed -> "Mark as not done"
                        task.recurrence != null -> "Done — move to next occurrence"
                        else -> "Mark task as done"
                    })
                }
            }

            // Subtasks
            item {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SectionHeader("Subtasks (${current.subtasks.count { it.done }}/${current.subtasks.size})") {
                    TextButton(onClick = { editingSubtask = Subtask(taskId = task.id, title = "") }) {
                        Icon(Icons.Default.Add, null); Text("Add")
                    }
                }
            }
            items(current.sortedSubtasks, key = { "s${it.id}" }) { sub ->
                SubtaskRow(
                    sub,
                    onToggle = { vm.saveSubtask(sub.copy(done = it)) },
                    onClick = { editingSubtask = sub },
                )
            }

            // Attachments
            item {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SectionHeader("Attachments (${current.attachments.size})") {}
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickFiles.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Default.AttachFile, null); Text(" Add files")
                    }
                    OutlinedButton(onClick = {
                        val file = vm.storage.newPhotoFile()
                        pendingPhotoPath = file.absolutePath
                        try {
                            takePhoto.launch(vm.storage.uriForFile(file))
                        } catch (e: ActivityNotFoundException) {
                            Toast.makeText(context, "No camera app available", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Default.PhotoCamera, null); Text(" Take photo")
                    }
                }
            }
            items(current.attachments.sortedBy { it.addedAt }, key = { "a${it.id}" }) { a ->
                AttachmentRow(
                    a,
                    file = vm.storage.fileFor(a),
                    onOpen = {
                        val intent = Intent(Intent.ACTION_VIEW)
                            .setDataAndType(vm.storage.uriFor(a), a.mimeType)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        try {
                            context.startActivity(Intent.createChooser(intent, a.displayName))
                        } catch (e: ActivityNotFoundException) {
                            Toast.makeText(context, "No app can open this file", Toast.LENGTH_SHORT).show()
                        }
                    },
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
    deletingAttachment?.let { a ->
        ConfirmDialog(
            title = "Remove attachment?",
            text = a.displayName,
            onDismiss = { deletingAttachment = null },
            onConfirm = { vm.deleteAttachment(a) },
        )
    }
    editingSubtask?.let { sub ->
        SubtaskDialog(
            initial = sub,
            onDismiss = { editingSubtask = null },
            onSave = { vm.saveSubtask(it); editingSubtask = null },
            onDelete = { vm.deleteSubtask(sub); editingSubtask = null },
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

@Composable
private fun SubtaskRow(sub: Subtask, onToggle: (Boolean) -> Unit, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.Top) {
            Checkbox(checked = sub.done, onCheckedChange = onToggle)
            Column(Modifier.weight(1f).padding(top = 12.dp)) {
                Text(sub.title, style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (sub.done) TextDecoration.LineThrough else null)
                if (sub.description.isNotBlank()) {
                    Text(sub.description, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                sub.deadlineDate?.let { d ->
                    val overdue = !sub.done && d.isBefore(LocalDate.now())
                    Text("${formatDate(d)} · ${relativeDay(d)}", style = MaterialTheme.typography.labelMedium,
                        color = if (overdue) UrgentColor else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AttachmentRow(a: Attachment, file: File, onOpen: () -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (a.isImage) {
                    AsyncImage(model = file, contentDescription = a.displayName,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(a.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${formatSize(a.sizeBytes)} · ${a.mimeType}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Remove attachment") }
        }
    }
}

@Composable
private fun SubtaskDialog(initial: Subtask, onDismiss: () -> Unit, onSave: (Subtask) -> Unit, onDelete: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var text by rememberSaveable { mutableStateOf(initial.description) }
    var deadline by rememberSaveable { mutableStateOf(initial.deadlineEpochDay) }
    var pickDate by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "New subtask" else "Edit subtask") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(text, { text = it }, label = { Text("Text") }, minLines = 2,
                    modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Event, null)
                        Text(" " + (deadline?.let { formatDate(LocalDate.ofEpochDay(it)) } ?: "Deadline (optional)"))
                    }
                    if (deadline != null) {
                        IconButton(onClick = { deadline = null }) { Icon(Icons.Default.Close, "Clear deadline") }
                    }
                }
                if (initial.id != 0L) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error)
                        Text(" Delete subtask", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank(),
                onClick = { onSave(initial.copy(title = title.trim(), description = text.trim(), deadlineEpochDay = deadline)) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (pickDate) {
        DatePickerModal(deadline?.let(LocalDate::ofEpochDay), onDismiss = { pickDate = false }) {
            deadline = it.toEpochDay()
        }
    }
}
