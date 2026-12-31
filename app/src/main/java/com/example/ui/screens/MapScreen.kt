package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Streetview
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.TollCheckpointEntity
import com.example.data.model.AppPreferences
import com.example.data.model.NetworkStatus
import com.example.data.model.TileCacheProgress
import com.example.data.remote.GoogleMapsIntentHelper
import com.example.data.remote.MapLayerType
import com.example.data.tour.MasterSuggestion
import com.example.ui.Formatters
import com.example.ui.components.GoogleMapsComposeView
import com.example.ui.components.GoogleMapsEmbedView
import com.example.ui.components.LiveMapPinPopupCard
import com.example.ui.components.LiveNearbyRadarView
import com.example.ui.components.MapLabelMode
import com.example.ui.components.MasterSuggestionChipCard
import com.example.ui.components.PlacePhotoThumbnail
import com.example.ui.components.PlaceTypeBadge
import com.example.ui.components.PlaceTypeVisuals
import com.example.ui.components.StreetViewExplorerSheet
import com.example.ui.components.StreetViewTarget
import com.example.ui.components.isMapsSdkKeyConfigured
import com.example.ui.theme.PositiveEmerald
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure Google Maps interactive map screen — zero Esri, zero CARTO, zero OpenTopoMap.
 * Supports Road, Satellite, Hybrid, and Terrain Google Maps layers, interactive place
 * pins/carousel, zoom controls, Street View, radius tuning, and one-tap handoff to the
 * user's installed signed-in Google Maps app.
 */
