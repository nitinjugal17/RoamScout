package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.LocalActivity
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.expense.CategorySpendSummary
import com.example.data.expense.ExpenseCatalog
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.TripEntity
import com.example.ui.components.AddEditExpenseSheet
import com.example.ui.components.CurrencyRatesSheet
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.PositiveEmeraldContainer
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.WarningGold
import kotlinx.coroutines.launch

@Composable
fun ExpensesScreen(
    activeTrip: TripEntity?,
    selectedDayIndex: Int,
    homeCurrencyCode: String,
    expenses: List<ExpenseEntity>,
    currencies: List<CurrencyRateEntity>,
    onBack: () -> Unit,
    onAddOrUpdateExpense: (title: String, category: String, amount: Double, currencyCode: String, dayIndex: Int, notes: String, existingId: Long) -> Unit,
    onDeleteExpense: (Long) -> Unit,
    onSetHomeCurrency: (String) -> Unit,
    onSaveCurrencyRate: (code: String, name: String, symbol: String, unitsPerUsd: Double) -> Unit,
    onDeleteCurrencyRate: (String) -> Unit,
    onResetDefaultRates: () -> Unit,
    onExportText: suspend () -> String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val effectiveCurrencies = remember(currencies) {
        currencies.ifEmpty { ExpenseCatalog.defaultCurrencies }
    }
    val rateMap = remember(effectiveCurrencies) { ExpenseCatalog.rateMap(effectiveCurrencies) }

    var selectedCategoryFilter by remember { mutableStateOf<String?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var showRatesSheet by remember { mutableStateOf(false) }
    var showConverter by remember { mutableStateOf(false) }

    val totalSpendInHome = remember(expenses, homeCurrencyCode, rateMap) {
        expenses.sumOf { ExpenseCatalog.convert(it.amount, it.currencyCode, homeCurrencyCode, rateMap) }
    }
    val breakdown = remember(expenses, homeCurrencyCode, rateMap) {
        ExpenseCatalog.computeCategoryBreakdown(expenses, homeCurrencyCode, rateMap)
    }
    val daySpan = remember(expenses, activeTrip) {
        val activeDays = activeTrip?.dayCount ?: 1
        val maxExpenseDay = expenses.maxOfOrNull { it.dayIndex } ?: 1
        maxOf(activeDays, maxExpenseDay, 1)
    }
    val avgPerDay = if (expenses.isEmpty()) 0.0 else totalSpendInHome / daySpan.toDouble()

    val filteredExpenses = remember(expenses, selectedCategoryFilter) {
        if (selectedCategoryFilter == null) expenses
        else expenses.filter { it.category == selectedCategoryFilter }
    }

    if (showAddSheet || editingExpense != null) {
        val target = editingExpense
        AddEditExpenseSheet(
            editing = target,
            defaultCurrencyCode = homeCurrencyCode,
            defaultDayIndex = selectedDayIndex,
            maxDays = (activeTrip?.dayCount ?: 7).coerceAtLeast(1),
            currencies = effectiveCurrencies,
            onSave = { title, cat, amount, code, day, notes ->
                onAddOrUpdateExpense(title, cat, amount, code, day, notes, target?.id ?: 0L)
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
                            modifier = Modifier.testTag("expenses_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column {
                            Text("Trip Expenses", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = activeTrip?.title ?: "General Offline Budget",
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
                                scope.launch {
                                    val text = onExportText()
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Roam Scout Expense Summary")
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share Expense Summary"))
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
                                    Icon(Icons.Rounded.OfflinePin, contentDescription = null, tint = PositiveEmerald, modifier = Modifier.size(14.dp))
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
                            text = ExpenseCatalog.formatMoney(totalSpendInHome, homeCurrencyCode, rateMap),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatPill(
                                label = "Entries",
                                value = "${expenses.size}",
                                modifier = Modifier.weight(1f)
                            )
                            StatPill(
                                label = "Avg / Day",
                                value = ExpenseCatalog.formatMoney(avgPerDay, homeCurrencyCode, rateMap),
                                modifier = Modifier.weight(1f)
                            )
                            StatPill(
                                label = "Currencies",
                                value = "${effectiveCurrencies.size}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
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
            if (breakdown.isNotEmpty()) {
                item {
                    CategoryBreakdownCard(
                        breakdown = breakdown,
                        totalInHome = totalSpendInHome,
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
                                    selectedCategoryFilter = if (selectedCategoryFilter == cat) null else cat
                                },
                                label = { Text("$cat ($count)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = categoryColor(cat),
                                    selectedLabelColor = Color.White
                                ),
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
                                "Log meals, tickets, transit, and stays in any currency. Totals automatically convert using your locally saved rates.",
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
                    ExpenseRowCard(
                        expense = expense,
                        homeCurrencyCode = homeCurrencyCode,
                        rateMap = rateMap,
                        onClick = { editingExpense = expense }
                    )
                }
            }
        }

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

                    Surface(
                        color = PositiveEmeraldContainer,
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
                                color = PositiveEmerald
                            )
                            Text(
                                "= ${ExpenseCatalog.formatMoney(converted, toCode, rateMap)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = PositiveEmerald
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
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = stroke
                        )
                        var startAngle = -90f
                        breakdown.forEachIndexed { idx, row ->
                            val sweep = (row.percentage * 360f).coerceAtLeast(1.5f)
                            drawArc(
                                color = colors[idx],
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = false,
                                style = stroke
                            )
                            startAngle += sweep
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "${breakdown.size}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "groups",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(catColor)
                                    )
                                    Text(
                                        text = row.category,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${ExpenseCatalog.formatMoney(row.totalInHome, homeCurrencyCode, rateMap)} · $pct%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = {
                                    if (totalInHome > 0.0) row.percentage.coerceIn(0f, 1f) else 0f
                                },
                                color = catColor,
                                trackColor = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpenseRowCard(
    expense: ExpenseEntity,
    homeCurrencyCode: String,
    rateMap: Map<String, CurrencyRateEntity>,
    onClick: () -> Unit
) {
    val accent = categoryColor(expense.category)
    val isForeign = !expense.currencyCode.equals(homeCurrencyCode, ignoreCase = true)
    val converted = ExpenseCatalog.convert(expense.amount, expense.currencyCode, homeCurrencyCode, rateMap)

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("expense_item_${expense.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Day ${expense.dayIndex} · ${expense.category}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
        "Lodging" -> PositiveEmerald
        "Shopping" -> WarningGold
        else -> SignalCrimson
    }
}

private fun categoryIcon(category: String): ImageVector {
    return when (category) {
        "Food & Dining" -> Icons.Rounded.Restaurant
        "Sightseeing" -> Icons.Rounded.LocalActivity
        "Transport" -> Icons.Rounded.DirectionsBus
        "Lodging" -> Icons.Rounded.Hotel
        "Shopping" -> Icons.Rounded.ShoppingBag
        else -> Icons.Rounded.ReceiptLong
    }
}
