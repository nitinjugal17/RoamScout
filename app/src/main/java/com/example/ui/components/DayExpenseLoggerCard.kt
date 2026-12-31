package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.expense.ExpenseCatalog
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.ExpenseEntity
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.PositiveEmeraldContainer
import com.example.ui.theme.WarningGold
import com.example.ui.theme.WarningGoldContainer
import com.example.ui.theme.positiveContainerColor
import com.example.ui.theme.positiveContentColor
import com.example.ui.theme.warningContainerColor
import com.example.ui.theme.warningContentColor
import java.util.Locale

/**
 * Inline offline expense logger embedded directly inside the selected day of the itinerary planner.
 * Displays Dining vs. Activity vs. Other spending totals converted via locally stored rates,
 * quick-add buttons, and the day's tap-to-edit expense log.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayExpenseLoggerCard(
    selectedDayIndex: Int,
    allTripExpenses: List<ExpenseEntity>,
    currencies: List<CurrencyRateEntity>,
    homeCurrencyCode: String,
    dailySpendingLimit: Double = 0.0,
    onSetDailyLimit: (Double) -> Unit = {},
    onQuickAddCategory: (String) -> Unit,
    onEditExpense: (ExpenseEntity) -> Unit,
    onOpenFullExpenses: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showLimitDialog by remember { mutableStateOf(false) }
    val rateMap = remember(currencies) { ExpenseCatalog.rateMap(currencies) }
    val dayExpenses = remember(allTripExpenses, selectedDayIndex) {
        allTripExpenses.filter { it.dayIndex == selectedDayIndex }
            .sortedByDescending { it.spentAt }
    }

    val diningTotal = remember(dayExpenses, homeCurrencyCode, rateMap) {
        dayExpenses.filter { it.category == "Food & Dining" }
            .sumOf { ExpenseCatalog.convert(it.amount, it.currencyCode, homeCurrencyCode, rateMap) }
    }
    val activityTotal = remember(dayExpenses, homeCurrencyCode, rateMap) {
        dayExpenses.filter { it.category == "Sightseeing" }
            .sumOf { ExpenseCatalog.convert(it.amount, it.currencyCode, homeCurrencyCode, rateMap) }
    }
    val otherTotal = remember(dayExpenses, homeCurrencyCode, rateMap) {
        dayExpenses.filter { it.category != "Food & Dining" && it.category != "Sightseeing" }
            .sumOf { ExpenseCatalog.convert(it.amount, it.currencyCode, homeCurrencyCode, rateMap) }
    }
    val dayTotal = diningTotal + activityTotal + otherTotal

    val tripTotal = remember(allTripExpenses, homeCurrencyCode, rateMap) {
        allTripExpenses.sumOf { ExpenseCatalog.convert(it.amount, it.currencyCode, homeCurrencyCode, rateMap) }
    }

    val diningColor = MaterialTheme.colorScheme.secondary
    val activityColor = MaterialTheme.colorScheme.primary
    val otherColor = MaterialTheme.colorScheme.tertiary

    val isOverBudget = dailySpendingLimit > 0.0 && dayTotal > dailySpendingLimit
    val isNearBudget = dailySpendingLimit > 0.0 && !isOverBudget && dayTotal >= dailySpendingLimit * 0.8

    if (showLimitDialog) {
        DailyBudgetLimitDialog(
            currentLimit = dailySpendingLimit,
            homeCurrencyCode = homeCurrencyCode,
            rateMap = rateMap,
            onSave = { newLimit ->
                onSetDailyLimit(newLimit)
                showLimitDialog = false
            },
            onDismiss = { showLimitDialog = false }
        )
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isOverBudget) 1.5.dp else 1.dp,
            color = when {
                isOverBudget -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                isNearBudget -> WarningGold.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("day_expense_logger_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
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
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = "Daily spending",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Day $selectedDayIndex Spending",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.OfflinePin,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "Offline",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (allTripExpenses.isEmpty()) {
                                "Log meals & activities in any currency"
                            } else {
                                "Trip total: ${ExpenseCatalog.formatMoney(tripTotal, homeCurrencyCode, rateMap)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = ExpenseCatalog.formatMoney(dayTotal, homeCurrencyCode, rateMap),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isOverBudget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("day_expense_total")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(
                            onClick = { showLimitDialog = true },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("day_expense_set_limit_button")
                        ) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = if (dailySpendingLimit > 0.0) "Limit" else "Set Limit",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        TextButton(
                            onClick = onOpenFullExpenses,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("day_expense_all_days_button")
                        ) {
                            Text("All", style = MaterialTheme.typography.labelSmall)
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = "Open full expense tracker",
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            // Daily Budget Progress & Warning Banner
            AnimatedVisibility(visible = dailySpendingLimit > 0.0) {
                val pct = ((dayTotal / dailySpendingLimit.coerceAtLeast(0.01)) * 100.0).toInt()
                val progressFraction = (dayTotal / dailySpendingLimit.coerceAtLeast(0.01)).toFloat().coerceIn(0f, 1f)
                val barColor = when {
                    isOverBudget -> MaterialTheme.colorScheme.error
                    isNearBudget -> warningContentColor()
                    else -> positiveContentColor()
                }
                val bannerBg = when {
                    isOverBudget -> MaterialTheme.colorScheme.errorContainer
                    isNearBudget -> warningContainerColor()
                    else -> positiveContainerColor()
                }
                val bannerFg = when {
                    isOverBudget -> MaterialTheme.colorScheme.onErrorContainer
                    isNearBudget -> warningContentColor()
                    else -> positiveContentColor()
                }
                val statusMessage = when {
                    isOverBudget -> {
                        val overAmt = ExpenseCatalog.formatMoney(dayTotal - dailySpendingLimit, homeCurrencyCode, rateMap)
                        "Over daily budget by $overAmt ($pct%)"
                    }
                    isNearBudget -> {
                        val leftAmt = ExpenseCatalog.formatMoney((dailySpendingLimit - dayTotal).coerceAtLeast(0.0), homeCurrencyCode, rateMap)
                        "Near daily limit · $leftAmt left ($pct%)"
                    }
                    else -> {
                        val leftAmt = ExpenseCatalog.formatMoney((dailySpendingLimit - dayTotal).coerceAtLeast(0.0), homeCurrencyCode, rateMap)
                        "On track · $leftAmt remaining of ${ExpenseCatalog.formatMoney(dailySpendingLimit, homeCurrencyCode, rateMap)}"
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bannerBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(
                            when {
                                isOverBudget -> "budget_warning_exceeded"
                                isNearBudget -> "budget_warning_near"
                                else -> "budget_status_ok"
                            }
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isOverBudget || isNearBudget) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = if (isOverBudget) "Budget exceeded" else "Near budget limit",
                                    tint = bannerFg,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = bannerFg,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = bannerFg
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            }

            // Proportional spending split bar (Dining / Activity / Other)
            AnimatedVisibility(visible = dayTotal > 0.0) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                        horizontalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        val diningWeight = (diningTotal / dayTotal).toFloat()
                        val activityWeight = (activityTotal / dayTotal).toFloat()
                        val otherWeight = (otherTotal / dayTotal).toFloat()
                        if (diningWeight > 0f) {
                            Box(
                                modifier = Modifier
                                    .weight(diningWeight)
                                    .fillMaxHeight()
                                    .background(diningColor)
                            )
                        }
                        if (activityWeight > 0f) {
                            Box(
                                modifier = Modifier
                                    .weight(activityWeight)
                                    .fillMaxHeight()
                                    .background(activityColor)
                            )
                        }
                        if (otherWeight > 0f) {
                            Box(
                                modifier = Modifier
                                    .weight(otherWeight)
                                    .fillMaxHeight()
                                    .background(otherColor)
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SpendLegendChip(
                            label = "Dining",
                            amount = ExpenseCatalog.formatMoney(diningTotal, homeCurrencyCode, rateMap),
                            dotColor = diningColor
                        )
                        SpendLegendChip(
                            label = "Activities",
                            amount = ExpenseCatalog.formatMoney(activityTotal, homeCurrencyCode, rateMap),
                            dotColor = activityColor
                        )
                        if (otherTotal > 0.0) {
                            SpendLegendChip(
                                label = "Other",
                                amount = ExpenseCatalog.formatMoney(otherTotal, homeCurrencyCode, rateMap),
                                dotColor = otherColor
                            )
                        }
                    }
                }
            }

            // Quick-log buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = { onQuickAddCategory("Food & Dining") },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("day_log_dining_button")
                ) {
                    Icon(Icons.Rounded.Restaurant, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Dining", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = { onQuickAddCategory("Sightseeing") },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("day_log_activity_button")
                ) {
                    Icon(Icons.Rounded.Museum, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Activity", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onQuickAddCategory("Transport") },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("day_log_other_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Log other expense", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Other", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }

            // Day's expense list
            if (dayExpenses.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No spending logged on Day $selectedDayIndex yet. Tap Dining, Activity, or \"Log $\" on any scheduled stop.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    dayExpenses.forEachIndexed { idx, expense ->
                        if (idx > 0) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        }
                        val (icon, tint) = categoryVisuals(
                            category = expense.category,
                            diningColor = diningColor,
                            activityColor = activityColor,
                            otherColor = otherColor
                        )
                        val isForeign = !expense.currencyCode.equals(homeCurrencyCode, ignoreCase = true)
                        val convertedHome = if (isForeign) {
                            ExpenseCatalog.convert(expense.amount, expense.currencyCode, homeCurrencyCode, rateMap)
                        } else expense.amount

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditExpense(expense) }
                                .padding(vertical = 10.dp, horizontal = 2.dp)
                                .testTag("day_expense_row_${expense.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(tint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = expense.category,
                                    tint = tint,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = expense.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(expense.category)
                                        if (expense.notes.isNotBlank()) append(" · ${expense.notes}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = ExpenseCatalog.formatMoney(expense.amount, expense.currencyCode, rateMap),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (isForeign) {
                                    Text(
                                        text = "≈ ${ExpenseCatalog.formatMoney(convertedHome, homeCurrencyCode, rateMap)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun SpendLegendChip(
    label: String,
    amount: String,
    dotColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = "$label $amount",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

private fun categoryVisuals(
    category: String,
    diningColor: Color,
    activityColor: Color,
    otherColor: Color
): Pair<ImageVector, Color> = when (category) {
    "Food & Dining" -> Icons.Rounded.Restaurant to diningColor
    "Sightseeing" -> Icons.Rounded.Museum to activityColor
    "Transport" -> Icons.Rounded.DirectionsTransit to otherColor
    "Tolls & Fees" -> Icons.Rounded.Toll to otherColor
    "Lodging" -> Icons.Rounded.Hotel to otherColor
    "Shopping" -> Icons.Rounded.ShoppingBag to otherColor
    else -> Icons.AutoMirrored.Rounded.ReceiptLong to otherColor
}

@Composable
private fun DailyBudgetLimitDialog(
    currentLimit: Double,
    homeCurrencyCode: String,
    rateMap: Map<String, CurrencyRateEntity>,
    onSave: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    val symbol = rateMap[homeCurrencyCode]?.symbol ?: homeCurrencyCode
    var input by remember {
        mutableStateOf(
            if (currentLimit > 0.0) {
                String.format(Locale.US, "%.2f", currentLimit).removeSuffix(".00")
            } else ""
        )
    }
    val parsed = input.replace(",", "").toDoubleOrNull() ?: 0.0
    val presets = remember(homeCurrencyCode) {
        when (homeCurrencyCode) {
            "JPY", "KRW" -> listOf(5000.0, 10000.0, 20000.0, 35000.0)
            "INR" -> listOf(1500.0, 3000.0, 5000.0, 10000.0)
            else -> listOf(50.0, 100.0, 150.0, 250.0)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily Spending Limit") },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Get alerted when any trip day reaches 80% or exceeds your planned budget in $homeCurrencyCode.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { next ->
                        if (next.isEmpty() || next.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            input = next
                        }
                    },
                    label = { Text("Budget per day ($homeCurrencyCode)") },
                    prefix = { Text(symbol) },
                    isError = input.isNotEmpty() && parsed <= 0.0,
                    supportingText = if (input.isNotEmpty() && parsed <= 0.0) {
                        { Text("Enter a positive budget amount or tap Clear.") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_budget_input")
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(presets, key = { it }) { amt ->
                        val active = kotlin.math.abs(parsed - amt) < 0.01
                        FilterChip(
                            selected = active,
                            onClick = {
                                input = String.format(Locale.US, "%.0f", amt)
                            },
                            label = {
                                Text(
                                    ExpenseCatalog.formatMoney(amt, homeCurrencyCode, rateMap)
                                        .removeSuffix(".00"),
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(parsed) },
                enabled = parsed > 0.0,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("daily_budget_save_button")
            ) { Text("Save Limit") }
        },
        dismissButton = {
            Row {
                if (currentLimit > 0.0) {
                    TextButton(
                        onClick = { onSave(0.0) },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Clear") }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Cancel") }
            }
        }
    )
}