@Composable
fun MapScreen(
    prefs: AppPreferences,
    networkStatus: NetworkStatus,
    places: List<PlaceEntity>,
    scheduledPlaceIds: Set<String> = emptySet(),
    tileCacheProgress: TileCacheProgress,
    cachedAreasCount: Int = 0,
    storedSummariesCount: Int = 0,
    onOpenCacheDetails: () -> Unit = {},
    onMoveCenter: (Double, Double, String) -> Unit,
    onRadiusChange: (Double) -> Unit,
    onOpenAreaPicker: () -> Unit,
    onUseRecentLocation: () -> Unit,
    onCacheAreaOffline: () -> Unit,
    onOpenPlace: (String) -> Unit,
    onOpenTourMode: () -> Unit = {},
    onOpenTools: () -> Unit = {},
    tourModeActive: Boolean = false,
    tolls: List<TollCheckpointEntity> = emptyList(),
    masterSuggestions: List<MasterSuggestion> = emptyList(),
    liveLat: Double? = null,
    liveLon: Double? = null,
    headingDeg: Float? = null,
    breadcrumbs: List<Pair<Double, Double>> = emptyList(),
    rateMap: Map<String, CurrencyRateEntity> = emptyMap(),
    onToggleSave: ((String, Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val hasMapsSdkKey = remember { isMapsSdkKeyConfigured() }
    var usePinRadar by rememberSaveable { mutableStateOf(!hasMapsSdkKey) }
    var activeLayer by remember { mutableStateOf(MapLayerType.ROAD) }
    var currentZoom by remember { mutableIntStateOf(14) }
    var trafficEnabled by remember { mutableStateOf(false) }
    var showKeyNotice by remember { mutableStateOf(!hasMapsSdkKey) }
    var selectedPlace by remember { mutableStateOf<PlaceEntity?>(null) }
    var selectedToll by remember { mutableStateOf<TollCheckpointEntity?>(null) }
    var radiusSlider by remember(prefs.radiusKm) { mutableFloatStateOf(prefs.radiusKm.toFloat()) }
    var showRadiusPanel by remember { mutableStateOf(false) }
    var streetViewTarget by remember { mutableStateOf<StreetViewTarget?>(null) }
    var selectedCategories by remember { mutableStateOf(emptySet<String>()) }
    var onlyBookmarkedItinerary by remember { mutableStateOf(false) }
    val originLat = liveLat ?: prefs.centerLat
    val originLon = liveLon ?: prefs.centerLon
    val suggestionIds = remember(masterSuggestions) { masterSuggestions.map { it.id }.toSet() }
    val selectedSuggestion = remember(selectedPlace, selectedToll, masterSuggestions) {
        val targetId = selectedToll?.let { "toll_${it.id}" } ?: selectedPlace?.id
        targetId?.let { id -> masterSuggestions.firstOrNull { it.id == id } }
    }

    val isFilterActive = selectedCategories.isNotEmpty() || onlyBookmarkedItinerary

    val visiblePlaces = remember(places, selectedCategories, onlyBookmarkedItinerary, scheduledPlaceIds) {
        places.filter { p ->
            val catOk = selectedCategories.isEmpty() ||
                p.category in selectedCategories ||
                ("PIT_STOPS" in selectedCategories && PlaceTypeVisuals.isPitStop(p.category))
            val bookmarkOk = !onlyBookmarkedItinerary || p.isSaved || p.id in scheduledPlaceIds
            catOk && bookmarkOk
        }
    }

    LaunchedEffect(visiblePlaces) {
        val current = selectedPlace
        if (current != null && visiblePlaces.none { it.id == current.id }) {
            selectedPlace = null
        }
    }

    val focusLat = selectedPlace?.lat ?: prefs.centerLat
    val focusLon = selectedPlace?.lon ?: prefs.centerLon
    val focusLabel = selectedPlace?.name ?: prefs.centerLabel

    streetViewTarget?.let { initial ->
        val upcoming = remember(visiblePlaces, initial.id) {
            visiblePlaces.take(12).map { p ->
                StreetViewTarget(
                    id = p.id,
                    name = p.name,
                    category = p.category,
                    subType = p.subType,
                    lat = p.lat,
                    lon = p.lon,
                    distanceKm = p.distanceKm
                )
            }
        }
        StreetViewExplorerSheet(
            initialTarget = initial,
            upcomingTargets = upcoming,
            isOffline = networkStatus.effectiveOffline,
            onDismiss = { streetViewTarget = null }
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isSplitPane = maxWidth >= 640.dp
        val isShortHeight = maxHeight < 480.dp

        Row(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(if (isSplitPane) 0.62f else 1f)
                .fillMaxHeight()
        ) {
        // Full-bleed Google Maps canvas
        if (networkStatus.effectiveOffline) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            "Offline Mode Active",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            "Live Google Maps requires internet, or open your downloaded offline maps directly in the Google Maps app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Text(
                                text = "$cachedAreasCount local maps · $storedSummariesCount stored summaries",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onOpenCacheDetails,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("map_offline_view_cache_button")
                            ) {
                                Text("View Cache")
                            }
                            Button(
                                onClick = {
                                    GoogleMapsIntentHelper.openPlaceOrArea(
                                        context = context,
                                        name = focusLabel,
                                        lat = focusLat,
                                        lon = focusLon
                                    )
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Google Maps")
                            }
                        }
                    }
                }
            }
        } else if (usePinRadar) {
            LiveNearbyRadarView(
                originLat = originLat,
                originLon = originLon,
                places = visiblePlaces,
                tolls = tolls,
                breadcrumbs = breadcrumbs,
                selectedId = selectedToll?.let { "toll_${it.id}" } ?: selectedPlace?.id,
                radiusKm = radiusSlider.toDouble().coerceAtLeast(1.5),
                distanceUnit = prefs.distanceUnit,
                headingDeg = headingDeg,
                topOverlayPadding = 172.dp,
                bottomOverlayPadding = if (selectedPlace != null || selectedToll != null) 140.dp else 56.dp,
                labelMode = MapLabelMode.SMART,
                suggestionIds = suggestionIds,
                rateMap = rateMap,
                isLiveGps = liveLat != null && liveLon != null,
                onSelectItem = { item ->
                    if (item.isToll) {
                        selectedPlace = null
                        val tid = item.id.removePrefix("toll_").toLongOrNull()
                        selectedToll = tolls.firstOrNull { it.id == tid }
                    } else {
                        selectedToll = null
                        selectedPlace = visiblePlaces.firstOrNull { it.id == item.id }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("map_pin_radar_view")
            )
        } else if (hasMapsSdkKey) {
            GoogleMapsComposeView(
                centerLat = prefs.centerLat,
                centerLon = prefs.centerLon,
                focusLat = focusLat,
                focusLon = focusLon,
                zoomLevel = currentZoom.toFloat(),
                radiusMeters = radiusSlider.toDouble() * 1000.0,
                layerType = activeLayer,
                trafficEnabled = trafficEnabled,
                places = visiblePlaces,
                scheduledPlaceIds = scheduledPlaceIds,
                selectedPlaceId = selectedPlace?.id,
                onSelectPlace = { place ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedToll = null
                    selectedPlace = place
                    currentZoom = 16
                },
                onLongClickMoveCenter = { lat, lon ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    selectedPlace = null
                    onMoveCenter(lat, lon, String.format(Locale.US, "%.4f, %.4f", lat, lon))
                },
                onZoomChanged = { z -> currentZoom = z },
                breadcrumbs = breadcrumbs,
                tollCheckpoints = tolls,
                suggestionIds = suggestionIds,
                onOpenPlace = onOpenPlace,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("google_maps_main_view")
            )
        } else {
            GoogleMapsEmbedView(
                centerLat = focusLat,
                centerLon = focusLon,
                queryLabel = focusLabel,
                zoom = currentZoom,
                langCode = prefs.baseLanguageCode,
                mapTypeParam = activeLayer.gmapsTypeCode,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("google_maps_main_view")
            )
        }

        // Top floating HUD
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenAreaPicker()
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 5.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("map_area_picker_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.EditLocationAlt,
                                contentDescription = "Change area",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = focusLabel,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (usePinRadar) "Live Pin Radar · ${Formatters.distance(prefs.radiusKm, prefs.distanceUnit)}"
                                else "Google Maps · ${activeLayer.label} · ${Formatters.distance(prefs.radiusKm, prefs.distanceUnit)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                FilledTonalIconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        GoogleMapsIntentHelper.openPlaceOrArea(
                            context = context,
                            name = focusLabel,
                            lat = focusLat,
                            lon = focusLon
                        )
                    },
                    modifier = Modifier.testTag("map_open_gmaps_app_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open in Google Maps app (local account)"
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedPlace = null
                        onUseRecentLocation()
                    },
                    modifier = Modifier.testTag("map_recenter_button")
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = "Center on recent location")
                }

                FilledTonalIconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenTourMode()
                    },
                    modifier = Modifier.testTag("map_open_tour_button")
                ) {
                    Icon(
                        Icons.Rounded.Route,
                        contentDescription = "Open Live Tour Mode",
                        tint = if (tourModeActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenTools()
                    },
                    modifier = Modifier.testTag("map_tools_button")
                ) {
                    Icon(
                        Icons.Rounded.Apps,
                        contentDescription = "Tools & Settings"
                    )
                }
            }

            // Google Maps Layer Selector Chips + Pin Radar toggle
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("map_layer_chips_row")
            ) {
                item {
                    FilterChip(
                        selected = usePinRadar,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            usePinRadar = !usePinRadar
                        },
                        label = { Text(if (usePinRadar) "Pin Radar ON" else "Pin Radar") },
                        leadingIcon = { Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        elevation = FilterChipDefaults.filterChipElevation(elevation = 3.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_pin_radar_toggle")
                    )
                }
                items(MapLayerType.entries) { layer ->
                    val isSelected = !usePinRadar && activeLayer == layer
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            usePinRadar = false
                            activeLayer = layer
                        },
                        label = { Text(layer.shortLabel) },
                        leadingIcon = if (layer == MapLayerType.ROAD) {
                            { Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(15.dp)) }
                        } else null,
                        elevation = FilterChipDefaults.filterChipElevation(elevation = 3.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_layer_${layer.name.lowercase()}")
                    )
                }
            }

            // Category Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("map_filter_chips_row")
            ) {
                item {
                    FilterChip(
                        selected = !isFilterActive,
                        onClick = {
                            selectedCategories = emptySet()
                            onlyBookmarkedItinerary = false
                        },
                        label = { Text("All (${places.size})") },
                        leadingIcon = { Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        elevation = FilterChipDefaults.filterChipElevation(elevation = 2.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            selectedContainerColor = MaterialTheme.colorScheme.tertiary,
                            selectedLabelColor = MaterialTheme.colorScheme.onTertiary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                item {
                    val active = "TOURIST" in selectedCategories
                    FilterChip(
                        selected = active,
                        onClick = {
                            selectedCategories = if (active) selectedCategories - "TOURIST" else selectedCategories + "TOURIST"
                        },
                        label = { Text("Sights") },
                        leadingIcon = { Icon(Icons.Rounded.Museum, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                item {
                    val active = "FOOD" in selectedCategories
                    FilterChip(
                        selected = active,
                        onClick = {
                            selectedCategories = if (active) selectedCategories - "FOOD" else selectedCategories + "FOOD"
                        },
                        label = { Text("Food") },
                        leadingIcon = { Icon(Icons.Rounded.Restaurant, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                item {
                    val active = "PIT_STOPS" in selectedCategories
                    FilterChip(
                        selected = active,
                        onClick = {
                            selectedCategories = if (active) selectedCategories - "PIT_STOPS" else selectedCategories + "PIT_STOPS"
                        },
                        label = { Text("Stops") },
                        leadingIcon = { Icon(Icons.Rounded.LocalGasStation, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            selectedContainerColor = MaterialTheme.colorScheme.tertiary,
                            selectedLabelColor = MaterialTheme.colorScheme.onTertiary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                item {
                    FilterChip(
                        selected = onlyBookmarkedItinerary,
                        onClick = { onlyBookmarkedItinerary = !onlyBookmarkedItinerary },
                        label = { Text("Saved") },
                        leadingIcon = { Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            selectedContainerColor = PositiveEmerald,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("map_filter_saved")
                    )
                }
            }

            // Dismissible setup hint kept INSIDE top HUD column (only needed for embedded Google Maps without API key)
            if (showKeyNotice && !usePinRadar && !networkStatus.effectiveOffline && !isShortHeight) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(14.dp),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (usePinRadar) "Showing interactive pin radar with live popups."
                            else "Showing embedded Google Maps. Toggle Pin Radar for clickable pins & popups, or add MAPS_API_KEY.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showKeyNotice = false }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Dismiss key notice",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Right-side floating controls (Zoom, Street View, Radius toggle)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                shadowElevation = 4.dp
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { currentZoom = (currentZoom + 1).coerceAtMost(20) },
                        modifier = Modifier.testTag("map_zoom_in_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Zoom in")
                    }
                    Text(
                        text = "Z$currentZoom",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = { currentZoom = (currentZoom - 1).coerceAtLeast(4) },
                        modifier = Modifier.testTag("map_zoom_out_button")
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Zoom out")
                    }
                }
            }

            FilledTonalIconButton(
                onClick = {
                    streetViewTarget = StreetViewTarget(
                        id = selectedPlace?.id ?: "center",
                        name = focusLabel,
                        category = selectedPlace?.category ?: "TOURIST",
                        subType = selectedPlace?.subType ?: "Area",
                        lat = focusLat,
                        lon = focusLon,
                        distanceKm = selectedPlace?.distanceKm ?: 0.0
                    )
                },
                modifier = Modifier.testTag("map_street_view_button")
            ) {
                Icon(Icons.Rounded.Streetview, contentDescription = "Open Street View")
            }

            if (hasMapsSdkKey) {
                FilledTonalIconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        trafficEnabled = !trafficEnabled
                    },
                    modifier = Modifier.testTag("map_traffic_toggle_button")
                ) {
                    Icon(
                        Icons.Rounded.Traffic,
                        contentDescription = "Toggle live traffic",
                        tint = if (trafficEnabled) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            FilledTonalIconButton(
                onClick = { showRadiusPanel = !showRadiusPanel },
                modifier = Modifier.testTag("map_radius_toggle_button")
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = "Adjust search radius")
            }
        }

        // Bottom interactive place carousel + selected place card / radius control
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(visible = showRadiusPanel, enter = fadeIn(), exit = fadeOut()) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Search Radius · ${Formatters.distance(radiusSlider.toDouble(), prefs.distanceUnit)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            IconButton(onClick = { showRadiusPanel = false }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close radius panel")
                            }
                        }
                        Slider(
                            value = radiusSlider,
                            onValueChange = { radiusSlider = it },
                            valueRange = 0.5f..15f,
                            steps = 28,
                            onValueChangeFinished = {
                                onRadiusChange(radiusSlider.toDouble())
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Google Maps offline areas are managed inside the Google Maps app.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = onCacheAreaOffline,
                                enabled = !tileCacheProgress.isDownloading,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Save Places")
                            }
                        }
                    }
                }
            }

            if (!isSplitPane && (selectedPlace != null || selectedToll != null)) {
                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                    LiveMapPinPopupCard(
                        originLat = originLat,
                        originLon = originLon,
                        place = selectedPlace,
                        toll = selectedToll,
                        suggestion = selectedSuggestion,
                        distanceUnit = prefs.distanceUnit,
                        rateMap = rateMap,
                        onOpenDetails = onOpenPlace,
                        onDirections = { name, lat, lon -> GoogleMapsIntentHelper.openDirections(context, name, lat, lon) },
                        onToggleSave = onToggleSave,
                        onOpenTolls = onOpenTourMode,
                        onDismiss = {
                            selectedPlace = null
                            selectedToll = null
                        },
                        modifier = Modifier.testTag("map_selected_place_card")
                    )
                }
            }

            // Interactive horizontal place selector strip (compact screens only; wide uses right panel)
            if (!isSplitPane && visiblePlaces.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visiblePlaces.take(20), key = { it.id }) { place ->
                        val isSelected = selectedPlace?.id == place.id
                        val style = PlaceTypeVisuals.forPlace(place.category, place.subType)
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedToll = null
                                selectedPlace = place
                                currentZoom = 16
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            ),
                            shadowElevation = if (isSelected) 5.dp else 2.dp,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("map_place_pill_${place.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = style.icon,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else style.color,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = place.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatters.distance(place.distanceKm, prefs.distanceUnit),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
        } // end map Box

        // Right-side inspector list panel on tablets, foldables, and landscape screens
        if (isSplitPane) {
            Surface(
                tonalElevation = 1.dp,
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .weight(0.38f)
                    .fillMaxHeight()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Nearby on Map",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${visiblePlaces.size} spots in ${prefs.centerLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (masterSuggestions.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(masterSuggestions, key = { "map_ms_${it.id}" }) { sug ->
                                val isSel = (sug.isToll && selectedToll?.id == sug.toll?.id) || (!sug.isToll && selectedPlace?.id == sug.id)
                                MasterSuggestionChipCard(
                                    suggestion = sug,
                                    isSelected = isSel,
                                    onClick = {
                                        if (sug.isToll) {
                                            selectedPlace = null
                                            selectedToll = if (isSel) null else sug.toll
                                        } else {
                                            selectedToll = null
                                            selectedPlace = if (isSel) null else sug.place
                                            if (sug.place != null && !isSel) currentZoom = 16
                                        }
                                    }
                                )
                            }
                        }
                    }
                    if (selectedToll != null || selectedPlace != null) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                            LiveMapPinPopupCard(
                                originLat = originLat,
                                originLon = originLon,
                                place = selectedPlace,
                                toll = selectedToll,
                                suggestion = selectedSuggestion,
                                distanceUnit = prefs.distanceUnit,
                                rateMap = rateMap,
                                onOpenDetails = onOpenPlace,
                                onDirections = { name, lat, lon -> GoogleMapsIntentHelper.openDirections(context, name, lat, lon) },
                                onToggleSave = onToggleSave,
                                onOpenTolls = onOpenTourMode,
                                onDismiss = {
                                    selectedPlace = null
                                    selectedToll = null
                                }
                            )
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(visiblePlaces, key = { it.id }) { place ->
                            val isSelected = selectedPlace?.id == place.id
                            Card(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedToll = null
                                    selectedPlace = place
                                    currentZoom = 16
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(
                                    if (isSelected) 1.5.dp else 1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    PlacePhotoThumbnail(
                                        imageUrl = place.imageUrl,
                                        category = place.category,
                                        subType = place.subType,
                                        contentDescription = place.name,
                                        modifier = Modifier.size(56.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = place.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(place.subType)
                                                if (place.priceLevel.isNotBlank()) append(" · ${place.priceLevel}")
                                                append(" · ${Formatters.distance(place.distanceKm, prefs.distanceUnit)}")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (place.ratingSignal > 0f) {
                                            val hasRealRating = place.googleRatingCount > 0 || place.reviewCount > 0
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Icon(
                                                    imageVector = if (hasRealRating) Icons.Rounded.Star else Icons.Rounded.Info,
                                                    contentDescription = null,
                                                    tint = if (hasRealRating) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = when {
                                                        place.googleRatingCount > 0 -> String.format(Locale.US, "%.1f (%,d)", place.ratingSignal, place.googleRatingCount)
                                                        hasRealRating -> String.format(Locale.US, "%.1f", place.ratingSignal)
                                                        else -> String.format(Locale.US, "Info %.1f", place.ratingSignal)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    }
                                    IconButton(onClick = { onOpenPlace(place.id) }) {
                                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open place details", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        } // end split Row
    }
}
