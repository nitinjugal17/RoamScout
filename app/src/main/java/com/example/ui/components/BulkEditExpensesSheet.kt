package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.expense.BulkExpensePatch
import com.example.data.expense.BulkTagAction
import com.example.data.expense.ExpenseCatalog
import com.example.data.expense.ExpenseSplitMode
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.TripMemberEntity

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BulkEditExpensesSheet(
    selectedCount: Int,
    selectedTotalLabel: String,
    maxDays: Int,
    currencies: List<CurrencyRateEntity>,
    members: List<TripMemberEntity>,
    onApplyPatch: (BulkExpensePatch) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var changeDay by remember { mutableStateOf(false) }
    val safeMaxDays = maxDays.coerceAtLeast(1)
    var dayValue by remember(safeMaxDays) { mutableIntStateOf(1) }
    var selectedCurrency by remember { mutableStateOf<String?>(null) }
    var convertOnCurrencyChange by remember { mutableStateOf(true) }

    var updatePayer by remember { mutableStateOf(false) }
    var selectedPayerId by remember { mutableStateOf<Long?>(null) }
    var selectedSplitMode by remember { mutableStateOf<ExpenseSplitMode?>(null) }
    var splitMemberSelection by remember { mutableStateOf<Set<Long>>(emptySet()) }

    var tagAction by remember { mutableStateOf(BulkTagAction.KEEP) }
    var tagsInput by remember { mutableStateOf("") }

    val hasAnyChange = selectedCategory != null ||
        changeDay ||
        selectedCurrency != null ||
        updatePayer ||
        selectedSplitMode != null ||
        tagAction != BulkTagAction.KEEP

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.EditNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("Bulk Edit ($selectedCount selected)", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Combined total: $selectedTotalLabel · Only fields you set will change",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider()

            // Category
            Text("Category (leave unselected to keep)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExpenseCatalog.categories.forEach { cat ->
                    val active = selectedCategory == cat
                    FilterChip(
                        selected = active,
                        onClick = { selectedCategory = if (active) null else cat },
                        label = { Text(cat) },
                        leadingIcon = if (active) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("bulk_cat_${cat.lowercase().replace(" ", "_")}")
                    )
                }
            }

            // Day assignment
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = changeDay, onCheckedChange = { changeDay = it })
                    Text("Move to Trip Day", style = MaterialTheme.typography.titleSmall)
                }
                if (changeDay) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (dayValue > 1) dayValue-- }) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Previous day")
                        }
                        Text("Day $dayValue", style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { if (dayValue < maxDays.coerceAtLeast(1)) dayValue++ }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Next day")
                        }
                    }
                }
            }

            // Currency
            Text("Currency (optional)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(currencies, key = { it.code }) { rate ->
                    val active = selectedCurrency == rate.code
                    FilterChip(
                        selected = active,
                        onClick = { selectedCurrency = if (active) null else rate.code },
                        label = { Text("${rate.symbol} ${rate.code}") },
                        modifier = Modifier.heightIn(min = 44.dp)
                    )
                }
            }
            if (selectedCurrency != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = convertOnCurrencyChange, onCheckedChange = { convertOnCurrencyChange = it })
                    Text(
                        "Convert amounts using offline exchange rates (uncheck to relabel currency only)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // Payer & Split (when members exist)
            if (members.isNotEmpty()) {
                HorizontalDivider()
                Text("Paid By", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = !updatePayer,
                        onClick = { updatePayer = false },
                        label = { Text("Keep Existing") },
                        modifier = Modifier.heightIn(min = 44.dp)
                    )
                    FilterChip(
                        selected = updatePayer && selectedPayerId == null,
                        onClick = { updatePayer = true; selectedPayerId = null },
                        label = { Text("Unassigned") },
                        modifier = Modifier.heightIn(min = 44.dp)
                    )
                    members.forEach { m ->
                        FilterChip(
                            selected = updatePayer && selectedPayerId == m.id,
                            onClick = { updatePayer = true; selectedPayerId = m.id },
                            label = { Text(m.name) },
                            modifier = Modifier.heightIn(min = 44.dp)
                        )
                    }
                }

                Text("Split Rule", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedSplitMode == null,
                        onClick = { selectedSplitMode = null },
                        label = { Text("Keep Existing") },
                        modifier = Modifier.heightIn(min = 44.dp)
                    )
                    listOf(ExpenseSplitMode.EQUAL, ExpenseSplitMode.PAYER_ONLY).forEach { mode ->
                        FilterChip(
                            selected = selectedSplitMode == mode,
                            onClick = { selectedSplitMode = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier.heightIn(min = 44.dp)
                        )
                    }
                }
                if (selectedSplitMode == ExpenseSplitMode.EQUAL) {
                    Text(
                        "Split among (none checked = all trip members):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        members.forEach { m ->
                            val picked = m.id in splitMemberSelection
                            FilterChip(
                                selected = picked,
                                onClick = {
                                    splitMemberSelection = if (picked) splitMemberSelection - m.id else splitMemberSelection + m.id
                                },
                                label = { Text(m.name) },
                                modifier = Modifier.heightIn(min = 40.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider()
            Text("Tags", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BulkTagAction.entries.forEach { action ->
                    FilterChip(
                        selected = tagAction == action,
                        onClick = { tagAction = action },
                        label = { Text(action.label) },
                        modifier = Modifier.heightIn(min = 40.dp)
                    )
                }
            }
            if (tagAction == BulkTagAction.ADD || tagAction == BulkTagAction.REPLACE) {
                OutlinedTextField(
                    value = tagsInput,
                    onValueChange = { tagsInput = it },
                    label = { Text("Tags (comma-separated, e.g. business,highway)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bulk_tags_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) { Text("Cancel") }
                Button(
                    onClick = {
                        onApplyPatch(
                            BulkExpensePatch(
                                newCategory = selectedCategory,
                                newDayIndex = if (changeDay) dayValue else null,
                                newCurrencyCode = selectedCurrency,
                                convertAmountsOnCurrencyChange = convertOnCurrencyChange,
                                newPaidByMemberId = selectedPayerId,
                                updatePayer = updatePayer,
                                newSplitMode = selectedSplitMode,
                                newSplitMemberIds = if (selectedSplitMode == ExpenseSplitMode.EQUAL) splitMemberSelection.toList() else null,
                                tagAction = tagAction,
                                tagsRaw = tagsInput
                            )
                        )
                        onDismiss()
                    },
                    enabled = hasAnyChange && (tagAction !in listOf(BulkTagAction.ADD, BulkTagAction.REPLACE) || tagsInput.isNotBlank()),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.6f)
                        .heightIn(min = 50.dp)
                        .testTag("bulk_apply_button")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Apply to $selectedCount")
                }
            }
        }
    }
}
