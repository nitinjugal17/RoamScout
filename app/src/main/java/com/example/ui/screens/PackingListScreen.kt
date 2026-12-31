package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PackingItemEntity
import com.example.data.local.TripEntity
import com.example.data.packing.PackingCatalog
import com.example.data.packing.PackingTemplate
import com.example.data.packing.SmartSuggestion
import com.example.ui.theme.positiveContainerColor
import com.example.ui.theme.positiveContentColor
import kotlinx.coroutines.launch
import java.util.Locale

private enum class PackingFilter(val label: String) {
    ALL("All"),
    REMAINING("To Pack"),
    PACKED("Packed"),
    ESSENTIALS("Essentials")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PackingListScreen(
    activeTrip: TripEntity?,
    items: List<PackingItemEntity>,
    suggestions: List<SmartSuggestion>,
    onBack: () -> Unit,
    onAddOrUpdateItem: (category: String, name: String, qty: Int, essential: Boolean, notes: String, existingId: Long) -> Unit,
    onTogglePacked: (Long, Boolean) -> Unit,
    onUpdateQuantity: (Long, Int) -> Unit,
    onToggleEssential: (Long, Boolean) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onResetPacked: () -> Unit,
    onClearCategory: (String) -> Unit,
    onApplyTemplate: (PackingTemplate, Boolean) -> Unit,
    onAddSuggestion: (SmartSuggestion) -> Unit,
    onExportText: suspend () -> String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var filter by rememberSaveable { mutableStateOf(PackingFilter.ALL) }
    var search by rememberSaveable { mutableStateOf("") }
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<PackingItemEntity?>(null) }
    var showTemplateSheet by rememberSaveable { mutableStateOf(false) }
    var categoryPendingClear by rememberSaveable { mutableStateOf<String?>(null) }
    val collapsedCategories = remember { mutableStateMapOf<String, Boolean>() }

    val totalCount = items.size
    val packedCount = remember(items) { items.count { it.isPacked } }
    val essentialRemaining = remember(items) { items.count { it.isEssential && !it.isPacked } }

    val filteredItems = remember(items, filter, search) {
        val q = search.trim().lowercase(Locale.US)
        items.filter { item ->
            val fOk = when (filter) {
                PackingFilter.ALL -> true
                PackingFilter.REMAINING -> !item.isPacked
                PackingFilter.PACKED -> item.isPacked
                PackingFilter.ESSENTIALS -> item.isEssential
            }
            val qOk = q.isEmpty() ||
                item.name.lowercase(Locale.US).contains(q) ||
                item.category.lowercase(Locale.US).contains(q) ||
                item.notes.lowercase(Locale.US).contains(q)
            fOk && qOk
        }
    }

    val grouped = remember(filteredItems) {
        PackingCatalog.categories.mapNotNull { cat ->
            val list = filteredItems.filter { it.category == cat }
            if (list.isEmpty()) null else cat to list
        }
    }

    if (showAddSheet || editingItem != null) {
        val currentEditing = editingItem
        AddEditPackingItemSheet(
            editing = currentEditing,
            onSave = { cat, name, qty, essential, notes ->
                onAddOrUpdateItem(cat, name, qty, essential, notes, currentEditing?.id ?: 0L)
            },
            onDelete = if (currentEditing != null) {
                {
                    onDeleteItem(currentEditing.id)
                    editingItem = null
                }
            } else null,
            onDismiss = {
                showAddSheet = false
                editingItem = null
            }
        )
    }

