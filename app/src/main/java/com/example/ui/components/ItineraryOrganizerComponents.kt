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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ItineraryItemEntity
import com.example.data.local.PlaceEntity
import com.example.data.model.DistanceUnit
import com.example.ui.Formatters
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.PositiveEmeraldContainer
import com.example.ui.theme.positiveContainerColor
import com.example.ui.theme.positiveContentColor

enum class SavedSpotTrayFilter(val label: String) {
    ALL("All"),
    FOOD("Dining"),
    TOURIST("Attractions")
}

enum class DayStopFilter(val label: String) {
    ALL("All"),
    TOURIST("Attractions"),
    FOOD("Dining"),
    CUSTOM("Custom")
}

enum class DayPeriod(val label: String, val icon: ImageVector) {
    MORNING("Morning", Icons.Rounded.WbTwilight),
    AFTERNOON("Afternoon", Icons.Rounded.WbSunny),
    EVENING("Evening", Icons.Rounded.NightsStay)
}

fun dayPeriodForMinute(minuteOfDay: Int): DayPeriod = when {
    minuteOfDay < 720 -> DayPeriod.MORNING      // Before 12:00 PM
    minuteOfDay < 1020 -> DayPeriod.AFTERNOON   // 12:00 PM – 4:59 PM
    else -> DayPeriod.EVENING                   // 5:00 PM+
}

/**
 * Picks a sensible non-overlapping time slot on a day for a dining spot or attraction.
 */
fun suggestTimeSlotForPlace(
    existingDayItems: List<ItineraryItemEntity>,
    category: String
): Pair<Int, Int> {
    val isFood = category == "FOOD"
    val duration = if (isFood) 75 else 90
    val preferredStarts = if (isFood) {
        listOf(750, 1140, 510, 960) // 12:30 PM lunch, 7:00 PM dinner, 8:30 AM breakfast, 4:00 PM café
    } else {
        listOf(600, 840, 990, 540, 1080) // 10:00 AM, 2:00 PM, 4:30 PM, 9:00 AM, 6:00 PM
    }

    val sorted = existingDayItems.sortedBy { it.startMinuteOfDay }
    for (start in preferredStarts) {
        val end = (start + duration).coerceAtMost(1430)
        val collides = sorted.any { existing ->
            start < existing.endMinuteOfDay && end > existing.startMinuteOfDay
        }
        if (!collides) return start to end
    }

    val latestEnd = sorted.maxOfOrNull { it.endMinuteOfDay } ?: 540
    val fallbackStart = (latestEnd + 15).coerceIn(480, 1380)
    val fallbackEnd = (fallbackStart + duration).coerceAtMost(1439)
    return fallbackStart to fallbackEnd
}

/**
 * Computes time shifts (in minutes) to cleanly resolve overlapping stops on a day
 * using a 15-minute travel buffer between consecutive items.
 */
fun computeOverlapFixes(dayItems: List<ItineraryItemEntity>): List<Pair<Long, Int>> {
    val sorted = dayItems.sortedWith(compareBy({ it.startMinuteOfDay }, { it.sortOrder }))
    val fixes = mutableListOf<Pair<Long, Int>>()
    var prevEnd = -1
    for (item in sorted) {
        val desiredStart = if (prevEnd >= 0 && item.startMinuteOfDay < prevEnd) {
            (prevEnd + 15).coerceAtMost(1420)
        } else {
            item.startMinuteOfDay
        }
        val delta = desiredStart - item.startMinuteOfDay
        if (delta != 0) {
            fixes.add(item.id to delta)
        }
        val duration = (item.endMinuteOfDay - item.startMinuteOfDay).coerceAtLeast(15)
        prevEnd = (desiredStart + duration).coerceAtMost(1439)
    }
    return fixes
}

/**
 * Builds a balanced starter day plan from unscheduled saved attractions and dining spots.
 */
fun selectStarterSpotsForDay(unscheduledSaved: List<PlaceEntity>): List<PlaceEntity> {
    val attractions = unscheduledSaved.filter { it.category == "TOURIST" }.sortedByDescending { it.ratingSignal }
    val dining = unscheduledSaved.filter { it.category == "FOOD" }.sortedByDescending { it.ratingSignal }
    val picks = mutableListOf<PlaceEntity>()
    attractions.getOrNull(0)?.let { picks.add(it) }
    dining.getOrNull(0)?.let { picks.add(it) }
    attractions.getOrNull(1)?.let { picks.add(it) }
    dining.getOrNull(1)?.let { picks.add(it) }
    if (picks.size < 3) {
        unscheduledSaved.filterNot { p -> picks.any { it.id == p.id } }
            .take(3 - picks.size)
            .forEach { picks.add(it) }
    }
    return picks
}

/**
 * Horizontal organizer tray listing saved dining spots and attractions that can be
 * dropped into the selected day with one tap.
 */
