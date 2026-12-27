package com.neuroplanner.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neuroplanner.data.Note
import com.neuroplanner.ui.PlannerViewModel
import com.neuroplanner.ui.components.ColorPicker
import com.neuroplanner.ui.theme.NoteColors

private val NoteInk = Color(0xFF2B2B2B)

@Composable
fun NotesScreen(vm: PlannerViewModel, editing: Note?, onEdit: (Note?) -> Unit, modifier: Modifier = Modifier) {
    val notes by vm.notes.collectAsStateWithLifecycle()

    if (notes.isEmpty()) {
        Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text("No notes yet.\nTap + to stick a quick note.", textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        }
    } else {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(160.dp),
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
        ) {
            items(notes, key = { it.id }) { note ->
                Text(
                    note.text,
                    color = NoteInk,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 12,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp)
                        .shadow(3.dp, RoundedCornerShape(2.dp))
                        .background(Color(note.colorArgb), RoundedCornerShape(2.dp))
                        .clickable { onEdit(note) }
                        .padding(14.dp),
                )
            }
        }
    }

    editing?.let { note ->
        NoteDialog(
            initial = note,
            onDismiss = { onEdit(null) },
            onSave = { vm.saveNote(it); onEdit(null) },
            onDelete = { vm.deleteNote(note); onEdit(null) },
        )
    }
}

@Composable
private fun NoteDialog(initial: Note, onDismiss: () -> Unit, onSave: (Note) -> Unit, onDelete: () -> Unit) {
    var text by rememberSaveable(initial.id) { mutableStateOf(initial.text) }
    var color by rememberSaveable(initial.id) { mutableStateOf(initial.colorArgb) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(color),
        title = { Text(if (initial.id == 0L) "New note" else "Edit note", color = NoteInk) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    text, { text = it }, minLines = 5, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Write something…") },
                    // Paper colours are always light, so use dark ink regardless of the app theme.
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = NoteInk,
                        unfocusedTextColor = NoteInk,
                        cursorColor = NoteInk,
                        focusedBorderColor = NoteInk,
                        unfocusedBorderColor = NoteInk.copy(alpha = 0.5f),
                        focusedPlaceholderColor = NoteInk.copy(alpha = 0.6f),
                        unfocusedPlaceholderColor = NoteInk.copy(alpha = 0.6f),
                        selectionColors = TextSelectionColors(handleColor = NoteInk, backgroundColor = NoteInk.copy(alpha = 0.25f)),
                    ),
                )
                ColorPicker(NoteColors, color, onSelect = { color = it }, ringColor = NoteInk)
                if (initial.id != 0L) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, null, tint = Color(0xFFB71C1C))
                        Text(" Delete note", color = Color(0xFFB71C1C))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { onSave(initial.copy(text = text.trim(), colorArgb = color)) }) {
                Text("Save", color = NoteInk)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = NoteInk) } },
    )
}

fun newNote() = Note(text = "", colorArgb = NoteColors.first())
