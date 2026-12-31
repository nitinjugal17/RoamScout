package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.LabelOff
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.expense.ExpenseCatalog
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.TollCheckpointEntity
import com.example.data.local.TollCrossingEventEntity
import com.example.data.local.TourSessionEntity
import com.example.data.model.AppPreferences
import com.example.data.model.DistanceUnit
import com.example.data.remote.GoogleMapsIntentHelper
import com.example.data.remote.MapLayerType
import com.example.data.tour.MasterSuggestion
import com.example.data.tour.TourUiState
import com.example.data.tour.UpcomingPitStop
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
import com.example.ui.components.RadarPlotItem
import com.example.ui.components.TollTrackerSheet
import com.example.ui.components.isMapsSdkKeyConfigured
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.warningContainerColor
import com.example.ui.theme.warningContentColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class TourMapMode { RADAR, GOOGLE_MAP }

/**
 * Unified, live map-first Tour Mode copilot window.
 * Keeps GPS position, breadcrumb trail, nearby Sights/Food/Stays/Pit Stops, and Toll
 * checkpoints constantly updated while open, with 1-tap Start/Stop, Radar ↔ Google Map
 * switching, and zero cluttered vertical card walls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TourModeScreen(
    prefs: AppPreferences,
    tourState: TourUiState,
    upcomingPitStops: List<UpcomingPitStop>,
    nearbyHighlights: List<PlaceEntity>,
    pastSessions: List<TourSessionEntity>,
    onBack: () -> Unit,
    onStartTour: (String) -> Unit,
    onStopTourAndOpenStory: () -> Unit,
    onAcknowledgeBreak: () -> Unit,
    onScanPitStops: () -> Unit,
    onLogMoment: (placeId: String?, name: String, category: String, subType: String, lat: Double, lon: Double, note: String, photoUri: String) -> Unit,
    onOpenPlace: (String) -> Unit,
    onOpenStory: (Long) -> Unit,
    onDeleteSession: (Long) -> Unit,
    tollCheckpoints: List<TollCheckpointEntity> = emptyList(),
    tollCrossings: List<TollCrossingEventEntity> = emptyList(),
    currencies: List<CurrencyRateEntity> = emptyList(),
    isScanningTolls: Boolean = false,
    lastAutoTollCrossing: TollCrossingEventEntity? = null,
    onScanTolls: () -> Unit = {},
    onSaveTollCheckpoint: (String, String, Double, Double, Double, String, String, Float, Boolean, String, Long) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onToggleTollAutoTrack: (Long, Boolean) -> Unit = { _, _ -> },
    onDeleteTollCheckpoint: (Long) -> Unit = {},
    onLogTollCrossing: (TollCheckpointEntity) -> Unit = {},
    onUndoTollCrossing: (Long) -> Unit = {},
    onDismissAutoTollBanner: () -> Unit = {},
    onSetTollAutoAddEnabled: (Boolean) -> Unit = {},
    onSetTollVehicleClass: (String) -> Unit = {},
    liveNearbyItems: List<UpcomingPitStop> = emptyList(),
    masterSuggestions: List<MasterSuggestion> = emptyList(),
    isOffline: Boolean = false,
    onEnterTourScreen: () -> Unit = {},
    onExitTourScreen: () -> Unit = {},
    onToggleSavePlace: ((String, Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasMapsSdkKey = remember { isMapsSdkKeyConfigured() }
    var mapModeName by rememberSaveable { mutableStateOf(if (hasMapsSdkKey) TourMapMode.GOOGLE_MAP.name else TourMapMode.RADAR.name) }
    val mapMode = runCatching { TourMapMode.valueOf(mapModeName) }.getOrDefault(TourMapMode.RADAR)
    var labelModeName by rememberSaveable { mutableStateOf(MapLabelMode.SMART.name) }
    val labelMode = runCatching { MapLabelMode.valueOf(labelModeName) }.getOrDefault(MapLabelMode.SMART)
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    var selectedPlaceId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTollId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showTollsSheet by rememberSaveable { mutableStateOf(false) }
    var showStoriesSheet by rememberSaveable { mutableStateOf(false) }
    var showEndConfirm by rememberSaveable { mutableStateOf(false) }
    var sessionPendingDelete by remember { mutableStateOf<TourSessionEntity?>(null) }
    var momentTarget by remember { mutableStateOf<PlaceEntity?>(null) }
    var momentNote by rememberSaveable { mutableStateOf("") }
    var momentPhotoUri by rememberSaveable { mutableStateOf("") }

    val rateMap = remember(currencies) { ExpenseCatalog.rateMap(currencies) }
    val originLat = tourState.currentLat ?: prefs.centerLat
    val originLon = tourState.currentLon ?: prefs.centerLon

    // Start live GPS preview & periodic nearby refresh automatically while screen is open
    DisposableEffect(Unit) {
        onEnterTourScreen()
        onDispose { onExitTourScreen() }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            momentPhotoUri = uri.toString()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onStartTour("${prefs.centerLabel} Live Tour")
    }

    // Merge unified nearby feed with fallback to passed pitStops/highlights (keeps tests & callers seamless)
    val allNearby: List<UpcomingPitStop> = remember(liveNearbyItems, upcomingPitStops, nearbyHighlights, originLat, originLon) {
        if (liveNearbyItems.isNotEmpty()) liveNearbyItems
        else {
            val combined = (upcomingPitStops.map { it.place } + nearbyHighlights).distinctBy { it.id }
            combined.map { p ->
                val d = com.example.data.remote.OverpassNominatimClient.distanceKm(originLat, originLon, p.lat, p.lon)
                UpcomingPitStop(p.copy(distanceKm = d), d, ((d / 34.0) * 60.0).toInt().coerceAtLeast(1))
            }.sortedBy { it.distanceKm }
        }
    }

    val filteredNearby = remember(allNearby, selectedFilter) {
        when (selectedFilter) {
            "ALL" -> allNearby
            "TOLL" -> emptyList()
            "STOPS" -> allNearby.filter { PlaceTypeVisuals.isPitStop(it.place.category) }
            else -> allNearby.filter { it.place.category.equals(selectedFilter, ignoreCase = true) }
        }
    }

    val visibleMapPlaces = remember(filteredNearby) { filteredNearby.map { it.place } }
    val visibleMapTolls = remember(tollCheckpoints, selectedFilter) {
        if (selectedFilter == "ALL" || selectedFilter == "TOLL") tollCheckpoints else emptyList()
    }
    val activePlace = remember(selectedPlaceId, filteredNearby) {
        filteredNearby.firstOrNull { it.place.id == selectedPlaceId } ?: filteredNearby.firstOrNull()
    }
    val popupPlace = remember(selectedPlaceId, allNearby) {
        selectedPlaceId?.let { id -> allNearby.firstOrNull { it.place.id == id }?.place }
    }
    val popupToll = remember(selectedTollId, tollCheckpoints) {
        selectedTollId?.let { id -> tollCheckpoints.firstOrNull { it.id == id } }
    }
    val suggestionIds = remember(masterSuggestions) { masterSuggestions.map { it.id }.toSet() }
    val popupSuggestion = remember(selectedPlaceId, selectedTollId, masterSuggestions) {
        val targetId = selectedTollId?.let { "toll_$it" } ?: selectedPlaceId
        targetId?.let { id -> masterSuggestions.firstOrNull { it.id == id } }
    }

    val updatedLabel = remember(tourState.lastUpdatedAt) {
        if (tourState.lastUpdatedAt <= 0L) "Syncing"
        else Formatters.relativeTime(tourState.lastUpdatedAt)
    }

    val handleStartTap = {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            onStartTour("${prefs.centerLabel} Live Tour")
        } else {
            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    val mapCanvas: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { radarBottomPad ->
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                mapMode == TourMapMode.GOOGLE_MAP && !isOffline && hasMapsSdkKey -> {
                    GoogleMapsComposeView(
                        centerLat = originLat,
                        centerLon = originLon,
                        focusLat = activePlace?.place?.lat ?: originLat,
                        focusLon = activePlace?.place?.lon ?: originLon,
                        zoomLevel = 14.5f,
                        radiusMeters = maxOf(prefs.radiusKm, 2.0) * 1000.0,
                        layerType = MapLayerType.ROAD,
                        trafficEnabled = true,
                        places = visibleMapPlaces,
                        scheduledPlaceIds = emptySet(),
                        selectedPlaceId = selectedPlaceId,
                        onSelectPlace = { selectedPlaceId = it.id },
                        onLongClickMoveCenter = { _, _ -> onScanPitStops() },
                        onZoomChanged = {},
                        breadcrumbs = tourState.recentBreadcrumbs,
                        tollCheckpoints = visibleMapTolls,
                        suggestionIds = suggestionIds,
                        onOpenPlace = onOpenPlace,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                mapMode == TourMapMode.GOOGLE_MAP && !isOffline -> {
                    GoogleMapsEmbedView(
                        centerLat = activePlace?.place?.lat ?: originLat,
                        centerLon = activePlace?.place?.lon ?: originLon,
                        queryLabel = activePlace?.place?.name ?: prefs.centerLabel,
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
                        places = visibleMapPlaces,
                        tolls = visibleMapTolls,
                        breadcrumbs = tourState.recentBreadcrumbs,
                        selectedId = selectedTollId?.let { "toll_$it" } ?: selectedPlaceId,
                        radiusKm = maxOf(prefs.radiusKm, 3.0),
                        distanceUnit = prefs.distanceUnit,
                        headingDeg = tourState.liveHeadingDeg,
                        topOverlayPadding = 104.dp,
                        bottomOverlayPadding = radarBottomPad + if (popupPlace != null || popupToll != null) 140.dp else 0.dp,
                        labelMode = labelMode,
                        suggestionIds = suggestionIds,
                        rateMap = rateMap,
                        isLiveGps = tourState.isRecording || (tourState.currentLat != null && tourState.currentLon != null),
                        onSelectItem = { item: RadarPlotItem ->
                            if (item.isToll) {
                                selectedPlaceId = null
                                selectedTollId = item.id.removePrefix("toll_").toLongOrNull()
                            } else {
                                selectedTollId = null
                                selectedPlaceId = if (selectedPlaceId == item.id) null else item.id
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Floating rich popup card for any tapped pin or Master Suggestion
            AnimatedVisibility(
                visible = popupPlace != null || popupToll != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 12.dp, end = 12.dp, bottom = radarBottomPad + 36.dp)
            ) {
                LiveMapPinPopupCard(
                    originLat = originLat,
                    originLon = originLon,
                    place = popupPlace,
                    toll = popupToll,
                    suggestion = popupSuggestion,
                    distanceUnit = prefs.distanceUnit,
                    rateMap = rateMap,
                    onOpenDetails = { pid -> onOpenPlace(pid) },
                    onDirections = { name, lat, lon -> GoogleMapsIntentHelper.openDirections(context, name, lat, lon) },
                    onToggleSave = onToggleSavePlace,
                    onOpenTolls = { showTollsSheet = true },
                    onDismiss = {
                        selectedPlaceId = null
                        selectedTollId = null
                    }
                )
            }

            // Floating Top HUD (Back + Live Status + Radar/Map Toggle)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shadowElevation = 3.dp) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("tour_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                        shadowElevation = 3.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (tourState.isRecording) MaterialTheme.colorScheme.error else PositiveEmerald)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (tourState.isRecording) {
                                        "LIVE · ${Formatters.distance(tourState.totalDistanceKm, prefs.distanceUnit)} · ${tourState.elapsedMinutes}m · ${tourState.momentCount} ${if (tourState.momentCount == 1) "stop" else "stops"}"
                                    } else {
                                        "Nearby Live · ${prefs.centerLabel}"
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        tourState.isScanningPitStops -> "Updating map & nearby…"
                                        selectedFilter == "TOLL" -> "${tollCheckpoints.size} ${if (tollCheckpoints.size == 1) "toll" else "tolls"} · Updated $updatedLabel"
                                        else -> "${visibleMapPlaces.size} nearby · Updated $updatedLabel"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (tourState.isScanningPitStops) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            }
                        }
                    }

                    // 1-Tap Labels Toggle (Smart -> All -> Off) when in Radar mode
                    if (mapMode == TourMapMode.RADAR || isOffline) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            shadowElevation = 3.dp
                        ) {
                            IconButton(
                                onClick = {
                                    labelModeName = when (labelMode) {
                                        MapLabelMode.SMART -> MapLabelMode.ALL.name
                                        MapLabelMode.ALL -> MapLabelMode.OFF.name
                                        MapLabelMode.OFF -> MapLabelMode.SMART.name
                                    }
                                },
                                modifier = Modifier.testTag("tour_labels_toggle")
                            ) {
                                Icon(
                                    imageVector = if (labelMode == MapLabelMode.OFF) Icons.Rounded.LabelOff else Icons.Rounded.Label,
                                    contentDescription = "Pin popup labels: ${labelMode.label}",
                                    tint = if (labelMode == MapLabelMode.ALL) MaterialTheme.colorScheme.secondary
                                    else if (labelMode == MapLabelMode.SMART) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // 1-Tap Radar ↔ Google Map Switch (disabled gracefully when offline)
                    Surface(
                        onClick = {
                            if (!isOffline) {
                                mapModeName = if (mapMode == TourMapMode.RADAR) TourMapMode.GOOGLE_MAP.name else TourMapMode.RADAR.name
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = if (isOffline && mapMode == TourMapMode.RADAR) 0.7f else 0.95f),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tour_map_mode_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (mapMode == TourMapMode.RADAR) Icons.Rounded.Map else Icons.Rounded.Radar,
                                contentDescription = if (isOffline) "Google Map unavailable offline" else "Switch map view",
                                tint = if (isOffline && mapMode == TourMapMode.RADAR) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when {
                                    isOffline && mapMode == TourMapMode.RADAR -> "Offline"
                                    mapMode == TourMapMode.RADAR -> "Map"
                                    else -> "Radar"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isOffline && mapMode == TourMapMode.RADAR) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Compact live filter strip synced to both map pins & nearby cards
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val filters = listOf(
                        "ALL" to "All (${allNearby.size})",
                        "TOURIST" to "Sights",
                        "FOOD" to "Food",
                        "STAY" to "Stays",
                        "STOPS" to "Pit Stops",
                        "WASHROOM" to "Washroom",
                        "FUEL" to "Fuel/EV",
                        "MEDICAL" to "Medical",
                        "TOLL" to "Tolls (${tollCheckpoints.size})"
                    )
                    items(filters) { (key, label) ->
                        FilterChip(
                            selected = selectedFilter == key,
                            onClick = { selectedFilter = key },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("pit_filter_${key.lowercase()}")
                        )
                    }
                }

                // Auto-appearing Break Due alert
                AnimatedVisibility(visible = tourState.isRecording && tourState.breakDue, enter = fadeIn(), exit = fadeOut()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("break_alert_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(20.dp))
                            Text(
                                "Break due (${tourState.minutesSinceBreak}m) — nearby rest & washrooms shown",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onAcknowledgeBreak, modifier = Modifier.testTag("take_break_button")) {
                                Icon(Icons.Rounded.LocalCafe, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }
                    }
                }

                // Auto-appearing Route Toll Alert Banner
                AnimatedVisibility(visible = lastAutoTollCrossing != null || !tourState.approachingTollText.isNullOrBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = warningContainerColor()),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tour_toll_alert_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Toll, contentDescription = null, tint = warningContentColor(), modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                if (lastAutoTollCrossing != null) {
                                    Text(
                                        "Auto-added toll: ${lastAutoTollCrossing.tollName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = warningContentColor(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        ExpenseCatalog.formatMoney(lastAutoTollCrossing.feeAmount, lastAutoTollCrossing.currencyCode, rateMap),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = warningContentColor()
                                    )
                                } else {
                                    Text(tourState.approachingTollText.orEmpty(), style = MaterialTheme.typography.labelLarge, color = warningContentColor())
                                }
                            }
                            if (lastAutoTollCrossing != null) {
                                TextButton(onClick = { onUndoTollCrossing(lastAutoTollCrossing.id) }) {
                                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Undo")
                                }
                                TextButton(onClick = onDismissAutoTollBanner) { Text("OK") }
                            } else {
                                TextButton(onClick = { showTollsSheet = true }) { Text("View") }
                            }
                        }
                    }
                }
            }
        }
    }

    val controlsBar: @Composable () -> Unit = {
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!tourState.isRecording) {
                    Button(
                        onClick = handleStartTap,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("start_tour_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start Live", maxLines = 1)
                    }
                } else {
                    Button(
                        onClick = { showEndConfirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("stop_tour_story_button")
                    ) {
                        Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("End & Story", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                OutlinedButton(
                    onClick = { showTollsSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tour_tolls_button")
                ) {
                    Icon(Icons.Rounded.Toll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (tourState.sessionTollsCount > 0 && tourState.sessionTollTotalText.isNotBlank()) {
                            "${tourState.sessionTollsCount} · ${tourState.sessionTollTotalText}"
                        } else {
                            "Tolls (${tollCheckpoints.size})"
                        },
                        maxLines = 1
                    )
                }

                FilledTonalIconButton(
                    onClick = onScanPitStops,
                    modifier = Modifier.testTag("tour_scan_pitstops_action")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh nearby live")
                }

                if (pastSessions.isNotEmpty()) {
                    FilledTonalIconButton(
                        onClick = { showStoriesSheet = true },
                        modifier = Modifier.testTag("tour_stories_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "Recorded trip stories")
                    }
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isSplitPane = maxWidth >= 680.dp || (maxHeight < 480.dp && maxWidth >= 560.dp)

        if (isSplitPane) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight()
                ) {
                    mapCanvas(0.dp)
                }
                Column(
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (selectedFilter == "TOLL") "Tolls (${tollCheckpoints.size})" else "Nearby Right Now (${filteredNearby.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = if (tourState.currentSpeedKmh >= 5f) "${tourState.currentSpeedKmh.toInt()} km/h" else "Live",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (masterSuggestions.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(14.dp))
                                Text("Master Suggestions", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(masterSuggestions, key = { "tour_ms_${it.id}" }) { sug ->
                                    val isSel = (sug.isToll && selectedTollId == sug.toll?.id) || (!sug.isToll && selectedPlaceId == sug.id)
                                    MasterSuggestionChipCard(
                                        suggestion = sug,
                                        isSelected = isSel,
                                        onClick = {
                                            if (sug.isToll) {
                                                selectedPlaceId = null
                                                selectedTollId = if (isSel) null else sug.toll?.id
                                            } else {
                                                selectedTollId = null
                                                selectedPlaceId = if (isSel) null else sug.id
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (selectedFilter == "TOLL") {
                            if (tollCheckpoints.isEmpty()) {
                                item {
                                    EmptyNearbyNote("No tolls detected nearby yet. Tap Tolls below to scan route checkpoints.")
                                }
                            } else {
                                items(tollCheckpoints, key = { "toll_${it.id}" }) { toll ->
                                    CompactTollRow(toll, rateMap) { showTollsSheet = true }
                                }
                            }
                        } else if (filteredNearby.isEmpty()) {
                            item {
                                EmptyNearbyNote("No places match this filter yet. Tap Refresh to scan around your live location.")
                            }
                        } else {
                            items(filteredNearby, key = { it.place.id }) { item ->
                                LiveNearbyCompactCard(
                                    stop = item,
                                    unit = prefs.distanceUnit,
                                    isSelected = item.place.id == selectedPlaceId,
                                    isRecording = tourState.isRecording,
                                    onSelect = { selectedPlaceId = item.place.id },
                                    onOpen = { onOpenPlace(item.place.id) },
                                    onGo = { GoogleMapsIntentHelper.openDirections(context, item.place.name, item.place.lat, item.place.lon) },
                                    onLog = {
                                        momentTarget = item.place
                                        momentNote = ""
                                        momentPhotoUri = ""
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    controlsBar()
                }
            }
        } else {
            val dockCarouselBelowMap = maxHeight < 520.dp
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    mapCanvas(if (!dockCarouselBelowMap && (filteredNearby.isNotEmpty() || (selectedFilter == "TOLL" && tollCheckpoints.isNotEmpty()))) 132.dp else 0.dp)

                    // Floating compact horizontal Nearby carousel on bottom edge of tall phones only
                    if (!dockCarouselBelowMap && filteredNearby.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                        ) {
                            items(filteredNearby.take(20), key = { it.place.id }) { item ->
                                LiveNearbyCompactCard(
                                    stop = item,
                                    unit = prefs.distanceUnit,
                                    isSelected = item.place.id == (activePlace?.place?.id),
                                    isRecording = tourState.isRecording,
                                    onSelect = { selectedPlaceId = item.place.id },
                                    onOpen = { onOpenPlace(item.place.id) },
                                    onGo = { GoogleMapsIntentHelper.openDirections(context, item.place.name, item.place.lat, item.place.lon) },
                                    onLog = {
                                        momentTarget = item.place
                                        momentNote = ""
                                        momentPhotoUri = ""
                                    },
                                    modifier = Modifier.width(292.dp)
                                )
                            }
                        }
                    } else if (!dockCarouselBelowMap && selectedFilter == "TOLL" && tollCheckpoints.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                        ) {
                            items(tollCheckpoints, key = { "toll_${it.id}" }) { toll ->
                                Box(modifier = Modifier.width(250.dp)) {
                                    CompactTollRow(toll, rateMap) { showTollsSheet = true }
                                }
                            }
                        }
                    }
                }
                if (dockCarouselBelowMap && filteredNearby.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(filteredNearby.take(20), key = { it.place.id }) { item ->
                            LiveNearbyCompactCard(
                                stop = item,
                                unit = prefs.distanceUnit,
                                isSelected = item.place.id == (activePlace?.place?.id),
                                isRecording = tourState.isRecording,
                                onSelect = { selectedPlaceId = item.place.id },
                                onOpen = { onOpenPlace(item.place.id) },
                                onGo = { GoogleMapsIntentHelper.openDirections(context, item.place.name, item.place.lat, item.place.lon) },
                                onLog = {
                                    momentTarget = item.place
                                    momentNote = ""
                                    momentPhotoUri = ""
                                },
                                modifier = Modifier.width(268.dp)
                            )
                        }
                    }
                }
                controlsBar()
            }
        }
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
            routeWaypoints = buildList {
                add(originLat to originLon)
                allNearby.take(12).forEach { add(it.place.lat to it.place.lon) }
            },
            routeLabel = if (tourState.isRecording) "Live Tour" else "Nearby"
        )
    }

    if (showStoriesSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showStoriesSheet = false }, sheetState = sheetState) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Recorded Trip Stories (${pastSessions.size})", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                pastSessions.forEach { session ->
                    val dateStr = remember(session.startedAt) {
                        SimpleDateFormat("MMM d · h:mm a", Locale.US).format(Date(session.startedAt))
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showStoriesSheet = false
                                onOpenStory(session.id)
                            }
                            .testTag("past_tour_card_${session.id}"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(session.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "$dateStr · ${Formatters.distance(session.totalDistanceKm, prefs.distanceUnit)} · ${session.stopCount} ${if (session.stopCount == 1) "stop" else "stops"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { sessionPendingDelete = session },
                                modifier = Modifier.testTag("delete_tour_${session.id}")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete tour")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEndConfirm) {
        AlertDialog(
            onDismissRequest = { showEndConfirm = false },
            title = { Text("End Live Tour?") },
            text = { Text("Stops GPS recording and opens Trip Story Studio with your route, moments, collage, and MP4 export.") },
            confirmButton = {
                Button(
                    onClick = {
                        showEndConfirm = false
                        onStopTourAndOpenStory()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("End & Build Story") }
            },
            dismissButton = {
                TextButton(onClick = { showEndConfirm = false }) { Text("Keep Recording") }
            }
        )
    }

    sessionPendingDelete?.let { doomed ->
        AlertDialog(
            onDismissRequest = { sessionPendingDelete = null },
            title = { Text("Delete \"${doomed.title}\"?") },
            text = { Text("Removes this recorded route, its logged moments, and story script.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSession(doomed.id)
                        sessionPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { sessionPendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    val target = momentTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { momentTarget = null },
            title = { Text("Log Stop in Tour Story") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlaceTypeBadge(category = target.category, subType = target.subType, compact = true)
                        Text(target.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedTextField(
                        value = momentNote,
                        onValueChange = { momentNote = it },
                        label = { Text("Quick Note") },
                        placeholder = { Text("e.g., Great lunch stop or clean washroom") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("moment_note_input")
                    )
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("attach_moment_photo_button")
                    ) {
                        Icon(if (momentPhotoUri.isNotBlank()) Icons.Rounded.CheckCircle else Icons.Rounded.AddAPhoto, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (momentPhotoUri.isNotBlank()) "Photo attached" else "Attach Photo")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onLogMoment(target.id, target.name, target.category, target.subType, target.lat, target.lon, momentNote, momentPhotoUri)
                        momentTarget = null
                    },
                    modifier = Modifier.testTag("save_moment_button")
                ) { Text("Save Stop") }
            },
            dismissButton = {
                TextButton(onClick = { momentTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LiveNearbyCompactCard(
    stop: UpcomingPitStop,
    unit: DistanceUnit,
    isSelected: Boolean,
    isRecording: Boolean,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
    onGo: () -> Unit,
    onLog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val place = stop.place
    val style = PlaceTypeVisuals.forPlace(place.category, place.subType)
    Card(
        modifier = modifier
            .clickable { onSelect() }
            .testTag("pit_stop_card_${place.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)),
        border = BorderStroke(
            width = if (isSelected) 1.8.dp else 1.dp,
            color = if (isSelected) style.color else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 5.dp else 2.dp)
    ) {
        Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PlacePhotoThumbnail(
                    imageUrl = place.imageUrl,
                    category = place.category,
                    subType = place.subType,
                    contentDescription = place.name,
                    modifier = Modifier.size(48.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlaceTypeBadge(category = place.category, subType = place.subType, compact = true)
                        Surface(
                            color = style.containerColor,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "${Formatters.distance(stop.distanceKm, unit)} · ~${stop.etaMinutes}m",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = style.color,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = place.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton(
                    onClick = onGo,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pit_nav_${place.id}")
                ) {
                    Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Go", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpen,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Details", maxLines = 1) }
                if (isRecording) {
                    OutlinedButton(
                        onClick = onLog,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("pit_log_${place.id}")
                    ) {
                        Icon(Icons.Rounded.AddAPhoto, contentDescription = "Log stop", modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactTollRow(
    toll: TollCheckpointEntity,
    rateMap: Map<String, com.example.data.local.CurrencyRateEntity>,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = warningContainerColor().copy(alpha = 0.85f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.Toll, contentDescription = null, tint = warningContentColor())
            Column(modifier = Modifier.weight(1f)) {
                Text(toll.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = warningContentColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${toll.tollType} · ${ExpenseCatalog.formatMoney(toll.feeAmount, toll.currencyCode, rateMap)}", style = MaterialTheme.typography.labelSmall, color = warningContentColor())
            }
        }
    }
}

@Composable
private fun EmptyNearbyNote(text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(14.dp))
    }
}
