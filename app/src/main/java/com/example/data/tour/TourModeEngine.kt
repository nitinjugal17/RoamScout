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
    val liveHeadingDeg: Float? = null,
    val lastScanLat: Double? = null,
    val lastScanLon: Double? = null,
    val lastUpdatedAt: Long = 0L,
    val recentBreadcrumbs: List<Pair<Double, Double>> = emptyList(),
    val isPreviewListening: Boolean = false,
    val statusText: String = "Live map ready — tap Start Live to record & auto-log tolls",
    val isScanningPitStops: Boolean = false,
    val approachingTollText: String? = null,
    val sessionTollsCount: Int = 0,
    val sessionTollTotalText: String = ""
)

class TourModeEngine(private val context: Context) {

    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var locationCallback: LocationCallback? = null
    private var previewCallback: LocationCallback? = null
    private var tickerJob: Job? = null
    private var previewTickerJob: Job? = null
    private var lastLat: Double? = null
    private var lastLon: Double? = null
    private var lastPeriodicRefreshMs: Long = 0L
    private var breakIntervalMin: Int = 90
    private var autoScanThresholdKm: Double = 0.5

    private val _state = MutableStateFlow(TourUiState())
    val state: StateFlow<TourUiState> = _state.asStateFlow()

    var onBreadcrumb: ((lat: Double, lon: Double, speedMps: Float) -> Unit)? = null
    var onAutoScanNeeded: ((lat: Double, lon: Double) -> Unit)? = null
    var onPeriodicRefreshNeeded: ((lat: Double, lon: Double) -> Unit)? = null
    var onBreakDueChanged: ((due: Boolean, minutesSinceBreak: Int) -> Unit)? = null
    var onLocationFix: ((lat: Double, lon: Double, accuracyMeters: Float?, timestampMs: Long) -> Unit)? = null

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

    private var hasRealGpsFix: Boolean = false

    /**
     * Keeps the preview origin synced to the active area center whenever no real GPS fix
     * has arrived yet, preventing stale fallback coordinates (e.g. default city) after
     * onboarding or switching areas.
     */
    fun syncFallbackCenter(lat: Double, lon: Double) {
        if (_state.value.isRecording || hasRealGpsFix) return
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return
        _state.update { s ->
            s.copy(currentLat = lat, currentLon = lon)
        }
    }

