package com.neuroplanner.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neuroplanner.data.Task
import com.neuroplanner.data.decodeRecurrence
import com.neuroplanner.data.encode
import com.neuroplanner.ui.PlannerViewModel
import com.neuroplanner.ui.components.ColorPicker
import com.neuroplanner.ui.components.DatePickerModal
import com.neuroplanner.ui.components.TimePickerModal
import com.neuroplanner.ui.components.formatDate
import com.neuroplanner.ui.components.reminderLabel
import com.neuroplanner.ui.theme.TaskColors
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val ReminderPresets = listOf(0, 60, 3 * 60, 1440, 2 * 1440, 7 * 1440)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditScreen(
    vm: PlannerViewModel,
    taskId: Long,
    initialDate: LocalDate?,
    onBack: () -> Unit,
    onSaved: (id: Long, isNew: Boolean) -> Unit,
) {
    val allTags by vm.tags.collectAsStateWithLifecycle()

    var initialized by rememberSaveable { mutableStateOf(taskId == 0L) }
    var original by remember { mutableStateOf<Task?>(null) }
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf(TaskColors[5]) }
    var deadline by rememberSaveable { mutableStateOf(initialDate?.toEpochDay()) }
    var deadlineMinutes by rememberSaveable { mutableStateOf<Int?>(null) }
    var urgent by rememberSaveable { mutableStateOf(false) }
    var important by rememberSaveable { mutableStateOf(false) }
    var tagIds by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var newTags by rememberSaveable { mutableStateOf(listOf<String>()) }
    var recurrenceJson by rememberSaveable { mutableStateOf<String?>(null) }
    val recurrence = remember(recurrenceJson) { decodeRecurrence(recurrenceJson) }
    var reminders by rememberSaveable { mutableStateOf(if (taskId == 0L) listOf(1440) else listOf()) }

    LaunchedEffect(taskId) {
        if (taskId == 0L) return@LaunchedEffect
        val full = vm.observeTask(taskId).first() ?: return@LaunchedEffect
        original = full.task
        if (!initialized) {
            val t = full.task
            title = t.title; description = t.description; color = t.colorArgb
            deadline = t.deadlineEpochDay; deadlineMinutes = t.deadlineMinutes
            urgent = t.urgent; important = t.important
            tagIds = full.tags.map { it.id }
            reminders = full.reminders.map { it.minutesBefore }.sorted()
            recurrenceJson = t.recurrence?.encode()
            initialized = true
        }
    }

    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var reminderMenu by remember { mutableStateOf(false) }
    var customReminder by remember { mutableStateOf(false) }
    var tagInput by rememberSaveable { mutableStateOf("") }

    fun addTagFromInput() {
        val name = tagInput.trim().removePrefix("#").trim()
        if (name.isEmpty()) return
        val existing = allTags.firstOrNull { it.name.equals(name, ignoreCase = true) }
        when {
            existing != null -> if (existing.id !in tagIds) tagIds = tagIds + existing.id
            newTags.none { it.equals(name, ignoreCase = true) } -> newTags = newTags + name
        }
        tagInput = ""
    }

    val canSave = initialized && title.isNotBlank()
    fun save() {
        addTagFromInput()
        val base = original ?: Task(title = "", colorArgb = color)
        val task = base.copy(
            title = title.trim(), description = description.trim(), colorArgb = color,
            deadlineEpochDay = deadline, deadlineMinutes = if (deadline == null) null else deadlineMinutes,
            urgent = urgent, important = important,
            recurrence = if (deadline == null) null else recurrence,
        )
        vm.saveTask(task, tagIds.toSet(), newTags, reminders) { id -> onSaved(id, taskId == 0L) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (taskId == 0L) "New task" else "Edit task") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { TextButton(onClick = ::save, enabled = canSave) { Text("Save") } },
            )
        },
    ) { padding ->
        if (!initialized) {
            Box(Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(description, { description = it }, label = { Text("Text") }, minLines = 8,
                modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp))

            Section("Priority")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = !urgent, onClick = { urgent = false },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Not urgent") }
                SegmentedButton(selected = urgent, onClick = { urgent = true },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Urgent") }
            }
            Row(
                Modifier.fillMaxWidth().toggleable(value = important, role = Role.Switch) { important = it },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Important", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = important, onCheckedChange = null)
            }

            Section("Colour")
            ColorPicker(TaskColors, color, onSelect = { color = it })

            Section("Deadline")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickDate = true }) {
                    Icon(Icons.Default.Event, null)
                    Text(" " + (deadline?.let { formatDate(LocalDate.ofEpochDay(it)) } ?: "No deadline"))
                }
                if (deadline != null) {
                    OutlinedButton(onClick = { pickTime = true }) {
                        Icon(Icons.Default.Schedule, null)
                        Text(" " + (deadlineMinutes?.let { minutesToTime(it).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)) } ?: "All day"))
                    }
                    IconButton(onClick = { deadline = null; deadlineMinutes = null; recurrenceJson = null }) {
                        Icon(Icons.Default.Close, "Clear deadline")
                    }
                }
            }
            if (deadline != null && deadlineMinutes != null) {
                TextButton(onClick = { deadlineMinutes = null }) { Text("Make it all-day") }
            }

            Section("Repeat")
            RecurrenceEditor(
                rule = recurrence,
                anchor = deadline?.let(LocalDate::ofEpochDay),
                onNeedAnchor = { LocalDate.now().also { deadline = it.toEpochDay() } },
                onChange = { recurrenceJson = it?.encode() },
            )
            if (recurrence != null) {
                Text("Ticking the task off moves it to the next occurrence and resets its subtasks. " +
                    "The deadline is moved to the first matching day if needed.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Section("Reminders")
            if (deadline == null) {
                Text("Reminders fire relative to the deadline — set one to enable them.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (deadlineMinutes == null) {
                Text("All-day deadline: reminders count back from 09:00 on the deadline day.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                reminders.sorted().forEach { m ->
                    InputChip(
                        selected = false,
                        onClick = { reminders = reminders - m },
                        label = { Text(reminderLabel(m)) },
                        leadingIcon = { Icon(Icons.Default.Notifications, null) },
                        trailingIcon = { Icon(Icons.Default.Close, "Remove reminder") },
                    )
                }
                Box {
                    AssistChip(onClick = { reminderMenu = true }, label = { Text("Add reminder") },
                        leadingIcon = { Icon(Icons.Default.Add, null) })
                    DropdownMenu(expanded = reminderMenu, onDismissRequest = { reminderMenu = false }) {
                        ReminderPresets.filter { it !in reminders }.forEach { m ->
                            DropdownMenuItem(text = { Text(reminderLabel(m)) },
                                onClick = { reminders = reminders + m; reminderMenu = false })
                        }
                        DropdownMenuItem(text = { Text("Custom…") },
                            onClick = { reminderMenu = false; customReminder = true })
                    }
                }
            }

            Section("Tags")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                allTags.forEach { tag ->
                    val on = tag.id in tagIds
                    FilterChip(selected = on, onClick = { tagIds = if (on) tagIds - tag.id else tagIds + tag.id },
                        label = { Text("#${tag.name}") })
                }
                newTags.forEach { name ->
                    FilterChip(selected = true, onClick = { newTags = newTags - name },
                        label = { Text("#$name (new)") })
                }
            }
            OutlinedTextField(
                tagInput, { tagInput = it },
                label = { Text("Add tag") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { addTagFromInput() }),
                trailingIcon = {
                    IconButton(onClick = ::addTagFromInput, enabled = tagInput.isNotBlank()) {
                        Icon(Icons.Default.Add, "Add tag")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (taskId == 0L) {
                Text("Subtasks and attachments can be added after saving.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (pickDate) {
        DatePickerModal(deadline?.let(LocalDate::ofEpochDay), onDismiss = { pickDate = false }) {
            deadline = it.toEpochDay()
        }
    }
    if (pickTime) {
        TimePickerModal(deadlineMinutes?.let(::minutesToTime), onDismiss = { pickTime = false }) {
            deadlineMinutes = it.hour * 60 + it.minute
        }
    }
    if (customReminder) {
        CustomReminderDialog(onDismiss = { customReminder = false }) { m ->
            if (m !in reminders) reminders = reminders + m
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
}

private fun minutesToTime(m: Int): LocalTime = LocalTime.of(m / 60, m % 60)

@Composable
private fun CustomReminderDialog(onDismiss: () -> Unit, onAdd: (Int) -> Unit) {
    var amount by rememberSaveable { mutableStateOf("1") }
    var unit by rememberSaveable { mutableStateOf(1440) }
    val units = listOf(1 to "minutes", 60 to "hours", 1440 to "days", 7 * 1440 to "weeks")
    val value = amount.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(amount, { amount = it.filter(Char::isDigit).take(4) }, singleLine = true,
                    label = { Text("Amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    units.forEach { (m, label) ->
                        FilterChip(selected = unit == m, onClick = { unit = m }, label = { Text(label) })
                    }
                }
                Text("before the deadline")
            }
        },
        confirmButton = {
            TextButton(enabled = value != null && value > 0, onClick = { onAdd(value!! * unit); onDismiss() }) {
                Text("Add")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
