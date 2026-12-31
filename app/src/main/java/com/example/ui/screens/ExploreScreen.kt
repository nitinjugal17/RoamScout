package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CachedAreaEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.SummaryEntity
import com.example.data.model.AppPreferences
import com.example.data.model.FoodSpecsCatalog
import com.example.data.model.NetworkStatus
import com.example.data.model.ScoutProgress
import com.example.ui.ExploreFilter
import com.example.ui.ExploreSort
import com.example.ui.Formatters
import com.example.ui.components.AutoSummaryHeroCard
import com.example.ui.components.CustomFoodSpecDialog
import com.example.ui.components.GuardedDrawableImage
import com.example.ui.components.OfflineDataCacheCard
import com.example.ui.components.PlaceCard
import com.example.ui.components.PlaceTypeVisuals
import com.example.ui.components.StatusPill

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
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var showCustomFoodDialog by remember { mutableStateOf(false) }
    var showFoodPrefs by remember { mutableStateOf(prefs.activeFoodSpecs.isNotEmpty() || prefs.customFoodKeyword.isNotBlank()) }

    val sightsCount = remember(activeAreaPlaces) { activeAreaPlaces.count { it.category == "TOURIST" } }
    val foodCount = remember(activeAreaPlaces) { activeAreaPlaces.count { it.category == "FOOD" } }
    val pitStopsCount = remember(activeAreaPlaces) { activeAreaPlaces.count { PlaceTypeVisuals.isPitStop(it.category) } }
    val savedCount = remember(activeAreaPlaces) { activeAreaPlaces.count { it.isSaved } }

    if (showCustomFoodDialog) {
        CustomFoodSpecDialog(
            currentKeyword = prefs.customFoodKeyword,
            onSave = onSaveCustomFoodKeyword,
            onDismiss = { showCustomFoodDialog = false }
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isShortHeight = maxHeight < 500.dp
        val heroHeight = if (isShortHeight) 162.dp else 212.dp
        val columns = when {
            maxWidth >= 1000.dp -> 3
            maxWidth >= 600.dp -> 2
            else -> 1
        }
        val activePrefCount = remember(prefs) {
            prefs.activeFoodSpecs.size +
                prefs.avoidTags.size +
                prefs.preferredCuisines.size +
                (if (prefs.spicePreference != "Any") 1 else 0) +
                (if (prefs.pricePreference != "Any") 1 else 0) +
                (if (prefs.customFoodKeyword.isNotBlank()) 1 else 0)
        }
        val prefSummary = remember(prefs) {
            buildList {
                addAll(prefs.activeFoodSpecs.take(2))
                if (prefs.avoidTags.isNotEmpty()) add("No ${prefs.avoidTags.first().removePrefix("No ")}")
                if (prefs.spicePreference != "Any") add("${prefs.spicePreference} spice")
                if (prefs.pricePreference != "Any") add(prefs.pricePreference)
                if (prefs.preferredCuisines.isNotEmpty()) add(prefs.preferredCuisines.first())
                if (prefs.customFoodKeyword.isNotBlank()) add(prefs.customFoodKeyword)
            }.joinToString(" · ")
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
                    .fillMaxSize()
                    .widthIn(max = 1200.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                // Editorial Atlas Hero Header
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(heroHeight)
                            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                    ) {
                    GuardedDrawableImage(
                        drawableRes = R.drawable.img_hero_atlas,
                        contentDescription = "Roam Scout coastal atlas banner",
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0x5A072E2B),
                                        Color(0xB8072E2B),
                                        Color(0xE8072E2B)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Roam Scout",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = Color.White
                                    )
                                    if (scoutProgress.isScanning) {
                                        PulsingLiveDot(color = Color(0xFFF5A46C))
                                    }
                                }
                                Text(
                                    text = "Offline-first discovery · sandboxed digest",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.86f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenTourMode()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (tourModeActive) MaterialTheme.colorScheme.secondary else Color.White.copy(alpha = 0.22f),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("explore_tour_mode_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Route,
                                            contentDescription = "Open Tour Mode",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (tourModeActive) "Live" else "Tour",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White
                                        )
                                    }
                                }
                                StatusPill(
                                    isOffline = networkStatus.effectiveOffline,
                                    forcedOffline = prefs.offlineMode,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleOffline()
                                    }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenAreaPicker()
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White.copy(alpha = 0.95f),
                                shadowElevation = 3.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("area_picker_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.EditLocationAlt,
                                            contentDescription = "Change approximate area",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = prefs.centerLabel,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color(0xFF11201F),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${Formatters.distance(prefs.radiusKm, prefs.distanceUnit)} radius · Tap to switch",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF425451),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            val spinTransition = rememberInfiniteTransition(label = "radar_spin")
                            val spinAngle by spinTransition.animateFloat(
                                initialValue = 0f,
                                targetValue = 360f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(1600, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Restart
                                ),
                                label = "radar_angle"
                            )

                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDeepScout()
                                },
                                enabled = !scoutProgress.isScanning,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .heightIn(min = 52.dp)
                                    .testTag("deep_scout_button")
                            ) {
                                if (scoutProgress.isScanning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onSecondary
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Radar,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .rotate(if (scoutProgress.isScanning) spinAngle else 0f)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Scout", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            // Offline Data Cache Indicator (local maps & stored summaries)
            item {
                OfflineDataCacheCard(
                    cachedAreas = cachedAreas,
                    summaries = storedSummaries,
                    totalPlaces = totalStoredPlaces,
                    isOffline = networkStatus.effectiveOffline,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenCacheDetails()
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }

            // Live Scan Progress Strip
            item {
                AnimatedVisibility(
                    visible = scoutProgress.isScanning,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = scoutProgress.activeTask.ifBlank { "Scanning nearby places..." },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (scoutProgress.totalJobs > 0) {
                                    Text(
                                        text = "${scoutProgress.completedJobs}/${scoutProgress.totalJobs}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            if (scoutProgress.totalJobs > 0) {
                                LinearProgressIndicator(
                                    progress = {
                                        (scoutProgress.completedJobs.toFloat() / scoutProgress.totalJobs.toFloat())
                                            .coerceIn(0f, 1f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                )
                            }
                        }
                    }
                }
            }

            // Interactive Area KPI Pulse Strip
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InteractiveStatChip(
                        label = "Sights",
                        count = sightsCount,
                        icon = Icons.Rounded.Museum,
                        selected = selectedFilter == ExploreFilter.TOURIST,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectFilter(if (selectedFilter == ExploreFilter.TOURIST) ExploreFilter.ALL else ExploreFilter.TOURIST)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    InteractiveStatChip(
                        label = "Food",
                        count = foodCount,
                        icon = Icons.Rounded.Restaurant,
                        selected = selectedFilter == ExploreFilter.FOOD,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectFilter(if (selectedFilter == ExploreFilter.FOOD) ExploreFilter.ALL else ExploreFilter.FOOD)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    InteractiveStatChip(
                        label = "Stops",
                        count = pitStopsCount,
                        icon = Icons.Rounded.LocalGasStation,
                        selected = selectedFilter == ExploreFilter.PIT_STOPS,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectFilter(if (selectedFilter == ExploreFilter.PIT_STOPS) ExploreFilter.ALL else ExploreFilter.PIT_STOPS)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    InteractiveStatChip(
                        label = "Saved",
                        count = savedCount,
                        icon = Icons.Rounded.Bookmark,
                        selected = selectedFilter == ExploreFilter.SAVED,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectFilter(if (selectedFilter == ExploreFilter.SAVED) ExploreFilter.ALL else ExploreFilter.SAVED)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Auto-Summary Hero Card
            item {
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
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }

            // Persistent Menu Preferences Prompt Bar
            item {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenMenuPrefs()
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = if (activePrefCount > 0) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(
                        1.dp,
                        if (activePrefCount > 0) MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 10.dp)
                        .heightIn(min = 52.dp)
                        .testTag("explore_menu_prefs_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (activePrefCount > 0) MaterialTheme.colorScheme.secondary
                                    else MaterialTheme.colorScheme.primary
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.RestaurantMenu,
                                contentDescription = "Menu Preferences",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activePrefCount > 0) "Menu preferences active ($activePrefCount)" else "Set your menu preferences",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = prefSummary.ifBlank { "Dietary, allergens, spice & favorite cuisines" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = if (activePrefCount > 0) "Edit" else "Set",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (activePrefCount > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Search bar + Food Prefs toggle button
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search sights, cuisines, dishes…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear filter")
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

                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showFoodPrefs = !showFoodPrefs
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (showFoodPrefs || prefs.activeFoodSpecs.isNotEmpty()) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (showFoodPrefs || prefs.activeFoodSpecs.isNotEmpty()) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("toggle_food_specs_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = "Toggle food preferences",
                                tint = if (showFoodPrefs || prefs.activeFoodSpecs.isNotEmpty()) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            // Expandable Food Specifications Panel
            item {
                AnimatedVisibility(
                    visible = showFoodPrefs,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(modifier = Modifier.padding(bottom = 8.dp)) {
                        Text(
                            text = "Dietary & dish match (auto-checks menus & reviews)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                FilterChip(
                                    selected = prefs.customFoodKeyword.isNotBlank(),
                                    onClick = { showCustomFoodDialog = true },
                                    label = { Text(prefs.customFoodKeyword.ifBlank { "Custom dish" }) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("custom_food_spec_chip")
                                )
                            }
                            items(FoodSpecsCatalog.presets) { spec ->
                                val active = spec in prefs.activeFoodSpecs
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleFoodSpec(spec)
                                    },
                                    label = { Text(spec) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Category Filter Chips
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ExploreFilter.entries) { filter ->
                        val selected = filter == selectedFilter
                        FilterChip(
                            selected = selected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectFilter(filter)
                            },
                            label = { Text(filter.label) },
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

            // Interactive Sort Bar
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        Icon(
                            Icons.Rounded.Sort,
                            contentDescription = "Sort order",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .padding(end = 2.dp)
                        )
                    }
                    items(ExploreSort.entries) { sort ->
                        val active = sort == selectedSort
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectSort(sort)
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) MaterialTheme.colorScheme.tertiaryContainer else Color.Transparent,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sort_chip_${sort.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = sort.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) MaterialTheme.colorScheme.onTertiaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Section Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${places.size} ${selectedFilter.label} · ${selectedSort.label}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!networkStatus.effectiveOffline) {
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onScanArea()
                            },
                            enabled = !scoutProgress.isScanning,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("scan_area_button")
                        ) {
                            Icon(Icons.Rounded.TravelExplore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Refresh")
                        }
                    }
                }
            }

            if (places.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.TravelExplore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = if (selectedFilter == ExploreFilter.SAVED) "No saved places yet" else "No matching places cached",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (selectedFilter == ExploreFilter.SAVED) {
                                "Tap the bookmark icon on any landmark or food spot to pin it for offline travel."
                            } else {
                                "Pull down to scan nearby, or widen your area radius and adjust filters."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (!networkStatus.effectiveOffline && selectedFilter != ExploreFilter.SAVED) {
                            Spacer(Modifier.height(16.dp))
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
private fun InteractiveStatChip(
    label: String,
    count: Int,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        ),
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier
            .heightIn(min = 60.dp)
            .testTag("kpi_chip_${label.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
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
            .size(10.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
    )
}
