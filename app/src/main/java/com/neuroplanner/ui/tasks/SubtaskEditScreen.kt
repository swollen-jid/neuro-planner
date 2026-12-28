package com.neuroplanner.ui.tasks

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.neuroplanner.data.Attachment
import com.neuroplanner.data.Subtask
import com.neuroplanner.data.decodeRecurrence
import com.neuroplanner.data.encode
import com.neuroplanner.ui.PlannerViewModel
import com.neuroplanner.ui.components.ConfirmDialog
import com.neuroplanner.ui.components.DatePickerModal
import com.neuroplanner.ui.components.formatDate
import com.neuroplanner.ui.components.formatTime
import com.neuroplanner.ui.components.TimePickerModal
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.Schedule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate

/** Full-screen editor for a subtask: title, long text, deadline, done and its own attachments. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubtaskEditScreen(vm: PlannerViewModel, taskId: Long, subtaskId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val parent by remember(taskId) { vm.observeTask(taskId) }.collectAsState(initial = null)

    // Becomes non-zero once the subtask exists (immediately when editing, on first save/attachment when new).
    var id by rememberSaveable { mutableStateOf(subtaskId) }
    var loaded by rememberSaveable { mutableStateOf(subtaskId == 0L) }
    var original by remember { mutableStateOf<Subtask?>(null) }
    var title by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var deadline by rememberSaveable { mutableStateOf<Long?>(null) }
    var deadlineMinutes by rememberSaveable { mutableStateOf<Int?>(null) }
    var pickTime by remember { mutableStateOf(false) }
    var done by rememberSaveable { mutableStateOf(false) }
    var recurrenceJson by rememberSaveable { mutableStateOf<String?>(null) }
    // Like tasks, a new subtask starts with a "1 day before" reminder.
    var reminders by rememberSaveable { mutableStateOf(if (subtaskId == 0L) listOf(1440) else listOf()) }
    val recurrence = remember(recurrenceJson) { decodeRecurrence(recurrenceJson) }
    var pickDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var postponing by remember { mutableStateOf(false) }
    var deletingAttachment by remember { mutableStateOf<Attachment?>(null) }

    LaunchedEffect(subtaskId) {
        if (subtaskId == 0L) return@LaunchedEffect
        val s = vm.observeSubtask(subtaskId).first() ?: return@LaunchedEffect
        original = s
        if (!loaded) {
            title = s.title; text = s.description; deadline = s.deadlineEpochDay; done = s.done
            deadlineMinutes = s.deadlineMinutes
            recurrenceJson = s.recurrence?.encode()
            reminders = vm.getSubtaskReminders(subtaskId).map { it.minutesBefore }.sorted()
            loaded = true
        }
    }
    val attachments by remember(id) {
        if (id == 0L) flowOf(emptyList()) else vm.observeSubtaskAttachments(id)
    }.collectAsState(initial = emptyList())

    fun draft() = (original ?: Subtask(taskId = taskId, title = "")).copy(
        id = id, title = title.trim(), description = text.trim(), deadlineEpochDay = deadline, done = done,
        recurrence = if (deadline == null) null else recurrence,
        deadlineMinutes = if (deadline == null) null else deadlineMinutes,
    )

    /** Attachments need a subtask id: create the subtask if it doesn't exist yet (never as done — Save handles that). */
    suspend fun ensureSaved(): Long? {
        if (id != 0L) return id
        if (title.isBlank()) {
            Toast.makeText(context, "Give the subtask a title first", Toast.LENGTH_SHORT).show()
            return null
        }
        val first = draft().copy(done = false)
        val savedId = vm.saveSubtaskNow(first, reminders)
        id = savedId
        original = first.copy(id = savedId)
        return savedId
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (subtaskId == 0L) "New subtask" else "Edit subtask") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (id != 0L) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete subtask") }
                    TextButton(enabled = loaded && title.isNotBlank(), onClick = { vm.saveSubtask(draft(), reminders) { onBack() } }) {
                        Text("Save")
                    }
                },
            )
        },
    ) { padding ->
        if (!loaded) {
            Box(Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            parent?.task?.let { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(Color(t.colorArgb), CircleShape))
                    Text("  Part of: ${t.title}", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                text, { text = it }, label = { Text("Text") },
                minLines = 8,
                modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.Center,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = { pickDate = true }) {
                    Icon(Icons.Default.Event, null)
                    Text(" " + (deadline?.let { formatDate(LocalDate.ofEpochDay(it)) } ?: "Deadline (optional)"))
                }
                if (deadline != null) {
                    OutlinedButton(onClick = { pickTime = true }) {
                        Icon(Icons.Default.Schedule, null)
                        Text(" " + (deadlineMinutes?.let(::formatTime) ?: "All day"))
                    }
                    if (deadlineMinutes != null) {
                        TextButton(onClick = { deadlineMinutes = null }) { Text("All day") }
                    }
                    IconButton(onClick = { deadline = null; deadlineMinutes = null; recurrenceJson = null }) {
                        Icon(Icons.Default.Close, "Clear deadline")
                    }
                    // Postpone applies right away to the saved subtask (unsaved edits to the date would be ambiguous).
                    val stored = original
                    if (id != 0L && stored != null && !stored.done &&
                        stored.deadlineEpochDay == deadline && stored.deadlineMinutes == deadlineMinutes
                    ) {
                        TextButton(onClick = { postponing = true }) {
                            Icon(Icons.Default.Snooze, null); Text(" Postpone")
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().toggleable(done, role = Role.Checkbox) { done = it },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = done, onCheckedChange = null)
                Text(if (recurrence != null) "  Done (moves to the next occurrence on save)" else "  Done",
                    style = MaterialTheme.typography.bodyLarge)
            }

            Text("Reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp))
            RemindersEditor(
                reminders = reminders,
                hasDeadline = deadline != null,
                allDay = deadlineMinutes == null,
                onChange = { reminders = it },
            )

            Text("Repeat", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp))
            RecurrenceEditor(
                rule = recurrence,
                anchor = deadline?.let(LocalDate::ofEpochDay),
                onNeedAnchor = { LocalDate.now().also { deadline = it.toEpochDay() } },
                onChange = { recurrenceJson = it?.encode() },
            )

            Text("Attachments (${attachments.size})", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            AttachmentButtons(vm, enabled = title.isNotBlank() || id != 0L) {
                ensureSaved()?.let { AttachTarget(taskId, it) }
            }
            if (id == 0L) {
                Text("Adding a file saves the subtask.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            attachments.forEach { a ->
                AttachmentRow(a, vm.storage.fileFor(a), onOpen = { openAttachment(context, vm, a) },
                    onDelete = { deletingAttachment = a })
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (postponing) {
        original?.let { stored ->
            PostponeSubtaskDialog(stored, onDismiss = { postponing = false }) { by ->
                vm.postponeSubtask(stored.id, by) { updated ->
                    original = updated
                    deadline = updated.deadlineEpochDay
                    deadlineMinutes = updated.deadlineMinutes
                }
            }
        }
    }
    if (pickTime) {
        TimePickerModal(deadlineMinutes?.let { java.time.LocalTime.of(it / 60, it % 60) }, onDismiss = { pickTime = false }) {
            deadlineMinutes = it.hour * 60 + it.minute
        }
    }
    if (pickDate) {
        DatePickerModal(deadline?.let(LocalDate::ofEpochDay), onDismiss = { pickDate = false }) { deadline = it.toEpochDay() }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete subtask?",
            text = "\"${title.ifBlank { "Untitled" }}\" and its ${attachments.size} attachment(s) will be deleted.",
            onDismiss = { confirmDelete = false },
            onConfirm = { vm.deleteSubtask(draft()); onBack() },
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
}
