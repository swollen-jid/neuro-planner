package com.neuroplanner.ui.tasks

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.neuroplanner.data.Attachment
import com.neuroplanner.ui.PlannerViewModel
import com.neuroplanner.ui.components.formatSize
import kotlinx.coroutines.launch
import java.io.File

/** Where new attachments go: the task, and optionally one of its subtasks. */
data class AttachTarget(val taskId: Long, val subtaskId: Long? = null)

/**
 * "Add files" / "Take photo" buttons. [resolveTarget] runs after the user has picked something, so a
 * not-yet-saved subtask can be saved at that moment; return null to discard the pick.
 */
@Composable
fun AttachmentButtons(
    vm: PlannerViewModel,
    enabled: Boolean = true,
    resolveTarget: suspend () -> AttachTarget?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingPhotoPath by rememberSaveable { mutableStateOf<String?>(null) }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            resolveTarget()?.let { vm.addAttachments(it.taskId, it.subtaskId, uris) }
        }
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingPhotoPath?.let(::File)
        pendingPhotoPath = null
        if (file != null) scope.launch {
            val target = if (ok) resolveTarget() else null
            if (target != null) vm.addPhoto(target.taskId, target.subtaskId, file) else file.delete()
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(enabled = enabled, onClick = { pickFiles.launch(arrayOf("*/*")) }) {
            Icon(Icons.Default.AttachFile, null); Text(" Add files")
        }
        OutlinedButton(enabled = enabled, onClick = {
            val file = vm.storage.newPhotoFile()
            pendingPhotoPath = file.absolutePath
            try {
                takePhoto.launch(vm.storage.uriForFile(file))
            } catch (e: ActivityNotFoundException) {
                pendingPhotoPath = null
                Toast.makeText(context, "No camera app available", Toast.LENGTH_SHORT).show()
            }
        }) {
            Icon(Icons.Default.PhotoCamera, null); Text(" Take photo")
        }
    }
}

fun openAttachment(context: Context, vm: PlannerViewModel, a: Attachment) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(vm.storage.uriFor(a), a.mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent.createChooser(intent, a.displayName))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No app can open this file", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun AttachmentRow(a: Attachment, file: File, onOpen: () -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (a.isImage) {
                    AsyncImage(model = file, contentDescription = a.displayName,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(a.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${formatSize(a.sizeBytes)} · ${a.mimeType}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Remove attachment") }
        }
    }
}
