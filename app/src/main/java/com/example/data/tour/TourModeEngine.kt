package com.example.data.tour

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.data.local.PlaceEntity
import com.example.data.remote.OverpassNominatimClient
import com.example.ui.components.PlaceTypeVisuals
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

data class UpcomingPitStop(
    val place: PlaceEntity,
    val distanceKm: Double,
    val etaMinutes: Int
)

data class TourUiState(
    val isRecording: Boolean = false,
    val activeSessionId: Long? = null,
    val sessionTitle: String = "",
    val startedAt: Long = 0L,
    val lastBreakAt: Long = 0L,
    val elapsedMinutes: Int = 0,
    val minutesSinceBreak: Int = 0,
    val breakDue: Boolean = false,
    val totalDistanceKm: Double = 0.0,
    val pointCount: Int = 0,
    val momentCount: Int = 0,
    val currentLat: Double? = null,
    val currentLon: Double? = null,
    val currentSpeedKmh: Float = 0f,
    val lastScanLat: Double? = null,
    val lastScanLon: Double? = null,
    val statusText: String = "Tour Mode idle — tap Start Tour to begin live scouting & trip recording",
    val isScanningPitStops: Boolean = false
)

class TourModeEngine(private val context: Context) {

    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var locationCallback: LocationCallback? = null
    private var tickerJob: Job? = null
    private var lastLat: Double? = null
    private var lastLon: Double? = null
    private var breakIntervalMin: Int = 90
    private var autoScanThresholdKm: Double = 1.0

    private val _state = MutableStateFlow(TourUiState())
    val state: StateFlow<TourUiState> = _state.asStateFlow()

    var onBreadcrumb: ((lat: Double, lon: Double, speedMps: Float) -> Unit)? = null
    var onAutoScanNeeded: ((lat: Double, lon: Double) -> Unit)? = null
    var onBreakDueChanged: ((due: Boolean, minutesSinceBreak: Int) -> Unit)? = null

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun updateSettings(autoScanKm: Double, breakIntervalMinutes: Int) {
        autoScanThresholdKm = autoScanKm.coerceIn(0.3, 5.0)
        breakIntervalMin = breakIntervalMinutes.coerceIn(20, 240)
        recomputeTimers()
    }

