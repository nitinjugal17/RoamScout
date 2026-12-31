package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.data.local.PlaceEntity
import com.example.data.remote.MapLayerType
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import kotlinx.coroutines.CancellationException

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

        // Discovered place pins
        places.forEach { place ->
            key(place.id) {
                val markerState = rememberUpdatedMarkerState(position = LatLng(place.lat, place.lon))
                val isSelected = place.id == selectedPlaceId
                val isScheduled = place.id in scheduledPlaceIds
                val hue = when {
                    isSelected -> BitmapDescriptorFactory.HUE_RED
                    place.isSaved || isScheduled -> BitmapDescriptorFactory.HUE_GREEN
                    place.category == "FOOD" -> BitmapDescriptorFactory.HUE_ORANGE
                    PlaceTypeVisuals.isPitStop(place.category) -> BitmapDescriptorFactory.HUE_AZURE
                    else -> BitmapDescriptorFactory.HUE_CYAN
                }

                Marker(
                    state = markerState,
                    title = place.name,
                    snippet = buildString {
                        append(place.subType)
                        if (place.cuisine.isNotBlank()) append(" · ${place.cuisine}")
                    },
                    icon = BitmapDescriptorFactory.defaultMarker(hue),
                    alpha = if (isSelected) 1f else 0.92f,
                    zIndex = if (isSelected) 10f else if (place.isSaved) 5f else 1f,
                    onClick = {
                        onSelectPlace(place)
                        false
                    }
                )
            }
        }
    }
}
