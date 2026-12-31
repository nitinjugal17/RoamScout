package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PlaceEntity
import com.example.data.local.TourSessionEntity
import com.example.data.model.AppPreferences
import com.example.data.remote.GoogleMapsIntentHelper
import com.example.data.tour.TourUiState
import com.example.data.tour.UpcomingPitStop
import com.example.ui.components.PlaceTypeBadge
import com.example.ui.components.PlaceTypeVisuals
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    onDeleteSession: (Long) -> Unit
) {
    val context = LocalContext.current
    var showStartDialog by remember { mutableStateOf(false) }
    var tourTitleDraft by remember { mutableStateOf("${prefs.centerLabel} Road Tour") }
    var selectedPitFilter by remember { mutableStateOf("ALL") }

    // Log Moment Dialog State
    var momentTarget by remember { mutableStateOf<PlaceEntity?>(null) }
    var momentNote by remember { mutableStateOf("") }
    var momentPhotoUri by remember { mutableStateOf("") }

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
        onStartTour(tourTitleDraft)
    }

    val filteredPitStops = remember(upcomingPitStops, selectedPitFilter) {
        if (selectedPitFilter == "ALL") upcomingPitStops
        else upcomingPitStops.filter { it.place.category.equals(selectedPitFilter, ignoreCase = true) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Tour Mode", fontWeight = FontWeight.Bold)
                        if (tourState.isRecording) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.error)
                                    )
                                    Text(
                                        "LIVE",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("tour_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onScanPitStops,
                        modifier = Modifier.testTag("tour_scan_pitstops_action")
                    ) {
                        if (tourState.isScanningPitStops) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Radar, contentDescription = "Scan nearby pit stops")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Live Tour Control HUD
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (tourState.isRecording) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (tourState.isRecording) tourState.sessionTitle else "Live Road-Trip Companion",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tourState.statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (tourState.isRecording) Icons.Rounded.MyLocation else Icons.Rounded.Route,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TourStatPill(
                                label = "Distance",
                                value = String.format(Locale.US, "%.1f km", tourState.totalDistanceKm),
                                modifier = Modifier.weight(1f)
                            )
                            TourStatPill(
                                label = "Elapsed",
                                value = "${tourState.elapsedMinutes} min",
                                modifier = Modifier.weight(1f)
                            )
                            TourStatPill(
                                label = "Stops",
                                value = "${tourState.momentCount}",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!tourState.isRecording) {
                                Button(
                                    onClick = {
                                        tourTitleDraft = "${prefs.centerLabel} Road Tour"
                                        showStartDialog = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("start_tour_button")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Start Tour Mode")
                                }
                                FilledTonalButton(
                                    onClick = onScanPitStops,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("scan_pitstops_idle_button")
                                ) {
                                    Icon(Icons.Rounded.Radar, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pit Stops")
                                }
                            } else {
                                Button(
                                    onClick = onStopTourAndOpenStory,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("stop_tour_story_button")
                                ) {
                                    Icon(Icons.Rounded.StopCircle, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("End & Build Story")
                                }
                                FilledTonalButton(
                                    onClick = onScanPitStops,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("scan_pitstops_live_button")
                                ) {
                                    Icon(Icons.Rounded.Radar, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Refresh")
                                }
                            }
                        }
                    }
                }
            }

            // 2. Break Alert Banner
            item {
                AnimatedVisibility(visible = tourState.isRecording && tourState.breakDue) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("break_alert_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Rounded.WarningAmber,
                                contentDescription = "Break recommended",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Time for a Break!",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    "Traveling for ${tourState.minutesSinceBreak} min (limit: ${prefs.tourBreakIntervalMin} min). Check upcoming washrooms, rest areas & break shops below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            FilledTonalButton(
                                onClick = onAcknowledgeBreak,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("take_break_button")
                            ) {
                                Icon(Icons.Rounded.LocalCafe, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }
                    }
                }
            }

            // 3. Place-Type Legend + Break Timer info
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "Break alert every ${prefs.tourBreakIntervalMin}m · Auto-scan ${String.format(Locale.US, "%.1f", prefs.tourAutoScanKm)} km",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 4. Upcoming Pit Stops Header & Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Upcoming Road-Trip Pit Stops (${filteredPitStops.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val filters = listOf(
                            "ALL" to "All Pit Stops",
                            "WASHROOM" to "Washrooms",
                            "FUEL" to "Fuel / EV",
                            "REST_AREA" to "Rest Areas",
                            "SHOPPING" to "Break Shops",
                            "MEDICAL" to "Medical",
                            "PARKING" to "Parking"
                        )
                        items(filters) { (key, label) ->
                            FilterChip(
                                selected = selectedPitFilter == key,
                                onClick = { selectedPitFilter = key },
                                label = { Text(label) },
                                modifier = Modifier.testTag("pit_filter_${key.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (filteredPitStops.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "No pit stops loaded yet for this filter",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Tap Scan to find public & accessible washrooms, fuel/EV chargers, rest areas, break shops, pharmacies, and parking nearby.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = onScanPitStops,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("empty_scan_pitstops_button")
                            ) {
                                Icon(Icons.Rounded.Radar, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Scan Nearby Pit Stops")
                            }
                        }
                    }
                }
            } else {
                items(filteredPitStops, key = { it.place.id }) { stop ->
                    UpcomingPitStopCard(
                        stop = stop,
                        isRecording = tourState.isRecording,
                        onOpenPlace = { onOpenPlace(stop.place.id) },
                        onNavigate = {
                            GoogleMapsIntentHelper.openDirections(
                                context = context,
                                name = stop.place.name,
                                lat = stop.place.lat,
                                lon = stop.place.lon
                            )
                        },
                        onLogVisit = {
                            momentTarget = stop.place
                            momentNote = ""
                            momentPhotoUri = ""
                        }
                    )
                }
            }

            // 5. Tailored Nearby Sights & Dining Carousel
            if (nearbyHighlights.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tailored Nearby Sights & Dining",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(nearbyHighlights.take(10), key = { it.id }) { place ->
                            Card(
                                modifier = Modifier
                                    .width(230.dp)
                                    .clickable { onOpenPlace(place.id) },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PlaceTypeBadge(category = place.category, subType = place.subType, compact = true)
                                    Text(
                                        place.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        String.format(Locale.US, "%.1f km away", place.distanceKm),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (tourState.isRecording) {
                                        TextButton(
                                            onClick = {
                                                momentTarget = place
                                                momentNote = ""
                                                momentPhotoUri = ""
                                            },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Log Stop")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. Recorded Trip Stories Archive
            item {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Recorded Trips & Story Studio (${pastSessions.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
            if (pastSessions.isEmpty()) {
                item {
                    Text(
                        "Completed tours appear here with a route map, photo collage PNG, narration script, and local MP4 story video.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(pastSessions, key = { it.id }) { session ->
                    val dateStr = remember(session.startedAt) {
                        SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US).format(Date(session.startedAt))
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenStory(session.id) }
                            .testTag("past_tour_card_${session.id}"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    session.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "$dateStr · ${String.format(Locale.US, "%.1f", session.totalDistanceKm)} km · ${session.stopCount} stops",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onDeleteSession(session.id) },
                                modifier = Modifier.testTag("delete_tour_${session.id}")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete tour")
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showStartDialog) {
        AlertDialog(
            onDismissRequest = { showStartDialog = false },
            title = { Text("Start Live Tour Mode") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Roam Scout will track your movement, scout upcoming pit stops, remind you to take breaks, and record your trip for Story Studio.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = tourTitleDraft,
                        onValueChange = { tourTitleDraft = it },
                        label = { Text("Trip / Tour Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tour_title_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showStartDialog = false
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    modifier = Modifier.testTag("confirm_start_tour_button")
                ) {
                    Text("Start Recording")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartDialog = false }) {
                    Text("Cancel")
                }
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
                        label = { Text("Memory / Quick Note") },
                        placeholder = { Text("e.g., Clean accessible washroom & great coffee") },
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
                            .height(48.dp)
                            .testTag("attach_moment_photo_button")
                    ) {
                        Icon(
                            if (momentPhotoUri.isNotBlank()) Icons.Rounded.CheckCircle else Icons.Rounded.AddAPhoto,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (momentPhotoUri.isNotBlank()) "Photo attached (tap to change)" else "Attach Photo for Collage & Video")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onLogMoment(
                            target.id,
                            target.name,
                            target.category,
                            target.subType,
                            target.lat,
                            target.lon,
                            momentNote,
                            momentPhotoUri
                        )
                        momentTarget = null
                    },
                    modifier = Modifier.testTag("save_moment_button")
                ) {
                    Text("Save Stop")
                }
            },
            dismissButton = {
                TextButton(onClick = { momentTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun TourStatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun UpcomingPitStopCard(
    stop: UpcomingPitStop,
    isRecording: Boolean,
    onOpenPlace: () -> Unit,
    onNavigate: () -> Unit,
    onLogVisit: () -> Unit
) {
    val place = stop.place
    val style = PlaceTypeVisuals.forPlace(place.category, place.subType)
    val tags = remember(place.dietaryTags) {
        place.dietaryTags.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(4)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenPlace() }
            .testTag("pit_stop_card_${place.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                        text = "${String.format(Locale.US, "%.1f", stop.distanceKm)} km · ~${stop.etaMinutes} min",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = style.color,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = place.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (tags.isNotEmpty()) {
                Text(
                    text = tags.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onNavigate,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pit_nav_${place.id}")
                ) {
                    Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Directions")
                }
                if (isRecording) {
                    OutlinedButton(
                        onClick = onLogVisit,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("pit_log_${place.id}")
                    ) {
                        Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Log")
                    }
                }
            }
        }
    }
}
