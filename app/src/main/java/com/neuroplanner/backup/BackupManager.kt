package com.neuroplanner.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.neuroplanner.data.AppDatabase
import com.neuroplanner.data.Attachment
import com.neuroplanner.data.AttachmentStorage
import com.neuroplanner.data.Note
import com.neuroplanner.data.Reminder
import com.neuroplanner.data.Subtask
import com.neuroplanner.data.Tag
import com.neuroplanner.data.Task
import com.neuroplanner.data.TaskTagCrossRef
import com.neuroplanner.reminders.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupData(
    val formatVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val tasks: List<Task>,
    val subtasks: List<Subtask>,
    val tags: List<Tag>,
    val taskTags: List<TaskTagCrossRef>,
    val attachments: List<Attachment>,
    val reminders: List<Reminder>,
    val notes: List<Note>,
)

/**
 * Backup format: a ZIP containing `data.json` plus every attachment under `attachments/`.
 * Import replaces all current data.
 */
class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val storage: AttachmentStorage,
    private val scheduler: ReminderScheduler,
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }
    private val dao = db.dao()

    suspend fun export(target: Uri): Int = withContext(Dispatchers.IO) {
        val data = BackupData(
            tasks = dao.rawTasks(),
            subtasks = dao.rawSubtasks(),
            tags = dao.rawTags(),
            taskTags = dao.rawTaskTags(),
            attachments = dao.rawAttachments(),
            reminders = dao.getAllReminders(),
            notes = dao.rawNotes(),
        )
        val out = context.contentResolver.openOutputStream(target, "wt")
            ?: error("Cannot write to the selected file")
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(DATA_ENTRY))
            zip.write(json.encodeToString(BackupData.serializer(), data).toByteArray())
            zip.closeEntry()
            for (a in data.attachments) {
                val file = storage.fileFor(a)
                if (!file.exists()) continue
                zip.putNextEntry(ZipEntry(ATTACHMENT_PREFIX + a.storedName))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        data.tasks.size
    }

    suspend fun import(source: Uri): BackupData = withContext(Dispatchers.IO) {
        // Unpack into a staging dir first so a broken file leaves current data untouched.
        val staging = File(context.cacheDir, "import_staging").apply { deleteRecursively(); mkdirs() }
        var data: BackupData? = null
        val input = context.contentResolver.openInputStream(source) ?: error("Cannot open the selected file")
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                when {
                    entry.name == DATA_ENTRY ->
                        data = json.decodeFromString(BackupData.serializer(), zip.readBytes().decodeToString())
                    entry.name.startsWith(ATTACHMENT_PREFIX) && !entry.isDirectory -> {
                        // Only keep the bare file name to rule out path traversal.
                        val name = File(entry.name).name
                        File(staging, name).outputStream().use { zip.copyTo(it) }
                    }
                }
            }
        }
        val backup = data ?: error("Not a Neuro Planner backup (data.json missing)")

        scheduler.cancel(dao.getAllReminders())
        db.withTransaction {
            dao.clearTasks() // cascades to subtasks, task tags, attachments, reminders
            dao.clearTags()
            dao.clearNotes()
            dao.insertTasks(backup.tasks)
            dao.insertSubtasks(backup.subtasks)
            dao.insertTags(backup.tags)
            dao.insertTaskTags(backup.taskTags)
            dao.insertAttachments(backup.attachments)
            dao.insertReminders(backup.reminders)
            dao.insertNotes(backup.notes)
        }
        storage.dir.listFiles()?.forEach { it.delete() }
        staging.listFiles()?.forEach { it.renameTo(File(storage.dir, it.name)) }
        staging.deleteRecursively()
        dao.getAllTasks().forEach(scheduler::schedule)
        backup
    }

    private companion object {
        const val DATA_ENTRY = "data.json"
        const val ATTACHMENT_PREFIX = "attachments/"
    }
}
