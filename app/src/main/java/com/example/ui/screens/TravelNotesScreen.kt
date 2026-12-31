package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material.icons.rounded.Emergency
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TravelNoteEntity
import com.example.data.local.TripEntity
import com.example.data.notes.NoteTemplate
import com.example.data.notes.TravelNoteCatalog
import com.example.ui.theme.positiveContainerColor
import com.example.ui.theme.positiveContentColor
import com.example.ui.theme.warningContainerColor
import com.example.ui.theme.warningContentColor
import kotlinx.coroutines.launch
import java.util.Locale

private const val FILTER_ALL = "ALL"
private const val FILTER_PINNED = "PINNED"

@Composable
fun TravelNotesScreen(
    activeTrip: TripEntity?,
    notes: List<TravelNoteEntity>,
    onBack: () -> Unit,
    onSaveNote: (category: String, title: String, content: String, referenceCode: String, isPinned: Boolean, existingId: Long) -> Unit,
    onTogglePinned: (Long, Boolean) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onExportText: suspend () -> String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var search by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var showEditorSheet by rememberSaveable { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<TravelNoteEntity?>(null) }
    var pendingTemplate by remember { mutableStateOf<NoteTemplate?>(null) }

    val pinnedCount = remember(notes) { notes.count { it.isPinned } }

    val filteredNotes = remember(notes, search, selectedFilter) {
        val q = search.trim().lowercase(Locale.US)
        notes.filter { note ->
            val filterOk = when (selectedFilter) {
                FILTER_ALL -> true
                FILTER_PINNED -> note.isPinned
                else -> note.category == selectedFilter
            }
            val qOk = q.isEmpty() ||
                note.title.lowercase(Locale.US).contains(q) ||
                note.content.lowercase(Locale.US).contains(q) ||
                note.referenceCode.lowercase(Locale.US).contains(q) ||
                note.category.lowercase(Locale.US).contains(q)
            filterOk && qOk
        }
    }

    if (showEditorSheet || editingNote != null || pendingTemplate != null) {
        val target = editingNote
        val template = pendingTemplate
        AddEditTravelNoteSheet(
            editing = target,
            template = template,
            onSave = { cat, title, content, code, pinned ->
                onSaveNote(cat, title, content, code, pinned, target?.id ?: 0L)
            },
            onDelete = if (target != null) {
                {
                    onDeleteNote(target.id)
                    editingNote = null
                }
            } else null,
            onDismiss = {
                showEditorSheet = false
                editingNote = null
                pendingTemplate = null
            }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("notes_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column {
                            Text("Quick Notes & Tips", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = activeTrip?.title ?: "General Offline Reference",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                val text = onExportText()
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Roam Scout Travel Notes")
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(intent, "Share Travel Notes"))
                                }.onFailure {
                                    Toast.makeText(context, "No app available to share notes", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.testTag("notes_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share travel notes")
                    }
                }
            }

            // Offline Summary Strip & Quick-Start Templates
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.OfflinePin, contentDescription = null, tint = positiveContentColor(), modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (notes.isEmpty()) "Always available offline"
                                    else "${notes.size} ${if (notes.size == 1) "note" else "notes"} saved locally · $pinnedCount pinned",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        Text(
                            text = "Quick-add template:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(TravelNoteCatalog.templates, key = { it.id }) { tmpl ->
                                Surface(
                                    onClick = { pendingTemplate = tmpl },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, noteCategoryColor(tmpl.category).copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("note_template_${tmpl.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = noteCategoryIcon(tmpl.category),
                                            contentDescription = null,
                                            tint = noteCategoryColor(tmpl.category),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = tmpl.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Search bar
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search customs, codes, numbers…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notes_search_input")
                )
            }

            // Filter chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedFilter == FILTER_ALL,
                            onClick = { selectedFilter = FILTER_ALL },
                            label = { Text("All (${notes.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    if (pinnedCount > 0 || selectedFilter == FILTER_PINNED) {
                        item {
                            FilterChip(
                                selected = selectedFilter == FILTER_PINNED,
                                onClick = { selectedFilter = if (selectedFilter == FILTER_PINNED) FILTER_ALL else FILTER_PINNED },
                                label = { Text("Pinned ($pinnedCount)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    items(TravelNoteCatalog.categories) { cat ->
                        val count = notes.count { it.category == cat }
                        if (count > 0 || selectedFilter == cat) {
                            FilterChip(
                                selected = selectedFilter == cat,
                                onClick = { selectedFilter = if (selectedFilter == cat) FILTER_ALL else cat },
                                label = { Text("$cat ($count)") },
                                colors = noteCategoryChipColors(cat),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            // Empty state or Notes List
            if (notes.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "Keep critical travel info offline",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Jot down reservation codes, local emergency numbers, tipping customs, transit rules, or phrases to access instantly without internet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = { showEditorSheet = true },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add First Note")
                            }
                        }
                    }
                }
            } else if (filteredNotes.isEmpty()) {
                item {
                    Text(
                        "No notes match your search or filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                }
            } else {
                items(filteredNotes, key = { it.id }) { note ->
                    TravelNoteCard(
                        note = note,
                        onEdit = { editingNote = note },
                        onTogglePin = { onTogglePinned(note.id, note.isPinned) },
                        onCopyCode = { code ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            if (cm != null) {
                                cm.setPrimaryClip(ClipData.newPlainText(note.title, code))
                                Toast.makeText(context, "Copied $code", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Clipboard unavailable", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onDial = { phone ->
                            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(phone)}"))
                            runCatching { context.startActivity(dialIntent) }
                                .onFailure { Toast.makeText(context, "No dialer app available on this device", Toast.LENGTH_SHORT).show() }
                        }
                    )
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { showEditorSheet = true },
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text("New Note") },
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("notes_add_fab")
        )
    }
}

@Composable
private fun TravelNoteCard(
    note: TravelNoteEntity,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onCopyCode: (String) -> Unit,
    onDial: (String) -> Unit
) {
    val accent = noteCategoryColor(note.category)
    val canDial = TravelNoteCatalog.isDialablePhone(note.referenceCode)

    Card(
        onClick = onEdit,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (note.isPinned) 1.5.dp else 1.dp,
            color = if (note.isPinned) accent.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("travel_note_card_${note.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = noteCategoryIcon(note.category),
                            contentDescription = note.category,
                            tint = accent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = note.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = note.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                }

                IconButton(onClick = onTogglePin) {
                    Icon(
                        imageVector = if (note.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (note.isPinned) "Unpin note" else "Pin note",
                        tint = if (note.isPinned) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (note.referenceCode.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (note.category == TravelNoteCatalog.CAT_EMERGENCY) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        positiveContainerColor()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = note.referenceCode,
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                            color = if (note.category == TravelNoteCatalog.CAT_EMERGENCY) MaterialTheme.colorScheme.onErrorContainer else positiveContentColor(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row {
                            val refFg = if (note.category == TravelNoteCatalog.CAT_EMERGENCY) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else positiveContentColor()
                            if (canDial) {
                                IconButton(onClick = { onDial(note.referenceCode) }) {
                                    Icon(
                                        Icons.Rounded.Call,
                                        contentDescription = "Dial number",
                                        tint = refFg,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(onClick = { onCopyCode(note.referenceCode) }) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy code",
                                    tint = refFg,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (note.content.isNotBlank()) {
                Text(
                    text = note.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddEditTravelNoteSheet(
    editing: TravelNoteEntity?,
    template: NoteTemplate?,
    onSave: (category: String, title: String, content: String, referenceCode: String, isPinned: Boolean) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var category by remember {
        mutableStateOf(editing?.category ?: template?.category ?: TravelNoteCatalog.CAT_TIPS)
    }
    var title by remember {
        mutableStateOf(editing?.title ?: template?.defaultTitle ?: "")
    }
    var referenceCode by remember {
        mutableStateOf(editing?.referenceCode ?: template?.defaultCode ?: "")
    }
    var content by remember {
        mutableStateOf(editing?.content ?: template?.defaultContent ?: "")
    }
    var isPinned by remember {
        mutableStateOf(editing?.isPinned ?: template?.pinnedByDefault ?: false)
    }

    val codeLabel = when (category) {
        TravelNoteCatalog.CAT_EMERGENCY -> "Phone / Hotline Number"
        TravelNoteCatalog.CAT_RESERVATION -> "Confirmation / Ref Code"
        else -> "Code / Number (optional)"
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (editing == null) "New Travel Note" else "Edit Travel Note",
                style = MaterialTheme.typography.headlineSmall
            )

            Text("Category", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TravelNoteCatalog.categories.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) },
                        colors = noteCategoryChipColors(cat),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title (required)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_title_input")
            )

            OutlinedTextField(
                value = referenceCode,
                onValueChange = { referenceCode = it },
                label = { Text(codeLabel) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_code_input")
            )

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("Details, tips, or customs") },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_content_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pin to top for quick offline access", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = isPinned, onCheckedChange = { isPinned = it })
            }

            Button(
                onClick = {
                    onSave(category, title, content, referenceCode, isPinned)
                    onDismiss()
                },
                enabled = title.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("note_save_button")
            ) {
                Text(if (editing == null) "Save Offline Note" else "Update Note")
            }

            if (onDelete != null) {
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("note_delete_button")
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Remove Note")
                }
            }
        }
    }
}

@Composable
private fun noteCategoryColor(category: String): Color {
    return when (category) {
        TravelNoteCatalog.CAT_EMERGENCY -> MaterialTheme.colorScheme.error
        TravelNoteCatalog.CAT_RESERVATION -> positiveContentColor()
        TravelNoteCatalog.CAT_CUSTOMS -> MaterialTheme.colorScheme.secondary
        TravelNoteCatalog.CAT_TRANSPORT -> MaterialTheme.colorScheme.tertiary
        TravelNoteCatalog.CAT_PHRASES -> warningContentColor()
        else -> MaterialTheme.colorScheme.primary
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun noteCategoryChipColors(category: String) = when (category) {
    TravelNoteCatalog.CAT_EMERGENCY -> FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
    )
    TravelNoteCatalog.CAT_RESERVATION -> FilterChipDefaults.filterChipColors(
        selectedContainerColor = positiveContainerColor(),
        selectedLabelColor = positiveContentColor()
    )
    TravelNoteCatalog.CAT_CUSTOMS -> FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.secondary,
        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
    )
    TravelNoteCatalog.CAT_TRANSPORT -> FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.tertiary,
        selectedLabelColor = MaterialTheme.colorScheme.onTertiary
    )
    TravelNoteCatalog.CAT_PHRASES -> FilterChipDefaults.filterChipColors(
        selectedContainerColor = warningContainerColor(),
        selectedLabelColor = warningContentColor()
    )
    else -> FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
    )
}

private fun noteCategoryIcon(category: String): ImageVector {
    return when (category) {
        TravelNoteCatalog.CAT_EMERGENCY -> Icons.Rounded.Emergency
        TravelNoteCatalog.CAT_RESERVATION -> Icons.Rounded.ConfirmationNumber
        TravelNoteCatalog.CAT_CUSTOMS -> Icons.Rounded.Public
        TravelNoteCatalog.CAT_TRANSPORT -> Icons.Rounded.DirectionsTransit
        TravelNoteCatalog.CAT_PHRASES -> Icons.Rounded.Translate
        else -> Icons.Rounded.Lightbulb
    }
}
