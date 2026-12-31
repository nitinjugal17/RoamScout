package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.LabelOff
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.TollCheckpointEntity
import com.example.data.model.AppPreferences
import com.example.data.model.NetworkStatus
import com.example.data.remote.GoogleMapsIntentHelper
import com.example.data.remote.MapLayerType
import com.example.data.tour.MasterSuggestion
import com.example.data.tour.SuggestionKind
import com.example.data.tour.TourUiState
import com.example.ui.theme.positiveContentColor
import com.example.ui.theme.warningContainerColor
import com.example.ui.theme.warningContentColor
import kotlin.math.roundToInt

enum class LiveMapDockMode {
    DEFAULT,
    EXPANDED,
    MINI
}

private enum class ActiveMapEngine { RADAR, GOOGLE_MAP }

/**
 * Persistent always-on Active Live Map wrapper hosted across app screens (except full-screen
 * Map & Tour Mode routes so maps are never duplicated). Displays live GPS location indicator,
 * per-pin type popups with collision-free decluttering, rich tap popup card, and context-aware
 * Master Suggestions.
 *
 * - On wide tablets/landscape (>= 840dp): docks cleanly side-by-side beside the active screen.
 * - On phones/portrait (< 840dp): docks a compact interactive live map strip above the content.
 * - On very short landscape viewports (< 460dp): defaults to a sleek live ticker bar with 1-tap expand.
 */
