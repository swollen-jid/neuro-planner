package com.neuroplanner.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import android.widget.Toast
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.neuroplanner.widget.CalendarWidgetReceiver
import com.neuroplanner.widget.TasksWidgetReceiver
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neuroplanner.NeuroPlannerApp
import com.neuroplanner.data.Tag
import com.neuroplanner.ui.PlannerViewModel
import com.neuroplanner.ui.components.ConfirmDialog
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: PlannerViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as NeuroPlannerApp
    val tags by vm.tags.collectAsStateWithLifecycle()

    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    var renaming by remember { mutableStateOf<Tag?>(null) }
    var deleting by remember { mutableStateOf<Tag?>(null) }

    var notificationsAllowed by remember { mutableStateOf(true) }
    var exactAllowed by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        notificationsAllowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        exactAllowed = app.scheduler.canScheduleExact()
        onPauseOrDispose { }
    }
    val scope = rememberCoroutineScope()
    fun pinWidget(receiver: Class<out GlanceAppWidgetReceiver>) {
        scope.launch {
            val supported = GlanceAppWidgetManager(context).requestPinGlanceAppWidget(receiver)
            if (!supported) {
                Toast.makeText(context, "Your launcher doesn't support this — long-press the home screen and choose Widgets.", Toast.LENGTH_LONG).show()
            }
        }
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsAllowed = it
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(vm::export)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingImport = uri
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Header("Backup")
            Text("Export saves all tasks, subtasks, tags, reminders, notes and attachments into a single .zip file. " +
                "Import replaces everything currently in the app with the contents of a backup.",
                style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { exportLauncher.launch("neuro-planner-backup-${LocalDate.now()}.zip") }) {
                    Icon(Icons.Default.Upload, null); Text(" Export")
                }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }) {
                    Icon(Icons.Default.Download, null); Text(" Import")
                }
            }

            HorizontalDivider()
            Header("Notifications")
            if (!notificationsAllowed) {
                Text("Notifications are blocked, so reminders cannot be shown.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text("Allow notifications")
                }
            } else {
                Text("Notifications are allowed.", style = MaterialTheme.typography.bodyMedium)
            }
            if (!exactAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Text("Exact alarms are off: reminders may arrive a few minutes late.",
                    style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                    )
                }) { Text("Allow exact reminders") }
            }

            HorizontalDivider()
            Header("Alert sounds")
            AlertSoundSettings()

            HorizontalDivider()
            Header("Home screen widgets")
            Text("Calendar shows task deadlines for the month; Tasks lists open tasks. Tapping a task opens it.",
                style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pinWidget(CalendarWidgetReceiver::class.java) }) { Text("Add Calendar") }
                OutlinedButton(onClick = { pinWidget(TasksWidgetReceiver::class.java) }) { Text("Add Tasks") }
            }

            HorizontalDivider()
            Header("Tags")
            if (tags.isEmpty()) {
                Text("No tags yet. Add them while editing a task.", style = MaterialTheme.typography.bodyMedium)
            }
            tags.forEach { tag ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("#${tag.name}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { renaming = tag }) { Icon(Icons.Default.Edit, "Rename tag") }
                    IconButton(onClick = { deleting = tag }) { Icon(Icons.Default.Delete, "Delete tag") }
                }
            }
        }
    }

    pendingImport?.let { uri ->
        ConfirmDialog(
            title = "Replace all data?",
            text = "Everything currently in Neuro Planner will be replaced by the backup. Consider exporting first.",
            confirmLabel = "Import",
            onDismiss = { pendingImport = null },
            onConfirm = { vm.import(uri) },
        )
    }
    deleting?.let { tag ->
        ConfirmDialog(
            title = "Delete tag?",
            text = "#${tag.name} will be removed from all tasks.",
            onDismiss = { deleting = null },
            onConfirm = { vm.deleteTag(tag) },
        )
    }
    renaming?.let { tag ->
        var name by remember(tag.id) { mutableStateOf(tag.name) }
        val clash = tags.any { it.id != tag.id && it.name.equals(name.trim(), ignoreCase = true) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename tag") },
            text = {
                OutlinedTextField(name, { name = it }, singleLine = true, isError = clash,
                    supportingText = { if (clash) Text("A tag with this name exists") })
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && !clash, onClick = { vm.renameTag(tag, name); renaming = null }) {
                    Text("Save")
                }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary)
}
