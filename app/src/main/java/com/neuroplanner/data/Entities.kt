package com.neuroplanner.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@Serializable
@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val colorArgb: Int,
    /** Deadline day as [LocalDate.toEpochDay]; null = no deadline. */
    val deadlineEpochDay: Long? = null,
    /** Optional deadline time as minutes after midnight; null = all-day. */
    val deadlineMinutes: Int? = null,
    val urgent: Boolean = false,
    val important: Boolean = false,
    val completed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** Repeat rule; null = one-off task. Requires a deadline (the current occurrence). */
    val recurrence: Recurrence? = null,
) {
    val deadlineDate: LocalDate? get() = deadlineEpochDay?.let(LocalDate::ofEpochDay)
    val deadlineTime: LocalTime? get() = deadlineMinutes?.let { LocalTime.of(it / 60, it % 60) }

    /** The moment reminders are counted back from: deadline time, or 09:00 for all-day deadlines. */
    fun deadlineMoment(): LocalDateTime? =
        deadlineDate?.atTime(deadlineTime ?: LocalTime.of(DEFAULT_REMINDER_HOUR, 0))

    companion object {
        const val DEFAULT_REMINDER_HOUR = 9
    }
}

@Serializable
@Entity(
    tableName = "subtasks",
    foreignKeys = [ForeignKey(
        entity = Task::class, parentColumns = ["id"], childColumns = ["taskId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("taskId")],
)
data class Subtask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val title: String,
    val description: String = "",
    val deadlineEpochDay: Long? = null,
    val done: Boolean = false,
    val position: Int = 0,
    /** Repeat rule; requires a deadline (the current occurrence). Ticking it off moves it to the next one. */
    val recurrence: Recurrence? = null,
    /** Optional time as minutes after midnight; null = all-day. */
    val deadlineMinutes: Int? = null,
) {
    val deadlineDate: LocalDate? get() = deadlineEpochDay?.let(LocalDate::ofEpochDay)
    val deadlineTime: LocalTime? get() = deadlineMinutes?.let { LocalTime.of(it / 60, it % 60) }

    /** The moment reminders count back from: the subtask's time, or 09:00 when it is all-day. */
    fun deadlineMoment(): LocalDateTime? =
        deadlineDate?.atTime(deadlineTime ?: LocalTime.of(Task.DEFAULT_REMINDER_HOUR, 0))
}

@Serializable
@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class Tag(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Serializable
@Entity(
    tableName = "task_tags",
    primaryKeys = ["taskId", "tagId"],
    foreignKeys = [
        ForeignKey(Task::class, ["id"], ["taskId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Tag::class, ["id"], ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("tagId")],
)
data class TaskTagCrossRef(val taskId: Long, val tagId: Long)

@Serializable
@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(Task::class, ["id"], ["taskId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Subtask::class, ["id"], ["subtaskId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("taskId"), Index("subtaskId")],
)
data class Attachment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    /** File name inside the app's private attachments directory. */
    val storedName: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val addedAt: Long = System.currentTimeMillis(),
    /** Set when the file belongs to a subtask (taskId is still the parent task). */
    val subtaskId: Long? = null,
) {
    val isImage: Boolean get() = mimeType.startsWith("image/")
}

@Serializable
@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(Task::class, ["id"], ["taskId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Subtask::class, ["id"], ["subtaskId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("taskId"), Index("subtaskId")],
)
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    /** How long before the deadline moment to notify. 0 = at the deadline. */
    val minutesBefore: Int,
    /** Set when this reminder is for a subtask (taskId is still the parent task). */
    val subtaskId: Long? = null,
)

@Serializable
@Entity(tableName = "notes")
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val colorArgb: Int,
    val updatedAt: Long = System.currentTimeMillis(),
)

data class TaskFull(
    @Embedded val task: Task,
    @Relation(parentColumn = "id", entityColumn = "taskId")
    val subtasks: List<Subtask>,
    @Relation(
        parentColumn = "id", entityColumn = "id",
        associateBy = Junction(TaskTagCrossRef::class, parentColumn = "taskId", entityColumn = "tagId"),
    )
    val tags: List<Tag>,
    @Relation(parentColumn = "id", entityColumn = "taskId")
    val attachments: List<Attachment>,
    @Relation(parentColumn = "id", entityColumn = "taskId")
    val reminders: List<Reminder>,
) {
    val sortedSubtasks: List<Subtask> get() = subtasks.sortedWith(compareBy({ it.position }, { it.id }))
    val taskAttachments: List<Attachment> get() = attachments.filter { it.subtaskId == null }
    fun attachmentsOf(subtaskId: Long): List<Attachment> = attachments.filter { it.subtaskId == subtaskId }
    val taskReminders: List<Reminder> get() = reminders.filter { it.subtaskId == null }
    fun remindersOf(subtaskId: Long): List<Reminder> = reminders.filter { it.subtaskId == subtaskId }
}
