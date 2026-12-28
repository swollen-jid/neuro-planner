package com.neuroplanner.data

import android.net.Uri
import androidx.room.withTransaction
import com.neuroplanner.reminders.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

class PlannerRepository(
    private val db: AppDatabase,
    val storage: AttachmentStorage,
    private val scheduler: ReminderScheduler,
) {
    private val dao = db.dao()

    val tasks = dao.observeTasks()
    val tags = dao.observeTags()
    val notes = dao.observeNotes()

    fun observeTask(id: Long) = dao.observeTask(id)
    suspend fun getTask(id: Long) = dao.getTask(id)
    suspend fun allTasks() = dao.getAllTasks()

    /** Inserts or updates [task] with its tags and reminders, and reschedules its notifications. Returns the id. */
    suspend fun saveTask(task: Task, tagIds: Set<Long>, reminderMinutes: List<Int>): Long {
        val existing = dao.getTask(task.id)
        existing?.let { scheduler.cancel(it.reminders) }
        // Snap a repeating task onto its schedule only when the deadline or rule changed, so a postponed
        // occurrence stays where it was put when other fields are edited.
        val old = existing?.task
        val task = if (old == null || old.deadlineEpochDay != task.deadlineEpochDay || old.recurrence != task.recurrence) {
            alignToRule(task)
        } else task
        val id = db.withTransaction {
            val id = if (task.id == 0L) dao.insertTask(task) else task.id.also { dao.updateTask(task) }
            dao.clearTaskTags(id)
            dao.insertTaskTags(tagIds.map { TaskTagCrossRef(id, it) })
            dao.clearReminders(id)
            dao.insertReminders(reminderMinutes.distinct().map { Reminder(taskId = id, minutesBefore = it) })
            id
        }
        dao.getTask(id)?.let(scheduler::schedule)
        return id
    }

    /** A recurring task's deadline must be an occurrence: move it to the first one on or after the chosen date. */
    private fun alignToRule(task: Task): Task {
        val rule = task.recurrence ?: return task
        val date = task.deadlineDate ?: return task.copy(recurrence = null)
        return task.copy(deadlineEpochDay = rule.firstOnOrAfter(date).toEpochDay())
    }

    /**
     * Marks a task done or not done. Completing a recurring task instead moves it to its next occurrence
     * (subtasks reset and shifted along); returns that date, or null if the task was simply completed.
     */
    suspend fun setTaskCompleted(id: Long, completed: Boolean): LocalDate? {
        val full = dao.getTask(id) ?: return null
        val task = full.task
        val rule = task.recurrence
        val deadline = task.deadlineDate
        if (completed && rule != null && deadline != null) {
            val next = rule.nextAfter(deadline)
            if (rule.allows(next)) {
                val shift = next.toEpochDay() - deadline.toEpochDay()
                scheduler.cancel(full.reminders)
                db.withTransaction {
                    dao.updateTask(task.copy(deadlineEpochDay = next.toEpochDay(), completed = false))
                    full.subtasks.forEach {
                        val shifted = it.deadlineDate?.plusDays(shift)
                        // Repeating subtasks stay on their own schedule: snap to their next matching day.
                        val newDeadline = shifted?.let { d -> it.recurrence?.firstOnOrAfter(d) ?: d }
                        dao.updateSubtask(it.copy(done = false, deadlineEpochDay = newDeadline?.toEpochDay()))
                    }
                }
                dao.getTask(id)?.let(scheduler::schedule)
                return next
            }
        }
        dao.setTaskCompleted(id, completed)
        dao.getTask(id)?.let { full ->
            if (completed) scheduler.cancel(full.reminders) else scheduler.schedule(full)
        }
        return null
    }

    /** Pushes the task's deadline later (see [postponedDeadline]) and re-registers its reminders. Returns the updated task. */
    suspend fun postponeTask(id: Long, by: Postpone): Task? {
        val full = dao.getTask(id) ?: return null
        val (day, minutes) = postponedDeadline(full.task, by, LocalDateTime.now())
        val updated = full.task.copy(deadlineEpochDay = day, deadlineMinutes = minutes)
        scheduler.cancel(full.reminders)
        dao.updateTask(updated)
        dao.getTask(id)?.let(scheduler::schedule)
        return updated
    }

    suspend fun deleteTask(id: Long) {
        val full = dao.getTask(id) ?: return
        scheduler.cancel(full.reminders)
        withContext(Dispatchers.IO) { full.attachments.forEach(storage::delete) }
        dao.deleteTask(id)
    }

    // Subtasks
    fun observeSubtask(id: Long) = dao.observeSubtask(id)
    fun observeSubtaskAttachments(subtaskId: Long) = dao.observeSubtaskAttachments(subtaskId)

    /** Inserts or updates; returns the subtask's id. */
    suspend fun saveSubtask(subtask: Subtask, reminderMinutes: List<Int>? = null): Long =
        saveSubtaskWithResult(subtask, reminderMinutes).first

    suspend fun getSubtaskReminders(subtaskId: Long) = dao.getSubtaskReminders(subtaskId)

    /** Runs [change] with the task's alarms cancelled first and re-registered afterwards. */
    private suspend fun <T> rescheduling(taskId: Long, change: suspend () -> T): T {
        dao.getTask(taskId)?.let { scheduler.cancel(it.reminders) }
        val result = change()
        dao.getTask(taskId)?.let(scheduler::schedule)
        return result
    }

    /**
     * Inserts or updates a subtask. A repeating subtask's deadline is aligned to its rule, and saving it as done
     * moves it to the next occurrence instead (still not done). Returns the id and that next date, if any.
     */
    suspend fun saveSubtaskWithResult(subtask: Subtask, reminderMinutes: List<Int>? = null): Pair<Long, LocalDate?> =
        rescheduling(subtask.taskId) { saveSubtaskInternal(subtask, reminderMinutes) }

    /** [reminderMinutes] replaces the subtask's reminders; null keeps them (e.g. ticking it off). */
    private suspend fun saveSubtaskInternal(subtask: Subtask, reminderMinutes: List<Int>?): Pair<Long, LocalDate?> {
        var s = subtask
        var next: LocalDate? = null
        val rule = s.recurrence
        val deadline = s.deadlineDate
        if (deadline == null) s = s.copy(recurrence = null, deadlineMinutes = null)
        if (rule != null && deadline != null) {
            // Snap onto the schedule only when the deadline or rule changed; a postponed occurrence stays put,
            // and ticking it off continues from where it is (so no occurrence is skipped).
            val stored = if (s.id != 0L) dao.getSubtask(s.id) else null
            val changed = stored == null || stored.deadlineEpochDay != s.deadlineEpochDay || stored.recurrence != rule
            val current = if (changed) rule.firstOnOrAfter(deadline) else deadline
            s = s.copy(deadlineEpochDay = current.toEpochDay())
            if (s.done) {
                val following = rule.nextAfter(current)
                if (rule.allows(following)) {
                    s = s.copy(done = false, deadlineEpochDay = following.toEpochDay())
                    next = following
                }
            }
        }
        val id = db.withTransaction {
            val id = if (s.id == 0L) {
                dao.insertSubtask(s.copy(position = dao.nextSubtaskPosition(s.taskId)))
            } else {
                dao.updateSubtask(s)
                s.id
            }
            if (reminderMinutes != null) {
                dao.clearSubtaskReminders(id)
                dao.insertReminders(reminderMinutes.distinct().map { Reminder(taskId = s.taskId, minutesBefore = it, subtaskId = id) })
            }
            id
        }
        return id to next
    }

    /** Pushes a subtask's deadline later (see [postponedMoment]). Returns the updated subtask. */
    suspend fun postponeSubtask(id: Long, by: Postpone): Subtask? {
        val sub = dao.getSubtask(id) ?: return null
        val (date, minutes) = postponedMoment(sub.deadlineDate, sub.deadlineMinutes, by, LocalDateTime.now())
        val updated = sub.copy(deadlineEpochDay = date.toEpochDay(), deadlineMinutes = minutes)
        rescheduling(sub.taskId) { dao.updateSubtask(updated) }
        return updated
    }

    suspend fun deleteSubtask(subtask: Subtask) {
        val files = dao.getSubtaskAttachments(subtask.id)
        rescheduling(subtask.taskId) { dao.deleteSubtask(subtask) } // attachment and reminder rows cascade
        withContext(Dispatchers.IO) { files.forEach(storage::delete) }
    }

    // Tags
    /** Returns the id of the tag with this name, creating it if needed. */
    suspend fun ensureTag(name: String): Long {
        val clean = name.trim()
        return dao.findTag(clean)?.id ?: dao.insertTag(Tag(name = clean))
    }

    suspend fun renameTag(tag: Tag, name: String) = dao.updateTag(tag.copy(name = name.trim()))
    suspend fun deleteTag(tag: Tag) = dao.deleteTag(tag)

    // Attachments
    suspend fun addAttachment(taskId: Long, subtaskId: Long?, uri: Uri) {
        val attachment = withContext(Dispatchers.IO) { storage.importUri(taskId, uri) }
        dao.insertAttachment(attachment.copy(subtaskId = subtaskId))
    }

    suspend fun addPhoto(taskId: Long, subtaskId: Long?, file: File) {
        if (file.length() > 0) dao.insertAttachment(storage.attachmentForPhoto(taskId, file).copy(subtaskId = subtaskId))
        else file.delete()
    }

    suspend fun deleteAttachment(attachment: Attachment) {
        dao.deleteAttachment(attachment)
        withContext(Dispatchers.IO) { storage.delete(attachment) }
    }

    // Notes
    suspend fun saveNote(note: Note) {
        val stamped = note.copy(updatedAt = System.currentTimeMillis())
        if (note.id == 0L) dao.insertNote(stamped) else dao.updateNote(stamped)
    }

    suspend fun deleteNote(note: Note) = dao.deleteNote(note)

    suspend fun rescheduleAllReminders() {
        dao.getAllTasks().forEach(scheduler::schedule)
    }
}