@Composable
fun ActiveLiveMapHost(
    showMapDock: Boolean,
    prefs: AppPreferences,
    networkStatus: NetworkStatus,
    tourState: TourUiState,
    places: List<PlaceEntity>,
    tolls: List<TollCheckpointEntity>,
    masterSuggestions: List<MasterSuggestion>,
    rateMap: Map<String, CurrencyRateEntity>,
    hasLocationPermission: Boolean,
    onRequestLocation: () -> Unit,
    onOpenPlace: (String) -> Unit,
    onToggleSave: (String, Boolean) -> Unit,
    onOpenFullTourMap: () -> Unit,
    onOpenTolls: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (!showMapDock) {
        Box(modifier = modifier.fillMaxSize()) { content() }
        return
    }

    var dockModeName by rememberSaveable { mutableStateOf(LiveMapDockMode.DEFAULT.name) }
    val dockMode = runCatching { LiveMapDockMode.valueOf(dockModeName) }.getOrDefault(LiveMapDockMode.DEFAULT)
    var engineName by rememberSaveable { mutableStateOf(ActiveMapEngine.RADAR.name) }
    val engine = runCatching { ActiveMapEngine.valueOf(engineName) }.getOrDefault(ActiveMapEngine.RADAR)
    var labelModeName by rememberSaveable { mutableStateOf(MapLabelMode.SMART.name) }
    val labelMode = runCatching { MapLabelMode.valueOf(labelModeName) }.getOrDefault(MapLabelMode.SMART)
    var categoryFilter by rememberSaveable { mutableStateOf("ALL") }
    var selectedPinId by rememberSaveable { mutableStateOf<String?>(null) }

    val originLat = tourState.currentLat ?: prefs.centerLat
    val originLon = tourState.currentLon ?: prefs.centerLon
    val isLiveGps = hasLocationPermission && tourState.currentLat != null && tourState.currentLon != null
    val isOffline = networkStatus.effectiveOffline

    val filteredPlaces = remember(places, categoryFilter) {
        when (categoryFilter) {
            "ALL" -> places
            "TOLL" -> emptyList()
            "STOPS" -> places.filter { PlaceTypeVisuals.isPitStop(it.category) }
            else -> places.filter { it.category.equals(categoryFilter, ignoreCase = true) }
        }
    }
    val visibleTolls = remember(tolls, categoryFilter) {
        if (categoryFilter == "ALL" || categoryFilter == "TOLL") tolls else emptyList()
    }
    val suggestionIds = remember(masterSuggestions) { masterSuggestions.map { it.id }.toSet() }

    val selectedPlace = remember(selectedPinId, places) {
        if (selectedPinId != null && !selectedPinId!!.startsWith("toll_")) {
            places.firstOrNull { it.id == selectedPinId }
        } else null
    }
    val selectedToll = remember(selectedPinId, tolls) {
        if (selectedPinId != null && selectedPinId!!.startsWith("toll_")) {
            val rawId = selectedPinId!!.removePrefix("toll_").toLongOrNull()
            tolls.firstOrNull { it.id == rawId }
        } else null
    }
    val selectedSuggestion = remember(selectedPinId, masterSuggestions) {
        selectedPinId?.let { id -> masterSuggestions.firstOrNull { it.id == id } }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 840.dp
        val isVeryShort = maxHeight < 460.dp
        val effectiveMode = if (dockMode == LiveMapDockMode.DEFAULT && isVeryShort && !isWide) {
            LiveMapDockMode.MINI
        } else {
            dockMode
        }

        val livePanel: @Composable (Modifier, Boolean) -> Unit = { panelModifier, compactHeight ->
            PersistentLiveMapCard(
                dockMode = effectiveMode,
                isWide = isWide,
                compactHeight = compactHeight,
                prefs = prefs,
                isOffline = isOffline,
                isLiveGps = isLiveGps,
                isRecording = tourState.isRecording,
                speedKmh = tourState.currentSpeedKmh,
                headingDeg = tourState.liveHeadingDeg,
                breadcrumbs = tourState.recentBreadcrumbs,
                originLat = originLat,
                originLon = originLon,
                places = filteredPlaces,
                tolls = visibleTolls,
                allPlacesCount = places.size,
                allTollsCount = tolls.size,
                masterSuggestions = masterSuggestions,
                suggestionIds = suggestionIds,
                rateMap = rateMap,
                engine = engine,
                labelMode = labelMode,
                categoryFilter = categoryFilter,
                selectedPinId = selectedPinId,
                selectedPlace = selectedPlace,
                selectedToll = selectedToll,
                selectedSuggestion = selectedSuggestion,
                hasLocationPermission = hasLocationPermission,
                onRequestLocation = onRequestLocation,
                onSelectCategory = { categoryFilter = it },
                onToggleEngine = {
                    if (!isOffline) {
                        engineName = if (engine == ActiveMapEngine.RADAR) ActiveMapEngine.GOOGLE_MAP.name else ActiveMapEngine.RADAR.name
                    }
                },
                onCycleLabels = {
                    labelModeName = when (labelMode) {
                        MapLabelMode.SMART -> MapLabelMode.ALL.name
                        MapLabelMode.ALL -> MapLabelMode.OFF.name
                        MapLabelMode.OFF -> MapLabelMode.SMART.name
                    }
                },
                onChangeDockMode = { next -> dockModeName = next.name },
                onSelectPin = { selectedPinId = it },
                onOpenPlace = onOpenPlace,
                onToggleSave = onToggleSave,
                onOpenFullTourMap = onOpenFullTourMap,
                onOpenTolls = onOpenTolls,
                modifier = panelModifier
            )
        }

        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    content()
                }
                val mapModifier = when (effectiveMode) {
                    LiveMapDockMode.MINI -> Modifier
                        .width(232.dp)
                        .fillMaxHeight()
                        .padding(start = 4.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
                    LiveMapDockMode.EXPANDED -> Modifier
                        .weight(1.05f)
                        .fillMaxHeight()
                        .padding(start = 4.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
                    LiveMapDockMode.DEFAULT -> Modifier
                        .widthIn(min = 340.dp, max = 440.dp)
                        .weight(0.58f)
                        .fillMaxHeight()
                        .padding(start = 4.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
                }
                livePanel(mapModifier, false)
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                val mapModifier = when (effectiveMode) {
                    LiveMapDockMode.MINI -> Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                    LiveMapDockMode.EXPANDED -> Modifier
                        .fillMaxWidth()
                        .weight(0.88f)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                    LiveMapDockMode.DEFAULT -> Modifier
                        .fillMaxWidth()
                        .height(226.dp)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                }
                livePanel(mapModifier, effectiveMode == LiveMapDockMode.DEFAULT)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun PersistentLiveMapCard(
    dockMode: LiveMapDockMode,
    isWide: Boolean,
    compactHeight: Boolean,
    prefs: AppPreferences,
    isOffline: Boolean,
    isLiveGps: Boolean,
    isRecording: Boolean,
    speedKmh: Float,
    headingDeg: Float?,
    breadcrumbs: List<Pair<Double, Double>>,
    originLat: Double,
    originLon: Double,
    places: List<PlaceEntity>,
    tolls: List<TollCheckpointEntity>,
    allPlacesCount: Int,
    allTollsCount: Int,
    masterSuggestions: List<MasterSuggestion>,
    suggestionIds: Set<String>,
    rateMap: Map<String, CurrencyRateEntity>,
    engine: ActiveMapEngine,
    labelMode: MapLabelMode,
    categoryFilter: String,
    selectedPinId: String?,
    selectedPlace: PlaceEntity?,
    selectedToll: TollCheckpointEntity?,
    selectedSuggestion: MasterSuggestion?,
    hasLocationPermission: Boolean,
    onRequestLocation: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onToggleEngine: () -> Unit,
    onCycleLabels: () -> Unit,
    onChangeDockMode: (LiveMapDockMode) -> Unit,
    onSelectPin: (String?) -> Unit,
    onOpenPlace: (String) -> Unit,
    onToggleSave: (String, Boolean) -> Unit,
    onOpenFullTourMap: () -> Unit,
    onOpenTolls: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasMapsSdkKey = remember { isMapsSdkKeyConfigured() }
    val statusDotColor = when {
        isRecording -> MaterialTheme.colorScheme.error
        isLiveGps -> positiveContentColor()
        else -> MaterialTheme.colorScheme.secondary
    }
    val statusLabel = when {
        isRecording && speedKmh >= 5f -> "LIVE · ${speedKmh.roundToInt()} km/h"
        isRecording -> "LIVE · ${prefs.centerLabel}"
        isLiveGps && speedKmh >= 5f -> "GPS · ${speedKmh.roundToInt()} km/h"
        isLiveGps -> "GPS · ${prefs.centerLabel}"
        else -> "Area · ${prefs.centerLabel}"
    }

    // Ultra-compact ticker mode (keeps live location + top master suggestion visible at all time)
    if (dockMode == LiveMapDockMode.MINI && !isWide) {
        val topPick = masterSuggestions.firstOrNull()
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            shadowElevation = 2.dp,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("active_live_map_mini_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onChangeDockMode(LiveMapDockMode.DEFAULT) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = topPick?.let { "★ ${it.badge}: ${it.title} (${it.reason})" }
                            ?: "${allPlacesCount} nearby · Tap to open live map",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { onChangeDockMode(LiveMapDockMode.DEFAULT) },
                    modifier = Modifier.size(36.dp).testTag("active_live_map_expand_button")
                ) {
                    Icon(Icons.Rounded.UnfoldMore, contentDescription = "Show live map", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = onOpenFullTourMap,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Rounded.OpenInFull, contentDescription = "Open full live map", modifier = Modifier.size(18.dp))
                }
            }
        }
        return
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        shadowElevation = 3.dp,
        modifier = modifier.testTag("active_live_map_panel")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Header Strip: Location indicator + controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            if (!hasLocationPermission) onRequestLocation()
                            else onOpenFullTourMap()
                        }
                        .semantics { contentDescription = statusLabel }
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Column {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!compactHeight || isWide) {
                            Text(
                                text = if (!hasLocationPermission) "Tap to enable live GPS"
                                else "${places.size} shown · ${if (tolls.isNotEmpty()) "${tolls.size} tolls · " else ""}${labelMode.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // GPS enable quick icon if not yet permitted
                if (!hasLocationPermission) {
                    IconButton(
                        onClick = onRequestLocation,
                        modifier = Modifier.size(36.dp).testTag("active_map_gps_button")
                    ) {
                        Icon(
                            Icons.Rounded.MyLocation,
                            contentDescription = "Enable live GPS location",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Labels toggle (Smart -> All -> Off)
                IconButton(
                    onClick = onCycleLabels,
                    modifier = Modifier.size(36.dp).testTag("active_map_labels_toggle")
                ) {
                    Icon(
                        imageVector = if (labelMode == MapLabelMode.OFF) Icons.Rounded.LabelOff else Icons.Rounded.Label,
                        contentDescription = "Pin callout labels: ${labelMode.label}",
                        tint = if (labelMode == MapLabelMode.ALL) MaterialTheme.colorScheme.secondary
                        else if (labelMode == MapLabelMode.SMART) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Radar <-> Google Map toggle
                IconButton(
                    onClick = onToggleEngine,
                    enabled = !isOffline,
                    modifier = Modifier.size(36.dp).testTag("active_map_engine_toggle")
                ) {
                    Icon(
                        imageVector = if (engine == ActiveMapEngine.RADAR) Icons.Rounded.Map else Icons.Rounded.Radar,
                        contentDescription = if (engine == ActiveMapEngine.RADAR) "Switch to Google Map" else "Switch to Live Pin Radar",
                        tint = if (isOffline) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Dock size toggle
                IconButton(
                    onClick = {
                        val next = when (dockMode) {
                            LiveMapDockMode.DEFAULT -> LiveMapDockMode.EXPANDED
                            LiveMapDockMode.EXPANDED -> LiveMapDockMode.MINI
                            LiveMapDockMode.MINI -> LiveMapDockMode.DEFAULT
                        }
                        onChangeDockMode(next)
                    },
                    modifier = Modifier.size(36.dp).testTag("active_map_size_toggle")
                ) {
                    Icon(
                        imageVector = when (dockMode) {
                            LiveMapDockMode.DEFAULT -> Icons.Rounded.OpenInFull
                            LiveMapDockMode.EXPANDED -> Icons.Rounded.UnfoldLess
                            LiveMapDockMode.MINI -> Icons.Rounded.UnfoldMore
                        },
                        contentDescription = "Resize live map panel",
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (!compactHeight && isWide) {
                    IconButton(
                        onClick = onOpenFullTourMap,
                        modifier = Modifier.size(36.dp).testTag("active_map_fullscreen_button")
                    ) {
                        Icon(Icons.Rounded.GpsFixed, contentDescription = "Open full Live Tour Map", modifier = Modifier.size(18.dp))
                    }
                }
            }

            // 2. Category indicator filter strip (only shown when wide or expanded so compact peek maximizes map space)
            if (isWide || dockMode == LiveMapDockMode.EXPANDED) {
                val cats = listOf(
                    "ALL" to "All ($allPlacesCount)",
                    "TOURIST" to "Sights",
                    "FOOD" to "Food",
                    "STAY" to "Stays",
                    "STOPS" to "Stops",
                    "TOLL" to "Tolls ($allTollsCount)"
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                ) {
                    items(cats) { (key, lbl) ->
                        FilterChip(
                            selected = categoryFilter == key,
                            onClick = { onSelectCategory(key) },
                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.heightIn(min = 34.dp)
                        )
                    }
                }
            }

            // 3. Interactive Live Map Canvas + Floating Selected Pin Popup
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    engine == ActiveMapEngine.GOOGLE_MAP && !isOffline && hasMapsSdkKey -> {
                        GoogleMapsComposeView(
                            centerLat = originLat,
                            centerLon = originLon,
                            focusLat = selectedPlace?.lat ?: selectedToll?.lat ?: originLat,
                            focusLon = selectedPlace?.lon ?: selectedToll?.lon ?: originLon,
                            zoomLevel = 14f,
                            radiusMeters = maxOf(prefs.radiusKm, 2.0) * 1000.0,
                            layerType = MapLayerType.ROAD,
                            trafficEnabled = true,
                            places = places,
                            scheduledPlaceIds = emptySet(),
                            selectedPlaceId = selectedPinId,
                            onSelectPlace = { onSelectPin(it.id) },
                            onLongClickMoveCenter = { _, _ -> },
                            onZoomChanged = {},
                            breadcrumbs = breadcrumbs,
                            tollCheckpoints = tolls,
                            suggestionIds = suggestionIds,
                            onOpenPlace = onOpenPlace,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    engine == ActiveMapEngine.GOOGLE_MAP && !isOffline -> {
                        GoogleMapsEmbedView(
                            centerLat = selectedPlace?.lat ?: selectedToll?.lat ?: originLat,
                            centerLon = selectedPlace?.lon ?: selectedToll?.lon ?: originLon,
                            queryLabel = selectedPlace?.name ?: selectedToll?.name ?: prefs.centerLabel,
                            zoom = 14,
                            langCode = prefs.baseLanguageCode,
                            mapTypeParam = "m",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        LiveNearbyRadarView(
                            originLat = originLat,
                            originLon = originLon,
                            places = places,
                            tolls = tolls,
                            breadcrumbs = breadcrumbs,
                            selectedId = selectedPinId,
                            radiusKm = maxOf(prefs.radiusKm, 2.5),
                            distanceUnit = prefs.distanceUnit,
                            headingDeg = headingDeg,
                            labelMode = if (compactHeight) MapLabelMode.SMART else labelMode,
                            suggestionIds = suggestionIds,
                            rateMap = rateMap,
                            isLiveGps = isLiveGps || isRecording,
                            bottomOverlayPadding = if (selectedPlace != null || selectedToll != null) 4.dp else 0.dp,
                            onSelectItem = { item ->
                                onSelectPin(if (selectedPinId == item.id) null else item.id)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Floating popup explaining what the selected pin is
                androidx.compose.animation.AnimatedVisibility(
                    visible = selectedPlace != null || selectedToll != null,
                    enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                    exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    LiveMapPinPopupCard(
                        originLat = originLat,
                        originLon = originLon,
                        place = selectedPlace,
                        toll = selectedToll,
                        suggestion = selectedSuggestion,
                        distanceUnit = prefs.distanceUnit,
                        rateMap = rateMap,
                        onOpenDetails = { pid -> onOpenPlace(pid) },
                        onDirections = { name, lat, lon ->
                            GoogleMapsIntentHelper.openDirections(context, name, lat, lon)
                        },
                        onToggleSave = onToggleSave,
                        onOpenTolls = onOpenTolls,
                        onDismiss = { onSelectPin(null) }
                    )
                }
            }

            // 4. Master Suggestions Strip (synced directly to live map pins & popups)
            if (masterSuggestions.isNotEmpty() && !compactHeight) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(top = 6.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Master Suggestions",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "Tap to pinpoint",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.testTag("master_suggestions_strip")
                    ) {
                        items(masterSuggestions, key = { it.id }) { sug ->
                            val isSelected = selectedPinId == sug.id
                            MasterSuggestionChipCard(
                                suggestion = sug,
                                isSelected = isSelected,
                                onClick = {
                                    onSelectPin(if (isSelected) null else sug.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MasterSuggestionChipCard(
    suggestion: MasterSuggestion,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accent = when {
        suggestion.kind == SuggestionKind.TOLL_AHEAD -> warningContentColor()
        isDark -> PlaceTypeVisuals.darkSafeAccent(suggestion.category, suggestion.subType)
        else -> PlaceTypeVisuals.forPlace(suggestion.category, suggestion.subType).color
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        else if (suggestion.kind == SuggestionKind.TOLL_AHEAD) warningContainerColor().copy(alpha = 0.7f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier
            .widthIn(min = 148.dp, max = 210.dp)
            .testTag("master_suggestion_${suggestion.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (suggestion.isToll) Icons.Rounded.Toll else Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(11.dp)
                )
                Text(
                    text = suggestion.badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                    maxLines = 1
                )
            }
            Text(
                text = suggestion.title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = suggestion.reason,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
