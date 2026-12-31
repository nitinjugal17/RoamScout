package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RoamScoutApp
import com.example.data.expense.BulkExpensePatch
import com.example.data.expense.ExpenseCatalog
import com.example.data.expense.ExpenseEmailDraft
import com.example.data.local.CachedAreaEntity
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.ItineraryItemEntity
import com.example.data.local.MenuItemEntity
import com.example.data.local.PackingItemEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.ReviewSnippetEntity
import com.example.data.local.ScoutLogEntity
import com.example.data.local.SummaryEntity
import com.example.data.local.TollCheckpointEntity
import com.example.data.local.TollCrossingEventEntity
import com.example.data.local.TourMomentEntity
import com.example.data.local.TourPointEntity
import com.example.data.local.TourSessionEntity
import com.example.data.local.TravelNoteEntity
import com.example.data.local.TripEntity
import com.example.data.local.TripMemberEntity
import com.example.data.local.WeatherForecastEntity
import com.example.data.toll.TollTrackingEngine
import com.example.data.tour.TourModeEngine
import com.example.data.tour.TourUiState
import com.example.data.tour.UpcomingPitStop
import com.example.ui.components.PlaceTypeVisuals
import com.example.data.packing.PackingCatalog
import com.example.data.packing.PackingTemplate
import com.example.data.packing.SmartSuggestion
import com.example.data.model.AppPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.DistanceUnit
import com.example.data.model.LlmBackend
import com.example.data.model.ModelStatus
import com.example.data.model.NetworkStatus
import com.example.data.model.NominatimSuggestion
import com.example.data.model.ScoutProgress
import com.example.data.model.StealthProfile
import com.example.data.model.TileCacheProgress
import com.example.data.remote.GoogleMapsIntentHelper
import com.example.data.remote.OsmTileCacheHelper
import com.example.data.remote.OverpassNominatimClient
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

enum class ExploreFilter(val label: String) {
    ALL("All"),
    TOURIST("Sights"),
    STAYS("Stays"),
    FOOD("Food"),
    PIT_STOPS("Pit Stops"),
    SAVED("Saved")
}

enum class ExploreSort(val label: String) {
    NEAREST("Nearest"),
    TOP_RATED("Top Rated"),
    MOST_REVIEWED("Most Reviewed"),
    SAVED_FIRST("Saved First")
}

