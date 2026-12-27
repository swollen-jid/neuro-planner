package com.neuroplanner.ui.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.neuroplanner.alerts.AlertKind
import com.neuroplanner.alerts.AlertSettings
import com.neuroplanner.alerts.AlertSound
import kotlinx.coroutines.launch

/** Result of the system sound picker: [picked] is null when "None" was chosen. */
private data class PickedSound(val picked: Uri?)

private class PickSystemSound : ActivityResultContract<Uri?, PickedSound?>() {
    override fun createIntent(context: Context, input: Uri?) = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Alert sound")
        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_NOTIFICATION_URI)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, input)

    @Suppress("DEPRECATION")
    override fun parseResult(resultCode: Int, intent: Intent?): PickedSound? =
        if (resultCode == Activity.RESULT_OK) PickedSound(intent?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI))
        else null
}

@Composable
fun AlertSoundSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(AlertSound.load(context)) }
    var pickingFor by remember { mutableStateOf(AlertKind.REMINDER) }

    fun update(new: AlertSettings) {
        settings = new
        AlertSound.save(context, new)
    }
    fun setSound(kind: AlertKind, uri: Uri?) = update(
        if (kind == AlertKind.REMINDER) settings.copy(reminderSound = uri) else settings.copy(focusSound = uri)
    )

    val systemPicker = rememberLauncherForActivityResult(PickSystemSound()) { result ->
        result?.let { setSound(pickingFor, it.picked) }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            // Keep access to the file across restarts.
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            setSound(pickingFor, uri)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(AlertKind.REMINDER to "Task reminders", AlertKind.FOCUS to "Focus timer").forEach { (kind, label) ->
            val uri = settings.soundFor(kind)
            Column {
                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(" " + AlertSound.title(context, uri), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    IconButton(enabled = uri != null, onClick = {
                        uri?.let { scope.launch { AlertSound.play(context, it, settings) } }
                    }) { Icon(Icons.Default.PlayArrow, "Play $label sound") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickingFor = kind; systemPicker.launch(uri) }) { Text("Choose sound") }
                    TextButton(onClick = { pickingFor = kind; filePicker.launch(arrayOf("audio/*")) }) { Text("From file…") }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().toggleable(settings.overrideSilent, role = Role.Switch) {
                update(settings.copy(overrideSilent = it))
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Always play, even in silent mode", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Plays as an alarm at the volume below, ignoring silent/vibrate mode and phone volume. " +
                        "Your alarm volume is restored afterwards. Do Not Disturb lets it through if alarms are allowed there (the default).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = settings.overrideSilent, onCheckedChange = null)
        }
        if (settings.overrideSilent) {
            var volume by remember { mutableStateOf(settings.volumePercent.toFloat()) }
            Text("Alert volume: ${volume.toInt()}%", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = volume,
                onValueChange = { volume = it },
                onValueChangeFinished = { update(settings.copy(volumePercent = volume.toInt())) },
                valueRange = 5f..100f,
            )
        }
    }
}
