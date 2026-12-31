package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.data.local.PlaceEntity
import com.example.data.local.TollCheckpointEntity
import com.example.data.remote.MapLayerType
import com.example.ui.theme.warningContainerColor
import com.example.ui.theme.warningContentColor
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MarkerInfoWindow
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import kotlinx.coroutines.CancellationException
import java.util.Locale

/**
 * Checks whether a real Google Maps SDK API key has been provided via the Secrets panel (.env).
 */
fun isMapsSdkKeyConfigured(): Boolean {
    val key = runCatching { BuildConfig.MAPS_API_KEY }.getOrDefault("").trim()
    return key.isNotEmpty() && !key.startsWith("MY_", ignoreCase = true)
}

/**
 * Official Google Maps Compose interactive map component with:
 * - Native Road, Satellite, Hybrid, and Terrain layers
 * - Color-coded interactive Marker pins for every discovered sight, food spot, pit stop & saved place
 * - Radius Circle overlay matching the user's active search radius
 * - Long-press anywhere to move the discovery center pin
 * - Smooth animated camera transitions and live zoom support
 */
@Composable
fun GoogleMapsComposeView(
    centerLat: Double,
    centerLon: Double,
    focusLat: Double,
    focusLon: Double,
    zoomLevel: Float,
    radiusMeters: Double,
    layerType: MapLayerType,
    trafficEnabled: Boolean,
    places: List<PlaceEntity>,
    scheduledPlaceIds: Set<String>,
    selectedPlaceId: String?,
    onSelectPlace: (PlaceEntity) -> Unit,
    onLongClickMoveCenter: (Double, Double) -> Unit,
    onZoomChanged: (Int) -> Unit,
    breadcrumbs: List<Pair<Double, Double>> = emptyList(),
    tollCheckpoints: List<TollCheckpointEntity> = emptyList(),
    suggestionIds: Set<String> = emptySet(),
    onOpenPlace: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val hasLocationPermission = remember(context) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(focusLat, focusLon), zoomLevel)
    }

    // Smoothly animate camera when focus target or zoom buttons change
    LaunchedEffect(focusLat, focusLon, zoomLevel) {
        val target = LatLng(focusLat, focusLon)
        val current = cameraPositionState.position.target
        val distChanged = kotlin.math.abs(current.latitude - target.latitude) > 0.0001 ||
            kotlin.math.abs(current.longitude - target.longitude) > 0.0001
        val zoomChanged = kotlin.math.abs(cameraPositionState.position.zoom - zoomLevel) > 0.4f
        if (distChanged || zoomChanged) {
            try {
                cameraPositionState.animate(
                    update = CameraUpdateFactory.newLatLngZoom(target, zoomLevel),
                    durationMs = 450
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Ignore transient map layout errors before map is fully laid out
            }
        }
    }

    LaunchedEffect(cameraPositionState.isMoving) {
        if (!cameraPositionState.isMoving) {
            onZoomChanged(cameraPositionState.position.zoom.toInt().coerceIn(4, 20))
        }
    }

    val gmapType = when (layerType) {
        MapLayerType.SATELLITE -> MapType.SATELLITE
        MapLayerType.HYBRID -> MapType.HYBRID
        MapLayerType.TERRAIN -> MapType.TERRAIN
        MapLayerType.ROAD -> MapType.NORMAL
    }

    val mapProperties = remember(gmapType, trafficEnabled, hasLocationPermission) {
        MapProperties(
            mapType = gmapType,
            isTrafficEnabled = trafficEnabled,
            isMyLocationEnabled = hasLocationPermission
        )
    }

    val uiSettings = remember {
        MapUiSettings(
            compassEnabled = true,
            myLocationButtonEnabled = false,
            zoomControlsEnabled = false,
            mapToolbarEnabled = true,
            rotationGesturesEnabled = true,
            scrollGesturesEnabled = true,
            tiltGesturesEnabled = true,
            zoomGesturesEnabled = true
        )
    }

    val radiusStroke = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
    val radiusFill = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)

    GoogleMap(
        modifier = modifier
            .fillMaxSize()
            .testTag("google_maps_compose_native"),
        cameraPositionState = cameraPositionState,
        properties = mapProperties,
        uiSettings = uiSettings,
        onMapLongClick = { latLng ->
            onLongClickMoveCenter(latLng.latitude, latLng.longitude)
        }
    ) {
        // Active search radius overlay
        Circle(
            center = LatLng(centerLat, centerLon),
            radius = radiusMeters.coerceAtLeast(200.0),
            strokeColor = radiusStroke,
            strokeWidth = 3f,
            fillColor = radiusFill
        )

        // Live GPS trail polyline (used in Tour Mode)
        if (breadcrumbs.size >= 2) {
            Polyline(
                points = breadcrumbs.map { (lat, lon) -> LatLng(lat, lon) },
                color = MaterialTheme.colorScheme.secondary,
                width = 8f
            )
        }

        // Route toll checkpoints overlay with rich InfoWindow popup
        tollCheckpoints.forEach { toll ->
            key("toll_${toll.id}") {
                val tollState = rememberUpdatedMarkerState(position = LatLng(toll.lat, toll.lon))
                MarkerInfoWindow(
                    state = tollState,
                    title = "Toll: ${toll.name}",
                    snippet = "${toll.tollType} · ${toll.currencyCode} ${toll.feeAmount}",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_YELLOW),
                    alpha = 0.94f
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = warningContainerColor(),
                        border = BorderStroke(1.dp, warningContentColor().copy(alpha = 0.5f)),
                        modifier = Modifier.widthIn(max = 220.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Rounded.Toll, contentDescription = null, tint = warningContentColor(), modifier = Modifier.size(14.dp))
                                Text("Toll · ${toll.tollType}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = warningContentColor())
                            }
                            Text(toll.name, style = MaterialTheme.typography.labelLarge, color = warningContentColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${if (toll.isEstimated) "Est." else "Exact"} ${toll.currencyCode} ${String.format(Locale.US, "%.2f", toll.feeAmount)}", style = MaterialTheme.typography.labelSmall, color = warningContentColor())
                        }
                    }
                }
            }
        }

        // Discovered place pins with rich InfoWindow popup showing what each pin is
        places.forEach { place ->
            key(place.id) {
                val markerState = rememberUpdatedMarkerState(position = LatLng(place.lat, place.lon))
                val isSelected = place.id == selectedPlaceId
                val isScheduled = place.id in scheduledPlaceIds
                val isSuggested = place.id in suggestionIds
                val hue = when {
                    isSelected -> BitmapDescriptorFactory.HUE_RED
                    place.isSaved || isScheduled -> BitmapDescriptorFactory.HUE_GREEN
                    isSuggested -> BitmapDescriptorFactory.HUE_VIOLET
                    place.category == "FOOD" -> BitmapDescriptorFactory.HUE_ORANGE
                    PlaceTypeVisuals.isPitStop(place.category) -> BitmapDescriptorFactory.HUE_AZURE
                    else -> BitmapDescriptorFactory.HUE_CYAN
                }
                val hasRealRating = place.ratingSignal > 0f && (place.googleRatingCount > 0 || place.reviewCount > 0)

                MarkerInfoWindow(
                    state = markerState,
                    title = place.name,
                    snippet = buildString {
                        append(place.subType)
                        if (place.cuisine.isNotBlank()) append(" · ${place.cuisine}")
                    },
                    icon = BitmapDescriptorFactory.defaultMarker(hue),
                    alpha = if (isSelected) 1f else 0.94f,
                    zIndex = if (isSelected) 10f else if (isSuggested || place.isSaved) 6f else 1f,
                    onClick = {
                        onSelectPlace(place)
                        false
                    },
                    onInfoWindowClick = {
                        onOpenPlace?.invoke(place.id)
                    }
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        shadowElevation = 4.dp,
                        modifier = Modifier.widthIn(max = 230.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                PlaceTypeBadge(category = place.category, subType = place.subType, compact = true)
                                if (isSuggested) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(13.dp))
                                }
                            }
                            Text(place.name, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (place.cuisine.isNotBlank()) {
                                    Text(place.cuisine, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                if (place.ratingSignal > 0f) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(
                                            if (hasRealRating) Icons.Rounded.Star else Icons.Rounded.Info,
                                            contentDescription = null,
                                            tint = if (hasRealRating) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            if (hasRealRating) String.format(Locale.US, "%.1f", place.ratingSignal)
                                            else String.format(Locale.US, "Info %.1f", place.ratingSignal),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Text("Tap popup for full details", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}
