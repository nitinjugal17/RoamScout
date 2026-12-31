package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.expense.ExpenseCatalog
import com.example.data.expense.ExpenseSplitMode
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.TripMemberEntity
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditExpenseSheet(
    editing: ExpenseEntity?,
    defaultCurrencyCode: String,
    defaultDayIndex: Int,
    maxDays: Int,
    currencies: List<CurrencyRateEntity>,
    onSave: (
        title: String,
        category: String,
        amount: Double,
        currencyCode: String,
        dayIndex: Int,
        notes: String,
        paidByMemberId: Long?,
        splitMode: String,
        splitMemberIds: String,
        splitSharesJson: String,
        tags: String
    ) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    members: List<TripMemberEntity> = emptyList(),
    initialTitle: String = "",
    initialCategory: String? = null,
    dailySpendingLimit: Double = 0.0,
    existingExpenses: List<ExpenseEntity> = emptyList()
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val rateMap = remember(currencies) { ExpenseCatalog.rateMap(currencies) }
    val sortedCurrencies = remember(currencies) {
        currencies.ifEmpty { ExpenseCatalog.defaultCurrencies }
    }

    var title by remember { mutableStateOf(editing?.title ?: initialTitle) }
    var amountText by remember {
        mutableStateOf(
            if (editing != null) {
                String.format(Locale.US, "%.2f", editing.amount).removeSuffix(".00")
            } else ""
        )
    }
    var currencyCode by remember { mutableStateOf(editing?.currencyCode ?: defaultCurrencyCode) }
    var category by remember {
        mutableStateOf(editing?.category ?: initialCategory ?: ExpenseCatalog.categories.first())
    }
    var dayIndex by remember { mutableIntStateOf((editing?.dayIndex ?: defaultDayIndex).coerceIn(1, maxDays.coerceAtLeast(1))) }
    var notes by remember { mutableStateOf(editing?.notes ?: "") }
    var tagsInput by remember { mutableStateOf(editing?.tags ?: "") }
    var paidByMemberId by remember {
        mutableStateOf(editing?.paidByMemberId ?: members.firstOrNull { it.isSelf }?.id)
    }
    var splitMode by remember {
        mutableStateOf(
            runCatching { ExpenseSplitMode.valueOf(editing?.splitMode ?: "EQUAL") }
                .getOrDefault(ExpenseSplitMode.EQUAL)
        )
    }
    var splitMemberSelection by remember {
        mutableStateOf(
            com.example.data.expense.ExpenseSettlementEngine.parseMemberIds(editing?.splitMemberIds.orEmpty()).toSet()
        )
    }
    var customSharesMap by remember {
        mutableStateOf(
            com.example.data.expense.ExpenseSettlementEngine.parseCustomShares(editing?.splitSharesJson.orEmpty())
                .mapValues { String.format(Locale.US, "%.2f", it.value).removeSuffix(".00") }
        )
    }

    val parsedAmount = amountText.replace(",", "").toDoubleOrNull() ?: 0.0
    val newAmountHome = ExpenseCatalog.convert(parsedAmount, currencyCode, defaultCurrencyCode, rateMap)
    val convertedPreview = if (parsedAmount > 0.0 && !currencyCode.equals(defaultCurrencyCode, ignoreCase = true)) {
        "≈ ${ExpenseCatalog.formatMoney(newAmountHome, defaultCurrencyCode, rateMap)} in $defaultCurrencyCode (offline rate)"
    } else null

    val projectedDayTotal = remember(existingExpenses, dayIndex, editing, newAmountHome, defaultCurrencyCode, rateMap) {
        val base = existingExpenses
            .filter { it.dayIndex == dayIndex && it.id != (editing?.id ?: -1L) }
            .sumOf { ExpenseCatalog.convert(it.amount, it.currencyCode, defaultCurrencyCode, rateMap) }
        base + newAmountHome
    }
    val willExceedBudget = dailySpendingLimit > 0.0 && parsedAmount > 0.0 && projectedDayTotal > dailySpendingLimit
    val willApproachBudget = dailySpendingLimit > 0.0 && parsedAmount > 0.0 && !willExceedBudget && projectedDayTotal >= dailySpendingLimit * 0.8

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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (editing == null) "Log Expense" else "Edit Expense",
                    style = MaterialTheme.typography.headlineSmall
                )
                if (editing?.isAutoGenerated == true) {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            "Auto-Toll",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Description (e.g., Ramen lunch, Metro pass)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_title_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            amountText = input
                        }
                    },
                    label = { Text("Amount") },
                    prefix = { Text(rateMap[currencyCode]?.symbol ?: currencyCode) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("expense_amount_input")
                )
            }

            if (convertedPreview != null) {
                Text(
                    text = convertedPreview,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (willExceedBudget || willApproachBudget) {
                val limitFmt = ExpenseCatalog.formatMoney(dailySpendingLimit, defaultCurrencyCode, rateMap)
                val projFmt = ExpenseCatalog.formatMoney(projectedDayTotal, defaultCurrencyCode, rateMap)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (willExceedBudget) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_sheet_budget_warning")
                ) {
                    Text(
                        text = if (willExceedBudget) {
                            "Heads up: Day $dayIndex total will be $projFmt (over your $limitFmt daily limit)"
                        } else {
                            "Day $dayIndex total will reach $projFmt of your $limitFmt daily limit"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (willExceedBudget) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            Text("Currency", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(sortedCurrencies, key = { it.code }) { rate ->
                    FilterChip(
                        selected = currencyCode.equals(rate.code, ignoreCase = true),
                        onClick = { currencyCode = rate.code },
                        label = { Text("${rate.symbol} ${rate.code}") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Text("Category", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExpenseCatalog.categories.forEach { cat ->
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
                Text("Trip Day", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (dayIndex > 1) dayIndex-- }) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Previous day")
                    }
                    Text("Day $dayIndex", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { if (dayIndex < maxDays.coerceAtLeast(1)) dayIndex++ }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Next day")
                    }
                }
            }

            if (members.isNotEmpty()) {
                Text("Paid By", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = paidByMemberId == null,
                        onClick = { paidByMemberId = null },
                        label = { Text("Unassigned") },
                        modifier = Modifier.heightIn(min = 42.dp)
                    )
                    members.forEach { m ->
                        FilterChip(
                            selected = paidByMemberId == m.id,
                            onClick = { paidByMemberId = m.id },
                            label = { Text(m.name) },
                            modifier = Modifier.heightIn(min = 42.dp)
                        )
                    }
                }

                Text("Split Mode", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ExpenseSplitMode.entries.forEach { mode ->
                        FilterChip(
                            selected = splitMode == mode,
                            onClick = { splitMode = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier.heightIn(min = 42.dp)
                        )
                    }
                }

                if (splitMode == ExpenseSplitMode.EQUAL) {
                    Text(
                        "Split among (none checked = everyone):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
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
                } else if (splitMode == ExpenseSplitMode.CUSTOM) {
                    members.forEach { m ->
                        OutlinedTextField(
                            value = customSharesMap[m.id].orEmpty(),
                            onValueChange = { raw ->
                                if (raw.isEmpty() || raw.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                    customSharesMap = customSharesMap + (m.id to raw)
                                }
                            },
                            label = { Text("${m.name} weight / amount ($currencyCode)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            OutlinedTextField(
                value = tagsInput,
                onValueChange = { tagsInput = it },
                label = { Text("Tags (comma-separated, e.g. business,toll)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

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
                    val encodedIds = if (splitMode == ExpenseSplitMode.EQUAL) {
                        com.example.data.expense.ExpenseSettlementEngine.encodeMemberIds(splitMemberSelection.toList())
                    } else ""
                    val encodedShares = if (splitMode == ExpenseSplitMode.CUSTOM) {
                        com.example.data.expense.ExpenseSettlementEngine.encodeCustomShares(
                            customSharesMap.mapNotNull { (id, txt) ->
                                txt.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }?.let { id to it }
                            }.toMap()
                        )
                    } else ""
                    onSave(
                        title,
                        category,
                        parsedAmount,
                        currencyCode,
                        dayIndex,
                        notes,
                        paidByMemberId,
                        splitMode.name,
                        encodedIds,
                        encodedShares,
                        tagsInput
                    )
                    onDismiss()
                },
                enabled = title.isNotBlank() && parsedAmount > 0.0,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("expense_save_button")
            ) {
                Text(if (editing == null) "Save Expense" else "Update Expense")
            }

            if (onDelete != null) {
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("expense_delete_button")
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Remove Expense")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyRatesSheet(
    homeCurrencyCode: String,
    currencies: List<CurrencyRateEntity>,
    onSetHomeCurrency: (String) -> Unit,
    onSaveRate: (code: String, name: String, symbol: String, unitsPerUsd: Double) -> Unit,
    onDeleteRate: (String) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAddForm by remember { mutableStateOf(false) }
    var editingRate by remember { mutableStateOf<CurrencyRateEntity?>(null) }

    var codeInput by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    var symbolInput by remember { mutableStateOf("") }
    var rateInput by remember { mutableStateOf("") }

    fun loadForEdit(rate: CurrencyRateEntity) {
        editingRate = rate
        codeInput = rate.code
        nameInput = rate.name
        symbolInput = rate.symbol
        rateInput = ExpenseCatalog.formatRatePreview(rate.unitsPerUsd)
        showAddForm = true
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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Offline Currency Rates", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Stored locally · Relative to 1.00 USD",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onResetDefaults,
                    modifier = Modifier.testTag("rates_reset_defaults_button")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset default rates")
                }
            }

            if (showAddForm) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            if (editingRate == null) "Add Custom Currency" else "Edit ${editingRate?.code} Rate",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = codeInput,
                                onValueChange = { if (it.length <= 5) codeInput = it.uppercase(Locale.US) },
                                label = { Text("Code") },
                                enabled = editingRate == null,
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = symbolInput,
                                onValueChange = { if (it.length <= 4) symbolInput = it },
                                label = { Text("Symbol") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text("Currency name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = rateInput,
                            onValueChange = { input ->
                                if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,4}$"))) {
                                    rateInput = input
                                }
                            },
                            label = { Text("Units per 1 USD") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("currency_rate_value_input")
                        )
                        val parsed = rateInput.toDoubleOrNull() ?: 0.0
                        val normalizedCode = codeInput.trim().uppercase(Locale.US)
                        val isUsdAddConflict = editingRate == null && normalizedCode == "USD"
                        val codeValid = normalizedCode.matches(Regex("^[A-Z]{2,5}$")) && !isUsdAddConflict
                        val rateValid = parsed.isFinite() && parsed > 0.0
                        if ((codeInput.isNotEmpty() && !codeValid) || (rateInput.isNotEmpty() && !rateValid)) {
                            Text(
                                text = when {
                                    isUsdAddConflict -> "USD is the locked 1.00 base currency and cannot be added."
                                    codeInput.isNotEmpty() && !codeValid -> "Enter a 2–5 letter alphabetic currency code."
                                    else -> "Exchange rate must be greater than 0."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    showAddForm = false
                                    editingRate = null
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Cancel") }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    onSaveRate(codeInput, nameInput, symbolInput, parsed)
                                    showAddForm = false
                                    editingRate = null
                                    codeInput = ""
                                    nameInput = ""
                                    symbolInput = ""
                                    rateInput = ""
                                },
                                enabled = codeValid && rateValid,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("currency_rate_save_button")
                            ) { Text("Save Rate") }
                        }
                    }
                }
            } else {
                OutlinedButton(
                    onClick = {
                        editingRate = null
                        codeInput = ""
                        nameInput = ""
                        symbolInput = ""
                        rateInput = ""
                        showAddForm = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("add_custom_currency_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Custom Currency")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(currencies, key = { it.code }) { rate ->
                    val isHome = rate.code.equals(homeCurrencyCode, ignoreCase = true)
                    Card(
                        onClick = { onSetHomeCurrency(rate.code) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isHome) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isHome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "${rate.symbol}  ${rate.code}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    if (isHome) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Text(
                                                    "Base",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    "${rate.name} · 1 USD = ${ExpenseCatalog.formatRatePreview(rate.unitsPerUsd)} ${rate.code}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (rate.code != "USD") {
                                    IconButton(onClick = { loadForEdit(rate) }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit ${rate.code} rate", modifier = Modifier.size(18.dp))
                                    }
                                    if (!isHome) {
                                        IconButton(onClick = { onDeleteRate(rate.code) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete ${rate.code}", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