    categoryPendingClear?.let { cat ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { categoryPendingClear = null },
            title = { Text("Clear \"$cat\"?") },
            text = { Text("This removes every item in the $cat section from this packing list.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearCategory(cat)
                        categoryPendingClear = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { categoryPendingClear = null }) { Text("Cancel") }
            }
        )
    }

    if (showTemplateSheet) {
        TemplatePickerSheet(
            dayCount = activeTrip?.dayCount ?: 3,
            hasExisting = items.isNotEmpty(),
            onApply = { tmpl, replace ->
                onApplyTemplate(tmpl, replace)
                showTemplateSheet = false
            },
            onDismiss = { showTemplateSheet = false }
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
                            modifier = Modifier.testTag("packing_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column {
                            Text("Smart Packing List", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = activeTrip?.title ?: "General Offline Checklist",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row {
                        IconButton(
                            onClick = onResetPacked,
                            enabled = packedCount > 0,
                            modifier = Modifier.testTag("packing_reset_button")
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = "Unpack all")
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val text = onExportText()
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Packing List")
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(intent, "Share Packing List"))
                                    }.onFailure {
                                        android.widget.Toast.makeText(context, "No app available to share checklist", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.testTag("packing_share_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share checklist")
                        }
                    }
                }
            }

            // Progress summary card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Luggage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = if (totalCount == 0) "No items yet" else "$packedCount / $totalCount Packed",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Surface(
                                color = if (totalCount > 0 && packedCount == totalCount) positiveContainerColor() else MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.OfflinePin,
                                        contentDescription = null,
                                        tint = if (totalCount > 0 && packedCount == totalCount) positiveContentColor() else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = when {
                                            totalCount == 0 -> "Offline"
                                            packedCount == totalCount -> "All Set!"
                                            essentialRemaining > 0 -> "$essentialRemaining essential left"
                                            else -> "${totalCount - packedCount} left"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (totalCount > 0 && packedCount == totalCount) positiveContentColor() else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        if (totalCount > 0) {
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { (packedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { showTemplateSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("packing_templates_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Browse Packing Templates (${PackingCatalog.templates.size})")
                        }
                    }
                }
            }

            // Smart trip-aware suggestions
            if (suggestions.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Smart Suggestions",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(suggestions, key = { "${it.category}_${it.name}" }) { sug ->
                                Surface(
                                    onClick = { onAddSuggestion(sug) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                        Column {
                                            Text(sug.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                            Text(sug.reason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Search & Filters
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search items or categories…") },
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
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PackingFilter.entries) { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            // Empty State
            if (items.isEmpty()) {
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
                            Text("Start your offline packing list", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Pick a smart template tailored to your ${activeTrip?.dayCount ?: 3}-day trip or add custom items by category.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = { showTemplateSheet = true },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Load a Template")
                            }
                        }
                    }
                }
            } else if (grouped.isEmpty()) {
                item {
                    Text(
                        "No items match your current filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
            } else {
                grouped.forEach { (category, catItems) ->
                    val catPacked = catItems.count { it.isPacked }
                    val isCollapsed = collapsedCategories[category] == true
                    item(key = "header_$category") {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { collapsedCategories[category] = !isCollapsed }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(category, style = MaterialTheme.typography.titleMedium)
                                        Surface(
                                            color = if (catPacked == catItems.size) positiveContainerColor() else MaterialTheme.colorScheme.surfaceContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "$catPacked/${catItems.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (catPacked == catItems.size) positiveContentColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { categoryPendingClear = category }) {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = "Clear $category",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Icon(
                                            if (isCollapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                            contentDescription = if (isCollapsed) "Expand" else "Collapse"
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = !isCollapsed) {
                                    Column(modifier = Modifier.padding(bottom = 6.dp)) {
                                        catItems.forEach { item ->
                                            PackingItemRow(
                                                item = item,
                                                onTogglePacked = { onTogglePacked(item.id, item.isPacked) },
                                                onDecQty = { if (item.quantity > 1) onUpdateQuantity(item.id, item.quantity - 1) },
                                                onIncQty = { onUpdateQuantity(item.id, item.quantity + 1) },
                                                onToggleEssential = { onToggleEssential(item.id, item.isEssential) },
                                                onEdit = { editingItem = item }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { showAddSheet = true },
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text("Add Item") },
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("packing_add_item_fab")
        )
    }
}

@Composable
private fun PackingItemRow(
    item: PackingItemEntity,
    onTogglePacked: () -> Unit,
    onDecQty: () -> Unit,
    onIncQty: () -> Unit,
    onToggleEssential: () -> Unit,
    onEdit: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTogglePacked)
            .padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 2.dp)
            .testTag("packing_item_${item.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onTogglePacked) {
            Icon(
                imageVector = if (item.isPacked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                contentDescription = if (item.isPacked) "Packed" else "Unpacked",
                tint = if (item.isPacked) positiveContentColor() else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyMedium.copy(
                    textDecoration = if (item.isPacked) TextDecoration.LineThrough else TextDecoration.None
                ),
                color = if (item.isPacked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (item.notes.isNotBlank()) {
                Text(
                    text = item.notes,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Compact accessible quantity badge stepper
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onDecQty)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity", modifier = Modifier.size(16.dp))
            }
            Text(
                text = "x${item.quantity}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onIncQty)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase quantity", modifier = Modifier.size(16.dp))
            }
        }

        IconButton(onClick = onToggleEssential) {
            Icon(
                imageVector = if (item.isEssential) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                contentDescription = if (item.isEssential) "Essential item" else "Mark essential",
                tint = if (item.isEssential) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(onClick = onEdit) {
            Icon(Icons.Rounded.Edit, contentDescription = "Edit item", modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddEditPackingItemSheet(
    editing: PackingItemEntity?,
    onSave: (category: String, name: String, qty: Int, essential: Boolean, notes: String) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(editing?.name ?: "") }
    var category by remember { mutableStateOf(editing?.category ?: PackingCatalog.categories.first()) }
    var qty by remember { mutableIntStateOf(editing?.quantity ?: 1) }
    var essential by remember { mutableStateOf(editing?.isEssential ?: false) }
    var notes by remember { mutableStateOf(editing?.notes ?: "") }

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
                if (editing == null) "Add Packing Item" else "Edit Packing Item",
                style = MaterialTheme.typography.headlineSmall
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Item name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("packing_item_name_input")
            )
            Text("Category", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PackingCatalog.categories.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Quantity", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (qty > 1) qty-- }) { Icon(Icons.Rounded.Remove, contentDescription = "Less") }
                    Text("$qty", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { if (qty < 99) qty++ }) { Icon(Icons.Rounded.Add, contentDescription = "More") }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mark as essential", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = essential, onCheckedChange = { essential = it })
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    onSave(category, name, qty, essential, notes)
                    onDismiss()
                },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("packing_item_save_button")
            ) {
                Text(if (editing == null) "Add to Checklist" else "Save Changes")
            }
            if (onDelete != null) {
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("packing_item_delete_button")
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Remove Item")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplatePickerSheet(
    dayCount: Int,
    hasExisting: Boolean,
    onApply: (PackingTemplate, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var replaceMode by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Packing Templates", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Quantities automatically scale for your $dayCount-day trip.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (hasExisting) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Replace existing items", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = replaceMode, onCheckedChange = { replaceMode = it })
                }
            }
            PackingCatalog.templates.forEach { tmpl ->
                Card(
                    onClick = { onApply(tmpl, replaceMode) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_${tmpl.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tmpl.title, style = MaterialTheme.typography.titleMedium)
                            Text(tmpl.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                "${tmpl.items.size} items",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