    @SuppressLint("MissingPermission")
    fun startTour(
        sessionId: Long,
        title: String,
        initialLat: Double?,
        initialLon: Double?,
        autoScanKm: Double,
        breakIntervalMinutes: Int
    ) {
        stopInternal(resetSession = false)
        autoScanThresholdKm = autoScanKm.coerceIn(0.3, 5.0)
        breakIntervalMin = breakIntervalMinutes.coerceIn(20, 240)
        val now = System.currentTimeMillis()
        lastLat = initialLat
        lastLon = initialLon

        _state.value = TourUiState(
            isRecording = true,
            activeSessionId = sessionId,
            sessionTitle = title,
            startedAt = now,
            lastBreakAt = now,
            elapsedMinutes = 0,
            minutesSinceBreak = 0,
            breakDue = false,
            totalDistanceKm = 0.0,
            pointCount = if (initialLat != null && initialLon != null) 1 else 0,
            momentCount = 0,
            currentLat = initialLat,
            currentLon = initialLon,
            lastScanLat = initialLat,
            lastScanLon = initialLon,
            statusText = "Live scouting active · monitoring sights, dining & pit stops"
        )

        if (hasLocationPermission()) {
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 8_000L)
                .setMinUpdateIntervalMillis(4_000L)
                .setMinUpdateDistanceMeters(15f)
                .build()

            val cb = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val loc = result.lastLocation ?: return
                    handleLocationUpdate(loc)
                }
            }
            locationCallback = cb
            runCatching {
                fusedClient.requestLocationUpdates(request, cb, Looper.getMainLooper())
            }.onFailure { err ->
                _state.update { it.copy(statusText = "GPS updates unavailable: ${err.message}") }
            }
        } else {
            _state.update {
                it.copy(statusText = "Recording tour using map center (grant location permission for live GPS)")
            }
        }

        tickerJob = scope.launch {
            while (_state.value.isRecording) {
                delay(15_000L)
                recomputeTimers()
            }
        }
    }

    fun handleLocationUpdate(location: Location) {
        if (!_state.value.isRecording) return
        val lat = location.latitude
        val lon = location.longitude
        val speedMps = if (location.hasSpeed()) location.speed.coerceAtLeast(0f) else 0f

        val prevLat = lastLat
        val prevLon = lastLon
        val deltaKm = if (prevLat != null && prevLon != null) {
            OverpassNominatimClient.distanceKm(prevLat, prevLon, lat, lon)
        } else 0.0

        // Ignore noisy tiny jumps below 15m or unrealistic GPS spikes > 25 km per tick
        val countedDelta = if (deltaKm in 0.015..25.0) deltaKm else 0.0
        if (countedDelta > 0.0 || prevLat == null) {
            lastLat = lat
            lastLon = lon
            onBreadcrumb?.invoke(lat, lon, speedMps)
        }

        val scanLat = _state.value.lastScanLat
        val scanLon = _state.value.lastScanLon
        val movedFromScanKm = if (scanLat != null && scanLon != null) {
            OverpassNominatimClient.distanceKm(scanLat, scanLon, lat, lon)
        } else Double.MAX_VALUE

        val shouldScan = movedFromScanKm >= autoScanThresholdKm
        _state.update { s ->
            s.copy(
                totalDistanceKm = s.totalDistanceKm + countedDelta,
                pointCount = s.pointCount + if (countedDelta > 0.0 || prevLat == null) 1 else 0,
                currentLat = lat,
                currentLon = lon,
                currentSpeedKmh = speedMps * 3.6f,
                lastScanLat = if (shouldScan) lat else s.lastScanLat,
                lastScanLon = if (shouldScan) lon else s.lastScanLon,
                statusText = if (shouldScan) {
                    "Moved ${String.format(Locale.US, "%.1f", movedFromScanKm)} km — auto-scouting nearby places & pit stops"
                } else {
                    s.statusText
                }
            )
        }

        if (shouldScan) {
            onAutoScanNeeded?.invoke(lat, lon)
        }
    }

    fun markManualScan(lat: Double, lon: Double) {
        _state.update { it.copy(lastScanLat = lat, lastScanLon = lon) }
    }

    fun setScanningPitStops(scanning: Boolean, message: String? = null) {
        _state.update {
            it.copy(
                isScanningPitStops = scanning,
                statusText = message ?: it.statusText
            )
        }
    }

    fun incrementMomentCount() {
        _state.update { it.copy(momentCount = it.momentCount + 1) }
    }

    fun acknowledgeBreak() {
        val now = System.currentTimeMillis()
        _state.update {
            it.copy(
                lastBreakAt = now,
                minutesSinceBreak = 0,
                breakDue = false,
                statusText = "Break logged! Timer reset for next $breakIntervalMin min"
            )
        }
        onBreakDueChanged?.invoke(false, 0)
    }

    private fun recomputeTimers() {
        val current = _state.value
        if (!current.isRecording) return
        val now = System.currentTimeMillis()
        val elapsedMin = ((now - current.startedAt) / 60_000L).toInt().coerceAtLeast(0)
        val sinceBreak = ((now - current.lastBreakAt) / 60_000L).toInt().coerceAtLeast(0)
        val due = sinceBreak >= breakIntervalMin
        val wasDue = current.breakDue
        _state.update {
            it.copy(
                elapsedMinutes = elapsedMin,
                minutesSinceBreak = sinceBreak,
                breakDue = due
            )
        }
        if (due && !wasDue) {
            onBreakDueChanged?.invoke(true, sinceBreak)
        }
    }

    fun stopTour(): TourUiState {
        recomputeTimers()
        val snapshot = _state.value
        stopInternal(resetSession = true)
        return snapshot
    }

    private fun stopInternal(resetSession: Boolean) {
        locationCallback?.let { cb ->
            runCatching { fusedClient.removeLocationUpdates(cb) }
        }
        locationCallback = null
        tickerJob?.cancel()
        tickerJob = null
        if (resetSession) {
            lastLat = null
            lastLon = null
            _state.value = TourUiState()
        }
    }

    fun shutdown() {
        stopInternal(resetSession = true)
    }

    companion object {
        fun computeUpcomingPitStops(
            places: List<PlaceEntity>,
            originLat: Double,
            originLon: Double,
            speedKmh: Float,
            enabledCategories: Set<String>,
            maxCount: Int = 20
        ): List<UpcomingPitStop> {
            val effectiveSpeedKmh = when {
                speedKmh >= 12f -> speedKmh.toDouble().coerceAtMost(110.0)
                else -> 38.0 // reasonable mixed city/road-trip ETA estimate
            }
            return places
                .filter { p ->
                    val cat = p.category.uppercase(Locale.US)
                    PlaceTypeVisuals.isPitStop(cat) && cat in enabledCategories
                }
                .map { p ->
                    val dist = OverpassNominatimClient.distanceKm(originLat, originLon, p.lat, p.lon)
                    val etaMin = ((dist / effectiveSpeedKmh) * 60.0).roundToInt().coerceAtLeast(1)
                    UpcomingPitStop(place = p.copy(distanceKm = dist), distanceKm = dist, etaMinutes = etaMin)
                }
                .sortedBy { it.distanceKm }
                .take(maxCount)
        }
    }
}
