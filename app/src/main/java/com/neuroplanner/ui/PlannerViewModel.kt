package com.neuroplanner.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neuroplanner.NeuroPlannerApp
import com.neuroplanner.data.Attachment
import com.neuroplanner.data.Note
import com.neuroplanner.data.Subtask
import com.neuroplanner.data.Tag
import com.neuroplanner.data.Task
import com.neuroplanner.data.TaskFull
import com.neuroplanner.ui.components.TaskFilter
import com.neuroplanner.ui.components.formatDate
import com.neuroplanner.ui.components.formatDateTime
import com.neuroplanner.ui.components.formatDeadline
import com.neuroplanner.data.Postpone
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** Activity-scoped ViewModel shared by all screens; the filter is shared between list and calendar. */
class PlannerViewModel(private val app: NeuroPlannerApp) : ViewModel() {
    private val repo = app.repository
    val storage get() = repo.storage

    val filter = MutableStateFlow(TaskFilter())

    val allTasks: StateFlow<List<TaskFull>> =
        repo.tasks.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val filteredTasks: StateFlow<List<TaskFull>> =
        combine(allTasks, filter) { tasks, f -> tasks.filter(f::matches).sortedWith(taskOrder) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val tags: StateFlow<List<Tag>> = repo.tags.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val notes: StateFlow<List<Note>> = repo.notes.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun observeTask(id: Long) = repo.observeTask(id)

    private fun launch(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: Exception) {
            _messages.send("Error: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun saveTask(task: Task, tagIds: Set<Long>, newTagNames: List<String>, reminders: List<Int>, onSaved: (Long) -> Unit) =
        launch {
            val allTagIds = tagIds + newTagNames.filter { it.isNotBlank() }.map { repo.ensureTag(it) }
            onSaved(repo.saveTask(task, allTagIds, reminders))
        }

    fun setCompleted(id: Long, done: Boolean) = launch {
        repo.setTaskCompleted(id, done)?.let { next -> _messages.send("Done — next occurrence ${formatDate(next)}") }
    }
    fun deleteTask(id: Long) = launch { repo.deleteTask(id) }

    fun postponeSubtask(id: Long, by: Postpone, onDone: (Subtask) -> Unit = {}) = launch {
        repo.postponeSubtask(id, by)?.let { sub ->
            _messages.send("\"${sub.title}\" postponed to ${formatDateTime(sub.deadlineDate!!, sub.deadlineMinutes)}")
            onDone(sub)
        }
    }

    fun postpone(id: Long, by: Postpone) = launch {
        repo.postponeTask(id, by)?.let { _messages.send("Postponed to ${formatDeadline(it)}") }
    }

    fun saveSubtask(subtask: Subtask, reminderMinutes: List<Int>? = null, onSaved: (Long) -> Unit = {}) = launch {
        val (id, next) = repo.saveSubtaskWithResult(subtask, reminderMinutes)
        next?.let { _messages.send("Subtask done — next occurrence ${formatDate(it)}") }
        onSaved(id)
    }
    suspend fun saveSubtaskNow(subtask: Subtask, reminderMinutes: List<Int>? = null): Long = repo.saveSubtask(subtask, reminderMinutes)
    suspend fun getSubtaskReminders(subtaskId: Long) = repo.getSubtaskReminders(subtaskId)
    fun observeSubtask(id: Long) = repo.observeSubtask(id)
    fun observeSubtaskAttachments(subtaskId: Long) = repo.observeSubtaskAttachments(subtaskId)
    fun deleteSubtask(subtask: Subtask) = launch { repo.deleteSubtask(subtask) }

    fun renameTag(tag: Tag, name: String) = launch { repo.renameTag(tag, name) }
    fun deleteTag(tag: Tag) = launch {
        repo.deleteTag(tag)
        filter.value = filter.value.copy(tagIds = filter.value.tagIds - tag.id)
    }

    fun addAttachments(taskId: Long, subtaskId: Long?, uris: List<Uri>) =
        launch { uris.forEach { repo.addAttachment(taskId, subtaskId, it) } }
    fun addPhoto(taskId: Long, subtaskId: Long?, file: File) = launch { repo.addPhoto(taskId, subtaskId, file) }
    fun deleteAttachment(a: Attachment) = launch { repo.deleteAttachment(a) }

    fun saveNote(note: Note) = launch { repo.saveNote(note) }
    fun deleteNote(note: Note) = launch { repo.deleteNote(note) }

    fun export(uri: Uri) = launch {
        val n = app.backupManager.export(uri)
        _messages.send("Exported $n tasks")
    }

    fun import(uri: Uri) = launch {
        val data = app.backupManager.import(uri)
        filter.value = TaskFilter()
        _messages.send("Imported ${data.tasks.size} tasks and ${data.notes.size} notes")
    }

    companion object {
        /** Not done first, then urgent+important, urgent, important, then by nearest deadline. */
        val taskOrder: Comparator<TaskFull> = compareBy<TaskFull>(
            { it.task.completed },
            { !(it.task.urgent && it.task.important) },
            { !it.task.urgent },
            { !it.task.important },
            { it.task.deadlineEpochDay ?: Long.MAX_VALUE },
            { it.task.deadlineMinutes ?: Int.MAX_VALUE },
            { -it.task.createdAt },
        )
    }
}