data class PendingDeepLink(
    val tab: String? = null,
    val placeId: String? = null,
    val nonce: Long = System.nanoTime()
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as RoamScoutApp).repository
    private val tourEngine = TourModeEngine(application)
    private val tollTracker = TollTrackingEngine()
    private val tollEvalMutex = kotlinx.coroutines.sync.Mutex()
    private val sessionCrossedTollCount = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile
    private var sessionTollTotalHome: Double = 0.0

    val preferences: StateFlow<AppPreferences> = repo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val networkStatus: StateFlow<NetworkStatus> = repo.networkStatus
    val modelStatus: StateFlow<ModelStatus> = repo.llmEngine.status
    val scoutProgress: StateFlow<ScoutProgress> = repo.scoutProgress
    val tileCacheProgress: StateFlow<TileCacheProgress> = repo.tileCacheProgress
    val allPlaces: StateFlow<List<PlaceEntity>> = repo.allPlaces
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cachedAreas: StateFlow<List<CachedAreaEntity>> = repo.cachedAreas
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allSummaries: StateFlow<List<SummaryEntity>> = repo.allSummaries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recentLogs: StateFlow<List<ScoutLogEntity>> = repo.recentLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val totalPlacesCount: StateFlow<Int> = repo.totalPlacesCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val totalMenusCount: StateFlow<Int> = repo.totalMenusCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val totalReviewsCount: StateFlow<Int> = repo.totalReviewsCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val allTrips: StateFlow<List<TripEntity>> = repo.allTrips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scheduledPlaceIds: StateFlow<Set<String>> = repo.scheduledPlaceIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _selectedTripId = MutableStateFlow<Long?>(null)
    val activeTrip: StateFlow<TripEntity?> = combine(allTrips, _selectedTripId) { trips, selectedId ->
        trips.firstOrNull { it.id == selectedId } ?: trips.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _selectedDayIndex = MutableStateFlow(1)
    val selectedDayIndex: StateFlow<Int> = _selectedDayIndex.asStateFlow()

    val activeTripItems: StateFlow<List<ItineraryItemEntity>> = activeTrip
        .flatMapLatest { trip ->
            if (trip == null) kotlinx.coroutines.flow.flowOf(emptyList())
            else repo.observeItineraryForTrip(trip.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activePackingItems: StateFlow<List<PackingItemEntity>> = activeTrip
        .flatMapLatest { trip ->
            repo.observePackingItems(trip?.id ?: 0L)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeExpenses: StateFlow<List<ExpenseEntity>> = activeTrip
        .flatMapLatest { trip ->
            repo.observeExpenses(trip?.id ?: 0L)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeTripMembers: StateFlow<List<TripMemberEntity>> = activeTrip
        .flatMapLatest { trip ->
            repo.observeTripMembers(trip?.id ?: 0L)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeTollCheckpoints: StateFlow<List<TollCheckpointEntity>> = activeTrip
        .flatMapLatest { trip ->
            repo.observeTollCheckpoints(trip?.id ?: 0L)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeTollCrossings: StateFlow<List<TollCrossingEventEntity>> = activeTrip
        .flatMapLatest { trip ->
            repo.observeTollCrossings(trip?.id ?: 0L)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isScanningTolls = MutableStateFlow(false)
    val isScanningTolls: StateFlow<Boolean> = _isScanningTolls.asStateFlow()

    private val _lastAutoTollCrossing = MutableStateFlow<TollCrossingEventEntity?>(null)
    val lastAutoTollCrossing: StateFlow<TollCrossingEventEntity?> = _lastAutoTollCrossing.asStateFlow()

    val currencyRates: StateFlow<List<CurrencyRateEntity>> = repo.currencyRates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExpenseCatalog.defaultCurrencies)

    val activeTravelNotes: StateFlow<List<TravelNoteEntity>> = activeTrip
        .flatMapLatest { trip ->
            repo.observeTravelNotes(trip?.id ?: 0L)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val weatherForecast: StateFlow<List<WeatherForecastEntity>> = preferences
        .flatMapLatest { p ->
            repo.observeWeatherForecast(p.centerLat, p.centerLon)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isRefreshingWeather = MutableStateFlow(false)
    val isRefreshingWeather: StateFlow<Boolean> = _isRefreshingWeather.asStateFlow()

    val tourUiState: StateFlow<TourUiState> = tourEngine.state
    val tourSessions: StateFlow<List<TourSessionEntity>> = repo.observeTourSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _storyRenderProgress = MutableStateFlow(0f)
    val storyRenderProgress: StateFlow<Float> = _storyRenderProgress.asStateFlow()

    private val _storyRenderStatus = MutableStateFlow("")
    val storyRenderStatus: StateFlow<String> = _storyRenderStatus.asStateFlow()

    private val _isRenderingStoryMedia = MutableStateFlow(false)
    val isRenderingStoryMedia: StateFlow<Boolean> = _isRenderingStoryMedia.asStateFlow()

    val upcomingPitStops: StateFlow<List<UpcomingPitStop>> = combine(
        allPlaces,
        tourUiState,
        preferences
    ) { places, tour, prefs ->
        val originLat = tour.currentLat ?: prefs.centerLat
        val originLon = tour.currentLon ?: prefs.centerLon
        TourModeEngine.computeUpcomingPitStops(
            places = places,
            originLat = originLat,
            originLon = originLon,
            speedKmh = tour.currentSpeedKmh,
            enabledCategories = repo.enabledPitStopCategories(prefs),
            maxCount = 24
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val liveNearbyItems: StateFlow<List<UpcomingPitStop>> = combine(
        allPlaces,
        tourUiState,
        preferences
    ) { places, tour, prefs ->
        val originLat = tour.currentLat ?: prefs.centerLat
        val originLon = tour.currentLon ?: prefs.centerLon
        TourModeEngine.computeLiveNearbyItems(
            places = places,
            originLat = originLat,
            originLon = originLon,
            speedKmh = tour.currentSpeedKmh,
            enabledPitCategories = repo.enabledPitStopCategories(prefs),
            maxRadiusKm = maxOf(prefs.radiusKm * 1.5, 5.0),
            maxCount = 50
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val masterSuggestions: StateFlow<List<com.example.data.tour.MasterSuggestion>> = combine(
        combine(allPlaces, activeTollCheckpoints, tourUiState) { p, t, u -> Triple(p, t, u) },
        combine(preferences, weatherForecast, scheduledPlaceIds, currencyRates) { pr, w, sc, r ->
            listOf(pr, w, sc, r)
        }
    ) { (places, tolls, tour), misc ->
        @Suppress("UNCHECKED_CAST")
        val prefs = misc[0] as AppPreferences
        @Suppress("UNCHECKED_CAST")
        val weather = misc[1] as List<WeatherForecastEntity>
        @Suppress("UNCHECKED_CAST")
        val scheduled = misc[2] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val ratesList = misc[3] as List<CurrencyRateEntity>
        val originLat = tour.currentLat ?: prefs.centerLat
        val originLon = tour.currentLon ?: prefs.centerLon
        val hourNow = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        com.example.data.tour.MasterSuggestionsEngine.buildSuggestions(
            places = places,
            tolls = tolls,
            originLat = originLat,
            originLon = originLon,
            speedKmh = tour.currentSpeedKmh,
            hourOfDay = hourNow,
            prefs = prefs,
            weatherToday = weather.firstOrNull(),
            scheduledPlaceIds = scheduled,
            rates = ExpenseCatalog.rateMap(ratesList),
            maxRadiusKm = maxOf(prefs.radiusKm * 2.0, 6.0),
            maxSuggestions = 7
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val packingSuggestions: StateFlow<List<SmartSuggestion>> = combine(
        activeTrip,
        activeTripItems,
        activePackingItems,
        cachedAreas
    ) { trip, stops, packing, areas ->
        PackingCatalog.generateSmartSuggestions(
            trip = trip,
            itineraryItems = stops,
            existingItems = packing,
            hasOfflineMapCached = areas.isNotEmpty()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val areaSummary: StateFlow<SummaryEntity?> = preferences
        .flatMapLatest { p ->
            val key = OverpassNominatimClient.makeAreaKey(p.centerLat, p.centerLon, p.radiusKm)
            repo.observeSummary("area:$key")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _selectedFilter = MutableStateFlow(ExploreFilter.ALL)
    val selectedFilter: StateFlow<ExploreFilter> = _selectedFilter.asStateFlow()

    private val _selectedSort = MutableStateFlow(ExploreSort.NEAREST)
    val selectedSort: StateFlow<ExploreSort> = _selectedSort.asStateFlow()

    private val _pendingDeepLink = MutableStateFlow<PendingDeepLink?>(null)
    val pendingDeepLink: StateFlow<PendingDeepLink?> = _pendingDeepLink.asStateFlow()

    fun setSortOrder(sort: ExploreSort) {
        _selectedSort.value = sort
    }

    fun consumeDeepLink(intent: Intent?) {
        val tab = intent?.getStringExtra("open_tab")
        val placeId = intent?.getStringExtra("open_place_id")
        if (!tab.isNullOrBlank() || !placeId.isNullOrBlank()) {
            _pendingDeepLink.value = PendingDeepLink(tab = tab, placeId = placeId)
            intent.removeExtra("open_tab")
            intent.removeExtra("open_place_id")
        }
    }

    fun clearPendingDeepLink() {
        _pendingDeepLink.value = null
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _areaSuggestions = MutableStateFlow<List<NominatimSuggestion>>(emptyList())
    val areaSuggestions: StateFlow<List<NominatimSuggestion>> = _areaSuggestions.asStateFlow()

    private val _isSearchingArea = MutableStateFlow(false)
    val isSearchingArea: StateFlow<Boolean> = _isSearchingArea.asStateFlow()

    private val _tileCacheBytes = MutableStateFlow(0L)
    val tileCacheBytes: StateFlow<Long> = _tileCacheBytes.asStateFlow()

    private val _remoteProbeStatus = MutableStateFlow<String?>(null)
    val remoteProbeStatus: StateFlow<String?> = _remoteProbeStatus.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    val activeAreaPlaces: StateFlow<List<PlaceEntity>> = combine(allPlaces, preferences) { places, prefs ->
        val generousRadius = maxOf(prefs.radiusKm * 1.5, prefs.radiusKm + 2.0)
        places.mapNotNull { p ->
            val dist = OverpassNominatimClient.distanceKm(prefs.centerLat, prefs.centerLon, p.lat, p.lon)
            if (dist <= generousRadius) p.copy(distanceKm = dist) else null
        }.sortedBy { it.distanceKm }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredPlaces: StateFlow<List<PlaceEntity>> = combine(
        allPlaces,
        selectedFilter,
        selectedSort,
        searchQuery,
        preferences
    ) { places, filter, sort, query, prefs ->
        val specs = buildSet {
            addAll(prefs.activeFoodSpecs)
            if (prefs.customFoodKeyword.isNotBlank()) add(prefs.customFoodKeyword)
        }
        val generousRadius = maxOf(prefs.radiusKm * 1.5, prefs.radiusKm + 2.0)
        val scoped = places.mapNotNull { p ->
            val dist = OverpassNominatimClient.distanceKm(prefs.centerLat, prefs.centerLon, p.lat, p.lon)
            if (filter == ExploreFilter.SAVED || dist <= generousRadius) p.copy(distanceKm = dist) else null
        }
        val matching = scoped.filter { p ->
            val catOk = when (filter) {
                ExploreFilter.ALL -> true
                ExploreFilter.TOURIST -> p.category == "TOURIST"
                ExploreFilter.STAYS -> p.category == "STAY"
                ExploreFilter.FOOD -> p.category == "FOOD"
                ExploreFilter.PIT_STOPS -> PlaceTypeVisuals.isPitStop(p.category)
                ExploreFilter.SAVED -> p.isSaved
            }
            val q = query.trim().lowercase(Locale.ROOT)
            val queryOk = q.isEmpty() ||
                p.name.lowercase(Locale.ROOT).contains(q) ||
                p.cuisine.lowercase(Locale.ROOT).contains(q) ||
                p.subType.lowercase(Locale.ROOT).contains(q) ||
                p.dietaryTags.lowercase(Locale.ROOT).contains(q) ||
                p.address.lowercase(Locale.ROOT).contains(q) ||
                p.shortDescription.lowercase(Locale.ROOT).contains(q)
            val specOk = if (specs.isEmpty() || p.category == "TOURIST") true else {
                val hay = "${p.name} ${p.cuisine} ${p.dietaryTags} ${p.shortDescription}".lowercase(Locale.ROOT)
                specs.any { hay.contains(it.lowercase(Locale.ROOT)) }
            }
            catOk && queryOk && (filter == ExploreFilter.FOOD && specs.isNotEmpty()).let { strict ->
                if (strict) specOk else true
            }
        }
        when (sort) {
            ExploreSort.NEAREST -> matching.sortedWith(
                compareByDescending<PlaceEntity> { p ->
                    if (p.category != "FOOD") false
                    else {
                        val specMatch = specs.isNotEmpty() && specs.any { "${p.name} ${p.cuisine} ${p.dietaryTags}".contains(it, ignoreCase = true) }
                        val cuisineMatch = prefs.preferredCuisines.isNotEmpty() && prefs.preferredCuisines.any { "${p.name} ${p.cuisine} ${p.subType}".contains(it, ignoreCase = true) }
                        val priceMatch = when (prefs.pricePreference) {
                            "Budget" -> p.priceLevel in setOf("$", "Free")
                            "Moderate" -> p.priceLevel == "$$"
                            "Fine Dining" -> p.priceLevel in setOf("$$$", "$$$$")
                            else -> false
                        }
                        specMatch || cuisineMatch || priceMatch
                    }
                }.thenBy { it.distanceKm }
            )
            ExploreSort.TOP_RATED -> matching.sortedWith(
                compareByDescending<PlaceEntity> { it.ratingSignal }.thenBy { it.distanceKm }
            )
            ExploreSort.MOST_REVIEWED -> matching.sortedWith(
                compareByDescending<PlaceEntity> { it.reviewCount }.thenByDescending { it.ratingSignal }
            )
            ExploreSort.SAVED_FIRST -> matching.sortedWith(
                compareByDescending<PlaceEntity> { it.isSaved }.thenBy { it.distanceKm }
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshStorageStats()
        viewModelScope.launch {
            repo.recoverOrphanedRecordingSessions()
            val prefs = repo.preferencesFlow.first()
            if (prefs.llmModelPath.isNotBlank()) {
                repo.llmEngine.loadModelIfConfigured(prefs)
            }
            if (prefs.onboardingDone && prefs.autoDiscoverOnLaunch && !networkStatus.value.effectiveOffline) {
                val existing = repo.allPlaces.first()
                if (existing.isEmpty()) {
                    repo.discoverArea(deepScoutAfter = false)
                }
            }
        }
        viewModelScope.launch {
            repo.lastError.collect { err ->
                if (!err.isNullOrBlank()) {
                    _snackbarEvents.tryEmit(err)
                    repo.clearError()
                }
            }
        }
        // Update Tour Engine thresholds whenever only tour settings change
        viewModelScope.launch {
            preferences
                .map { Triple(it.tourAutoScanKm, it.tourBreakIntervalMin, it.tollTriggerRadiusMeters to it.tollCooldownMinutes) }
                .distinctUntilChanged()
                .collect { (scanKm, breakMin, tollCfg) ->
                    tourEngine.updateSettings(scanKm, breakMin)
                    tollTracker.updateConfig(tollCfg.first, tollCfg.second)
                }
        }
        // Automatically ensure 5-day weather is cached only when location or connectivity changes
        viewModelScope.launch {
            combine(
                preferences.map { it.centerLat to it.centerLon }.distinctUntilChanged(),
                networkStatus.map { it.effectiveOffline }.distinctUntilChanged()
            ) { (lat, lon), offline -> Triple(lat, lon, offline) }
                .collect { (lat, lon, offline) ->
                    tourEngine.syncFallbackCenter(lat, lon)
                    if (!offline) {
                        repo.refreshWeatherForecast(force = false)
                    }
                }
        }
        setupTourCallbacks()
    }

    private fun setupTourCallbacks() {
        tourEngine.onBreadcrumb = { lat, lon, speedMps ->
            val st = tourEngine.state.value
            val sid = st.activeSessionId
            if (sid != null) {
                viewModelScope.launch {
                    repo.recordTourBreadcrumb(
                        sessionId = sid,
                        lat = lat,
                        lon = lon,
                        speedMps = speedMps,
                        totalDistanceKm = st.totalDistanceKm,
                        durationMinutes = st.elapsedMinutes,
                        stopCount = st.momentCount
                    )
                }
            }
        }
        tourEngine.onAutoScanNeeded = { lat, lon ->
            viewModelScope.launch {
                val label = repo.reverseGeocodeLabel(lat, lon)
                repo.prefsRepo.setCenter(lat, lon, label)
                if (!networkStatus.value.effectiveOffline) {
                    tourEngine.setScanningPitStops(true, "Updating nearby around $label…")
                    repo.discoverArea(deepScoutAfter = false)
                    repo.discoverPitStopsAround(lat, lon)
                    tourEngine.setScanningPitStops(false, "Live around $label")
                }
            }
        }
        tourEngine.onPeriodicRefreshNeeded = { lat, lon ->
            viewModelScope.launch {
                if (networkStatus.value.effectiveOffline || tourEngine.state.value.isScanningPitStops) return@launch
                tourEngine.setScanningPitStops(true, "Refreshing nearby map pins…")
                val prefs = preferences.value
                repo.discoverPitStopsAround(lat, lon, maxOf(prefs.radiusKm, 5.0))
                if (tourEngine.state.value.isRecording && prefs.tollAutoAddEnabled) {
                    repo.discoverTollsAround(activeTrip.value?.id ?: 0L, lat, lon, maxOf(prefs.radiusKm * 3.0, 15.0))
                }
                tourEngine.setScanningPitStops(false, "Live · updated nearby")
            }
        }
        tourEngine.onBreakDueChanged = { due, mins ->
            if (due) {
                _snackbarEvents.tryEmit("Break recommended! You've been traveling for $mins min — check upcoming pit stops.")
            }
        }
        tourEngine.onLocationFix = { lat, lon, accuracy, timestampMs ->
            viewModelScope.launch {
                tollEvalMutex.lock()
                try {
                    val prefs = preferences.value
                    val tripId = activeTrip.value?.id ?: 0L
                    val checkpoints = repo.getCheckpointsForTracking(tripId)
                    if (checkpoints.isEmpty()) return@launch
                    tollTracker.seedLastCrossed(checkpoints)
                    val alerts = tollTracker.evaluateLocation(lat, lon, accuracy, timestampMs, checkpoints)
                    val rates = ExpenseCatalog.rateMap(currencyRates.value)
                    alerts.forEach { alert ->
                        val feeFmt = ExpenseCatalog.formatMoney(alert.estimatedFee, alert.currencyCode, rates)
                        if (alert.isCrossing) {
                            val sid = tourEngine.state.value.activeSessionId
                            val (crossId, _) = repo.recordTollCrossing(
                                tripId = tripId,
                                tourSessionId = sid,
                                checkpoint = alert.checkpoint,
                                lat = lat,
                                lon = lon,
                                dayIndex = _selectedDayIndex.value,
                                autoAddExpense = prefs.tollAutoAddEnabled,
                                wasAutoDetected = true,
                                timestampMs = timestampMs
                            )
                            val (count, totalHome) = if (sid != null) {
                                repo.getActiveSessionTollTotal(tripId, sid, prefs.homeCurrencyCode)
                            } else {
                                sessionTollTotalHome += ExpenseCatalog.convert(alert.estimatedFee, alert.currencyCode, prefs.homeCurrencyCode, rates)
                                sessionCrossedTollCount.incrementAndGet() to sessionTollTotalHome
                            }
                            sessionCrossedTollCount.set(count)
                            sessionTollTotalHome = totalHome
                            val totalFmt = ExpenseCatalog.formatMoney(totalHome, prefs.homeCurrencyCode, rates)
                            tourEngine.updateTollOverlay(null, count, totalFmt)
                            _lastAutoTollCrossing.value = repo.observeTollCrossings(tripId).first().firstOrNull { it.id == crossId }
                            val msg = if (prefs.tollAutoAddEnabled) {
                                "Toll crossed: ${alert.checkpoint.name} — auto-added $feeFmt"
                            } else {
                                "Toll crossed: ${alert.checkpoint.name} ($feeFmt logged)"
                            }
                            _snackbarEvents.tryEmit(msg)
                        } else if (alert.isApproaching && prefs.tollNotifyOnApproach) {
                            val distLabel = if (alert.distanceMeters >= 1000.0) {
                                String.format(Locale.US, "%.1f km", alert.distanceMeters / 1000.0)
                            } else "${alert.distanceMeters.toInt()} m"
                            val approachTxt = "Approaching ${alert.checkpoint.name} ($distLabel) · ~$feeFmt"
                            val totalFmt = ExpenseCatalog.formatMoney(sessionTollTotalHome, prefs.homeCurrencyCode, rates)
                            tourEngine.updateTollOverlay(approachTxt, sessionCrossedTollCount.get(), totalFmt)
                            _snackbarEvents.tryEmit(approachTxt)
                        }
                    }
                } finally {
                    tollEvalMutex.unlock()
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        tourEngine.shutdown()
    }

    fun refreshWeather(force: Boolean = true) {
        viewModelScope.launch {
            _isRefreshingWeather.value = true
            repo.refreshWeatherForecast(force = force)
                .onSuccess {
                    if (force && !networkStatus.value.effectiveOffline) {
                        _snackbarEvents.tryEmit("5-day weather forecast cached offline")
                    }
                }
                .onFailure {
                    if (force) _snackbarEvents.tryEmit(it.message ?: "Weather refresh unavailable")
                }
            _isRefreshingWeather.value = false
        }
    }

    fun observePlace(placeId: String): Flow<PlaceEntity?> = repo.observePlace(placeId)
    fun observeMenus(placeId: String): Flow<List<MenuItemEntity>> = repo.observeMenus(placeId)
    fun observeReviews(placeId: String): Flow<List<ReviewSnippetEntity>> = repo.observeReviews(placeId)
    fun observeLogsForPlace(placeName: String): Flow<List<ScoutLogEntity>> = repo.observeLogsForPlace(placeName)
    fun observePlaceSummary(placeId: String): Flow<SummaryEntity?> = repo.observeSummary("place:$placeId")

    fun setFilter(filter: ExploreFilter) { _selectedFilter.value = filter }
    fun setSearchQuery(q: String) { _searchQuery.value = q }

    fun completeOnboardingAndDiscover(
        useLocation: Boolean,
        foodSpecs: Set<String> = emptySet(),
        avoidTags: Set<String> = emptySet(),
        spicePreference: String = "Any"
    ) {
        viewModelScope.launch {
            if (foodSpecs.isNotEmpty()) repo.prefsRepo.setFoodSpecs(foodSpecs)
            if (avoidTags.isNotEmpty()) repo.prefsRepo.setAvoidTags(avoidTags)
            if (spicePreference.isNotBlank() && spicePreference != "Any") {
                repo.prefsRepo.setSpicePreference(spicePreference)
            }
            repo.prefsRepo.setMenuPrefsPrompted(true)
            repo.prefsRepo.setOnboardingDone(true)
            if (useLocation) {
                repo.fetchAndApplyRecentLocation()
                    .onSuccess { restartForegroundLivePreview() }
                    .onFailure { _snackbarEvents.tryEmit(it.message ?: "Using default area center") }
            }
            repo.discoverArea(deepScoutAfter = false)
        }
    }

    fun isDeviceLocationEnabled(): Boolean = repo.isDeviceLocationEnabled()

    fun useRecentLocationAndScan() {
        viewModelScope.launch {
            repo.fetchAndApplyRecentLocation()
                .onSuccess { label ->
                    restartForegroundLivePreview()
                    _snackbarEvents.tryEmit("Area set to $label")
                    repo.discoverArea(deepScoutAfter = false)
                }
                .onFailure {
                    _snackbarEvents.tryEmit(it.message ?: "Could not fetch recent location")
                }
        }
    }

    fun handleIncomingMapsIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_VIEW) return
        val safeCopy = Intent(intent)
        intent.action = null
        intent.data = null
        intent.removeExtra(Intent.EXTRA_TEXT)
        viewModelScope.launch {
            val shared = GoogleMapsIntentHelper.extractLocationFromIntent(safeCopy) ?: return@launch
            repo.handleSharedGoogleMapsLocation(shared)
                .onSuccess { label ->
                    _snackbarEvents.tryEmit("Loaded from Google Maps: $label")
                    repo.discoverArea(deepScoutAfter = false)
                }
                .onFailure {
                    _snackbarEvents.tryEmit(it.message ?: "Could not parse shared Google Maps location")
                }
        }
    }

    fun searchAreaSuggestions(query: String) {
        if (query.trim().length < 2) {
            _areaSuggestions.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearchingArea.value = true
            repo.searchAreas(query)
                .onSuccess { _areaSuggestions.value = it }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Area search unavailable offline") }
            _isSearchingArea.value = false
        }
    }

    fun clearAreaSuggestions() { _areaSuggestions.value = emptyList() }

    fun applyAreaCenter(lat: Double, lon: Double, label: String, autoScan: Boolean = true) {
        viewModelScope.launch {
            val isRawCoords = label.isBlank() || label.trim().matches(Regex("-?\\d+(\\.\\d+)?,\\s*-?\\d+(\\.\\d+)?"))
            val resolvedLabel = if (isRawCoords) repo.reverseGeocodeLabel(lat, lon) else label.trim()
            repo.prefsRepo.setCenter(lat, lon, resolvedLabel)
            tourEngine.syncFallbackCenter(lat, lon)
            _areaSuggestions.value = emptyList()
            _snackbarEvents.tryEmit("Area set to $resolvedLabel")
            if (autoScan) {
                repo.discoverArea(deepScoutAfter = false)
            } else {
                repo.regenerateAreaSummary()
            }
        }
    }

    fun setRadiusKm(km: Double) {
        viewModelScope.launch {
            repo.prefsRepo.setRadiusKm(km)
            repo.regenerateAreaSummary()
        }
    }

    fun refreshConnectivity() {
        repo.refreshConnectivity()
    }

    fun scanArea(deepScout: Boolean = false) {
        viewModelScope.launch {
            repo.refreshConnectivity()
            repo.discoverArea(deepScoutAfter = deepScout)
        }
    }

    fun runDeepScoutOnly() {
        viewModelScope.launch {
            repo.refreshConnectivity()
            repo.runDeepScout()
        }
    }

    fun scoutSinglePlace(placeId: String) {
        viewModelScope.launch {
            repo.refreshConnectivity()
            _snackbarEvents.tryEmit("Running Obscura sandbox check...")
            repo.scoutSinglePlace(placeId)
                .onSuccess { _snackbarEvents.tryEmit(it) }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Scan failed") }
        }
    }

    fun setPlaceWebsiteAndScout(placeId: String, rawUrl: String) {
        viewModelScope.launch {
            repo.refreshConnectivity()
            _snackbarEvents.tryEmit("Saving website & running Obscura...")
            repo.updatePlaceWebsiteAndScout(placeId, rawUrl)
                .onSuccess { _snackbarEvents.tryEmit(it) }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Could not save website") }
        }
    }

    fun obscuraExtractionJs(): String = repo.obscuraRunner.buildExtractionJs()

    fun ingestSandboxCapturedPage(placeId: String, url: String, rawJson: String) {
        viewModelScope.launch {
            repo.ingestSandboxCapturedPage(placeId, url, rawJson)
                .onSuccess { _snackbarEvents.tryEmit(it) }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Could not extract details from page") }
        }
    }

    fun regeneratePlaceSummary(placeId: String) {
        viewModelScope.launch {
            repo.regeneratePlaceSummary(placeId)
            _snackbarEvents.tryEmit("Summary refreshed")
        }
    }

    fun toggleFoodSpec(spec: String) {
        viewModelScope.launch {
            repo.prefsRepo.toggleFoodSpec(spec)
            repo.prefsRepo.setMenuPrefsPrompted(true)
            repo.regenerateAreaSummary()
        }
    }

    fun toggleAvoidTag(tag: String) {
        viewModelScope.launch {
            repo.prefsRepo.toggleAvoidTag(tag)
            repo.prefsRepo.setMenuPrefsPrompted(true)
        }
    }

    fun setSpicePreference(spice: String) {
        viewModelScope.launch {
            repo.prefsRepo.setSpicePreference(spice)
            repo.prefsRepo.setMenuPrefsPrompted(true)
        }
    }

    fun setPricePreference(price: String) {
        viewModelScope.launch {
            repo.prefsRepo.setPricePreference(price)
            repo.prefsRepo.setMenuPrefsPrompted(true)
        }
    }

    fun togglePreferredCuisine(cuisine: String) {
        viewModelScope.launch {
            repo.prefsRepo.togglePreferredCuisine(cuisine)
            repo.prefsRepo.setMenuPrefsPrompted(true)
        }
    }

    fun setMenuPrefsPrompted(prompted: Boolean) {
        viewModelScope.launch {
            repo.prefsRepo.setMenuPrefsPrompted(prompted)
        }
    }

    fun resetMenuPreferences() {
        viewModelScope.launch {
            repo.prefsRepo.resetMenuPreferences()
            _snackbarEvents.tryEmit("Menu preferences reset")
            repo.regenerateAreaSummary()
        }
    }

    fun setCustomFoodKeyword(keyword: String) {
        viewModelScope.launch {
            repo.prefsRepo.setCustomFoodKeyword(keyword)
            repo.prefsRepo.setMenuPrefsPrompted(true)
            repo.regenerateAreaSummary()
        }
    }

    fun toggleSaved(placeId: String, currentSaved: Boolean) {
        viewModelScope.launch {
            repo.toggleSaved(placeId, !currentSaved)
            _snackbarEvents.tryEmit(if (!currentSaved) "Saved for offline planning" else "Removed from saved")
        }
    }

    fun cacheCurrentAreaOffline() {
        viewModelScope.launch {
            repo.cacheCurrentAreaOffline()
                .onSuccess { _snackbarEvents.tryEmit("Downloading tiles for ${it.label}...") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Offline caching failed") }
            refreshStorageStats()
        }
    }

    fun deleteCachedArea(areaKey: String) {
        viewModelScope.launch {
            repo.deleteCachedArea(areaKey)
            refreshStorageStats()
        }
    }

    fun clearAllCache() {
        viewModelScope.launch {
            repo.clearAllCache()
            refreshStorageStats()
            _snackbarEvents.tryEmit("Cleared cached map tiles & places")
        }
    }

    fun clearLogs() {
        viewModelScope.launch { repo.clearLogs() }
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            _tileCacheBytes.value = OsmTileCacheHelper.currentTileCacheBytes()
            repo.llmEngine.refreshDeviceMetrics()
        }
    }

    suspend fun exportItineraryJson(): String = repo.exportItineraryJson()

    // --- Multi-Day Offline Itinerary Planner ---
    fun observeItineraryForPlace(placeId: String): Flow<List<ItineraryItemEntity>> =
        repo.observeItineraryForPlace(placeId)

    fun selectTrip(tripId: Long) {
        _selectedTripId.value = tripId
        _selectedDayIndex.value = 1
    }

    fun selectDayIndex(dayIndex: Int) {
        _selectedDayIndex.value = dayIndex.coerceAtLeast(1)
    }

    fun ensureDefaultTripAndSelect() {
        viewModelScope.launch {
            val id = repo.ensureDefaultTrip()
            if (_selectedTripId.value == null) _selectedTripId.value = id
        }
    }

    fun createTrip(title: String, areaLabel: String, startDateEpochDay: Long, dayCount: Int, notes: String = "") {
        viewModelScope.launch {
            val id = repo.createTrip(title, areaLabel, startDateEpochDay, dayCount, notes)
            _selectedTripId.value = id
            _selectedDayIndex.value = 1
            _snackbarEvents.tryEmit("Created \"$title\" ($dayCount days)")
        }
    }

    fun updateTrip(tripId: Long, title: String, areaLabel: String, startDateEpochDay: Long, dayCount: Int, notes: String = "") {
        viewModelScope.launch {
            repo.updateTrip(tripId, title, areaLabel, startDateEpochDay, dayCount, notes)
            if (_selectedDayIndex.value > dayCount) _selectedDayIndex.value = dayCount.coerceAtLeast(1)
            _snackbarEvents.tryEmit("Updated trip details")
        }
    }

    fun addDayToActiveTrip() {
        val trip = activeTrip.value ?: return
        viewModelScope.launch {
            val count = repo.addDayToTrip(trip.id)
            _selectedDayIndex.value = count
            _snackbarEvents.tryEmit("Added Day $count")
        }
    }

    fun deleteTrip(tripId: Long) {
        viewModelScope.launch {
            repo.deleteTrip(tripId)
            if (_selectedTripId.value == tripId) _selectedTripId.value = null
            _selectedDayIndex.value = 1
            _snackbarEvents.tryEmit("Deleted trip")
        }
    }

    fun scheduleStop(
        existingId: Long = 0L,
        tripId: Long?,
        dayIndex: Int,
        placeId: String?,
        title: String,
        category: String,
        subType: String,
        startMinuteOfDay: Int,
        endMinuteOfDay: Int,
        notes: String,
        reminderEnabled: Boolean,
        reminderMinutesBefore: Int
    ) {
        viewModelScope.launch {
            val targetTripId = tripId ?: repo.ensureDefaultTrip()
            val (_, alarmScheduled) = repo.scheduleItineraryItem(
                existingId = existingId,
                tripId = targetTripId,
                dayIndex = dayIndex,
                placeId = placeId,
                title = title,
                category = category,
                subType = subType,
                startMinuteOfDay = startMinuteOfDay,
                endMinuteOfDay = endMinuteOfDay,
                notes = notes,
                reminderEnabled = reminderEnabled,
                reminderMinutesBefore = reminderMinutesBefore
            )
            _selectedTripId.value = targetTripId
            _selectedDayIndex.value = dayIndex
            val msg = when {
                reminderEnabled && alarmScheduled -> "Scheduled with reminder"
                reminderEnabled -> "Saved (past time — reminder skipped)"
                else -> if (existingId == 0L) "Added to Day $dayIndex" else "Updated stop"
            }
            _snackbarEvents.tryEmit(msg)
        }
    }

    fun toggleItineraryCompleted(itemId: Long, currentCompleted: Boolean) {
        viewModelScope.launch { repo.toggleItineraryCompleted(itemId, !currentCompleted) }
    }

    fun moveItineraryItemToDay(itemId: Long, newDay: Int) {
        viewModelScope.launch {
            repo.moveItineraryItemToDay(itemId, newDay)
            _snackbarEvents.tryEmit("Moved to Day $newDay")
        }
    }

    fun shiftItineraryTime(itemId: Long, deltaMinutes: Int) {
        viewModelScope.launch { repo.shiftItineraryTime(itemId, deltaMinutes) }
    }

    fun deleteItineraryItem(itemId: Long) {
        viewModelScope.launch {
            repo.deleteItineraryItem(itemId)
            _snackbarEvents.tryEmit("Removed stop from itinerary")
        }
    }

    // --- Smart Packing List ---
    fun addPackingItem(
        category: String,
        name: String,
        quantity: Int = 1,
        isEssential: Boolean = false,
        notes: String = "",
        existingId: Long = 0L
    ) {
        if (name.isBlank()) return
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            repo.addPackingItem(tripId, category, name, quantity, isEssential, notes, existingId)
            _snackbarEvents.tryEmit(if (existingId == 0L) "Added \"$name\"" else "Updated \"$name\"")
        }
    }

    fun togglePackingItem(id: Long, currentPacked: Boolean) {
        viewModelScope.launch { repo.togglePackingItem(id, !currentPacked) }
    }

    fun updatePackingQuantity(id: Long, quantity: Int) {
        viewModelScope.launch { repo.updatePackingQuantity(id, quantity) }
    }

    fun togglePackingEssential(id: Long, currentEssential: Boolean) {
        viewModelScope.launch { repo.togglePackingEssential(id, !currentEssential) }
    }

    fun deletePackingItem(id: Long) {
        viewModelScope.launch {
            repo.deletePackingItem(id)
            _snackbarEvents.tryEmit("Removed item")
        }
    }

    fun resetPackingList() {
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            repo.resetPackingList(tripId)
            _snackbarEvents.tryEmit("All items marked unpacked")
        }
    }

    fun clearPackingCategory(category: String) {
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            repo.clearPackingCategory(tripId, category)
            _snackbarEvents.tryEmit("Cleared $category")
        }
    }

    fun applyPackingTemplate(template: PackingTemplate, replaceExisting: Boolean) {
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            val count = repo.applyPackingTemplate(tripId, template, replaceExisting)
            _snackbarEvents.tryEmit("Added $count item(s) from ${template.title}")
        }
    }

    fun addSmartSuggestion(suggestion: SmartSuggestion) {
        addPackingItem(
            category = suggestion.category,
            name = suggestion.name,
            quantity = suggestion.quantity,
            isEssential = suggestion.isEssential,
            notes = suggestion.reason
        )
    }

    suspend fun exportPackingText(): String {
        return repo.formatPackingChecklistText(activeTrip.value?.id ?: 0L)
    }

    // --- Offline Trip Expense Tracker, Members, Bulk Edit, Email & Automated Tolls ---
    fun addOrUpdateExpense(
        title: String,
        category: String,
        amount: Double,
        currencyCode: String,
        dayIndex: Int,
        notes: String,
        existingId: Long = 0L,
        paidByMemberId: Long? = null,
        splitMode: String = "EQUAL",
        splitMemberIds: String = "",
        splitSharesJson: String = "",
        tags: String = ""
    ) {
        if (title.isBlank()) {
            _snackbarEvents.tryEmit("Enter a description for the expense")
            return
        }
        if (!amount.isFinite() || amount <= 0.0) {
            _snackbarEvents.tryEmit("Enter a valid positive amount")
            return
        }
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            repo.upsertExpense(
                tripId = tripId,
                title = title,
                category = category,
                amount = amount,
                currencyCode = currencyCode,
                dayIndex = dayIndex,
                notes = notes,
                existingId = existingId,
                paidByMemberId = paidByMemberId,
                splitMode = splitMode,
                splitMemberIds = splitMemberIds,
                splitSharesJson = splitSharesJson,
                tags = tags
            )
            val prefs = preferences.value
            val limit = prefs.dailySpendingLimit
            if (limit > 0.0) {
                val rates = ExpenseCatalog.rateMap(currencyRates.value)
                val home = prefs.homeCurrencyCode
                val dayItems = repo.observeExpenses(tripId).first().filter { it.dayIndex == dayIndex }
                val dayTotal = dayItems.sumOf {
                    ExpenseCatalog.convert(it.amount, it.currencyCode, home, rates)
                }
                when {
                    dayTotal > limit -> {
                        val over = ExpenseCatalog.formatMoney(dayTotal - limit, home, rates)
                        val totalFmt = ExpenseCatalog.formatMoney(dayTotal, home, rates)
                        val limitFmt = ExpenseCatalog.formatMoney(limit, home, rates)
                        _snackbarEvents.tryEmit("Day $dayIndex over budget by $over ($totalFmt / $limitFmt)")
                    }
                    dayTotal >= limit * 0.8 -> {
                        val pct = ((dayTotal / limit) * 100.0).toInt().coerceIn(0, 100)
                        val left = ExpenseCatalog.formatMoney((limit - dayTotal).coerceAtLeast(0.0), home, rates)
                        _snackbarEvents.tryEmit("Day $dayIndex at $pct% of daily budget ($left left)")
                    }
                    else -> {
                        _snackbarEvents.tryEmit(if (existingId == 0L) "Added expense" else "Updated expense")
                    }
                }
            } else {
                _snackbarEvents.tryEmit(if (existingId == 0L) "Added expense" else "Updated expense")
            }
        }
    }

    fun deleteExpense(id: Long) {
        viewModelScope.launch {
            repo.deleteExpense(id)
            _snackbarEvents.tryEmit("Removed expense")
        }
    }

    fun bulkUpdateExpenses(ids: List<Long>, patch: BulkExpensePatch) {
        if (ids.isEmpty()) return
        val maxDays = (activeTrip.value?.dayCount ?: 30).coerceAtLeast(1)
        viewModelScope.launch {
            val count = repo.bulkUpdateExpenses(ids, patch, maxDays)
            _snackbarEvents.tryEmit("Updated $count expense(s)")
        }
    }

    fun bulkDeleteExpenses(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val count = repo.bulkDeleteExpenses(ids)
            _snackbarEvents.tryEmit("Deleted $count expense(s)")
        }
    }

    fun saveTripMember(
        name: String,
        email: String,
        role: String,
        colorHex: String,
        defaultShareWeight: Double,
        isSelf: Boolean,
        notes: String = "",
        existingId: Long = 0L
    ) {
        if (name.isBlank()) {
            _snackbarEvents.tryEmit("Member name is required")
            return
        }
        val cleanEmail = email.trim()
        if (cleanEmail.isNotBlank() && !com.example.data.expense.ExpenseEmailComposer.isValidEmail(cleanEmail)) {
            _snackbarEvents.tryEmit("Enter a valid email address or leave blank")
            return
        }
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            repo.upsertTripMember(tripId, name, cleanEmail, role, colorHex, defaultShareWeight, isSelf, notes, existingId)
            _snackbarEvents.tryEmit(if (existingId == 0L) "Added ${name.trim()}" else "Updated ${name.trim()}")
        }
    }

    fun deleteTripMember(memberId: Long) {
        viewModelScope.launch {
            repo.deleteTripMember(memberId)
            _snackbarEvents.tryEmit("Removed member & updated expense references")
        }
    }

    suspend fun buildExpenseEmailDraft(
        customIntro: String = "",
        focusMemberId: Long? = null,
        subsetIds: List<Long>? = null,
        customRecipients: List<String> = emptyList()
    ): ExpenseEmailDraft {
        return repo.buildExpenseEmailDraft(
            tripId = activeTrip.value?.id ?: 0L,
            homeCurrency = preferences.value.homeCurrencyCode,
            customIntro = customIntro,
            focusMemberId = focusMemberId,
            subsetIds = subsetIds,
            customRecipients = customRecipients
        )
    }

    fun dismissAutoTollBanner() {
        _lastAutoTollCrossing.value = null
    }

    fun scanTollsNow() {
        if (_isScanningTolls.value) return
        viewModelScope.launch {
            _isScanningTolls.value = true
            try {
                val prefs = repo.preferencesFlow.first()
                val lat = tourUiState.value.currentLat ?: prefs.centerLat
                val lon = tourUiState.value.currentLon ?: prefs.centerLon
                val tripId = activeTrip.value?.id ?: 0L
                repo.discoverTollsAround(tripId, lat, lon, maxOf(prefs.radiusKm * 3.0, 15.0))
                    .onSuccess { count ->
                        _snackbarEvents.tryEmit(if (count > 0) "Found $count toll/crossing checkpoint(s)" else "No tolled crossings found in this area")
                    }
                    .onFailure { err ->
                        _snackbarEvents.tryEmit(err.message ?: "Toll scan failed")
                    }
            } finally {
                _isScanningTolls.value = false
            }
        }
    }

    fun saveTollCheckpoint(
        name: String,
        tollType: String,
        lat: Double,
        lon: Double,
        feeAmount: Double,
        currencyCode: String,
        vehicleClass: String,
        triggerRadiusMeters: Float,
        isAutoTrackEnabled: Boolean,
        notes: String = "",
        existingId: Long = 0L
    ) {
        if (name.isBlank() || !feeAmount.isFinite() || feeAmount < 0.0) {
            _snackbarEvents.tryEmit("Enter a valid toll name and fee")
            return
        }
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            repo.upsertTollCheckpoint(
                tripId = tripId,
                name = name,
                tollType = tollType,
                lat = lat,
                lon = lon,
                feeAmount = feeAmount,
                currencyCode = currencyCode,
                vehicleClass = vehicleClass,
                triggerRadiusMeters = triggerRadiusMeters,
                isAutoTrackEnabled = isAutoTrackEnabled,
                isEstimated = false,
                notes = notes,
                existingId = existingId
            )
            _snackbarEvents.tryEmit(if (existingId == 0L) "Added toll checkpoint" else "Updated toll checkpoint")
        }
    }

    fun toggleTollAutoTrack(checkpointId: Long, currentlyEnabled: Boolean) {
        viewModelScope.launch {
            repo.setTollCheckpointAutoTrack(checkpointId, !currentlyEnabled)
        }
    }

    fun deleteTollCheckpoint(checkpointId: Long) {
        viewModelScope.launch {
            repo.deleteTollCheckpoint(checkpointId)
            _snackbarEvents.tryEmit("Removed toll checkpoint")
        }
    }

    fun logOrSimulateTollCrossing(checkpoint: TollCheckpointEntity, wasAutoDetected: Boolean = false) {
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            val prefs = repo.preferencesFlow.first()
            val sid = tourUiState.value.activeSessionId
            val (crossId, _) = repo.recordTollCrossing(
                tripId = tripId,
                tourSessionId = sid,
                checkpoint = checkpoint,
                lat = checkpoint.lat,
                lon = checkpoint.lon,
                dayIndex = _selectedDayIndex.value,
                autoAddExpense = true,
                wasAutoDetected = wasAutoDetected
            )
            val rates = ExpenseCatalog.rateMap(currencyRates.value)
            val homeAmt = ExpenseCatalog.convert(checkpoint.feeAmount, checkpoint.currencyCode, prefs.homeCurrencyCode, rates)
            sessionTollTotalHome += homeAmt
            val count = sessionCrossedTollCount.incrementAndGet()
            tourEngine.updateTollOverlay(
                null,
                count,
                ExpenseCatalog.formatMoney(sessionTollTotalHome, prefs.homeCurrencyCode, rates)
            )
            _lastAutoTollCrossing.value = repo.observeTollCrossings(tripId).first().firstOrNull { it.id == crossId }
            val feeFmt = ExpenseCatalog.formatMoney(checkpoint.feeAmount, checkpoint.currencyCode, rates)
            _snackbarEvents.tryEmit("Logged toll: ${checkpoint.name} ($feeFmt added to Tolls & Fees)")
        }
    }

    fun undoTollCrossing(crossingId: Long) {
        viewModelScope.launch {
            tollEvalMutex.lock()
            try {
                val undone = repo.undoTollCrossing(crossingId)
                if (_lastAutoTollCrossing.value?.id == crossingId) _lastAutoTollCrossing.value = null
                if (undone != null) {
                    val (cpId, sid, prevCrossedAtMs) = undone
                    tollTracker.clearCrossing(cpId, prevCrossedAtMs)
                    val prefs = repo.preferencesFlow.first()
                    val tripId = activeTrip.value?.id ?: 0L
                    val rates = ExpenseCatalog.rateMap(currencyRates.value)
                    if (sid != null && sid == tourUiState.value.activeSessionId) {
                        val (count, totalHome) = repo.getActiveSessionTollTotal(tripId, sid, prefs.homeCurrencyCode)
                        sessionCrossedTollCount.set(count)
                        sessionTollTotalHome = totalHome
                        tourEngine.updateTollOverlay(
                            null,
                            count,
                            if (count > 0) ExpenseCatalog.formatMoney(totalHome, prefs.homeCurrencyCode, rates) else ""
                        )
                    }
                }
                _snackbarEvents.tryEmit("Undid toll crossing & removed auto-added expense")
            } finally {
                tollEvalMutex.unlock()
            }
        }
    }

    fun updateTollCrossingFee(crossingId: Long, newFee: Double, currencyCode: String) {
        if (!newFee.isFinite() || newFee < 0.0) return
        viewModelScope.launch {
            repo.updateTollCrossingFee(crossingId, newFee, currencyCode)
            _snackbarEvents.tryEmit("Updated toll fee & synced expense")
        }
    }

    fun setDailySpendingLimit(limit: Double) {
        viewModelScope.launch {
            val clean = limit.coerceAtLeast(0.0)
            repo.prefsRepo.setDailySpendingLimit(clean)
            if (clean > 0.0) {
                val rates = ExpenseCatalog.rateMap(currencyRates.value)
                val home = preferences.value.homeCurrencyCode
                _snackbarEvents.tryEmit("Daily limit set to ${ExpenseCatalog.formatMoney(clean, home, rates)}")
            } else {
                _snackbarEvents.tryEmit("Daily spending limit cleared")
            }
        }
    }

    fun setHomeCurrency(code: String) {
        viewModelScope.launch {
            repo.prefsRepo.setHomeCurrencyCode(code)
            _snackbarEvents.tryEmit("Home currency set to ${code.uppercase(Locale.US)}")
        }
    }

    fun saveCurrencyRate(code: String, name: String, symbol: String, unitsPerUsd: Double) {
        val cleanCode = code.trim().uppercase(Locale.US)
        if (cleanCode.length !in 2..5) {
            _snackbarEvents.tryEmit("Currency code must be 2–5 letters")
            return
        }
        if (!unitsPerUsd.isFinite() || unitsPerUsd <= 0.0) {
            _snackbarEvents.tryEmit("Exchange rate must be greater than 0")
            return
        }
        viewModelScope.launch {
            repo.saveCurrencyRate(cleanCode, name, symbol, unitsPerUsd)
            _snackbarEvents.tryEmit("Saved offline rate for $cleanCode")
        }
    }

    fun deleteCurrencyRate(code: String) {
        viewModelScope.launch {
            repo.deleteCurrencyRate(code)
            _snackbarEvents.tryEmit("Removed $code")
        }
    }

    fun resetDefaultCurrencyRates() {
        viewModelScope.launch {
            repo.resetDefaultCurrencyRates()
            _snackbarEvents.tryEmit("Restored default reference rates")
        }
    }

    suspend fun exportExpensesText(): String {
        val home = preferences.value.homeCurrencyCode
        return repo.formatExpensesSummaryText(activeTrip.value?.id ?: 0L, home)
    }

    // --- Offline Quick Notes & Travel Tips ---
    fun saveTravelNote(
        category: String,
        title: String,
        content: String,
        referenceCode: String,
        isPinned: Boolean,
        existingId: Long = 0L
    ) {
        if (title.isBlank() && content.isBlank() && referenceCode.isBlank()) return
        val tripId = activeTrip.value?.id ?: 0L
        viewModelScope.launch {
            repo.upsertTravelNote(
                tripId = tripId,
                category = category,
                title = title.ifBlank { category },
                content = content,
                referenceCode = referenceCode,
                isPinned = isPinned,
                existingId = existingId
            )
            _snackbarEvents.tryEmit(if (existingId == 0L) "Saved offline note" else "Updated note")
        }
    }

    fun toggleTravelNotePinned(id: Long, currentlyPinned: Boolean) {
        viewModelScope.launch {
            repo.toggleTravelNotePinned(id, !currentlyPinned)
        }
    }

    fun deleteTravelNote(id: Long) {
        viewModelScope.launch {
            repo.deleteTravelNote(id)
            _snackbarEvents.tryEmit("Removed note")
        }
    }

    suspend fun exportTravelNotesText(): String {
        return repo.formatTravelNotesText(activeTrip.value?.id ?: 0L)
    }

    // --- Settings Updates ---
    fun setOfflineMode(offline: Boolean) = viewModelScope.launch {
        repo.prefsRepo.setOfflineMode(offline)
        _snackbarEvents.tryEmit(if (offline) "Offline mode enabled" else "Online discovery enabled")
    }
    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch { repo.prefsRepo.setThemeMode(mode) }
    fun setDistanceUnit(unit: DistanceUnit) = viewModelScope.launch { repo.prefsRepo.setDistanceUnit(unit) }
    fun setApproximateOnly(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setApproximateOnly(enabled) }
    fun setAutoDiscover(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setAutoDiscover(enabled) }
    fun setAutoSummarize(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setAutoSummarize(enabled) }
    fun setBaseLanguageCode(code: String) = viewModelScope.launch {
        repo.prefsRepo.setBaseLanguageCode(code)
        val name = com.example.data.model.AppLanguageCatalog.displayNameFor(code)
        _snackbarEvents.tryEmit("Base language set to $name")
    }
    fun setAutoTranslateObscura(enabled: Boolean) = viewModelScope.launch {
        repo.prefsRepo.setAutoTranslateObscura(enabled)
        _snackbarEvents.tryEmit(if (enabled) "Auto-translation enabled for Obscura results" else "Auto-translation paused")
    }

    fun setStealthProfile(profile: StealthProfile) = viewModelScope.launch { repo.prefsRepo.setStealthProfile(profile) }
    fun setBlockImagesTrackers(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setBlockImagesAndTrackers(enabled) }
    fun setIsolateCookies(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setIsolateCookies(enabled) }
    fun setPerSiteTimeout(sec: Int) = viewModelScope.launch { repo.prefsRepo.setPerSiteTimeout(sec) }
    fun setMaxRetries(retries: Int) = viewModelScope.launch { repo.prefsRepo.setMaxRetries(retries) }
    fun setMaxConcurrentJobs(jobs: Int) = viewModelScope.launch { repo.prefsRepo.setMaxConcurrentJobs(jobs) }
    fun setRemoteObscuraEnabled(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setRemoteObscuraEnabled(enabled) }
    fun setRemoteObscuraEndpoint(endpoint: String) = viewModelScope.launch {
        val trimmed = endpoint.trim()
        if (trimmed.isNotBlank()) {
            val err = com.example.data.remote.ObscuraRunner.validateRemoteEndpoint(trimmed)
            if (err != null) {
                _snackbarEvents.tryEmit(err)
                return@launch
            }
        }
        repo.prefsRepo.setRemoteObscuraEndpoint(trimmed)
    }

    fun probeRemoteObscura(endpoint: String) {
        viewModelScope.launch {
            _remoteProbeStatus.value = "Checking..."
            repo.obscuraRunner.checkRemoteEndpoint(endpoint)
                .onSuccess { _remoteProbeStatus.value = it }
                .onFailure { _remoteProbeStatus.value = "Unreachable: ${it.message}" }
        }
    }

    fun resetCircuitBreakers() {
        repo.obscuraRunner.resetCircuitBreakers()
        _snackbarEvents.tryEmit("Host circuit breakers reset")
    }

    fun setLlmBackend(backend: LlmBackend) = viewModelScope.launch {
        repo.prefsRepo.setLlmBackend(backend)
        val p = repo.preferencesFlow.first()
        if (p.llmModelPath.isNotBlank()) repo.llmEngine.loadModelIfConfigured(p)
    }
    fun setLlmMaxTokens(tokens: Int) = viewModelScope.launch { repo.prefsRepo.setLlmMaxTokens(tokens) }
    fun setLlmTemperature(temp: Float) = viewModelScope.launch { repo.prefsRepo.setLlmTemperature(temp) }
    fun setTileCacheQuotaMb(mb: Int) = viewModelScope.launch {
        repo.prefsRepo.setTileCacheQuotaMb(mb)
        OsmTileCacheHelper.initialize(getApplication(), mb)
    }

    fun importLlmModel(uri: Uri) {
        viewModelScope.launch {
            repo.importModelUri(uri)
                .onSuccess { _snackbarEvents.tryEmit("Imported & loaded $it") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Model import failed") }
        }
    }

    fun downloadLlmModel(url: String) {
        viewModelScope.launch {
            repo.downloadModelUrl(url)
                .onSuccess { _snackbarEvents.tryEmit("Downloaded $it") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Model download failed") }
        }
    }

    fun reloadLlmModel() {
        viewModelScope.launch {
            val p = repo.preferencesFlow.first()
            repo.llmEngine.loadModelIfConfigured(p)
                .onSuccess { _snackbarEvents.tryEmit("Local LLM ready") }
                .onFailure { _snackbarEvents.tryEmit("Using extractive fallback: ${it.message}") }
        }
    }

    fun cancelLlmDownload() {
        repo.llmEngine.cancelDownload()
        _snackbarEvents.tryEmit("Cancelling model transfer...")
    }

    fun removeLlmModel() {
        viewModelScope.launch {
            repo.removeActiveModel()
            _snackbarEvents.tryEmit("Removed local model; extractive summarizer active")
        }
    }

    // --- Tour Mode & Story Studio ---
    @Volatile
    private var isStartingTour = false
    @Volatile
    private var isForegroundLive = false
    @Volatile
    private var isTourScreenOpen = false

    fun observeTourSession(sessionId: Long): Flow<TourSessionEntity?> = repo.observeTourSession(sessionId)
    fun observeTourPoints(sessionId: Long): Flow<List<TourPointEntity>> = repo.observeTourPoints(sessionId)
    fun observeTourMoments(sessionId: Long): Flow<List<TourMomentEntity>> = repo.observeTourMoments(sessionId)

    fun enterForegroundLiveMap() {
        isForegroundLive = true
        viewModelScope.launch {
            val prefs = repo.preferencesFlow.first()
            tourEngine.startLivePreview(prefs.centerLat, prefs.centerLon)
        }
    }

    fun exitForegroundLiveMap() {
        isForegroundLive = false
        if (!isTourScreenOpen && !tourUiState.value.isRecording) {
            tourEngine.stopLivePreview()
        }
    }

    fun restartForegroundLivePreview() {
        if (!isForegroundLive && !isTourScreenOpen) return
        tourEngine.stopLivePreview()
        viewModelScope.launch {
            val prefs = repo.preferencesFlow.first()
            tourEngine.startLivePreview(prefs.centerLat, prefs.centerLon)
        }
    }

    fun enterTourModeScreen() {
        isTourScreenOpen = true
        viewModelScope.launch {
            val prefs = repo.preferencesFlow.first()
            tourEngine.startLivePreview(prefs.centerLat, prefs.centerLon)
            if (!networkStatus.value.effectiveOffline) {
                val lat = tourUiState.value.currentLat ?: prefs.centerLat
                val lon = tourUiState.value.currentLon ?: prefs.centerLon
                if (liveNearbyItems.value.isEmpty() || upcomingPitStops.value.isEmpty()) {
                    scanPitStopsNow()
                } else {
                    repo.discoverPitStopsAround(lat, lon, maxOf(prefs.radiusKm, 5.0))
                }
            }
        }
    }

    fun exitTourModeScreen() {
        isTourScreenOpen = false
        if (!isForegroundLive && !tourUiState.value.isRecording) {
            tourEngine.stopLivePreview()
        }
    }

    fun startTourMode(title: String = "") {
        if (tourUiState.value.isRecording || isStartingTour) return
        isStartingTour = true
        viewModelScope.launch {
            try {
                val prefs = repo.preferencesFlow.first()
                val sessionTitle = title.trim().ifBlank { "${prefs.centerLabel} Road Tour" }
                val sessionId = repo.startTourSession(sessionTitle, prefs.centerLabel)
                repo.prefsRepo.setTourModeEnabled(true)
                tollTracker.resetSessionState()
                tollTracker.updateConfig(prefs.tollTriggerRadiusMeters, prefs.tollCooldownMinutes)
                sessionCrossedTollCount.set(0)
                sessionTollTotalHome = 0.0
                tourEngine.startTour(
                    sessionId = sessionId,
                    title = sessionTitle,
                    initialLat = prefs.centerLat,
                    initialLon = prefs.centerLon,
                    autoScanKm = prefs.tourAutoScanKm,
                    breakIntervalMinutes = prefs.tourBreakIntervalMin
                )
                _snackbarEvents.tryEmit("Tour Mode active — recording & scouting pit stops")
                if (!networkStatus.value.effectiveOffline) {
                    scanPitStopsNow()
                    scanTollsNow()
                }
            } finally {
                isStartingTour = false
            }
        }
    }

    fun stopTourModeAndOpenStory(onFinished: (Long) -> Unit) {
        viewModelScope.launch {
            val snapshot = tourEngine.stopTour()
            repo.prefsRepo.setTourModeEnabled(false)
            val sid = snapshot.activeSessionId ?: return@launch
            val prefs = repo.preferencesFlow.first()
            repo.finishTourSession(
                sessionId = sid,
                totalDistanceKm = snapshot.totalDistanceKm,
                durationMinutes = snapshot.elapsedMinutes.coerceAtLeast(1),
                autoClearLive = prefs.tourAutoClearOnStop
            )
            _snackbarEvents.tryEmit("Tour saved! Ready in Story Studio.")
            onFinished(sid)
        }
    }

    fun acknowledgeTourBreak() {
        tourEngine.acknowledgeBreak()
        _snackbarEvents.tryEmit("Break logged — timer reset")
    }

    fun scanPitStopsNow() {
        viewModelScope.launch {
            val prefs = repo.preferencesFlow.first()
            val lat = tourUiState.value.currentLat ?: prefs.centerLat
            val lon = tourUiState.value.currentLon ?: prefs.centerLon
            tourEngine.markManualScan(lat, lon)
            tourEngine.setScanningPitStops(true, "Scanning washrooms, fuel/EV, rest areas & shops...")
            repo.discoverPitStopsAround(lat, lon, maxOf(prefs.radiusKm, 5.0))
                .onSuccess { count ->
                    tourEngine.setScanningPitStops(false, "Found $count pit stop(s) nearby")
                    _snackbarEvents.tryEmit("Found $count nearby pit stop(s)")
                }
                .onFailure { err ->
                    tourEngine.setScanningPitStops(false, err.message ?: "Pit-stop scan unavailable")
                    _snackbarEvents.tryEmit(err.message ?: "Pit-stop scan unavailable")
                }
        }
    }

    fun logTourMoment(
        placeId: String?,
        placeName: String,
        category: String,
        subType: String,
        lat: Double,
        lon: Double,
        note: String,
        photoUri: String
    ) {
        viewModelScope.launch {
            val sid = tourUiState.value.activeSessionId ?: return@launch
            repo.logTourMoment(sid, placeId, placeName, category, subType, lat, lon, note, photoUri)
            tourEngine.incrementMomentCount()
            _snackbarEvents.tryEmit("Added \"$placeName\" to tour story")
        }
    }

    fun deleteTourMoment(momentId: Long) = viewModelScope.launch {
        repo.deleteTourMoment(momentId)
    }

    fun deleteTourSession(sessionId: Long) = viewModelScope.launch {
        repo.deleteTourSession(sessionId)
        _snackbarEvents.tryEmit("Deleted tour recording")
    }

    fun clearLiveDiscoveryData() = viewModelScope.launch {
        repo.clearLiveDiscoveryOnly()
        _snackbarEvents.tryEmit("Cleared live discoveries — saved spots & tour stories kept safe")
    }

    fun generateTourStoryScript(sessionId: Long) = viewModelScope.launch {
        _snackbarEvents.tryEmit("Writing story script...")
        repo.generateTourStoryScript(sessionId)
            .onSuccess { engine -> _snackbarEvents.tryEmit("Story updated via $engine") }
            .onFailure { _snackbarEvents.tryEmit(it.message ?: "Story generation failed") }
    }

    fun saveCustomTourStoryScript(sessionId: Long, script: String) = viewModelScope.launch {
        repo.saveCustomTourStoryScript(sessionId, script)
        _snackbarEvents.tryEmit("Saved script edits")
    }

    fun generateTourCollage(sessionId: Long) {
        if (_isRenderingStoryMedia.value) return
        viewModelScope.launch {
            _isRenderingStoryMedia.value = true
            _storyRenderStatus.value = "Composing trip collage poster..."
            _storyRenderProgress.value = 0.5f
            try {
                repo.exportTripCollage(sessionId)
                    .onSuccess {
                        _storyRenderProgress.value = 1f
                        _storyRenderStatus.value = "Collage saved to Pictures/RoamScout"
                        _snackbarEvents.tryEmit("Trip collage PNG saved & ready to share")
                    }
                    .onFailure {
                        _storyRenderStatus.value = "Collage failed: ${it.message}"
                        _snackbarEvents.tryEmit(it.message ?: "Collage export failed")
                    }
            } finally {
                _isRenderingStoryMedia.value = false
            }
        }
    }

    fun generateTourVideo(sessionId: Long) {
        if (_isRenderingStoryMedia.value) return
        viewModelScope.launch {
            _isRenderingStoryMedia.value = true
            _storyRenderProgress.value = 0.05f
            _storyRenderStatus.value = "Starting local H.264 video encoder..."
            try {
                repo.exportTripVideo(sessionId) { progress, status ->
                    _storyRenderProgress.value = progress
                    _storyRenderStatus.value = status
                }.onSuccess {
                    _storyRenderProgress.value = 1f
                    _storyRenderStatus.value = "Video story saved to Movies/RoamScout"
                    _snackbarEvents.tryEmit("MP4 story video rendered on-device!")
                }.onFailure {
                    _storyRenderStatus.value = "Video failed: ${it.message}"
                    _snackbarEvents.tryEmit(it.message ?: "Video export failed")
                }
            } finally {
                _isRenderingStoryMedia.value = false
            }
        }
    }

    // --- Tour & Ollama Settings Setters ---
    fun setTourAutoScanKm(km: Double) = viewModelScope.launch { repo.prefsRepo.setTourAutoScanKm(km) }
    fun setTourBreakIntervalMin(min: Int) = viewModelScope.launch { repo.prefsRepo.setTourBreakIntervalMin(min) }
    fun setTourKeepLiveOnly(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setTourKeepLiveOnly(enabled) }
    fun setTourAutoClearOnStop(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setTourAutoClearOnStop(enabled) }
    fun setTourShowWashrooms(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setTourShowWashrooms(enabled) }
    fun setTourShowFuelEv(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setTourShowFuelEv(enabled) }
    fun setTourShowRestAreas(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setTourShowRestAreas(enabled) }
    fun setTourShowShops(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setTourShowShops(enabled) }
    fun setTourShowMedical(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setTourShowMedical(enabled) }
    fun setTourShowParking(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setTourShowParking(enabled) }
    fun setOllamaConfig(endpoint: String, modelName: String) = viewModelScope.launch {
        val trimmed = endpoint.trim()
        if (trimmed.isNotBlank()) {
            val err = com.example.data.remote.ObscuraRunner.validateRemoteEndpoint(trimmed)
            if (err != null) {
                _snackbarEvents.tryEmit(err)
                return@launch
            }
        }
        repo.prefsRepo.setOllamaConfig(trimmed, modelName)
        _snackbarEvents.tryEmit("Saved local Ollama narration settings")
    }
    fun setTollAutoAddEnabled(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setTollAutoAddEnabled(enabled) }
    fun setTollVehicleClass(code: String) = viewModelScope.launch { repo.prefsRepo.setTollVehicleClass(code) }
    fun setTollTriggerRadiusMeters(meters: Int) = viewModelScope.launch { repo.prefsRepo.setTollTriggerRadiusMeters(meters) }
    fun setTollCooldownMinutes(min: Int) = viewModelScope.launch { repo.prefsRepo.setTollCooldownMinutes(min) }
    fun setTollFallbackFeeUsd(amountUsd: Double) = viewModelScope.launch { repo.prefsRepo.setTollFallbackFeeUsd(amountUsd) }
    fun setTollNotifyOnApproach(enabled: Boolean) = viewModelScope.launch { repo.prefsRepo.setTollNotifyOnApproach(enabled) }
}