    /**
     * Begins lightweight live GPS updates + periodic nearby refreshes whenever the Tour Mode
     * map window is visible on screen — even before the user taps Start Live recording.
     */
    @SuppressLint("MissingPermission")
    fun startLivePreview(fallbackLat: Double, fallbackLon: Double) {
        if (_state.value.isRecording || _state.value.isPreviewListening) return
        val now = System.currentTimeMillis()
        _state.update { s ->
            s.copy(
                isPreviewListening = true,
                currentLat = if (hasRealGpsFix) (s.currentLat ?: fallbackLat) else fallbackLat,
                currentLon = if (hasRealGpsFix) (s.currentLon ?: fallbackLon) else fallbackLon,
                lastUpdatedAt = if (s.lastUpdatedAt == 0L) now else s.lastUpdatedAt,
                statusText = if (hasLocationPermission()) "Live map syncing nearby places…" else "Showing nearby map (grant GPS for live tracking)"
            )
        }
        if (hasLocationPermission()) {
            val req = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 8_000L)
                .setMinUpdateIntervalMillis(4_000L)
                .setMinUpdateDistanceMeters(10f)
                .build()
            val cb = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val loc = result.lastLocation ?: return
                    if (_state.value.isRecording) return
                    val lat = loc.latitude
                    val lon = loc.longitude
                    if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return
                    hasRealGpsFix = true
                    val heading = if (loc.hasBearing() && loc.bearing.isFinite()) loc.bearing else null
                    val speedKmh = if (loc.hasSpeed() && loc.speed.isFinite()) loc.speed.coerceAtLeast(0f) * 3.6f else 0f
                    val prevScanLat = _state.value.lastScanLat
                    val prevScanLon = _state.value.lastScanLon
                    val moved = if (prevScanLat != null && prevScanLon != null) {
                        OverpassNominatimClient.distanceKm(prevScanLat, prevScanLon, lat, lon)
                    } else Double.MAX_VALUE
                    _state.update {
                        it.copy(
                            currentLat = lat,
                            currentLon = lon,
                            currentSpeedKmh = speedKmh,
                            liveHeadingDeg = heading ?: it.liveHeadingDeg,
                            lastScanLat = if (moved >= 0.3) lat else it.lastScanLat,
                            lastScanLon = if (moved >= 0.3) lon else it.lastScanLon,
                            lastUpdatedAt = System.currentTimeMillis(),
                            statusText = "Live nearby radar · GPS locked"
                        )
                    }
                    if (moved >= 0.3) {
                        lastPeriodicRefreshMs = System.currentTimeMillis()
                        onPeriodicRefreshNeeded?.invoke(lat, lon)
                    }
                }
            }
            previewCallback = cb
            runCatching { fusedClient.requestLocationUpdates(req, cb, Looper.getMainLooper()) }
        }

        previewTickerJob?.cancel()
        previewTickerJob = scope.launch {
            while (_state.value.isPreviewListening && !_state.value.isRecording) {
                delay(45_000L)
                val lat = _state.value.currentLat ?: fallbackLat
                val lon = _state.value.currentLon ?: fallbackLon
                if (System.currentTimeMillis() - lastPeriodicRefreshMs >= 40_000L) {
                    lastPeriodicRefreshMs = System.currentTimeMillis()
                    onPeriodicRefreshNeeded?.invoke(lat, lon)
                }
            }
        }
    }

    fun stopLivePreview() {
        previewCallback?.let { cb -> runCatching { fusedClient.removeLocationUpdates(cb) } }
        previewCallback = null
        previewTickerJob?.cancel()
        previewTickerJob = null
        _state.update { it.copy(isPreviewListening = false) }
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
        stopLivePreview()
        stopInternal(resetSession = false)
        autoScanThresholdKm = autoScanKm.coerceIn(0.3, 5.0)
        breakIntervalMin = breakIntervalMinutes.coerceIn(20, 240)
        val now = System.currentTimeMillis()
        lastLat = initialLat
        lastLon = initialLon
        lastPeriodicRefreshMs = now
        val initialTrail = if (initialLat != null && initialLon != null) listOf(initialLat to initialLon) else emptyList()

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
            pointCount = initialTrail.size,
            momentCount = 0,
            currentLat = initialLat,
            currentLon = initialLon,
            lastScanLat = initialLat,
            lastScanLon = initialLon,
            lastUpdatedAt = now,
            recentBreadcrumbs = initialTrail,
            statusText = "Live tracking · map & nearby spots auto-refreshing"
        )

        if (hasLocationPermission()) {
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5_000L)
                .setMinUpdateIntervalMillis(3_000L)
                .setMinUpdateDistanceMeters(8f)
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
                it.copy(statusText = "Recording with map center (grant GPS for live trail)")
            }
        }

        tickerJob = scope.launch {
            while (_state.value.isRecording) {
                delay(15_000L)
                recomputeTimers()
                val s = _state.value
                val nowTick = System.currentTimeMillis()
                val lat = s.currentLat
                val lon = s.currentLon
                if (lat != null && lon != null && nowTick - lastPeriodicRefreshMs >= 45_000L) {
                    lastPeriodicRefreshMs = nowTick
                    onPeriodicRefreshNeeded?.invoke(lat, lon)
                }
            }
        }
    }

    fun handleLocationUpdate(location: Location) {
        if (!_state.value.isRecording) return
        val lat = location.latitude
        val lon = location.longitude
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return
        // Ignore very coarse cell-tower jumps once we already have an anchor point
        if (lastLat != null && location.hasAccuracy() && location.accuracy > 150f) return
        val speedMps = if (location.hasSpeed() && location.speed.isFinite()) location.speed.coerceAtLeast(0f) else 0f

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

        val heading = if (location.hasBearing() && location.bearing.isFinite()) location.bearing else null
        val shouldScan = movedFromScanKm >= autoScanThresholdKm
        val nowMs = System.currentTimeMillis()
        _state.update { s ->
            val updatedTrail = if (countedDelta > 0.0 || prevLat == null) {
                (s.recentBreadcrumbs + (lat to lon)).takeLast(180)
            } else s.recentBreadcrumbs
            s.copy(
                totalDistanceKm = s.totalDistanceKm + countedDelta,
                pointCount = s.pointCount + if (countedDelta > 0.0 || prevLat == null) 1 else 0,
                currentLat = lat,
                currentLon = lon,
                currentSpeedKmh = speedMps * 3.6f,
                liveHeadingDeg = heading ?: s.liveHeadingDeg,
                lastScanLat = if (shouldScan) lat else s.lastScanLat,
                lastScanLon = if (shouldScan) lon else s.lastScanLon,
                lastUpdatedAt = nowMs,
                recentBreadcrumbs = updatedTrail,
                statusText = if (shouldScan) {
                    "Moved ${String.format(Locale.US, "%.1f", movedFromScanKm)} km — updating map & nearby"
                } else {
                    s.statusText
                }
            )
        }

        val accuracy = if (location.hasAccuracy() && location.accuracy.isFinite()) location.accuracy else null
        onLocationFix?.invoke(lat, lon, accuracy, nowMs)

        if (shouldScan) {
            lastPeriodicRefreshMs = nowMs
            onAutoScanNeeded?.invoke(lat, lon)
        }
    }

    fun updateTollOverlay(approachingText: String?, crossedCount: Int, totalFormatted: String) {
        _state.update {
            it.copy(
                approachingTollText = approachingText,
                sessionTollsCount = crossedCount,
                sessionTollTotalText = totalFormatted
            )
        }
    }

    fun markManualScan(lat: Double, lon: Double) {
        _state.update { it.copy(lastScanLat = lat, lastScanLon = lon) }
    }

    fun setScanningPitStops(scanning: Boolean, message: String? = null) {
        _state.update {
            it.copy(
                isScanningPitStops = scanning,
                lastUpdatedAt = if (!scanning) System.currentTimeMillis() else it.lastUpdatedAt,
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
        stopLivePreview()
        stopInternal(resetSession = true)
    }

    companion object {
        /**
         * Returns a unified live-sorted feed of ALL nearby items (Sights, Food, Stays, and
         * enabled pit stops) with real distance and ETA for the Tour Mode live map & carousel.
         */
        fun computeLiveNearbyItems(
            places: List<PlaceEntity>,
            originLat: Double,
            originLon: Double,
            speedKmh: Float,
            enabledPitCategories: Set<String>,
            maxRadiusKm: Double = 8.0,
            maxCount: Int = 50
        ): List<UpcomingPitStop> {
            val effectiveSpeedKmh = when {
                speedKmh >= 12f -> speedKmh.toDouble().coerceAtMost(110.0)
                else -> 34.0
            }
            return places
                .filter { p ->
                    val cat = p.category.uppercase(Locale.US)
                    !PlaceTypeVisuals.isPitStop(cat) || cat in enabledPitCategories
                }
                .mapNotNull { p ->
                    val dist = OverpassNominatimClient.distanceKm(originLat, originLon, p.lat, p.lon)
                    if (!dist.isFinite()) return@mapNotNull null
                    val etaMin = ((dist / effectiveSpeedKmh) * 60.0).roundToInt().coerceAtLeast(1)
                    UpcomingPitStop(place = p.copy(distanceKm = dist), distanceKm = dist, etaMinutes = etaMin)
                }
                .filter { it.distanceKm <= maxRadiusKm.coerceAtLeast(1.0) }
                .sortedBy { it.distanceKm }
                .take(maxCount)
        }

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
                .mapNotNull { p ->
                    val dist = OverpassNominatimClient.distanceKm(originLat, originLon, p.lat, p.lon)
                    if (!dist.isFinite()) return@mapNotNull null
                    val etaMin = ((dist / effectiveSpeedKmh) * 60.0).roundToInt().coerceAtLeast(1)
                    UpcomingPitStop(place = p.copy(distanceKm = dist), distanceKm = dist, etaMinutes = etaMin)
                }
                .sortedBy { it.distanceKm }
                .take(maxCount)
        }
    }
}
