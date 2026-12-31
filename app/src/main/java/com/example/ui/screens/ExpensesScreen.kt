package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.LocalActivity
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.expense.BulkExpensePatch
import com.example.data.expense.CategorySpendSummary
import com.example.data.expense.ExpenseCatalog
import com.example.data.expense.ExpenseEmailDraft
import com.example.data.expense.ExpenseSettlementEngine
import com.example.data.expense.GroupExpenseReport
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.TollCheckpointEntity
import com.example.data.local.TollCrossingEventEntity
import com.example.data.local.TripEntity
import com.example.data.local.TripMemberEntity
import com.example.data.model.AppPreferences
import com.example.ui.components.AddEditExpenseSheet
import com.example.ui.components.BulkEditExpensesSheet
import com.example.ui.components.CurrencyRatesSheet
import com.example.ui.components.ExpenseEmailSheet
import com.example.ui.components.TollTrackerSheet
import com.example.ui.components.TripMembersSheet
import com.example.ui.components.parseHexColor
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.WarningGold
import com.example.ui.theme.positiveContainerColor
import com.example.ui.theme.positiveContentColor
import com.example.ui.theme.warningContainerColor
import com.example.ui.theme.warningContentColor
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpensesScreen(
    prefs: AppPreferences = AppPreferences(),
    activeTrip: TripEntity?,
    selectedDayIndex: Int,
    homeCurrencyCode: String,
    expenses: List<ExpenseEntity>,
    currencies: List<CurrencyRateEntity>,
    members: List<TripMemberEntity> = emptyList(),
    tollCheckpoints: List<TollCheckpointEntity> = emptyList(),
    tollCrossings: List<TollCrossingEventEntity> = emptyList(),
    isScanningTolls: Boolean = false,
    onBack: () -> Unit,
    onAddOrUpdateExpense: (
        title: String,
        category: String,
        amount: Double,
        currencyCode: String,
        dayIndex: Int,
        notes: String,
        existingId: Long,
        paidByMemberId: Long?,
        splitMode: String,
        splitMemberIds: String,
        splitSharesJson: String,
        tags: String
    ) -> Unit,
    onDeleteExpense: (Long) -> Unit,
    onBulkUpdateExpenses: (List<Long>, BulkExpensePatch) -> Unit = { _, _ -> },
    onBulkDeleteExpenses: (List<Long>) -> Unit = {},
    onSaveMember: (
        name: String,
        email: String,
        role: String,
        colorHex: String,
        defaultShareWeight: Double,
        isSelf: Boolean,
        notes: String,
        existingId: Long
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onDeleteMember: (Long) -> Unit = {},
    onBuildEmailDraft: suspend (
        customIntro: String,
        focusMemberId: Long?,
        subsetIds: List<Long>?,
        customRecipients: List<String>
    ) -> ExpenseEmailDraft = { _, _, _, _ ->
        ExpenseEmailDraft(emptyList(), "", "", "", "", "")
    },
    onScanTolls: () -> Unit = {},
    onSaveTollCheckpoint: (
        name: String,
        tollType: String,
        lat: Double,
        lon: Double,
        feeAmount: Double,
        currencyCode: String,
        vehicleClass: String,
        triggerRadiusMeters: Float,
        isAutoTrackEnabled: Boolean,
        notes: String,
        existingId: Long
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onToggleTollAutoTrack: (Long, Boolean) -> Unit = { _, _ -> },
    onDeleteTollCheckpoint: (Long) -> Unit = {},
    onLogTollCrossing: (TollCheckpointEntity) -> Unit = {},
    onUndoTollCrossing: (Long) -> Unit = {},
    onSetTollAutoAddEnabled: (Boolean) -> Unit = {},
    onSetTollVehicleClass: (String) -> Unit = {},
    onSetHomeCurrency: (String) -> Unit,
    onSaveCurrencyRate: (code: String, name: String, symbol: String, unitsPerUsd: Double) -> Unit,
    onDeleteCurrencyRate: (String) -> Unit,
    onResetDefaultRates: () -> Unit,
    onExportText: suspend () -> String,
    modifier: Modifier = Modifier,
    routeWaypoints: List<Pair<Double, Double>> = emptyList(),
    routeLabel: String = ""
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val effectiveCurrencies = remember(currencies) {
        currencies.ifEmpty { ExpenseCatalog.defaultCurrencies }
    }
    val rateMap = remember(effectiveCurrencies) { ExpenseCatalog.rateMap(effectiveCurrencies) }
    val memberMap = remember(members) { members.associateBy { it.id } }

    var selectedCategoryFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var showRatesSheet by rememberSaveable { mutableStateOf(false) }
    var showConverter by rememberSaveable { mutableStateOf(false) }
    var showMembersSheet by rememberSaveable { mutableStateOf(false) }
    var showTollsSheet by rememberSaveable { mutableStateOf(false) }
    var showEmailSheet by rememberSaveable { mutableStateOf(false) }
    var emailFocusMemberId by remember { mutableStateOf<Long?>(null) }
    var emailSubsetIds by remember { mutableStateOf<List<Long>?>(null) }

    // Bulk multi-select state
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulkEditSheet by rememberSaveable { mutableStateOf(false) }
    var showBulkDeleteConfirm by rememberSaveable { mutableStateOf(false) }

    val report = remember(expenses, members, homeCurrencyCode, rateMap, activeTrip?.dayCount) {
        ExpenseSettlementEngine.buildReport(
            expenses = expenses,
            members = members,
            homeCurrency = homeCurrencyCode,
            rates = rateMap,
            tripDayCount = activeTrip?.dayCount ?: 1
        )
    }

    val filteredExpenses = remember(expenses, selectedCategoryFilter) {
        if (selectedCategoryFilter == null) expenses
        else expenses.filter { it.category == selectedCategoryFilter }
    }

    val validSelectedIds = remember(selectedIds, expenses) {
        val all = expenses.map { it.id }.toSet()
        selectedIds.intersect(all)
    }
    val selectedTotalHome = remember(validSelectedIds, expenses, homeCurrencyCode, rateMap) {
        expenses.filter { it.id in validSelectedIds }
            .sumOf { ExpenseCatalog.convert(it.amount, it.currencyCode, homeCurrencyCode, rateMap) }
    }
    val selectedTotalLabel = ExpenseCatalog.formatMoney(selectedTotalHome, homeCurrencyCode, rateMap)

    // Dialogs & Sheets
    if (showBulkDeleteConfirm && validSelectedIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text("Delete ${validSelectedIds.size} ${if (validSelectedIds.size == 1) "expense" else "expenses"}?") },
            text = { Text("This permanently removes ${validSelectedIds.size} selected entries totaling $selectedTotalLabel.") },
            confirmButton = {
                Button(
                    onClick = {
                        onBulkDeleteExpenses(validSelectedIds.toList())
                        selectedIds = emptySet()
                        selectionMode = false
                        showBulkDeleteConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showBulkEditSheet && validSelectedIds.isNotEmpty()) {
        BulkEditExpensesSheet(
            selectedCount = validSelectedIds.size,
            selectedTotalLabel = selectedTotalLabel,
            maxDays = (activeTrip?.dayCount ?: 30).coerceAtLeast(1),
            currencies = effectiveCurrencies,
            members = members,
            onApplyPatch = { patch ->
                onBulkUpdateExpenses(validSelectedIds.toList(), patch)
                selectedIds = emptySet()
                selectionMode = false
            },
            onDismiss = { showBulkEditSheet = false }
        )
    }

    if (showMembersSheet) {
        TripMembersSheet(
            members = members,
            report = report,
            rateMap = rateMap,
            onSaveMember = onSaveMember,
            onDeleteMember = onDeleteMember,
            onEmailMemberStatement = { m ->
                showMembersSheet = false
                emailFocusMemberId = m.id
                emailSubsetIds = null
                showEmailSheet = true
            },
            onEmailAllMembers = {
                showMembersSheet = false
                emailFocusMemberId = null
                emailSubsetIds = null
                showEmailSheet = true
            },
            onDismiss = { showMembersSheet = false }
        )
    }

    if (showTollsSheet) {
        TollTrackerSheet(
            prefs = prefs,
            checkpoints = tollCheckpoints,
            crossings = tollCrossings,
            rateMap = rateMap,
            isScanning = isScanningTolls,
            onScanTolls = onScanTolls,
            onSaveCheckpoint = onSaveTollCheckpoint,
            onToggleAutoTrack = onToggleTollAutoTrack,
            onDeleteCheckpoint = onDeleteTollCheckpoint,
            onLogCrossing = onLogTollCrossing,
            onUndoCrossing = onUndoTollCrossing,
            onSetAutoAddEnabled = onSetTollAutoAddEnabled,
            onSetVehicleClass = onSetTollVehicleClass,
            onDismiss = { showTollsSheet = false },
            routeWaypoints = routeWaypoints,
            routeLabel = routeLabel
        )
    }

    if (showEmailSheet) {
        ExpenseEmailSheet(
            members = members,
            initialFocusMemberId = emailFocusMemberId,
            subsetIds = emailSubsetIds,
            onBuildDraft = onBuildEmailDraft,
            onDismiss = {
                showEmailSheet = false
                emailFocusMemberId = null
                emailSubsetIds = null
            }
        )
    }

    if (showAddSheet || editingExpense != null) {
        val target = editingExpense
        AddEditExpenseSheet(
            editing = target,
            defaultCurrencyCode = homeCurrencyCode,
            defaultDayIndex = selectedDayIndex,
            maxDays = (activeTrip?.dayCount ?: 7).coerceAtLeast(1),
            currencies = effectiveCurrencies,
            members = members,
            onSave = { title, cat, amount, code, day, notes, payerId, splitMode, splitIds, sharesJson, tags ->
                onAddOrUpdateExpense(
                    title, cat, amount, code, day, notes, target?.id ?: 0L,
                    payerId, splitMode, splitIds, sharesJson, tags
                )
            },
            onDelete = if (target != null) {
                {
                    onDeleteExpense(target.id)
                    editingExpense = null
                }
            } else null,
            onDismiss = {
                showAddSheet = false
                editingExpense = null
            }
        )
    }

    if (showRatesSheet) {
        CurrencyRatesSheet(
            homeCurrencyCode = homeCurrencyCode,
            currencies = effectiveCurrencies,
            onSetHomeCurrency = onSetHomeCurrency,
            onSaveRate = onSaveCurrencyRate,
            onDeleteRate = onDeleteCurrencyRate,
            onResetDefaults = onResetDefaultRates,
            onDismiss = { showRatesSheet = false }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 104.dp),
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
                            onClick = {
                                if (selectionMode) {
                                    selectionMode = false
                                    selectedIds = emptySet()
                                } else onBack()
                            },
                            modifier = Modifier.testTag("expenses_back_button")
                        ) {
                            Icon(
                                if (selectionMode) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (selectionMode) "Exit selection" else "Back"
                            )
                        }
                        Column {
                            Text(
                                if (selectionMode) "${validSelectedIds.size} Selected" else "Trip Expenses",
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (selectionMode) "Total: $selectedTotalLabel"
                                else activeTrip?.title ?: "General Offline Budget",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row {
                        IconButton(
                            onClick = { showRatesSheet = true },
                            modifier = Modifier.testTag("expenses_rates_button")
                        ) {
                            Icon(Icons.Rounded.CurrencyExchange, contentDescription = "Manage offline currency rates")
                        }
                        IconButton(
                            onClick = {
                                emailFocusMemberId = null
                                emailSubsetIds = null
                                showEmailSheet = true
                            },
                            modifier = Modifier.testTag("expenses_email_button")
                        ) {
                            Icon(Icons.Rounded.Email, contentDescription = "Draft email breakdown")
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val text = onExportText()
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Roam Scout Expense Summary")
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(intent, "Share Expense Summary"))
                                    }.onFailure {
                                        android.widget.Toast.makeText(context, "No app available to share summary", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.testTag("expenses_share_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share expense summary")
                        }
                    }
                }
            }

            // Total Spend Hero Card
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Total Spend", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Surface(
                                onClick = { showRatesSheet = true },
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .testTag("home_currency_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.OfflinePin, contentDescription = null, tint = positiveContentColor(), modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "$homeCurrencyCode · Offline rates",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = ExpenseCatalog.formatMoney(report.totalSpendHome, homeCurrencyCode, rateMap),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (report.autoTollCount > 0) {
                            Spacer(Modifier.height(4.dp))
                            Surface(
                                onClick = { showTollsSheet = true },
                                color = warningContainerColor(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Rounded.Toll, contentDescription = null, tint = warningContentColor(), modifier = Modifier.size(13.dp))
                                    Text(
                                        "Includes ${ExpenseCatalog.formatMoney(report.autoTollSpendHome, homeCurrencyCode, rateMap)} in ${report.autoTollCount} ${if (report.autoTollCount == 1) "toll item" else "toll items"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = warningContentColor()
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatPill("Entries", "${expenses.size}", Modifier.weight(1f))
                            StatPill("Avg / Day", ExpenseCatalog.formatMoney(report.avgPerDayHome, homeCurrencyCode, rateMap), Modifier.weight(1f))
                            StatPill("Members", "${members.size}", Modifier.weight(1f))
                        }
                    }
                }
            }

            // Quick Toolkit Row: Members, Tolls, Bulk Edit, Email Report
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showMembersSheet = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("expenses_members_button")
                    ) {
                        Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Members (${members.size})")
                    }
                    OutlinedButton(
                        onClick = { showTollsSheet = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("expenses_tolls_button")
                    ) {
                        Icon(Icons.Rounded.Toll, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tolls (${tollCheckpoints.size})")
                    }
                    OutlinedButton(
                        onClick = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedIds = emptySet()
                        },
                        enabled = expenses.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("expenses_bulk_toggle_button")
                    ) {
                        Icon(Icons.Rounded.Checklist, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (selectionMode) "Done Selecting" else "Bulk Select")
                    }
                    OutlinedButton(
                        onClick = {
                            emailFocusMemberId = null
                            emailSubsetIds = null
                            showEmailSheet = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("expenses_email_report_chip")
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Email Report")
                    }
                }
            }

            // Bulk Selection Toolbar
            item {
                AnimatedVisibility(visible = selectionMode) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bulk_action_toolbar")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "${validSelectedIds.size} of ${filteredExpenses.size} selected · $selectedTotalLabel",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { selectedIds = filteredExpenses.map { it.id }.toSet() },
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .testTag("bulk_select_all_button")
                                ) { Text("Select All") }
                                OutlinedButton(
                                    onClick = { selectedIds = emptySet() },
                                    modifier = Modifier.heightIn(min = 44.dp)
                                ) { Text("Clear") }
                                Button(
                                    onClick = { showBulkEditSheet = true },
                                    enabled = validSelectedIds.isNotEmpty(),
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .testTag("bulk_edit_open_button")
                                ) {
                                    Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Bulk Edit")
                                }
                                OutlinedButton(
                                    onClick = {
                                        emailFocusMemberId = null
                                        emailSubsetIds = validSelectedIds.toList()
                                        showEmailSheet = true
                                    },
                                    enabled = validSelectedIds.isNotEmpty(),
                                    modifier = Modifier.heightIn(min = 44.dp)
                                ) {
                                    Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Email Selected")
                                }
                                OutlinedButton(
                                    onClick = { showBulkDeleteConfirm = true },
                                    enabled = validSelectedIds.isNotEmpty(),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier.heightIn(min = 44.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete")
                                }
                            }
                        }
                    }
                }
            }

            // Group Settlement Summary Card (when members exist)
            if (members.isNotEmpty()) {
                item {
                    GroupBalancesCard(
                        report = report,
                        rateMap = rateMap,
                        onOpenMembers = { showMembersSheet = true },
                        onDraftEmail = {
                            emailFocusMemberId = null
                            emailSubsetIds = null
                            showEmailSheet = true
                        }
                    )
                }
            }

            // Quick Offline Converter Card
            item {
                QuickCurrencyConverterCard(
                    expanded = showConverter,
                    onToggleExpand = { showConverter = !showConverter },
                    homeCurrencyCode = homeCurrencyCode,
                    currencies = effectiveCurrencies,
                    rateMap = rateMap,
                    onManageRates = { showRatesSheet = true }
                )
            }

            // Category Breakdown Chart Card
            if (report.categoryBreakdown.isNotEmpty()) {
                item {
                    CategoryBreakdownCard(
                        breakdown = report.categoryBreakdown,
                        totalInHome = report.totalSpendHome,
                        homeCurrencyCode = homeCurrencyCode,
                        rateMap = rateMap
                    )
                }
            }

            // Category Filter Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategoryFilter == null,
                            onClick = { selectedCategoryFilter = null },
                            label = { Text("All (${expenses.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    items(ExpenseCatalog.categories) { cat ->
                        val count = expenses.count { it.category == cat }
                        if (count > 0 || selectedCategoryFilter == cat) {
                            FilterChip(
                                selected = selectedCategoryFilter == cat,
                                onClick = {
                                    val next = if (selectedCategoryFilter == cat) null else cat
                                    selectedCategoryFilter = next
                                    if (next != null) {
                                        val visibleIds = expenses.filter { it.category == next }.map { it.id }.toSet()
                                        selectedIds = selectedIds.intersect(visibleIds)
                                    }
                                },
                                label = { Text("$cat ($count)") },
                                colors = categoryFilterChipColors(cat),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            // Empty State or Expense Entries
            if (expenses.isEmpty()) {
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
                            Text("Track trip spending offline", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Log meals, tolls, tickets, transit, and stays in any currency. Add members to split costs, bulk-edit entries, and email full HTML/CSV breakdowns.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = { showAddSheet = true },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Log First Expense")
                            }
                        }
                    }
                }
            } else if (filteredExpenses.isEmpty()) {
                item {
                    Text(
                        "No expenses in this category yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                }
            } else {
                items(filteredExpenses, key = { it.id }) { expense ->
                    val isSelected = expense.id in validSelectedIds
                    ExpenseRowCard(
                        expense = expense,
                        homeCurrencyCode = homeCurrencyCode,
                        rateMap = rateMap,
                        payerName = expense.paidByMemberId?.let { memberMap[it]?.name },
                        selectionMode = selectionMode,
                        isSelected = isSelected,
                        onClick = {
                            if (selectionMode) {
                                selectedIds = if (isSelected) selectedIds - expense.id else selectedIds + expense.id
                            } else {
                                editingExpense = expense
                            }
                        },
                        onLongClick = {
                            if (!selectionMode) {
                                selectionMode = true
                                selectedIds = setOf(expense.id)
                            }
                        }
                    )
                }
            }
        }

        if (!selectionMode) {
            ExtendedFloatingActionButton(
                onClick = { showAddSheet = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add Expense") },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(18.dp)
                    .testTag("expenses_add_fab")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupBalancesCard(
    report: GroupExpenseReport,
    rateMap: Map<String, CurrencyRateEntity>,
    onOpenMembers: () -> Unit,
    onDraftEmail: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Balances & Settlement",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row {
                    TextButton(onClick = onOpenMembers) { Text("Manage") }
                    TextButton(onClick = onDraftEmail) { Text("Email") }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                report.memberBalances.forEach { b ->
                    val netFmt = ExpenseCatalog.formatMoney(kotlin.math.abs(b.netBalanceHome), report.homeCurrency, rateMap)
                    val isCreditor = b.netBalanceHome > 0.005
                    val isDebtor = b.netBalanceHome < -0.005
                    Surface(
                        color = when {
                            isCreditor -> positiveContainerColor()
                            isDebtor -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surfaceContainer
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(b.member.colorHex))
                            )
                            Text(
                                text = when {
                                    isCreditor -> "${b.member.name}: +$netFmt"
                                    isDebtor -> "${b.member.name}: -$netFmt"
                                    else -> "${b.member.name}: settled"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = when {
                                    isCreditor -> positiveContentColor()
                                    isDebtor -> MaterialTheme.colorScheme.onErrorContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
            if (report.transfers.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                            Text("To Settle Up", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        report.transfers.forEach { t ->
                            Text(
                                "${t.fromMember.name} pays ${t.toMember.name} ${ExpenseCatalog.formatMoney(t.amountHome, report.homeCurrency, rateMap)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun QuickCurrencyConverterCard(
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    homeCurrencyCode: String,
    currencies: List<CurrencyRateEntity>,
    rateMap: Map<String, CurrencyRateEntity>,
    onManageRates: () -> Unit
) {
    var amountText by remember { mutableStateOf("100") }
    var fromCode by remember(homeCurrencyCode) {
        mutableStateOf(if (homeCurrencyCode == "EUR") "USD" else "EUR")
    }
    var toCode by remember(homeCurrencyCode) { mutableStateOf(homeCurrencyCode) }

    val inputValue = amountText.toDoubleOrNull() ?: 0.0
    val converted = ExpenseCatalog.convert(inputValue, fromCode, toCode, rateMap)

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
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("quick_converter_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.CurrencyExchange, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                    Column {
                        Text("Quick Currency Converter", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${ExpenseCatalog.formatMoney(inputValue, fromCode, rateMap)} = ${ExpenseCatalog.formatMoney(converted, toCode, rateMap)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse converter" else "Expand converter"
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                amountText = input
                            }
                        },
                        label = { Text("Amount in $fromCode") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("From", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        IconButton(
                            onClick = {
                                val temp = fromCode
                                fromCode = toCode
                                toCode = temp
                            }
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = "Swap currencies")
                        }
                        Text("To: $toCode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(currencies, key = { "from_${it.code}" }) { rate ->
                            FilterChip(
                                selected = fromCode == rate.code,
                                onClick = { fromCode = rate.code },
                                label = { Text(rate.code) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    Text("To", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(currencies, key = { "to_${it.code}" }) { rate ->
                            FilterChip(
                                selected = toCode == rate.code,
                                onClick = { toCode = rate.code },
                                label = { Text(rate.code) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    Surface(
                        color = positiveContainerColor(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                ExpenseCatalog.formatMoney(inputValue, fromCode, rateMap),
                                style = MaterialTheme.typography.titleSmall,
                                color = positiveContentColor()
                            )
                            Text(
                                "= ${ExpenseCatalog.formatMoney(converted, toCode, rateMap)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = positiveContentColor()
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onManageRates,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Edit Stored Rates")
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryBreakdownCard(
    breakdown: List<CategorySpendSummary>,
    totalInHome: Double,
    homeCurrencyCode: String,
    rateMap: Map<String, CurrencyRateEntity>
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val colors = breakdown.map { categoryColor(it.category) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Category Breakdown", style = MaterialTheme.typography.titleMedium)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.size(104.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Butt)
                        drawArc(color = trackColor, startAngle = 0f, sweepAngle = 360f, useCenter = false, style = stroke)
                        var startAngle = -90f
                        breakdown.forEachIndexed { idx, row ->
                            val sweep = (row.percentage * 360f).coerceAtLeast(1.5f)
                            drawArc(color = colors[idx], startAngle = startAngle, sweepAngle = sweep, useCenter = false, style = stroke)
                            startAngle += sweep
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${breakdown.size}", style = MaterialTheme.typography.titleMedium)
                        Text(if (breakdown.size == 1) "group" else "groups", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    breakdown.forEach { row ->
                        val catColor = categoryColor(row.category)
                        val pct = (row.percentage * 100f).toInt()
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(catColor))
                                    Text(row.category, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    "${ExpenseCatalog.formatMoney(row.totalInHome, homeCurrencyCode, rateMap)} · $pct%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { if (totalInHome > 0.0) row.percentage.coerceIn(0f, 1f) else 0f },
                                color = catColor,
                                trackColor = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ExpenseRowCard(
    expense: ExpenseEntity,
    homeCurrencyCode: String,
    rateMap: Map<String, CurrencyRateEntity>,
    payerName: String?,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val accent = categoryColor(expense.category)
    val isForeign = !expense.currencyCode.equals(homeCurrencyCode, ignoreCase = true)
    val converted = ExpenseCatalog.convert(expense.amount, expense.currencyCode, homeCurrencyCode, rateMap)
    val tagList = remember(expense.tags) { ExpenseCatalog.normalizeTags(expense.tags) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("expense_item_${expense.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                    contentDescription = if (isSelected) "Selected" else "Not selected",
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(expense.category),
                        contentDescription = expense.category,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = expense.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append("Day ${expense.dayIndex} · ${expense.category}")
                        if (!payerName.isNullOrBlank()) append(" · $payerName")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (expense.isAutoGenerated || tagList.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (expense.isAutoGenerated) {
                            Surface(color = warningContainerColor(), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    "Auto-Toll",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = warningContentColor(),
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        tagList.take(3).forEach { tag ->
                            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    "#$tag",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
                if (expense.notes.isNotBlank()) {
                    Text(
                        text = expense.notes,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = ExpenseCatalog.formatMoney(expense.amount, expense.currencyCode, rateMap),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isForeign) {
                    Text(
                        text = "≈ ${ExpenseCatalog.formatMoney(converted, homeCurrencyCode, rateMap)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun categoryColor(category: String): Color {
    return when (category) {
        "Food & Dining" -> MaterialTheme.colorScheme.secondary
        "Sightseeing" -> MaterialTheme.colorScheme.primary
        "Transport" -> MaterialTheme.colorScheme.tertiary
        "Tolls & Fees" -> warningContentColor()
        "Lodging" -> positiveContentColor()
        "Shopping" -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }
}

@Composable
private fun categoryFilterChipColors(category: String) = when (category) {
    "Food & Dining" -> FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.secondary,
        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
    )
    "Sightseeing" -> FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
    )
    "Transport" -> FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.tertiary,
        selectedLabelColor = MaterialTheme.colorScheme.onTertiary
    )
    "Tolls & Fees" -> FilterChipDefaults.filterChipColors(
        selectedContainerColor = warningContainerColor(),
        selectedLabelColor = warningContentColor()
    )
    "Lodging" -> FilterChipDefaults.filterChipColors(
        selectedContainerColor = positiveContainerColor(),
        selectedLabelColor = positiveContentColor()
    )
    "Shopping" -> FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
    )
    else -> FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
    )
}

private fun categoryIcon(category: String): ImageVector {
    return when (category) {
        "Food & Dining" -> Icons.Rounded.Restaurant
        "Sightseeing" -> Icons.Rounded.LocalActivity
        "Transport" -> Icons.Rounded.DirectionsBus
        "Tolls & Fees" -> Icons.Rounded.Toll
        "Lodging" -> Icons.Rounded.Hotel
        "Shopping" -> Icons.Rounded.ShoppingBag
        else -> Icons.AutoMirrored.Rounded.ReceiptLong
    }
}
