package com.neuroplanner.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PlannerDao {
    // Tasks
    @Transaction
    @Query("SELECT * FROM tasks")
    fun observeTasks(): Flow<List<TaskFull>>

    @Transaction
    @Query("SELECT * FROM tasks WHERE id = :id")
    fun observeTask(id: Long): Flow<TaskFull?>

    @Transaction
    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getTask(id: Long): TaskFull?

    @Transaction
    @Query("SELECT * FROM tasks")
    suspend fun getAllTasks(): List<TaskFull>

    @Insert
    suspend fun insertTask(task: Task): Long

    @Update
    suspend fun updateTask(task: Task)

    @Query("UPDATE tasks SET completed = :completed WHERE id = :id")
    suspend fun setTaskCompleted(id: Long, completed: Boolean)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTask(id: Long)

    // Subtasks
    @Insert
    suspend fun insertSubtask(subtask: Subtask): Long

    @Update
    suspend fun updateSubtask(subtask: Subtask)

    @Delete
    suspend fun deleteSubtask(subtask: Subtask)

    @Query("SELECT * FROM subtasks WHERE id = :id")
    fun observeSubtask(id: Long): Flow<Subtask?>

    @Query("SELECT * FROM subtasks WHERE id = :id")
    suspend fun getSubtask(id: Long): Subtask?

    @Query("SELECT * FROM attachments WHERE subtaskId = :subtaskId ORDER BY addedAt")
    fun observeSubtaskAttachments(subtaskId: Long): Flow<List<Attachment>>

    @Query("SELECT * FROM attachments WHERE subtaskId = :subtaskId")
    suspend fun getSubtaskAttachments(subtaskId: Long): List<Attachment>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM subtasks WHERE taskId = :taskId")
    suspend fun nextSubtaskPosition(taskId: Long): Int

    // Tags
    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE")
    fun observeTags(): Flow<List<Tag>>

    @Query("SELECT * FROM tags WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findTag(name: String): Tag?

    @Insert
    suspend fun insertTag(tag: Tag): Long

    @Update
    suspend fun updateTag(tag: Tag)

    @Delete
    suspend fun deleteTag(tag: Tag)

    @Query("DELETE FROM task_tags WHERE taskId = :taskId")
    suspend fun clearTaskTags(taskId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTaskTags(refs: List<TaskTagCrossRef>)

    // Reminders
    @Query("SELECT * FROM reminders")
    suspend fun getAllReminders(): List<Reminder>

    /** Removes the task's own reminders (not those of its subtasks). */
    @Query("DELETE FROM reminders WHERE taskId = :taskId AND subtaskId IS NULL")
    suspend fun clearReminders(taskId: Long)

    @Query("SELECT * FROM reminders WHERE subtaskId = :subtaskId ORDER BY minutesBefore")
    suspend fun getSubtaskReminders(subtaskId: Long): List<Reminder>

    @Query("DELETE FROM reminders WHERE subtaskId = :subtaskId")
    suspend fun clearSubtaskReminders(subtaskId: Long)

    @Insert
    suspend fun insertReminders(reminders: List<Reminder>)

    // Attachments
    @Insert
    suspend fun insertAttachment(attachment: Attachment): Long

    @Delete
    suspend fun deleteAttachment(attachment: Attachment)

    // Notes
    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun observeNotes(): Flow<List<Note>>

    @Insert
    suspend fun insertNote(note: Note): Long

    @Update
    suspend fun updateNote(note: Note)

    @Delete
    suspend fun deleteNote(note: Note)

    // Backup
    @Query("SELECT * FROM tasks") suspend fun rawTasks(): List<Task>
    @Query("SELECT * FROM subtasks") suspend fun rawSubtasks(): List<Subtask>
    @Query("SELECT * FROM tags") suspend fun rawTags(): List<Tag>
    @Query("SELECT * FROM task_tags") suspend fun rawTaskTags(): List<TaskTagCrossRef>
    @Query("SELECT * FROM attachments") suspend fun rawAttachments(): List<Attachment>
    @Query("SELECT * FROM notes") suspend fun rawNotes(): List<Note>

    @Insert suspend fun insertTasks(items: List<Task>)
    @Insert suspend fun insertSubtasks(items: List<Subtask>)
    @Insert suspend fun insertTags(items: List<Tag>)
    @Insert suspend fun insertAttachments(items: List<Attachment>)
    @Insert suspend fun insertNotes(items: List<Note>)

    @Query("DELETE FROM tasks") suspend fun clearTasks()
    @Query("DELETE FROM tags") suspend fun clearTags()
    @Query("DELETE FROM notes") suspend fun clearNotes()
}
