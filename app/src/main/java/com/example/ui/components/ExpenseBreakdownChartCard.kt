package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.expense.ExpenseCatalog
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.ExpenseEntity
import java.util.Locale

private enum class ChartScope(val label: String) {
    DAY("Day"),
    TRIP("All Days")
}

private enum class ChartMode(val label: String, val icon: ImageVector) {
    DONUT("Breakdown", Icons.Rounded.DonutLarge),
    BARS("By Day", Icons.Rounded.BarChart)
}

private enum class SpendBucket(val label: String, val icon: ImageVector) {
    DINING("Dining", Icons.Rounded.Restaurant),
    ACTIVITIES("Activities", Icons.Rounded.Museum),
    TRANSPORT("Transport", Icons.Rounded.DirectionsTransit),
    OTHER("Other", Icons.AutoMirrored.Rounded.ReceiptLong)
}

private data class BucketSlice(
    val bucket: SpendBucket,
    val totalHome: Double,
    val count: Int,
    val share: Float,
    val color: Color
)

private fun bucketForCategory(category: String): SpendBucket = when (category) {
    "Food & Dining" -> SpendBucket.DINING
    "Sightseeing" -> SpendBucket.ACTIVITIES
    "Transport", "Tolls & Fees" -> SpendBucket.TRANSPORT
    else -> SpendBucket.OTHER
}

/**
 * Native Jetpack Compose interactive spending breakdown chart for the itinerary planner.
 * Visualizes travel expenses categorized by Dining, Activities, Transport (and Other if present)
 * with both an interactive animated Donut chart and a multi-day stacked Bar chart.
 */
