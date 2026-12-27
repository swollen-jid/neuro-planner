package com.neuroplanner.ui.focus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neuroplanner.focus.FocusPhase
import com.neuroplanner.focus.PomodoroController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import com.neuroplanner.NeuroPlannerApp
import com.neuroplanner.alerts.AlertKind
import com.neuroplanner.alerts.AlertSound
import java.util.Locale

private val BreakColor = Color(0xFF43A047)

@Composable
fun FocusScreen(controller: PomodoroController, modifier: Modifier = Modifier) {
    val s by controller.state.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var editDurations by remember { mutableStateOf(false) }
    val app = LocalContext.current.applicationContext as NeuroPlannerApp

    LaunchedEffect(s.running, s.endAt) {
        now = System.currentTimeMillis()
        while (s.running) {
            delay(200)
            now = System.currentTimeMillis()
            if (now >= s.endAt && controller.onPhaseFinished()) {
                app.appScope.launch { AlertSound.play(app, AlertKind.FOCUS) }
            }
        }
    }

    val remaining = s.remaining(now)
    val total = s.durationMs().coerceAtLeast(1)
    val progress = (remaining.toFloat() / total).coerceIn(0f, 1f)
    val work = s.phase == FocusPhase.WORK
    val accent = if (work) MaterialTheme.colorScheme.primary else BreakColor
    val track = MaterialTheme.colorScheme.surfaceVariant

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(selected = work, onClick = { if (!work) controller.switchTo(FocusPhase.WORK) },
                shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Focus · ${s.workMinutes} min") }
            SegmentedButton(selected = !work, onClick = { if (work) controller.switchTo(FocusPhase.BREAK) },
                shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Break · ${s.breakMinutes} min") }
        }

        Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 18.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawArc(accent, -90f, 360f * progress, false, Offset(inset, inset), arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(formatClock(remaining), fontSize = 64.sp, fontWeight = FontWeight.Light)
                Text(
                    when {
                        s.running && work -> "Focus"
                        s.running -> "Break"
                        remaining < total -> "Paused"
                        else -> if (work) "Ready to focus" else "Ready for a break"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedIconButton(onClick = controller::reset, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Default.Replay, "Reset")
            }
            FilledIconButton(
                onClick = { if (s.running) controller.pause() else controller.start() },
                modifier = Modifier.size(88.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = accent),
            ) {
                Icon(if (s.running) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (s.running) "Pause" else "Start", Modifier.size(44.dp),
                    tint = if (work) MaterialTheme.colorScheme.onPrimary else Color.White)
            }
            OutlinedIconButton(onClick = { controller.switchTo() }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Default.SkipNext, if (work) "Skip to break" else "Skip to focus")
            }
        }

        val sessions = s.sessionsToday()
        Text(
            if (sessions == 0) "No focus sessions completed today yet"
            else "🍅".repeat(sessions.coerceAtMost(12)) + "\n$sessions focus session${if (sessions == 1) "" else "s"} today",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )

        TextButton(onClick = { editDurations = true }) {
            Icon(Icons.Default.Tune, null)
            Text("  Durations: ${s.workMinutes} / ${s.breakMinutes} min")
        }
        Spacer(Modifier.height(16.dp))
    }

    if (editDurations) {
        DurationsDialog(s.workMinutes, s.breakMinutes, onDismiss = { editDurations = false }) { w, b ->
            controller.setDurations(w, b)
        }
    }
}

private fun formatClock(ms: Long): String {
    val totalSec = (ms + 999) / 1000 // round up so it shows 25:00 at start and 00:01 just before the end
    return String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60)
}

@Composable
private fun DurationsDialog(work: Int, brk: Int, onDismiss: () -> Unit, onSave: (Int, Int) -> Unit) {
    var w by remember { mutableStateOf(work.toString()) }
    var b by remember { mutableStateOf(brk.toString()) }
    val wv = w.toIntOrNull()?.takeIf { it in 1..180 }
    val bv = b.toIntOrNull()?.takeIf { it in 1..60 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Timer durations") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(w, { w = it.filter(Char::isDigit).take(3) }, label = { Text("Focus (minutes)") },
                    singleLine = true, isError = wv == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(b, { b = it.filter(Char::isDigit).take(2) }, label = { Text("Break (minutes)") },
                    singleLine = true, isError = bv == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                TextButton(onClick = { w = "25"; b = "5" }) { Text("Restore 25 / 5") }
            }
        },
        confirmButton = {
            TextButton(enabled = wv != null && bv != null, onClick = { onSave(wv!!, bv!!); onDismiss() }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
