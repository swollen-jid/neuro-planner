package com.neuroplanner.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.neuroplanner.data.Task
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neuroplanner.ui.PlannerViewModel
import com.neuroplanner.ui.components.FilterBar

@Composable
fun TaskListScreen(vm: PlannerViewModel, onOpenTask: (Long) -> Unit, modifier: Modifier = Modifier) {
    val tasks by vm.filteredTasks.collectAsStateWithLifecycle()
    val all by vm.allTasks.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    var postponing by remember { mutableStateOf<Task?>(null) }

    Column(modifier.fillMaxSize()) {
        FilterBar(filter, tags, onChange = { vm.filter.value = it }, modifier = Modifier.padding(vertical = 4.dp))
        if (tasks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (all.isEmpty()) "No tasks yet.\nTap + to create your first task."
                    else "No tasks match the current filters.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(tasks, key = { it.task.id }) { full ->
                    TaskCard(
                        full,
                        onClick = { onOpenTask(full.task.id) },
                        onToggleDone = { vm.setCompleted(full.task.id, it) },
                        modifier = Modifier.animateItem(),
                        onLongClick = { if (!full.task.completed) postponing = full.task },
                    )
                }
            }
        }
    }
    postponing?.let { t ->
        PostponeDialog(t, onDismiss = { postponing = null }) { vm.postpone(t.id, it) }
    }
}
