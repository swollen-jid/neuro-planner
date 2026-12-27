package com.neuroplanner.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.neuroplanner.data.Frequency
import com.neuroplanner.data.MonthlyMode
import com.neuroplanner.data.Recurrence
import com.neuroplanner.ui.components.DatePickerModal
import com.neuroplanner.ui.components.dayName
import com.neuroplanner.ui.components.describe
import com.neuroplanner.ui.components.formatDate
import com.neuroplanner.ui.components.monthName
import com.neuroplanner.ui.components.ordinalWord
import java.time.LocalDate
import java.time.format.TextStyle

/**
 * Edits a repeat rule. [anchor] is the task's deadline (first occurrence); defaults are derived from it.
 * Choosing a repeat while there is no deadline calls [onNeedAnchor] so the caller can set one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecurrenceEditor(
    rule: Recurrence?,
    anchor: LocalDate?,
    onNeedAnchor: () -> LocalDate,
    onChange: (Recurrence?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Picker(
            label = rule?.let { frequencyLabel(it.frequency) } ?: "Does not repeat",
            options = listOf<Frequency?>(null) + Frequency.entries,
            optionLabel = { it?.let(::frequencyLabel) ?: "Does not repeat" },
            leading = { Icon(Icons.Default.Repeat, null) },
        ) { f ->
            onChange(f?.let { Recurrence.defaultFor(it, anchor ?: onNeedAnchor()) })
        }
        if (rule == null) return@Column

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Every")
            var text by remember(rule.frequency) { mutableStateOf(rule.interval.toString()) }
            OutlinedTextField(
                value = text,
                onValueChange = { v ->
                    text = v.filter(Char::isDigit).take(3)
                    text.toIntOrNull()?.takeIf { it > 0 }?.let { onChange(rule.copy(interval = it)) }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(72.dp),
            )
            Text(unitLabel(rule.frequency, rule.interval))
        }

        when (rule.frequency) {
            Frequency.DAILY -> Unit
            Frequency.WEEKLY -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..7).forEach { d ->
                    val on = d in rule.weekdays
                    FilterChip(
                        selected = on,
                        onClick = {
                            val next = if (on) rule.weekdays - d else rule.weekdays + d
                            if (next.isNotEmpty()) onChange(rule.copy(weekdays = next.sorted()))
                        },
                        label = { Text(dayName(d, TextStyle.SHORT)) },
                    )
                }
            }
            Frequency.MONTHLY -> Column {
                Choice(rule.monthlyMode == MonthlyMode.DAY_OF_MONTH, { onChange(rule.copy(monthlyMode = MonthlyMode.DAY_OF_MONTH)) }) {
                    Text("On day ")
                    Picker("${rule.dayOfMonth}", (1..31).toList(), { "$it" }) {
                        onChange(rule.copy(monthlyMode = MonthlyMode.DAY_OF_MONTH, dayOfMonth = it))
                    }
                }
                Choice(rule.monthlyMode == MonthlyMode.WEEKDAY_OF_MONTH, { onChange(rule.copy(monthlyMode = MonthlyMode.WEEKDAY_OF_MONTH)) }) {
                    Text("On the ")
                    Picker(ordinalWord(rule.weekOfMonth), listOf(1, 2, 3, 4, -1), ::ordinalWord) {
                        onChange(rule.copy(monthlyMode = MonthlyMode.WEEKDAY_OF_MONTH, weekOfMonth = it))
                    }
                    Text(" ")
                    Picker(dayName(rule.weekday), (1..7).toList(), { dayName(it) }) {
                        onChange(rule.copy(monthlyMode = MonthlyMode.WEEKDAY_OF_MONTH, weekday = it))
                    }
                }
                Choice(rule.monthlyMode == MonthlyMode.LAST_DAY, { onChange(rule.copy(monthlyMode = MonthlyMode.LAST_DAY)) }) {
                    Text("On the last day of the month")
                }
            }
            Frequency.YEARLY -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text("On ")
                Picker(monthName(rule.month), (1..12).toList(), { monthName(it) }) { onChange(rule.copy(month = it)) }
                Text(" ")
                Picker("${rule.dayOfMonth}", (1..31).toList(), { "$it" }) { onChange(rule.copy(dayOfMonth = it)) }
            }
        }

        var pickUntil by remember { mutableStateOf(false) }
        Text("Ends", style = MaterialTheme.typography.labelLarge)
        Choice(rule.untilEpochDay == null, { onChange(rule.copy(untilEpochDay = null)) }) { Text("Never") }
        Choice(rule.untilEpochDay != null, { pickUntil = true }) {
            Text("On " + (rule.untilEpochDay?.let { formatDate(LocalDate.ofEpochDay(it)) } ?: "a date…"))
        }
        if (pickUntil) {
            DatePickerModal(
                rule.untilEpochDay?.let(LocalDate::ofEpochDay) ?: (anchor ?: LocalDate.now()).plusMonths(3),
                onDismiss = { pickUntil = false },
            ) { onChange(rule.copy(untilEpochDay = it.toEpochDay())) }
        }

        Text(rule.describe(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun Choice(selected: Boolean, onSelect: () -> Unit, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Row(Modifier, verticalAlignment = Alignment.CenterVertically) { Text(" "); content() }
    }
}

@Composable
private fun <T> Picker(
    label: String,
    options: List<T>,
    optionLabel: (T) -> String,
    leading: (@Composable () -> Unit)? = null,
    onPick: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { open = true },
            label = { Text(label) },
            leadingIcon = leading,
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(text = { Text(optionLabel(o)) }, onClick = { onPick(o); open = false })
            }
        }
    }
}

private fun frequencyLabel(f: Frequency) = when (f) {
    Frequency.DAILY -> "Daily"
    Frequency.WEEKLY -> "Weekly"
    Frequency.MONTHLY -> "Monthly"
    Frequency.YEARLY -> "Yearly"
}

private fun unitLabel(f: Frequency, n: Int): String {
    val unit = when (f) {
        Frequency.DAILY -> "day"; Frequency.WEEKLY -> "week"; Frequency.MONTHLY -> "month"; Frequency.YEARLY -> "year"
    }
    return if (n == 1) unit else "${unit}s"
}