@Composable
fun ExpenseBreakdownChartCard(
    selectedDayIndex: Int,
    dayCount: Int,
    allTripExpenses: List<ExpenseEntity>,
    currencies: List<CurrencyRateEntity>,
    homeCurrencyCode: String,
    dailySpendingLimit: Double = 0.0,
    onJumpToDay: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val rateMap = remember(currencies) { ExpenseCatalog.rateMap(currencies) }

    var scope by remember { mutableStateOf(ChartScope.TRIP) }
    var chartMode by remember { mutableStateOf(ChartMode.DONUT) }
    var selectedBucket by remember { mutableStateOf<SpendBucket?>(null) }
    var focusedBarDay by remember(selectedDayIndex) { mutableIntStateOf(selectedDayIndex) }

    val diningColor = MaterialTheme.colorScheme.secondary
    val activitiesColor = MaterialTheme.colorScheme.primary
    val transportColor = MaterialTheme.colorScheme.tertiary
    val otherColor = MaterialTheme.colorScheme.outline

    fun colorFor(bucket: SpendBucket): Color = when (bucket) {
        SpendBucket.DINING -> diningColor
        SpendBucket.ACTIVITIES -> activitiesColor
        SpendBucket.TRANSPORT -> transportColor
        SpendBucket.OTHER -> otherColor
    }

    val scopedExpenses = remember(allTripExpenses, scope, selectedDayIndex) {
        if (scope == ChartScope.DAY) {
            allTripExpenses.filter { it.dayIndex == selectedDayIndex }
        } else {
            allTripExpenses
        }
    }

    val slices = remember(scopedExpenses, homeCurrencyCode, rateMap, diningColor, activitiesColor, transportColor, otherColor) {
        val totals = mutableMapOf<SpendBucket, Double>()
        val counts = mutableMapOf<SpendBucket, Int>()
        scopedExpenses.forEach { expense ->
            val bucket = bucketForCategory(expense.category)
            val converted = ExpenseCatalog.convert(expense.amount, expense.currencyCode, homeCurrencyCode, rateMap)
            totals[bucket] = (totals[bucket] ?: 0.0) + converted
            counts[bucket] = (counts[bucket] ?: 0) + 1
        }
        val grandTotal = totals.values.sum()
        SpendBucket.entries.mapNotNull { bucket ->
            val t = totals[bucket] ?: 0.0
            val c = counts[bucket] ?: 0
            // Always show Dining, Activities, and Transport in legend; show Other only if non-zero
            if (bucket == SpendBucket.OTHER && t <= 0.0) null
            else BucketSlice(
                bucket = bucket,
                totalHome = t,
                count = c,
                share = if (grandTotal > 0.0) (t / grandTotal).toFloat() else 0f,
                color = colorFor(bucket)
            )
        }
    }

    val totalSpend = remember(slices) { slices.sumOf { it.totalHome } }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("expense_breakdown_chart_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Mode toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Spending Breakdown",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Dining · Activities · Transport",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ChartMode.entries.forEach { mode ->
                        val active = chartMode == mode
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                chartMode = mode
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("chart_mode_${mode.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = mode.icon,
                                    contentDescription = mode.label,
                                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Scope chips (shown in Donut mode)
            if (chartMode == ChartMode.DONUT) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = scope == ChartScope.DAY,
                        onClick = {
                            scope = ChartScope.DAY
                            selectedBucket = null
                        },
                        label = { Text("Day $selectedDayIndex") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("chart_scope_day")
                    )
                    FilterChip(
                        selected = scope == ChartScope.TRIP,
                        onClick = {
                            scope = ChartScope.TRIP
                            selectedBucket = null
                        },
                        label = { Text("All Days ($dayCount)") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("chart_scope_trip")
                    )
                }
            }

            AnimatedContent(
                targetState = chartMode,
                label = "expense_chart_mode"
            ) { mode ->
                when (mode) {
                    ChartMode.DONUT -> {
                        DonutBreakdownSection(
                            slices = slices,
                            totalSpend = totalSpend,
                            selectedBucket = selectedBucket,
                            homeCurrencyCode = homeCurrencyCode,
                            rateMap = rateMap,
                            onSelectBucket = { bucket ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedBucket = if (selectedBucket == bucket) null else bucket
                            }
                        )
                    }
                    ChartMode.BARS -> {
                        DailyStackedBarSection(
                            dayCount = dayCount.coerceAtLeast(1),
                            allTripExpenses = allTripExpenses,
                            focusedDay = focusedBarDay,
                            homeCurrencyCode = homeCurrencyCode,
                            dailySpendingLimit = dailySpendingLimit,
                            rateMap = rateMap,
                            diningColor = diningColor,
                            activitiesColor = activitiesColor,
                            transportColor = transportColor,
                            otherColor = otherColor,
                            onFocusDay = { day ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                focusedBarDay = day
                                onJumpToDay(day)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DonutBreakdownSection(
    slices: List<BucketSlice>,
    totalSpend: Double,
    selectedBucket: SpendBucket?,
    homeCurrencyCode: String,
    rateMap: Map<String, CurrencyRateEntity>,
    onSelectBucket: (SpendBucket) -> Unit
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val animProgress by animateFloatAsState(
        targetValue = if (totalSpend > 0.0) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "donut_sweep"
    )

    val focusedSlice = selectedBucket?.let { b -> slices.firstOrNull { it.bucket == b } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(186.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(174.dp)) {
                val baseStroke = 22.dp.toPx()
                val activeStroke = 28.dp.toPx()
                val inset = activeStroke / 2f + 4.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)

                // Background ring track
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = baseStroke, cap = StrokeCap.Butt)
                )

                if (totalSpend > 0.0) {
                    val nonZero = slices.filter { it.share > 0f }
                    val gapDegrees = if (nonZero.size > 1) 3.5f else 0f
                    var startAngle = -90f
                    nonZero.forEach { slice ->
                        val fullSweep = slice.share * 360f * animProgress
                        val sweep = (fullSweep - gapDegrees).coerceAtLeast(1f)
                        val isHighlighted = selectedBucket == null || selectedBucket == slice.bucket
                        drawArc(
                            color = if (isHighlighted) slice.color else slice.color.copy(alpha = 0.25f),
                            startAngle = startAngle + gapDegrees / 2f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(
                                width = if (selectedBucket == slice.bucket) activeStroke else baseStroke,
                                cap = StrokeCap.Butt
                            )
                        )
                        startAngle += fullSweep
                    }
                }
            }

            // Center label
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = focusedSlice?.bucket?.label ?: "Total",
                    style = MaterialTheme.typography.labelSmall,
                    color = focusedSlice?.color ?: MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = ExpenseCatalog.formatMoney(
                        focusedSlice?.totalHome ?: totalSpend,
                        homeCurrencyCode,
                        rateMap
                    ),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (focusedSlice != null) {
                    Text(
                        text = "${String.format(Locale.US, "%.0f", focusedSlice.share * 100f)}% · ${focusedSlice.count} items",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (totalSpend <= 0.0) {
                    Text(
                        text = "No spending yet",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Interactive category breakdown rows
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            slices.forEach { slice ->
                val isSelected = selectedBucket == slice.bucket
                val pctLabel = "${String.format(Locale.US, "%.0f", slice.share * 100f)}%"
                Surface(
                    onClick = { onSelectBucket(slice.bucket) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) slice.color.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = if (isSelected) BorderStroke(1.dp, slice.color.copy(alpha = 0.6f)) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chart_slice_${slice.bucket.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(slice.color)
                                )
                                Icon(
                                    imageVector = slice.bucket.icon,
                                    contentDescription = slice.bucket.label,
                                    tint = slice.color,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = slice.bucket.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                )
                                if (slice.count > 0) {
                                    Text(
                                        text = "(${slice.count})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = pctLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = ExpenseCatalog.formatMoney(slice.totalHome, homeCurrencyCode, rateMap),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            if (slice.share > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(slice.share.coerceIn(0.02f, 1f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(slice.color)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyStackedBarSection(
    dayCount: Int,
    allTripExpenses: List<ExpenseEntity>,
    focusedDay: Int,
    homeCurrencyCode: String,
    dailySpendingLimit: Double,
    rateMap: Map<String, CurrencyRateEntity>,
    diningColor: Color,
    activitiesColor: Color,
    transportColor: Color,
    otherColor: Color,
    onFocusDay: (Int) -> Unit
) {
    data class DayBarData(
        val day: Int,
        val dining: Double,
        val activities: Double,
        val transport: Double,
        val other: Double
    ) {
        val total: Double get() = dining + activities + transport + other
    }

    val bars = remember(dayCount, allTripExpenses, homeCurrencyCode, rateMap) {
        (1..dayCount).map { day ->
            val items = allTripExpenses.filter { it.dayIndex == day }
            var d = 0.0
            var a = 0.0
            var t = 0.0
            var o = 0.0
            items.forEach { e ->
                val v = ExpenseCatalog.convert(e.amount, e.currencyCode, homeCurrencyCode, rateMap)
                when (bucketForCategory(e.category)) {
                    SpendBucket.DINING -> d += v
                    SpendBucket.ACTIVITIES -> a += v
                    SpendBucket.TRANSPORT -> t += v
                    SpendBucket.OTHER -> o += v
                }
            }
            DayBarData(day, d, a, t, o)
        }
    }

    val maxTotal = remember(bars, dailySpendingLimit) {
        maxOf(bars.maxOfOrNull { it.total } ?: 0.0, dailySpendingLimit).coerceAtLeast(1.0)
    }
    val focusedData = bars.firstOrNull { it.day == focusedDay } ?: bars.firstOrNull()
    val errorColor = MaterialTheme.colorScheme.error

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (focusedData != null) {
            val isOver = dailySpendingLimit > 0.0 && focusedData.total > dailySpendingLimit
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isOver) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isOver) "Day ${focusedData.day} · Over budget" else "Day ${focusedData.day}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isOver) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (dailySpendingLimit > 0.0) {
                            "${ExpenseCatalog.formatMoney(focusedData.total, homeCurrencyCode, rateMap)} / ${ExpenseCatalog.formatMoney(dailySpendingLimit, homeCurrencyCode, rateMap)}"
                        } else {
                            ExpenseCatalog.formatMoney(focusedData.total, homeCurrencyCode, rateMap)
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isOver) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(bars, key = { it.day }) { bar ->
                    val isFocused = bar.day == focusedDay
                    val heightFraction = (bar.total / maxTotal).toFloat().coerceIn(0f, 1f)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                        modifier = Modifier
                            .width(44.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onFocusDay(bar.day) }
                            .background(if (isFocused) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent)
                            .padding(vertical = 6.dp)
                            .testTag("chart_bar_day_${bar.day}")
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .width(24.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f))
                            )
                            if (bar.total > 0.0) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(heightFraction.coerceAtLeast(0.08f))
                                        .clip(RoundedCornerShape(6.dp)),
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    if (bar.other > 0.0) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight((bar.other / bar.total).toFloat().coerceAtLeast(0.02f))
                                                .background(otherColor)
                                        )
                                    }
                                    if (bar.transport > 0.0) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight((bar.transport / bar.total).toFloat().coerceAtLeast(0.02f))
                                                .background(transportColor)
                                        )
                                    }
                                    if (bar.activities > 0.0) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight((bar.activities / bar.total).toFloat().coerceAtLeast(0.02f))
                                                .background(activitiesColor)
                                        )
                                    }
                                    if (bar.dining > 0.0) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight((bar.dining / bar.total).toFloat().coerceAtLeast(0.02f))
                                                .background(diningColor)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        val barOverLimit = dailySpendingLimit > 0.0 && bar.total > dailySpendingLimit
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "D${bar.day}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isFocused || barOverLimit) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = when {
                                    barOverLimit -> errorColor
                                    isFocused -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Clip
                            )
                            if (barOverLimit) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(errorColor)
                                )
                            }
                        }
                    }
                }
            }

            if (dailySpendingLimit > 0.0) {
                val limitFraction = (dailySpendingLimit / maxTotal).toFloat().coerceIn(0f, 1f)
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 6.dp, bottom = 28.dp)
                ) {
                    val y = size.height * (1f - limitFraction)
                    drawLine(
                        color = errorColor.copy(alpha = 0.72f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                }
            }
        }

        // Compact Legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MiniDotLegend("Dining", diningColor)
            MiniDotLegend("Activities", activitiesColor)
            MiniDotLegend("Transport", transportColor)
        }
    }
}

@Composable
private fun MiniDotLegend(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
