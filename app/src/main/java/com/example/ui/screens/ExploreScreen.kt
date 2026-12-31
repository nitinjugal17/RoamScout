package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CachedAreaEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.SummaryEntity
import com.example.data.model.AppPreferences
import com.example.data.model.NetworkStatus
import com.example.data.model.ScoutProgress
import com.example.ui.ExploreFilter
import com.example.ui.ExploreSort
import com.example.ui.Formatters
import com.example.ui.components.AutoSummaryHeroCard
import com.example.ui.components.CustomFoodSpecDialog
import com.example.ui.components.OfflineDataCacheCard
import com.example.ui.components.PlaceCard
import com.example.ui.components.PlaceTypeVisuals

/**
 * Streamlined single-window Explore Hub ("one window, one page, one clear option").
 * Keeps real place cards visible right above the fold while offering effortless 1-tap
 * Smart Suggestions, instant area switching, Live Tour launch, and a single Tools menu
 * retaining every feature (Menu Prefs, Offline Cache, Scout Lab, Expenses, Packing, Notes, Settings).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    prefs: AppPreferences,
    networkStatus: NetworkStatus,
    places: List<PlaceEntity>,
    activeAreaPlaces: List<PlaceEntity> = places,
    totalPlaces: Int,
    summary: SummaryEntity?,
    selectedFilter: ExploreFilter,
    selectedSort: ExploreSort = ExploreSort.NEAREST,
    searchQuery: String,
    scoutProgress: ScoutProgress,
    onSelectFilter: (ExploreFilter) -> Unit,
    onSelectSort: (ExploreSort) -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onOpenAreaPicker: () -> Unit,
    onToggleOffline: () -> Unit,
    onScanArea: () -> Unit,
    onDeepScout: () -> Unit,
    onToggleFoodSpec: (String) -> Unit,
    onSaveCustomFoodKeyword: (String) -> Unit,
    onPlaceClick: (String) -> Unit,
    onToggleSave: (String, Boolean) -> Unit,
    tourModeActive: Boolean = false,
    onOpenTourMode: () -> Unit = {},
    cachedAreas: List<CachedAreaEntity> = emptyList(),
    storedSummaries: List<SummaryEntity> = emptyList(),
    totalStoredPlaces: Int = totalPlaces,
    onOpenCacheDetails: () -> Unit = {},
    onOpenMenuPrefs: () -> Unit = {},
    onOpenTools: () -> Unit = onOpenMenuPrefs,
    globalSavedCount: Int? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var showCustomFoodDialog by rememberSaveable { mutableStateOf(false) }
    var showBriefDrawer by rememberSaveable { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    val sightsCount = remember(activeAreaPlaces) { activeAreaPlaces.count { it.category == "TOURIST" } }
    val staysCount = remember(activeAreaPlaces) { activeAreaPlaces.count { it.category == "STAY" } }
    val foodCount = remember(activeAreaPlaces) { activeAreaPlaces.count { it.category == "FOOD" } }
    val pitStopsCount = remember(activeAreaPlaces) { activeAreaPlaces.count { PlaceTypeVisuals.isPitStop(it.category) } }
    val savedCount = globalSavedCount ?: remember(activeAreaPlaces) { activeAreaPlaces.count { it.isSaved } }

    if (showCustomFoodDialog) {
        CustomFoodSpecDialog(
            currentKeyword = prefs.customFoodKeyword,
            onSave = onSaveCustomFoodKeyword,
            onDismiss = { showCustomFoodDialog = false }
        )
    }

    val namedPlaces = remember(activeAreaPlaces) { activeAreaPlaces.filter { it.name.isNotBlank() } }
    val topSight = remember(namedPlaces) {
        namedPlaces.filter { it.category == "TOURIST" }
            .maxByOrNull { (if (it.reviewCount > 0 || it.googleRatingCount > 0) it.ratingSignal * 2f else 0f) + (it.reviewCount * 0.4f) - (it.distanceKm.toFloat() * 0.2f) }
    }
    val quickBite = remember(namedPlaces, prefs.activeFoodSpecs) {
        namedPlaces.filter { it.category == "FOOD" }
            .maxByOrNull { p ->
                val specBonus = if (prefs.activeFoodSpecs.any { "${p.name} ${p.cuisine} ${p.dietaryTags}".contains(it, ignoreCase = true) }) 3f else 0f
                val ratingScore = if (p.reviewCount > 0 || p.googleRatingCount > 0) p.ratingSignal else 0f
                specBonus + ratingScore + (p.menuCount * 0.25f) - (p.distanceKm.toFloat() * 0.35f)
            }
    }
    val topStay = remember(namedPlaces) {
        namedPlaces.filter { it.category == "STAY" }
            .maxByOrNull { p -> (if (p.reviewCount > 0 || p.googleRatingCount > 0) p.ratingSignal else 0f) + (p.reviewCount * 0.3f) - (p.distanceKm.toFloat() * 0.2f) }
    }
    val nearestPitStop = remember(namedPlaces) {
        namedPlaces.filter { PlaceTypeVisuals.isPitStop(it.category) }.minByOrNull { it.distanceKm }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 1000.dp -> 3
            maxWidth >= 600.dp -> 2
            else -> 1
        }

        PullToRefreshBox(
            isRefreshing = scoutProgress.isScanning,
            onRefresh = {
                if (!networkStatus.effectiveOffline && !scoutProgress.isScanning) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onScanArea()
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 1200.dp)
                    .fillMaxSize()
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp)
            ) {
                // 1. Calm Single-Row Top Bar: Area Picker + Live Tour Pill + Tools Sheet
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenAreaPicker()
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("area_picker_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.EditLocationAlt,
                                        contentDescription = "Change area",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = prefs.centerLabel,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (scoutProgress.isScanning) {
                                            PulsingLiveDot(color = MaterialTheme.colorScheme.secondary)
                                        }
                                    }
                                    Text(
                                        text = "${Formatters.distance(prefs.radiusKm, prefs.distanceUnit)} · ${if (networkStatus.effectiveOffline) "Offline cache" else "Live · Tap to switch"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        val tourBg = if (tourModeActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                        val tourFg = if (tourModeActive) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSecondary
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenTourMode()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = tourBg,
                            modifier = Modifier
                                .heightIn(min = 50.dp)
                                .testTag("explore_tour_mode_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Route,
                                    contentDescription = "Open Live Tour Map",
                                    tint = tourFg,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = if (tourModeActive) "LIVE" else "Tour",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = tourFg
                                )
                            }
                        }

                        FilledTonalIconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenTools()
                            },
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("explore_tools_button")
                        ) {
                            Icon(Icons.Rounded.GridView, contentDescription = "All Tools & Settings")
                        }
                    }
                }

                // 2. Single Search Bar + Compact Scout Trigger + Menu Prefs Button
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("Search places, dishes, stays…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                focusedContainerColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("explore_search_input")
                        )

                        FilledTonalIconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenMenuPrefs()
                            },
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("explore_menu_prefs_banner")
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = "Menu preferences")
                        }

                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDeepScout()
                            },
                            enabled = !scoutProgress.isScanning,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier
                                .heightIn(min = 50.dp)
                                .testTag("deep_scout_button")
                        ) {
                            if (scoutProgress.isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Rounded.Radar, contentDescription = "Deep Scout area", modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("Scout", maxLines = 1)
                        }
                    }
                }

                // 3. Easy 1-Tap Smart Suggestions Row
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("explore_smart_suggestions_row")
                    ) {
                        if (topSight != null) {
                            item {
                                SmartPickChip(
                                    label = "Top Sight: ${topSight.name}",
                                    icon = Icons.Rounded.Museum,
                                    onClick = { onPlaceClick(topSight.id) }
                                )
                            }
                        }
                        if (quickBite != null) {
                            item {
                                SmartPickChip(
                                    label = "Best Bite: ${quickBite.name}",
                                    icon = Icons.Rounded.Restaurant,
                                    onClick = { onPlaceClick(quickBite.id) }
                                )
                            }
                        }
                        if (topStay != null) {
                            item {
                                SmartPickChip(
                                    label = "Stay: ${topStay.name}",
                                    icon = Icons.Rounded.Hotel,
                                    onClick = { onPlaceClick(topStay.id) }
                                )
                            }
                        }
                        if (nearestPitStop != null) {
                            item {
                                SmartPickChip(
                                    label = "Pit Stop (${Formatters.distance(nearestPitStop.distanceKm, prefs.distanceUnit)})",
                                    icon = Icons.Rounded.LocalGasStation,
                                    onClick = { onPlaceClick(nearestPitStop.id) }
                                )
                            }
                        }
                        if (activeAreaPlaces.isNotEmpty()) {
                            item {
                                SmartPickChip(
                                    label = "Surprise Me",
                                    icon = Icons.Rounded.Casino,
                                    highlighted = true,
                                    onClick = {
                                        val pool = activeAreaPlaces.filter { it.reviewCount > 0 || it.menuCount > 0 }.ifEmpty { activeAreaPlaces }
                                        val idx = ((System.currentTimeMillis() / 1000L) % pool.size).toInt().coerceIn(0, pool.lastIndex)
                                        onPlaceClick(pool[idx].id)
                                    }
                                )
                            }
                        }
                    }
                }

                // 4. Compact Category Chips Row (with live counts)
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(ExploreFilter.entries) { filter ->
                            val selected = filter == selectedFilter
                            val count = when (filter) {
                                ExploreFilter.ALL -> activeAreaPlaces.size
                                ExploreFilter.TOURIST -> sightsCount
                                ExploreFilter.STAYS -> staysCount
                                ExploreFilter.FOOD -> foodCount
                                ExploreFilter.PIT_STOPS -> pitStopsCount
                                ExploreFilter.SAVED -> savedCount
                            }
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectFilter(filter)
                                },
                                label = { Text("${filter.label} ($count)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("filter_chip_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                // 5. Compact Results Header + Collapsible Brief + Sort Dropdown
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${places.size} ${selectedFilter.label}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                onClick = { showBriefDrawer = !showBriefDrawer },
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .semantics { stateDescription = if (showBriefDrawer) "Expanded" else "Collapsed" }
                                    .testTag("explore_brief_toggle")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                                    Text("Brief", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Icon(
                                        if (showBriefDrawer) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }

                        Box {
                            Surface(
                                onClick = { showSortMenu = true },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.testTag("explore_sort_dropdown_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Text(selectedSort.label, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                ExploreSort.entries.forEach { sort ->
                                    DropdownMenuItem(
                                        text = { Text(sort.label) },
                                        leadingIcon = if (sort == selectedSort) {
                                            { Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        onClick = {
                                            onSelectSort(sort)
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Expandable Area Brief + Offline Data Cache (keeps main list uncluttered!)
                item {
                    AnimatedVisibility(
                        visible = showBriefDrawer,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AutoSummaryHeroCard(
                                summary = summary,
                                areaLabel = prefs.centerLabel,
                                activeSpecs = prefs.activeFoodSpecs,
                                customKeyword = prefs.customFoodKeyword,
                                isOffline = networkStatus.effectiveOffline,
                                isScanning = scoutProgress.isScanning,
                                onRefreshClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDeepScout()
                                }
                            )
                            OfflineDataCacheCard(
                                cachedAreas = cachedAreas,
                                summaries = storedSummaries,
                                totalPlaces = totalStoredPlaces,
                                isOffline = networkStatus.effectiveOffline,
                                onClick = onOpenCacheDetails
                            )
                        }
                    }
                }

                // 6. Immediate Place Cards Grid / List
                if (places.isEmpty()) {
                    item {
                        val hasFilterOrSearch = searchQuery.isNotBlank() || (selectedFilter == ExploreFilter.FOOD && prefs.activeFoodSpecs.isNotEmpty())
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 28.dp, vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.TravelExplore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = when {
                                    selectedFilter == ExploreFilter.SAVED -> "No saved places yet"
                                    hasFilterOrSearch && activeAreaPlaces.isNotEmpty() -> "No matches for current filters"
                                    else -> "No places found nearby"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = when {
                                    selectedFilter == ExploreFilter.SAVED -> "Bookmark any spot to pin it for offline travel."
                                    hasFilterOrSearch && activeAreaPlaces.isNotEmpty() -> "Try clearing your search or adjusting dietary filters."
                                    else -> "Tap Scan to discover sights, dining, stays & pit stops around ${prefs.centerLabel}."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            if (hasFilterOrSearch && activeAreaPlaces.isNotEmpty()) {
                                Spacer(Modifier.height(14.dp))
                                OutlinedButton(
                                    onClick = {
                                        onSearchQueryChange("")
                                        onSelectFilter(ExploreFilter.ALL)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Clear Filters")
                                }
                            } else if (!networkStatus.effectiveOffline && selectedFilter != ExploreFilter.SAVED) {
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = onScanArea,
                                    enabled = !scoutProgress.isScanning,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Scan ${prefs.centerLabel}")
                                }
                            }
                        }
                    }
                } else {
                    val placeRows = places.chunked(columns)
                    items(placeRows, key = { row -> row.joinToString("_") { it.id } }) { rowPlaces ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max)
                                .padding(horizontal = 16.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowPlaces.forEach { place ->
                                PlaceCard(
                                    place = place,
                                    unit = prefs.distanceUnit,
                                    activeSpecs = prefs.activeFoodSpecs,
                                    onClick = { onPlaceClick(place.id) },
                                    onToggleSave = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleSave(place.id, place.isSaved)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .animateItem()
                                )
                            }
                            repeat(columns - rowPlaces.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartPickChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (highlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (highlighted) MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 200.dp)
            )
        }
    }
}

@Composable
private fun PulsingLiveDot(color: Color) {
    val transition = rememberInfiniteTransition(label = "live_dot")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )
    Box(
        modifier = Modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
    )
}
