package com.neuroplanner.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.AssistChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.neuroplanner.data.Tag
import com.neuroplanner.data.TaskFull

enum class TriFilter { ANY, YES, NO }

data class TaskFilter(
    val urgent: TriFilter = TriFilter.ANY,
    val important: TriFilter = TriFilter.ANY,
    val tagIds: Set<Long> = emptySet(),
    val showCompleted: Boolean = false,
) {
    val isActive: Boolean
        get() = urgent != TriFilter.ANY || important != TriFilter.ANY || tagIds.isNotEmpty()

    fun matches(full: TaskFull): Boolean {
        val t = full.task
        if (!showCompleted && t.completed) return false
        if (!urgent.accepts(t.urgent)) return false
        if (!important.accepts(t.important)) return false
        // A task matches if it has any of the selected tags.
        if (tagIds.isNotEmpty() && full.tags.none { it.id in tagIds }) return false
        return true
    }

    private fun TriFilter.accepts(value: Boolean) = when (this) {
        TriFilter.ANY -> true
        TriFilter.YES -> value
        TriFilter.NO -> !value
    }
}

/** Horizontally scrolling chip row for filtering by urgency, importance, tags and completion. */
@Composable
fun FilterBar(
    filter: TaskFilter,
    tags: List<Tag>,
    onChange: (TaskFilter) -> Unit,
    modifier: Modifier = Modifier,
    showCompletedToggle: Boolean = true,
) {
    Row(
        modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TriChip("Urgent", "Not urgent", filter.urgent) { onChange(filter.copy(urgent = it)) }
        TriChip("Important", "Not important", filter.important) { onChange(filter.copy(important = it)) }
        tags.forEach { tag ->
            val on = tag.id in filter.tagIds
            FilterChip(
                selected = on,
                onClick = {
                    onChange(filter.copy(tagIds = if (on) filter.tagIds - tag.id else filter.tagIds + tag.id))
                },
                label = { Text("#${tag.name}") },
            )
        }
        if (showCompletedToggle) {
            FilterChip(
                selected = filter.showCompleted,
                onClick = { onChange(filter.copy(showCompleted = !filter.showCompleted)) },
                label = { Text("Show done") },
            )
        }
        if (filter.isActive) {
            AssistChip(
                onClick = { onChange(TaskFilter(showCompleted = filter.showCompleted)) },
                label = { Text("Clear") },
                leadingIcon = { Icon(Icons.Default.Close, null) },
            )
        }
    }
}

@Composable
private fun TriChip(yesLabel: String, noLabel: String, value: TriFilter, onChange: (TriFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = value != TriFilter.ANY,
            onClick = { open = true },
            label = {
                Text(
                    when (value) {
                        TriFilter.ANY -> "$yesLabel: any"
                        TriFilter.YES -> yesLabel
                        TriFilter.NO -> noLabel
                    }
                )
            },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(TriFilter.ANY to "Any", TriFilter.YES to yesLabel, TriFilter.NO to noLabel).forEach { (v, l) ->
                DropdownMenuItem(text = { Text(l) }, onClick = { onChange(v); open = false })
            }
        }
    }
}
