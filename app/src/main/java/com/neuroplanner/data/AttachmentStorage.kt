package com.neuroplanner.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

/** Attachments are copied into app-private storage so they survive the source file being moved or deleted. */
class AttachmentStorage(private val context: Context) {

    val dir: File get() = File(context.filesDir, "attachments").apply { mkdirs() }

    fun fileFor(attachment: Attachment) = File(dir, attachment.storedName)

    fun uriFor(attachment: Attachment): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", fileFor(attachment))

    /** Creates an empty file for the camera to write into. */
    fun newPhotoFile(): File = File(dir, "photo_${UUID.randomUUID()}.jpg")

    fun uriForFile(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /** Copies [uri] into storage; returns an unsaved Attachment row (taskId set). */
    fun importUri(taskId: Long, uri: Uri): Attachment {
        val resolver = context.contentResolver
        var name: String? = null
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    name = c.getString(0)
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        val mime = resolver.getType(uri) ?: guessMime(name) ?: "application/octet-stream"
        val ext = name?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() && it.length <= 10 }
            ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        val stored = UUID.randomUUID().toString() + (ext?.let { ".$it" } ?: "")
        val target = File(dir, stored)
        resolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Cannot open $uri" }
            target.outputStream().use { input.copyTo(it) }
        }
        return Attachment(
            taskId = taskId,
            storedName = stored,
            displayName = name ?: stored,
            mimeType = mime,
            sizeBytes = if (size >= 0) size else target.length(),
        )
    }

    fun attachmentForPhoto(taskId: Long, file: File) = Attachment(
        taskId = taskId,
        storedName = file.name,
        displayName = file.name,
        mimeType = "image/jpeg",
        sizeBytes = file.length(),
    )

    fun delete(attachment: Attachment) {
        fileFor(attachment).delete()
    }

    private fun guessMime(name: String?): String? =
        name?.substringAfterLast('.', "")?.lowercase()
            ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
}
