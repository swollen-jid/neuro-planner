package com.neuroplanner.ui.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.neuroplanner.data.Postpone
import com.neuroplanner.data.Subtask
import com.neuroplanner.data.Task
import com.neuroplanner.data.postponedMoment
import com.neuroplanner.ui.components.formatDateTime
import com.neuroplanner.data.postponedDeadline
import com.neuroplanner.ui.components.DatePickerModal
import com.neuroplanner.ui.components.formatDeadline
import java.time.LocalDate
import java.time.LocalDateTime

/** Lets the user push [task]'s deadline later; each option shows where the deadline would land. */
@Composable
fun PostponeDialog(task: Task, onDismiss: () -> Unit, onPostpone: (Postpone) -> Unit) {
    val now = remember { LocalDateTime.now() }
    val options = buildList {
        if (task.deadlineMinutes != null) addAll(HourOptions)
        addAll(DayOptions)
    }
    PostponeDialogContent(
        title = task.title,
        current = formatDeadline(task),
        options = options,
        preview = { by ->
            val (day, minutes) = postponedDeadline(task, by, now)
            formatDeadline(task.copy(deadlineEpochDay = day, deadlineMinutes = minutes))
        },
        pickFrom = task.deadlineDate,
        onDismiss = onDismiss,
        onPostpone = onPostpone,
    )
}

/** Subtask version: hour options only when the subtask has a time. */
@Composable
fun PostponeSubtaskDialog(subtask: Subtask, onDismiss: () -> Unit, onPostpone: (Postpone) -> Unit) {
    val now = remember { LocalDateTime.now() }
    PostponeDialogContent(
        title = subtask.title,
        current = subtask.deadlineDate?.let { formatDateTime(it, subtask.deadlineMinutes) } ?: "no deadline",
        options = if (subtask.deadlineMinutes != null) HourOptions + DayOptions else DayOptions,
        preview = { by ->
            val (date, minutes) = postponedMoment(subtask.deadlineDate, subtask.deadlineMinutes, by, now)
            formatDateTime(date, minutes)
        },
        pickFrom = subtask.deadlineDate,
        onDismiss = onDismiss,
        onPostpone = onPostpone,
    )
}

private val HourOptions = listOf(
    "+1 hour" to Postpone.Hours(1),
    "+3 hours" to Postpone.Hours(3),
)

private val DayOptions = listOf(
    "+1 day" to Postpone.Days(1),
    "+3 days" to Postpone.Days(3),
    "+1 week" to Postpone.Days(7),
)

@Composable
private fun PostponeDialogContent(
    title: String,
    current: String,
    options: List<Pair<String, Postpone>>,
    preview: (Postpone) -> String,
    pickFrom: LocalDate?,
    onDismiss: () -> Unit,
    onPostpone: (Postpone) -> Unit,
) {
    var pickDate by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Snooze, null) },
        title = { Text("Postpone \"$title\"") },
        text = {
            Column {
                Text("Now due $current", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                options.forEach { (label, by) ->
                    Option(label, preview(by)) { onPostpone(by); onDismiss() }
                }
                Row(
                    Modifier.fillMaxWidth().clickable { pickDate = true }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Event, null)
                    Text("  Pick a date…", style = MaterialTheme.typography.bodyLarge)
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (pickDate) {
        DatePickerModal(
            initial = maxOf(pickFrom ?: LocalDate.now(), LocalDate.now()).plusDays(1),
            onDismiss = { pickDate = false },
        ) { onPostpone(Postpone.ToDate(it)); onDismiss() }
    }
}

@Composable
private fun Option(label: String, result: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(result, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
}