@Composable
fun SavedSpotsOrganizerTray(
    savedPlaces: List<PlaceEntity>,
    scheduledPlaceIds: Set<String>,
    selectedDayIndex: Int,
    distanceUnit: DistanceUnit,
    onQuickAddToDay: (PlaceEntity) -> Unit,
    onCustomizeAndAdd: (PlaceEntity) -> Unit,
    onAutoFillDay: () -> Unit,
    onOpenPlace: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var trayFilter by remember { mutableStateOf(SavedSpotTrayFilter.ALL) }

    val unscheduled = remember(savedPlaces, scheduledPlaceIds) {
        savedPlaces.filter { it.id !in scheduledPlaceIds }
    }
    val foodCount = remember(unscheduled) { unscheduled.count { it.category == "FOOD" } }
    val sightCount = remember(unscheduled) { unscheduled.count { it.category == "TOURIST" } }
    val visiblePlaces = remember(unscheduled, trayFilter) {
        when (trayFilter) {
            SavedSpotTrayFilter.ALL -> unscheduled
            SavedSpotTrayFilter.FOOD -> unscheduled.filter { it.category == "FOOD" }
            SavedSpotTrayFilter.TOURIST -> unscheduled.filter { it.category == "TOURIST" }
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("saved_spots_organizer_tray")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bookmark,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Saved Dining & Attractions",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (unscheduled.isEmpty()) {
                                if (savedPlaces.isEmpty()) "Bookmark places in Explore to organize here"
                                else if (savedPlaces.size == 1) "Your 1 saved spot is scheduled!"
                                else "All ${savedPlaces.size} saved spots are scheduled!"
                            } else {
                                "${unscheduled.size} ready to add to Day $selectedDayIndex"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (unscheduled.size >= 2) {
                    FilledTonalButton(
                        onClick = onAutoFillDay,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("auto_fill_day_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Auto-fill", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }

            if (unscheduled.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(SavedSpotTrayFilter.entries) { tab ->
                        val count = when (tab) {
                            SavedSpotTrayFilter.ALL -> unscheduled.size
                            SavedSpotTrayFilter.FOOD -> foodCount
                            SavedSpotTrayFilter.TOURIST -> sightCount
                        }
                        FilterChip(
                            selected = trayFilter == tab,
                            onClick = { trayFilter = tab },
                            label = { Text("${tab.label} ($count)") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                if (visiblePlaces.isEmpty()) {
                    Text(
                        text = "No unscheduled ${trayFilter.label.lowercase()} saved right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(visiblePlaces, key = { it.id }) { place ->
                            SavedSpotCard(
                                place = place,
                                selectedDayIndex = selectedDayIndex,
                                distanceUnit = distanceUnit,
                                onQuickAdd = { onQuickAddToDay(place) },
                                onCustomize = { onCustomizeAndAdd(place) },
                                onOpenPlace = { onOpenPlace(place.id) }
                            )
                        }
                    }
                }
            } else if (savedPlaces.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(positiveContainerColor())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = positiveContentColor(),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Every saved restaurant & attraction is placed on your itinerary.",
                        style = MaterialTheme.typography.bodySmall,
                        color = positiveContentColor()
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedSpotCard(
    place: PlaceEntity,
    selectedDayIndex: Int,
    distanceUnit: DistanceUnit,
    onQuickAdd: () -> Unit,
    onCustomize: () -> Unit,
    onOpenPlace: () -> Unit
) {
    val isFood = place.category == "FOOD"
    val accent = if (isFood) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    val accentContainer = if (isFood) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .width(210.dp)
            .clickable(onClick = onOpenPlace)
            .testTag("tray_saved_place_${place.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFood) Icons.Rounded.Restaurant else Icons.Rounded.Museum,
                        contentDescription = if (isFood) "Dining spot" else "Attraction",
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = place.name,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(place.subType)
                            if (place.cuisine.isNotBlank()) append(" · ${place.cuisine}")
                            else append(" · ${Formatters.distance(place.distanceKm, distanceUnit)}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onQuickAdd,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = accentContainer,
                        contentColor = accent
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("quick_add_day_${place.id}")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Day $selectedDayIndex",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = onCustomize,
                    modifier = Modifier.testTag("customize_add_${place.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Pick custom time slot",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Shows attractions/dining breakdown, total scheduled duration, and category filter
 * pills for the currently selected day.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayOverviewBar(
    dayItems: List<ItineraryItemEntity>,
    selectedFilter: DayStopFilter,
    onSelectFilter: (DayStopFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val sightCount = remember(dayItems) { dayItems.count { it.category == "TOURIST" } }
    val foodCount = remember(dayItems) { dayItems.count { it.category == "FOOD" } }
    val customCount = remember(dayItems) { dayItems.count { it.category != "TOURIST" && it.category != "FOOD" } }
    val totalMinutes = remember(dayItems) {
        dayItems.sumOf { (it.endMinuteOfDay - it.startMinuteOfDay).coerceAtLeast(15) }
    }
    val durationLabel = remember(totalMinutes) {
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(visible = dayItems.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallSummaryBadge(
                    icon = Icons.Rounded.Museum,
                    label = "$sightCount sight${if (sightCount == 1) "" else "s"}",
                    tint = MaterialTheme.colorScheme.primary,
                    bg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                )
                SmallSummaryBadge(
                    icon = Icons.Rounded.Restaurant,
                    label = "$foodCount dining",
                    tint = MaterialTheme.colorScheme.secondary,
                    bg = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                )
                SmallSummaryBadge(
                    icon = Icons.Rounded.Schedule,
                    label = durationLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    bg = MaterialTheme.colorScheme.surfaceContainer
                )
            }
        }

        AnimatedVisibility(visible = dayItems.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DayStopFilter.entries) { filter ->
                    val count = when (filter) {
                        DayStopFilter.ALL -> dayItems.size
                        DayStopFilter.TOURIST -> sightCount
                        DayStopFilter.FOOD -> foodCount
                        DayStopFilter.CUSTOM -> customCount
                    }
                    if (filter == DayStopFilter.ALL || count > 0) {
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { onSelectFilter(filter) },
                            label = { Text("${filter.label} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallSummaryBadge(
    icon: ImageVector,
    label: String,
    tint: Color,
    bg: Color
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = tint
            )
        }
    }
}

@Composable
fun DayPeriodHeader(
    period: DayPeriod,
    itemCount: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = period.icon,
            contentDescription = period.label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = period.label.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        )
        Text(
            text = "$itemCount",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
