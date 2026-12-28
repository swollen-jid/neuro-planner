package com.neuroplanner.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.neuroplanner.ui.components.reminderLabel

/** Reminder offsets offered in the menu (minutes before the deadline). */
val ReminderPresets = listOf(0, 60, 3 * 60, 1440, 2 * 1440, 7 * 1440)

/** Reminder chips with an "Add reminder" menu; shared by the task and subtask editors. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemindersEditor(reminders: List<Int>, hasDeadline: Boolean, allDay: Boolean, onChange: (List<Int>) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!hasDeadline) {
            Text("Reminders fire relative to the deadline — set one to enable them.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (allDay) {
            Text("All-day deadline: reminders count back from 09:00 on the deadline day.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            reminders.sorted().forEach { m ->
                InputChip(
                    selected = false,
                    onClick = { onChange(reminders - m) },
                    label = { Text(reminderLabel(m)) },
                    leadingIcon = { Icon(Icons.Default.Notifications, null) },
                    trailingIcon = { Icon(Icons.Default.Close, "Remove reminder") },
                )
            }
            Box {
                AssistChip(onClick = { menu = true }, label = { Text("Add reminder") },
                    leadingIcon = { Icon(Icons.Default.Add, null) })
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    ReminderPresets.filter { it !in reminders }.forEach { m ->
                        DropdownMenuItem(text = { Text(reminderLabel(m)) }, onClick = { onChange(reminders + m); menu = false })
                    }
                    DropdownMenuItem(text = { Text("Custom…") }, onClick = { menu = false; custom = true })
                }
            }
        }
    }
    if (custom) {
        CustomReminderDialog(onDismiss = { custom = false }) { m -> if (m !in reminders) onChange(reminders + m) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
