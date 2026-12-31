package com.example.data

import android.content.Context
import android.net.Uri
import com.example.data.expense.ExpenseCatalog
import com.example.data.llm.LocalLlmEngine
import com.example.data.llm.ObscuraTranslator
import com.example.data.local.AppDatabase
import com.example.data.local.CachedAreaEntity
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.ItineraryItemEntity
import com.example.data.local.MenuItemEntity
import com.example.data.local.PackingItemEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.ReviewSnippetEntity
import com.example.data.local.ScoutLogEntity
import com.example.data.local.SummaryEntity
import com.example.data.local.TourMomentEntity
import com.example.data.local.TourPointEntity
import com.example.data.local.TourSessionEntity
import com.example.data.local.TravelNoteEntity
import com.example.data.local.TripEntity
import com.example.data.local.WeatherForecastEntity
import com.example.data.tour.LocalMediaExporter
import com.example.data.tour.TripStoryGenerator
import com.example.data.packing.PackingCatalog
import com.example.data.packing.PackingTemplate
import com.example.data.reminder.ItineraryReminderScheduler
import com.example.data.model.AppPreferences
import com.example.data.model.AreaCacheStatus
import com.example.data.model.ExportedPlace
import com.example.data.model.ItineraryExport
import com.example.data.model.LogStage
import com.example.data.model.LogStatus
import com.example.data.model.NetworkStatus
import com.example.data.model.NominatimSuggestion
import com.example.data.model.ScoutProgress
import com.example.data.model.TileCacheProgress
import com.example.data.remote.GooglePlacesClient
import com.example.data.remote.LocationHelper
import com.example.data.remote.MenuAndReviewEnricher
import com.example.data.remote.NetworkMonitor
import com.example.data.remote.ObscuraRunner
import com.example.data.remote.OsmTileCacheHelper
import com.example.data.remote.OverpassNominatimClient
import com.example.data.remote.SharedMapsLocation
import com.example.data.remote.WeatherClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

class ScoutRepository(
    private val context: Context,
    private val db: AppDatabase,
    val prefsRepo: PreferencesRepository,
    val networkMonitor: NetworkMonitor,
    val geoClient: OverpassNominatimClient,
    val obscuraRunner: ObscuraRunner,
    val llmEngine: LocalLlmEngine,
    val locationHelper: LocationHelper,
    val googlePlacesClient: GooglePlacesClient = GooglePlacesClient(),
    val weatherClient: WeatherClient = WeatherClient()
) {
    private val scope = kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val translator = ObscuraTranslator(llmEngine)
    private val storyGenerator = TripStoryGenerator(llmEngine)

    val preferencesFlow: Flow<AppPreferences> = prefsRepo.preferencesFlow

    val networkStatus: StateFlow<NetworkStatus> = combine(
        networkMonitor.connectivityFlow,
        prefsRepo.preferencesFlow
    ) { sys, prefs ->
        NetworkStatus(
            isConnected = sys.isConnected,
            isMetered = sys.isMetered,
            effectiveOffline = prefs.offlineMode || !sys.isConnected,
            transportType = sys.transportType,
            isForcedOffline = prefs.offlineMode
        )
    }.stateIn(scope, SharingStarted.Eagerly, NetworkStatus())

    val allPlaces: Flow<List<PlaceEntity>> = db.placeDao().observeAllPlaces()
    val savedPlaces: Flow<List<PlaceEntity>> = db.placeDao().observeSavedPlaces()
    val allTrips: Flow<List<TripEntity>> = db.tripDao().observeAllTrips()
    val scheduledPlaceIds: Flow<Set<String>> = db.itineraryDao().observeScheduledPlaceIds()
        .let { flow -> kotlinx.coroutines.flow.flow { flow.collect { emit(it.toSet()) } } }
    val currencyRates: Flow<List<CurrencyRateEntity>> = db.currencyRateDao().observeAll()
    val cachedAreas: Flow<List<CachedAreaEntity>> = db.cachedAreaDao().observeAll()
    val allSummaries: Flow<List<SummaryEntity>> = db.summaryDao().observeAllSummaries()
    val recentLogs: Flow<List<ScoutLogEntity>> = db.scoutLogDao().observeRecentLogs()
    val totalPlacesCount: Flow<Int> = db.placeDao().observeTotalCount()
    val totalMenusCount: Flow<Int> = db.menuDao().observeTotalMenuCount()
    val totalReviewsCount: Flow<Int> = db.reviewDao().observeTotalReviewCount()

    init {
        scope.launch {
            if (db.currencyRateDao().count() == 0) {
                db.currencyRateDao().insertAll(ExpenseCatalog.defaultCurrencies)
            }
        }
    }

    fun observeExpenses(tripId: Long): Flow<List<ExpenseEntity>> = db.expenseDao().observeForTrip(tripId)
    fun observeTravelNotes(tripId: Long): Flow<List<TravelNoteEntity>> = db.travelNoteDao().observeForTrip(tripId)
    fun observeWeatherForecast(lat: Double, lon: Double): Flow<List<WeatherForecastEntity>> =
        db.weatherForecastDao().observeForArea(WeatherClient.makeWeatherAreaKey(lat, lon))

    fun observeTourSessions(): Flow<List<TourSessionEntity>> = db.tourDao().observeAllSessions()
    fun observeTourSession(sessionId: Long): Flow<TourSessionEntity?> = db.tourDao().observeSession(sessionId)
    fun observeTourPoints(sessionId: Long): Flow<List<TourPointEntity>> = db.tourDao().observePointsForSession(sessionId)
    fun observeTourMoments(sessionId: Long): Flow<List<TourMomentEntity>> = db.tourDao().observeMomentsForSession(sessionId)

    private val _scoutProgress = MutableStateFlow(ScoutProgress())
    val scoutProgress: StateFlow<ScoutProgress> = _scoutProgress.asStateFlow()

    private val _tileCacheProgress = MutableStateFlow(TileCacheProgress())
    val tileCacheProgress: StateFlow<TileCacheProgress> = _tileCacheProgress.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun clearError() {
        _lastError.value = null
    }

    fun observePlace(placeId: String): Flow<PlaceEntity?> = db.placeDao().observePlaceById(placeId)
    fun observeMenus(placeId: String): Flow<List<MenuItemEntity>> = db.menuDao().observeMenuForPlace(placeId)
    fun observeReviews(placeId: String): Flow<List<ReviewSnippetEntity>> = db.reviewDao().observeReviewsForPlace(placeId)
    fun observeSummary(scopeKey: String): Flow<SummaryEntity?> = db.summaryDao().observeSummary(scopeKey)
    fun observeItineraryForTrip(tripId: Long): Flow<List<ItineraryItemEntity>> = db.itineraryDao().observeItemsForTrip(tripId)
    fun observeItineraryForPlace(placeId: String): Flow<List<ItineraryItemEntity>> = db.itineraryDao().observeItemsForPlace(placeId)
    fun observePackingItems(tripId: Long): Flow<List<PackingItemEntity>> = db.packingDao().observeForTrip(tripId)

    suspend fun log(
        stage: LogStage,
        status: LogStatus,
        target: String,
        message: String,
        latencyMs: Long = 0L,
        bytesParsed: Int = 0
    ) {
        db.scoutLogDao().insert(
            ScoutLogEntity(
                stage = stage.name,
                status = status.name,
                target = target,
                message = message,
                latencyMs = latencyMs,
                bytesParsed = bytesParsed
            )
        )
    }

    suspend fun toggleSaved(placeId: String, saved: Boolean) {
        db.placeDao().setSaved(placeId, saved)
    }

    private fun looksLikeRawCoords(label: String): Boolean {
        val trimmed = label.trim()
        return trimmed.isBlank() ||
            trimmed.equals("Selected Area", ignoreCase = true) ||
            trimmed.matches(Regex("-?\\d+(\\.\\d+)?,\\s*-?\\d+(\\.\\d+)?"))
    }

    suspend fun reverseGeocodeLabel(lat: Double, lon: Double, langCode: String? = null): String {
        val prefs = prefsRepo.preferencesFlow.first()
        val lang = (langCode ?: prefs.baseLanguageCode).ifBlank { "en" }
        val fallback = String.format(Locale.US, "%.3f, %.3f", lat, lon)
        if (!networkStatus.value.effectiveOffline) {
            geoClient.reverseGeocode(lat, lon, lang).getOrNull()?.let { resolved ->
                if (!looksLikeRawCoords(resolved)) return resolved
            }
        }
        locationHelper.reverseGeocodeAndroid(lat, lon, lang)?.let { resolved ->
            if (!looksLikeRawCoords(resolved)) return resolved
        }
        return fallback
    }

    suspend fun searchAreas(query: String): Result<List<NominatimSuggestion>> {
        val prefs = prefsRepo.preferencesFlow.first()
        if (networkStatus.value.effectiveOffline) {
            val localMatches = locationHelper.searchAreaAndroid(query, prefs.baseLanguageCode)
            return if (localMatches.isNotEmpty()) Result.success(localMatches)
            else Result.failure(IllegalStateException("Offline mode is active. Disable offline mode to search new cities."))
        }
        val nominatimRes = geoClient.searchArea(query, prefs.baseLanguageCode)
        val list = nominatimRes.getOrNull().orEmpty()
        if (list.isNotEmpty()) return Result.success(list)
        // Fallback to Android Geocoder when Nominatim rate-limits or returns empty
        val androidRes = locationHelper.searchAreaAndroid(query, prefs.baseLanguageCode)
        return if (androidRes.isNotEmpty()) {
            Result.success(androidRes)
        } else {
            nominatimRes
        }
    }

    fun isDeviceLocationEnabled(): Boolean = locationHelper.isLocationEnabled()

    suspend fun fetchAndApplyRecentLocation(): Result<String> {
        val prefs = prefsRepo.preferencesFlow.first()
        if (!locationHelper.isLocationEnabled()) {
            return Result.failure(IllegalStateException("Device Location (GPS) is turned off. Enable it in Settings or share a pin from Google Maps."))
        }
        val loc = locationHelper.getRecentLocation(prefs.approximateLocationOnly)
            ?: return Result.failure(IllegalStateException("Could not get a GPS fix yet. Move outdoors, retry, or share a pin from Google Maps."))

        val label = reverseGeocodeLabel(loc.lat, loc.lon, prefs.baseLanguageCode)
        prefsRepo.setCenter(loc.lat, loc.lon, label)
        log(LogStage.DISCOVERY, LogStatus.INFO, loc.provider, "Location updated to $label (±${loc.accuracyMeters.toInt()}m)")
        return Result.success(label)
    }

    suspend fun handleSharedGoogleMapsLocation(shared: SharedMapsLocation): Result<String> {
        val prefs = prefsRepo.preferencesFlow.first()
        return if (shared.lat != null && shared.lon != null) {
            val label = shared.queryLabel?.takeIf { !looksLikeRawCoords(it) }
                ?: reverseGeocodeLabel(shared.lat, shared.lon, prefs.baseLanguageCode)
            prefsRepo.setCenter(shared.lat, shared.lon, label)
            log(LogStage.DISCOVERY, LogStatus.SUCCESS, "Google Maps Share", "Imported $label (${String.format(Locale.US, "%.4f, %.4f", shared.lat, shared.lon)})")
            Result.success(label)
        } else if (!shared.queryLabel.isNullOrBlank()) {
            val results = searchAreas(shared.queryLabel).getOrNull().orEmpty()
            val best = results.firstOrNull()
                ?: return Result.failure(IllegalStateException("Could not locate \"${shared.queryLabel}\" from the shared link."))
            prefsRepo.setCenter(best.lat, best.lon, best.shortName)
            log(LogStage.DISCOVERY, LogStatus.SUCCESS, "Google Maps Share", "Resolved ${best.shortName} from shared link")
            Result.success(best.shortName)
        } else {
            Result.failure(IllegalStateException("No coordinates found in the shared Google Maps link."))
        }
    }

    private fun isWithinActiveArea(place: PlaceEntity, centerLat: Double, centerLon: Double, radiusKm: Double): Boolean {
        val generousRadius = maxOf(radiusKm * 1.5, radiusKm + 2.0)
        return OverpassNominatimClient.distanceKm(centerLat, centerLon, place.lat, place.lon) <= generousRadius
    }

    private suspend fun getActiveAreaPlacesSnapshot(prefs: AppPreferences): List<PlaceEntity> {
        return db.placeDao().getAllPlacesSnapshot()
            .filter { isWithinActiveArea(it, prefs.centerLat, prefs.centerLon, prefs.radiusKm) }
            .map { p ->
                p.copy(distanceKm = OverpassNominatimClient.distanceKm(prefs.centerLat, prefs.centerLon, p.lat, p.lon))
            }
            .sortedBy { it.distanceKm }
    }

    suspend fun discoverArea(deepScoutAfter: Boolean = false): Result<Int> = coroutineScope {
        var prefs = prefsRepo.preferencesFlow.first()
        // Resolve raw coordinate labels into human-readable city/neighborhood names
        if (looksLikeRawCoords(prefs.centerLabel)) {
            val resolved = reverseGeocodeLabel(prefs.centerLat, prefs.centerLon, prefs.baseLanguageCode)
            if (!looksLikeRawCoords(resolved)) {
                prefsRepo.setCenter(prefs.centerLat, prefs.centerLon, resolved)
                prefs = prefs.copy(centerLabel = resolved)
            }
        }
        val areaKey = OverpassNominatimClient.makeAreaKey(prefs.centerLat, prefs.centerLon, prefs.radiusKm)

        if (networkStatus.value.effectiveOffline) {
            regenerateAreaSummary(areaKey, prefs)
            _lastError.value = "Offline — displaying cached places & summaries for ${prefs.centerLabel}."
            log(LogStage.CACHE, LogStatus.INFO, prefs.centerLabel, "Served cached places while offline")
            return@coroutineScope Result.failure(IllegalStateException("Offline mode active"))
        }

        val start = System.currentTimeMillis()
        _scoutProgress.value = ScoutProgress(
            isScanning = true,
            activeTask = "Discovering sights & dining near ${prefs.centerLabel}...",
            completedJobs = 0,
            totalJobs = if (deepScoutAfter) 12 else 3
        )

        val osmDeferred = async(Dispatchers.IO) {
            geoClient.discoverNearbyPlaces(
                centerLat = prefs.centerLat,
                centerLon = prefs.centerLon,
                radiusKm = prefs.radiusKm,
                includeFood = true,
                foodSpecs = prefs.activeFoodSpecs,
                customFoodKeyword = prefs.customFoodKeyword,
                timeoutSec = prefs.perSiteTimeoutSec
            )
        }
        val googleDeferred = async(Dispatchers.IO) {
            googlePlacesClient.discoverNearby(
                centerLat = prefs.centerLat,
                centerLon = prefs.centerLon,
                radiusKm = prefs.radiusKm,
                areaKey = areaKey,
                langCode = prefs.baseLanguageCode,
                foodSpecs = prefs.activeFoodSpecs
            )
        }

        val osmResult = osmDeferred.await()
        val googleResult = googleDeferred.await()
        val elapsed = System.currentTimeMillis() - start

        val osmPlaces = osmResult.getOrNull()?.first.orEmpty()
        val osmMirror = osmResult.getOrNull()?.second
        val googleData = googleResult.getOrNull()
        val googlePlaces = googleData?.places.orEmpty()
        val googleReviews = googleData?.reviews.orEmpty()

        // Always fall back to Wikipedia GeoSearch if combined sources are sparse or failed
        val wikiPlaces = if (osmPlaces.size + googlePlaces.size < 6) {
            geoClient.discoverViaWikipediaGeoSearch(
                centerLat = prefs.centerLat,
                centerLon = prefs.centerLon,
                radiusKm = prefs.radiusKm,
                areaKey = areaKey,
                langCode = prefs.baseLanguageCode
            ).getOrDefault(emptyList())
        } else emptyList()

        // Combine & deduplicate by normalized name (Google enriches ratings/photos/hours; OSM retains tags/wiki/menuUrl)
        val combinedByName = linkedMapOf<String, PlaceEntity>()
        osmPlaces.forEach { combinedByName[MenuAndReviewEnricher.normalizePlaceName(it.name)] = it }
        googlePlaces.forEach { gp ->
            val norm = MenuAndReviewEnricher.normalizePlaceName(gp.name)
            val existing = combinedByName[norm]
            if (existing != null) {
                combinedByName[norm] = existing.copy(
                    ratingSignal = if (gp.googleRatingCount > 0) gp.ratingSignal else existing.ratingSignal,
                    reviewCount = maxOf(existing.reviewCount, gp.reviewCount),
                    googleRatingCount = maxOf(existing.googleRatingCount, gp.googleRatingCount),
                    googleMapsUri = gp.googleMapsUri.ifBlank { existing.googleMapsUri },
                    priceLevel = gp.priceLevel.ifBlank { existing.priceLevel },
                    imageUrl = gp.imageUrl.ifBlank { existing.imageUrl },
                    menuUrl = existing.menuUrl.ifBlank { gp.menuUrl },
                    openingHours = existing.openingHours.ifBlank { gp.openingHours },
                    website = existing.website.ifBlank { gp.website },
                    address = existing.address.ifBlank { gp.address },
                    phone = existing.phone.ifBlank { gp.phone },
                    shortDescription = if (gp.shortDescription.length > existing.shortDescription.length) gp.shortDescription else existing.shortDescription
                )
            } else {
                combinedByName[norm] = gp
            }
        }
        wikiPlaces.forEach { wp ->
            val norm = MenuAndReviewEnricher.normalizePlaceName(wp.name)
            val existing = combinedByName[norm]
            if (existing == null) {
                combinedByName[norm] = wp
            } else if (existing.imageUrl.isBlank() && wp.imageUrl.isNotBlank()) {
                combinedByName[norm] = existing.copy(
                    imageUrl = wp.imageUrl,
                    wikipediaTitle = existing.wikipediaTitle.ifBlank { wp.wikipediaTitle }
                )
            }
        }

        val discovered = combinedByName.values.map { p ->
            p.copy(distanceKm = OverpassNominatimClient.distanceKm(prefs.centerLat, prefs.centerLon, p.lat, p.lon))
        }.sortedBy { it.distanceKm }

        if (discovered.isNotEmpty()) {
            val existingSavedIds = db.placeDao().getSavedPlacesSnapshot().map { it.id }.toSet()
            val merged = discovered.map { p ->
                if (p.id in existingSavedIds) p.copy(isSaved = true) else p
            }
            db.placeDao().upsertPlaces(merged)

            // Batch-resolve Wikipedia page thumbnails for spots still missing a real image
            val wikiTitlesMissingImg = merged
                .filter { it.imageUrl.isBlank() && it.wikipediaTitle.isNotBlank() }
                .map { it.wikipediaTitle }
                .distinct()
            if (wikiTitlesMissingImg.isNotEmpty()) {
                val imgMap = geoClient.fetchBatchWikipediaImages(wikiTitlesMissingImg)
                if (imgMap.isNotEmpty()) {
                    merged.forEach { p ->
                        if (p.imageUrl.isBlank() && p.wikipediaTitle.isNotBlank()) {
                            val resolved = imgMap[p.wikipediaTitle]
                                ?: imgMap[p.wikipediaTitle.substringAfter(":").replace('_', ' ')]
                            if (!resolved.isNullOrBlank()) {
                                db.placeDao().updatePlaceImage(p.id, resolved)
                            }
                        }
                    }
                }
            }

            // Attach Google Reviews directly to matched/saved placeIds
            if (googleReviews.isNotEmpty()) {
                val placeIdByGoogleId = googlePlaces.associate { gp ->
                    gp.id to (combinedByName[MenuAndReviewEnricher.normalizePlaceName(gp.name)]?.id ?: gp.id)
                }
                val remapped = googleReviews.map { r ->
                    r.copy(placeId = placeIdByGoogleId[r.placeId] ?: r.placeId)
                }
                remapped.map { it.placeId }.distinct().forEach { pid ->
                    db.reviewDao().clearForSourceType(pid, "GOOGLE")
                }
                db.reviewDao().insertAll(MenuAndReviewEnricher.deduplicateReviews(remapped))
            }

            val sourcesLabel = buildList {
                if (osmPlaces.isNotEmpty()) add("OSM (${osmPlaces.size})")
                if (googlePlaces.isNotEmpty()) add("Google (${googlePlaces.size})")
                if (wikiPlaces.isNotEmpty()) add("Wikipedia (${wikiPlaces.size})")
            }.joinToString(" + ").ifBlank {
                osmMirror?.substringAfter("://")?.substringBefore('/') ?: "Multi-Source"
            }

            log(
                LogStage.DISCOVERY,
                LogStatus.SUCCESS,
                sourcesLabel,
                "Discovered ${merged.size} spots near ${prefs.centerLabel} (${merged.count { it.category == "TOURIST" }} sights, ${merged.count { it.category == "FOOD" }} food)",
                latencyMs = elapsed
            )

            regenerateAreaSummary(areaKey, prefs)

            _scoutProgress.update {
                it.copy(
                    isScanning = deepScoutAfter,
                    completedJobs = 1,
                    placesFound = merged.size,
                    activeTask = if (deepScoutAfter) "Running Obscura multi-source extraction..." else "Done"
                )
            }

            if (deepScoutAfter) {
                runDeepScout(merged)
            } else {
                _scoutProgress.value = ScoutProgress(isScanning = false, placesFound = merged.size)
            }
            Result.success(merged.size)
        } else {
            _scoutProgress.value = ScoutProgress(isScanning = false)
            val errMsg = osmResult.exceptionOrNull()?.message
                ?: googleResult.exceptionOrNull()?.message
                ?: "No landmarks found within ${prefs.radiusKm} km"
            _lastError.value = "Discovery found 0 places near ${prefs.centerLabel}: $errMsg. Try increasing the radius."
            log(LogStage.DISCOVERY, LogStatus.WARNING, prefs.centerLabel, errMsg, latencyMs = elapsed)
            regenerateAreaSummary(areaKey, prefs)
            Result.failure(IOException(errMsg))
        }
    }

    suspend fun runDeepScout(targetPlaces: List<PlaceEntity>? = null) = coroutineScope {
        val prefs = prefsRepo.preferencesFlow.first()
        if (networkStatus.value.effectiveOffline) {
            _lastError.value = "Connect to the internet or turn off Offline Mode to run Obscura extraction."
            return@coroutineScope
        }

        val all = targetPlaces ?: getActiveAreaPlacesSnapshot(prefs)
        if (all.isEmpty()) return@coroutineScope

        val specs = buildSet {
            addAll(prefs.activeFoodSpecs)
            if (prefs.customFoodKeyword.isNotBlank()) add(prefs.customFoodKeyword)
        }

        // Prioritize spots with Wikipedia links, websites, and matching food specs
        val queue = all
            .sortedWith(
                compareByDescending<PlaceEntity> { it.website.isNotBlank() || it.wikipediaTitle.isNotBlank() }
                    .thenByDescending { place ->
                        specs.any { spec ->
                            "${place.name} ${place.cuisine} ${place.dietaryTags}".contains(spec, ignoreCase = true)
                        }
                    }
                    .thenBy { it.distanceKm }
            )
            .take(10)

        val sem = Semaphore(prefs.maxConcurrentJobs.coerceIn(1, 3))
        var done = 0
        var menusAdded = 0
        var reviewsAdded = 0

        _scoutProgress.value = ScoutProgress(
            isScanning = true,
            activeTask = "Obscura sandbox scanning ${queue.size} priority venues...",
            completedJobs = 0,
            totalJobs = queue.size,
            placesFound = all.size
        )

        queue.map { place ->
            async(Dispatchers.IO) {
                sem.withPermit {
                    val (mCount, rCount) = scoutSinglePlaceInternal(place, prefs, specs)
                    synchronized(this@ScoutRepository) {
                        done += 1
                        menusAdded += mCount
                        reviewsAdded += rCount
                        _scoutProgress.update {
                            it.copy(
                                completedJobs = done,
                                menusExtracted = menusAdded,
                                reviewsCollated = reviewsAdded,
                                currentUrl = place.website.ifBlank { place.wikipediaTitle.ifBlank { place.name } },
                                activeTask = "Scouted ${place.name} ($done/${queue.size})"
                            )
                        }
                    }
                }
            }
        }.awaitAll()

        val areaKey = OverpassNominatimClient.makeAreaKey(prefs.centerLat, prefs.centerLon, prefs.radiusKm)
        regenerateAreaSummary(areaKey, prefs)
        _scoutProgress.value = ScoutProgress(
            isScanning = false,
            activeTask = "Completed",
            completedJobs = queue.size,
            totalJobs = queue.size,
            placesFound = all.size,
            menusExtracted = menusAdded,
            reviewsCollated = reviewsAdded
        )
    }

    suspend fun scoutSinglePlace(placeId: String): Result<String> {
        val place = db.placeDao().getPlaceById(placeId)
            ?: return Result.failure(IllegalStateException("Place not found"))
        val prefs = prefsRepo.preferencesFlow.first()
        if (networkStatus.value.effectiveOffline) {
            return Result.failure(IllegalStateException("Offline mode active — showing cached reviews & menus."))
        }
        val specs = buildSet {
            addAll(prefs.activeFoodSpecs)
            if (prefs.customFoodKeyword.isNotBlank()) add(prefs.customFoodKeyword)
        }
        val (menus, reviews) = scoutSinglePlaceInternal(place, prefs, specs)
        val areaKey = OverpassNominatimClient.makeAreaKey(prefs.centerLat, prefs.centerLon, prefs.radiusKm)
        regenerateAreaSummary(areaKey, prefs)
        return Result.success("Extracted $menus menu items and $reviews reviews/snippets")
    }

    private suspend fun scoutSinglePlaceInternal(
        place: PlaceEntity,
        prefs: AppPreferences,
        specs: Set<String>
    ): Pair<Int, Int> {
        var newMenus = 0
        var newReviews = 0
        val collectedReviews = mutableListOf<ReviewSnippetEntity>()
        val collectedMenus = mutableListOf<MenuItemEntity>()
        var bestImageUrl = place.imageUrl
        var googleRating: Float? = null
        var googleRatingCount = place.googleRatingCount
        var googleMapsUri = place.googleMapsUri
        var priceLevel = place.priceLevel
        var discoveredWebsite = place.website
        var discoveredHours = place.openingHours
        var discoveredPhone = place.phone
        var discoveredAddress = place.address
        val isEffectiveOffline = networkStatus.value.effectiveOffline

        suspend fun processExtractedPage(rawPage: com.example.data.model.ExtractedPageResult): com.example.data.model.ExtractedPageResult {
            val page = if (prefs.autoTranslateObscura) {
                val tx = translator.translatePageToBaseLanguage(
                    page = rawPage,
                    configuredBaseLang = prefs.baseLanguageCode,
                    isOffline = isEffectiveOffline
                )
                if (tx.translatedItemsCount > 0 && tx.detectedLanguage != null) {
                    log(
                        stage = LogStage.LLM,
                        status = LogStatus.INFO,
                        target = place.name,
                        message = "Translated ${tx.translatedItemsCount} item(s) (${tx.detectedLanguage.uppercase(Locale.US)}→${tx.targetLanguage.uppercase(Locale.US)}) via ${tx.engineUsed}"
                    )
                }
                tx.page
            } else rawPage

            if (bestImageUrl.isBlank() && page.imageUrl.isNotBlank()) {
                bestImageUrl = page.imageUrl
            }
            newMenus += page.menuItems.size
            newReviews += page.reviews.size
            collectedMenus.addAll(
                page.menuItems.map { m ->
                    MenuItemEntity(
                        placeId = place.id,
                        name = m.name,
                        section = m.section,
                        priceText = m.priceText,
                        dietaryTags = m.dietaryTags,
                        sourceUrl = page.url,
                        description = m.description,
                        sourceLabel = m.sourceLabel.ifBlank { "Official Menu" },
                        imageUrl = m.imageUrl
                    )
                }
            )
            collectedReviews.addAll(
                page.reviews.map { r ->
                    ReviewSnippetEntity(
                        placeId = place.id,
                        sourceName = if (page.viaRemoteObscura) "Obscura Remote" else r.sourceName,
                        sourceUrl = r.sourceUrl,
                        text = r.text,
                        rating = r.rating,
                        sentiment = r.sentiment,
                        authorName = r.authorName,
                        relativeTime = r.relativeTime,
                        sourceType = r.sourceType.ifBlank { "OFFICIAL" }
                    )
                }
            )
            log(
                stage = if (page.menuItems.isNotEmpty()) LogStage.MENU else LogStage.OBSCURA_WEB,
                status = LogStatus.SUCCESS,
                target = place.name,
                message = "Parsed ${page.menuItems.size} menu items, ${page.reviews.size} snippets from ${page.url.substringAfter("://").substringBefore('/')}",
                latencyMs = page.latencyMs,
                bytesParsed = page.bytesRead
            )
            return page
        }

        // 1. Official menu URL / website via sandboxed ObscuraRunner (+ follow /menu sub-pages)
        val primaryUrl = place.menuUrl.ifBlank { place.website }
        if (primaryUrl.isNotBlank()) {
            val res = obscuraRunner.extractPage(
                url = primaryUrl,
                sourceName = "Official Site",
                prefs = prefs,
                foodSpecs = specs
            )
            res.fold(
                onSuccess = { rawPage ->
                    val page = processExtractedPage(rawPage)
                    // Follow up to 2 discovered menu sub-page URLs if homepage yielded few menu items
                    if (collectedMenus.size < 3 && page.menuPageUrls.isNotEmpty()) {
                        page.menuPageUrls
                            .filterNot { it == primaryUrl }
                            .take(2)
                            .forEach { menuSubUrl ->
                                obscuraRunner.extractPage(
                                    url = menuSubUrl,
                                    sourceName = "Official Menu",
                                    prefs = prefs,
                                    foodSpecs = specs
                                ).onSuccess { subRaw ->
                                    processExtractedPage(subRaw)
                                }
                            }
                    } else if (collectedMenus.isEmpty() && place.menuUrl.isNotBlank() && place.website.isNotBlank() && place.website != place.menuUrl) {
                        obscuraRunner.extractPage(
                            url = place.website,
                            sourceName = "Official Site",
                            prefs = prefs,
                            foodSpecs = specs
                        ).onSuccess { webRaw ->
                            processExtractedPage(webRaw)
                        }
                    }
                },
                onFailure = { err ->
                    log(
                        LogStage.OBSCURA_WEB,
                        LogStatus.WARNING,
                        place.name,
                        "Site check failed: ${err.message?.take(90)}"
                    )
                }
            )
        }

        // Helper to auto-translate non-base-language external snippets
        suspend fun normalizeSnippet(raw: com.example.data.model.ExtractedReview): com.example.data.model.ExtractedReview {
            if (!prefs.autoTranslateObscura) return raw
            val outcome = translator.translateSnippetToBaseLanguage(
                snippet = raw,
                configuredBaseLang = prefs.baseLanguageCode,
                isOffline = isEffectiveOffline
            )
            if (outcome.wasTranslated && outcome.detectedLanguage != null) {
                log(
                    stage = LogStage.LLM,
                    status = LogStatus.INFO,
                    target = place.name,
                    message = "Translated ${raw.sourceName} snippet (${outcome.detectedLanguage.uppercase(Locale.US)}→${outcome.targetLanguage.uppercase(Locale.US)}) via ${outcome.engineUsed}"
                )
            }
            return outcome.snippet
        }

        // 2. Wikipedia summary + thumbnail image for tourist landmarks / notable places
        if (place.wikipediaTitle.isNotBlank() || place.category == "TOURIST" || bestImageUrl.isBlank()) {
            val title = place.wikipediaTitle.ifBlank { place.name }
            val start = System.currentTimeMillis()
            geoClient.fetchWikipediaSummary(title).onSuccess { rawSnippet ->
                val snippet = normalizeSnippet(rawSnippet)
                if (bestImageUrl.isBlank() && snippet.imageUrl.isNotBlank()) {
                    bestImageUrl = snippet.imageUrl
                }
                if (place.wikipediaTitle.isNotBlank() || MenuAndReviewEnricher.isRelevantToPlace(snippet.text, place.name)) {
                    collectedReviews.add(
                        ReviewSnippetEntity(
                            placeId = place.id,
                            sourceName = snippet.sourceName,
                            sourceUrl = snippet.sourceUrl,
                            text = snippet.text,
                            rating = snippet.rating,
                            sentiment = snippet.sentiment,
                            authorName = snippet.authorName,
                            relativeTime = snippet.relativeTime,
                            sourceType = snippet.sourceType.ifBlank { "WIKIPEDIA" }
                        )
                    )
                    newReviews++
                    log(LogStage.REVIEW, LogStatus.SUCCESS, place.name, "Added Wikipedia guide context", System.currentTimeMillis() - start)
                }
            }
        }

        // 3. Wikivoyage travel snippet
        geoClient.fetchWikivoyageSnippet(place.name, prefs.centerLabel).onSuccess { rawSnippet ->
            val snippet = normalizeSnippet(rawSnippet)
            collectedReviews.add(
                ReviewSnippetEntity(
                    placeId = place.id,
                    sourceName = snippet.sourceName,
                    sourceUrl = snippet.sourceUrl,
                    text = snippet.text,
                    rating = snippet.rating,
                    sentiment = snippet.sentiment,
                    authorName = snippet.authorName,
                    relativeTime = snippet.relativeTime,
                    sourceType = snippet.sourceType.ifBlank { "WIKIVOYAGE" }
                )
            )
            newReviews++
        }

        // 4. Community/Reddit review mentions (strictly filtered to this place)
        geoClient.fetchRedditOrForumDiscovery(place.name, prefs.centerLabel).onSuccess { list ->
            list.forEach { rawSnippet ->
                val snippet = normalizeSnippet(rawSnippet)
                collectedReviews.add(
                    ReviewSnippetEntity(
                        placeId = place.id,
                        sourceName = snippet.sourceName,
                        sourceUrl = snippet.sourceUrl,
                        text = snippet.text,
                        rating = snippet.rating,
                        sentiment = snippet.sentiment,
                        authorName = snippet.authorName,
                        relativeTime = snippet.relativeTime,
                        sourceType = snippet.sourceType.ifBlank { "REDDIT" }
                    )
                )
                newReviews++
            }
            if (list.isNotEmpty()) {
                log(LogStage.REVIEW, LogStatus.SUCCESS, place.name, "Collated ${list.size} Reddit discussion snippet(s)")
            }
        }

        // 5. Web review collation (TripAdvisor, Yelp, Zomato, Eater, Michelin, Google snippets via search)
        geoClient.fetchWebReviews(place.name, prefs.centerLabel, place.category == "FOOD").onSuccess { list ->
            list.forEach { rawSnippet ->
                val snippet = normalizeSnippet(rawSnippet)
                collectedReviews.add(
                    ReviewSnippetEntity(
                        placeId = place.id,
                        sourceName = snippet.sourceName,
                        sourceUrl = snippet.sourceUrl,
                        text = snippet.text,
                        rating = snippet.rating,
                        sentiment = snippet.sentiment,
                        authorName = snippet.authorName,
                        relativeTime = snippet.relativeTime,
                        sourceType = snippet.sourceType.ifBlank { "WEB" }
                    )
                )
                newReviews++
            }
            if (list.isNotEmpty()) {
                log(LogStage.REVIEW, LogStatus.SUCCESS, place.name, "Collated ${list.size} web review snippet(s)")
            }
        }

        // 6. Optional Google Places enrichment & reviews (auto-activates when MAPS_API_KEY is set)
        if (GooglePlacesClient.isConfigured()) {
            googlePlacesClient.fetchGoogleEnrichmentForPlace(place, prefs.centerLabel, prefs.baseLanguageCode)
                .onSuccess { enrichment ->
                    if (enrichment != null) {
                        if (bestImageUrl.isBlank() && enrichment.imageUrl.isNotBlank()) bestImageUrl = enrichment.imageUrl
                        if (enrichment.rating != null) googleRating = enrichment.rating
                        if (enrichment.userRatingCount > 0) googleRatingCount = maxOf(googleRatingCount, enrichment.userRatingCount)
                        if (enrichment.googleMapsUri.isNotBlank()) googleMapsUri = enrichment.googleMapsUri
                        if (enrichment.priceLevel.isNotBlank()) priceLevel = enrichment.priceLevel
                        if (discoveredWebsite.isBlank() && enrichment.websiteUri.isNotBlank()) discoveredWebsite = enrichment.websiteUri
                        if (discoveredHours.isBlank() && enrichment.openingHours.isNotBlank()) discoveredHours = enrichment.openingHours
                        if (discoveredPhone.isBlank() && enrichment.phone.isNotBlank()) discoveredPhone = enrichment.phone
                        if (discoveredAddress.isBlank() && enrichment.address.isNotBlank()) discoveredAddress = enrichment.address
                        if (enrichment.reviews.isNotEmpty()) {
                            collectedReviews.addAll(enrichment.reviews)
                            newReviews += enrichment.reviews.size
                            log(LogStage.REVIEW, LogStatus.SUCCESS, place.name, "Added ${enrichment.reviews.size} Google Review(s)")
                        }
                    }
                }
        }

        // 7. Wikimedia Commons photo fallback if place still has no image
        if (bestImageUrl.isBlank()) {
            val cityToken = prefs.centerLabel.substringBefore(",").trim()
            val commonsImg = geoClient.fetchWikimediaCommonsImage("${place.name} $cityToken")
            if (commonsImg.isNotBlank()) {
                bestImageUrl = commonsImg
            }
        }

        // Persist enrichment fields (image, Google rating count, Maps link, price level, contact info)
        db.placeDao().updatePlaceEnrichment(
            id = place.id,
            imageUrl = bestImageUrl,
            menuUrl = place.menuUrl,
            googleRatingCount = googleRatingCount,
            googleMapsUri = googleMapsUri,
            priceLevel = priceLevel,
            website = discoveredWebsite,
            openingHours = discoveredHours,
            phone = discoveredPhone,
            address = discoveredAddress
        )

        // Persist deduplicated reviews cleanly by sourceType
        val dedupedNewReviews = MenuAndReviewEnricher.deduplicateReviews(collectedReviews)
        if (dedupedNewReviews.isNotEmpty()) {
            dedupedNewReviews.map { it.sourceType }.distinct().forEach { srcType ->
                db.reviewDao().clearForSourceType(place.id, srcType)
            }
            db.reviewDao().insertAll(dedupedNewReviews)
        }

        val allReviews = db.reviewDao().getReviewsSnapshot(place.id)

        // 8. If venue website lacked a scrapeable menu, mine explicitly mentioned dishes from collated reviews
        val finalMenusToPersist = collectedMenus
            .distinctBy { MenuAndReviewEnricher.normalizePlaceName(it.name) }
            .toMutableList()
        if (finalMenusToPersist.size < 2 && place.category == "FOOD" && allReviews.isNotEmpty()) {
            val existingNames = finalMenusToPersist.map { MenuAndReviewEnricher.normalizePlaceName(it.name) }.toSet()
            val mined = MenuAndReviewEnricher.mineDishesFromReviews(allReviews, place.category, specs)
                .filterNot { MenuAndReviewEnricher.normalizePlaceName(it.name) in existingNames }
            if (mined.isNotEmpty()) {
                val primaryReviewSource = allReviews.firstOrNull { it.sourceType == "GOOGLE" }?.sourceUrl
                    ?: allReviews.firstOrNull()?.sourceUrl.orEmpty()
                finalMenusToPersist.addAll(
                    mined.map { m ->
                        MenuItemEntity(
                            placeId = place.id,
                            name = m.name,
                            section = m.section,
                            priceText = m.priceText,
                            dietaryTags = m.dietaryTags,
                            sourceUrl = primaryReviewSource,
                            description = m.description,
                            sourceLabel = m.sourceLabel,
                            imageUrl = m.imageUrl
                        )
                    }
                )
                newMenus += mined.size
                log(LogStage.MENU, LogStatus.INFO, place.name, "Mined ${mined.size} dish mention(s) from collated reviews")
            }
        }

        // Persist cleanly (avoid wiping previously cached menus if new run got 0)
        if (finalMenusToPersist.isNotEmpty()) {
            db.menuDao().clearForPlace(place.id)
            db.menuDao().insertAll(finalMenusToPersist)
        }

        val allMenus = db.menuDao().getMenuSnapshot(place.id)
        // Preserve authentic Google ratings instead of overwriting with a small snippet average
        val resolvedRating = when {
            googleRating != null -> googleRating
            place.googleRatingCount > 0 && place.ratingSignal > 0f -> place.ratingSignal
            else -> allReviews.mapNotNull { it.rating }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
                ?: computeSignalFromSentiment(place.ratingSignal, allReviews)
        }
        val bestDesc = allReviews.firstOrNull { it.sourceType == "WIKIPEDIA" }?.text?.take(200)
            ?: allReviews.firstOrNull { it.sourceName == "Google Editorial" }?.text?.take(200)
            ?: place.shortDescription

        db.placeDao().updatePlaceStats(
            id = place.id,
            menuCount = allMenus.size,
            reviewCount = allReviews.size,
            rating = resolvedRating,
            description = bestDesc
        )

        // Automatically summarize this place always
        if (prefs.autoSummarizeAlways) {
            val freshPlace = db.placeDao().getPlaceById(place.id) ?: place
            val summary = llmEngine.summarizePlace(freshPlace, allMenus, allReviews, prefs)
            db.summaryDao().upsertSummary(summary)
        }

        return allMenus.size to allReviews.size
    }

    private fun computeSignalFromSentiment(base: Float, reviews: List<ReviewSnippetEntity>): Float {
        if (reviews.isEmpty()) return base
        val avgSent = reviews.map { it.sentiment }.average().toFloat()
        return (base + (avgSent * 0.45f)).coerceIn(2.8f, 4.95f)
    }

    suspend fun regeneratePlaceSummary(placeId: String) {
        val place = db.placeDao().getPlaceById(placeId) ?: return
        val prefs = prefsRepo.preferencesFlow.first()
        val menus = db.menuDao().getMenuSnapshot(placeId)
        val reviews = db.reviewDao().getReviewsSnapshot(placeId)
        val summary = llmEngine.summarizePlace(place, menus, reviews, prefs)
        db.summaryDao().upsertSummary(summary)
        log(LogStage.LLM, LogStatus.SUCCESS, place.name, "Summarized with ${summary.engineUsed}")
    }

    suspend fun regenerateAreaSummary(areaKey: String? = null, prefsOverride: AppPreferences? = null) {
        val prefs = prefsOverride ?: prefsRepo.preferencesFlow.first()
        val key = areaKey ?: OverpassNominatimClient.makeAreaKey(prefs.centerLat, prefs.centerLon, prefs.radiusKm)
        // Strictly scope LLM/extractive summary to places within the active location radius
        val areaPlaces = getActiveAreaPlacesSnapshot(prefs)
        val areaPlaceIds = areaPlaces.map { it.id }.toSet()
        val areaMenus = if (areaPlaceIds.isEmpty()) emptyList()
        else db.menuDao().getAllMenusSnapshot().filter { it.placeId in areaPlaceIds }
        val areaReviews = if (areaPlaceIds.isEmpty()) emptyList()
        else db.reviewDao().getAllReviewsSnapshot().filter { it.placeId in areaPlaceIds }
        val summary = llmEngine.summarizeArea(key, prefs.centerLabel, areaPlaces, areaMenus, areaReviews, prefs)
        db.summaryDao().upsertSummary(summary)
        log(LogStage.LLM, LogStatus.INFO, prefs.centerLabel, "Updated auto-summary for ${areaPlaces.size} local spots (${summary.engineUsed})")
    }

    suspend fun cacheCurrentAreaOffline(): Result<CachedAreaEntity> {
        val prefs = prefsRepo.preferencesFlow.first()
        if (networkStatus.value.effectiveOffline) {
            return Result.failure(IllegalStateException("Disable Offline Mode to download map tiles."))
        }
        val box = OsmTileCacheHelper.boundingBoxForRadius(prefs.centerLat, prefs.centerLon, prefs.radiusKm)
        val estTiles = OsmTileCacheHelper.estimateTileCount(box, prefs.cacheMinZoom, prefs.cacheMaxZoom)
        val areaKey = OverpassNominatimClient.makeAreaKey(prefs.centerLat, prefs.centerLon, prefs.radiusKm)
        val placeCount = db.placeDao().getAllPlacesSnapshot().size
        val estMb = (estTiles * 22L / 1024f) // avg ~22KB per OSM raster tile

        val entity = CachedAreaEntity(
            areaKey = areaKey,
            label = prefs.centerLabel,
            centerLat = prefs.centerLat,
            centerLon = prefs.centerLon,
            radiusKm = prefs.radiusKm,
            minLat = box.latSouth,
            maxLat = box.latNorth,
            minLon = box.lonWest,
            maxLon = box.lonEast,
            minZoom = prefs.cacheMinZoom,
            maxZoom = prefs.cacheMaxZoom,
            tileCount = estTiles,
            estimatedSizeMb = estMb,
            placeCount = placeCount,
            status = AreaCacheStatus.DOWNLOADING.name
        )
        db.cachedAreaDao().upsert(entity)
        _tileCacheProgress.value = TileCacheProgress(
            isDownloading = true,
            areaLabel = prefs.centerLabel,
            tilesDone = 0,
            tilesTotal = estTiles,
            statusText = "Downloading $estTiles map tiles for ${prefs.centerLabel}..."
        )

        withContext(Dispatchers.Main) {
            OsmTileCacheHelper.downloadTilesForArea(
                context = context,
                box = box,
                minZoom = prefs.cacheMinZoom,
                maxZoom = prefs.cacheMaxZoom,
                onProgress = { done, total ->
                    _tileCacheProgress.update {
                        it.copy(
                            tilesDone = done,
                            tilesTotal = total,
                            statusText = "Caching tiles ($done / $total)"
                        )
                    }
                },
                onComplete = { errors ->
                    val status = if (errors == 0) AreaCacheStatus.READY else AreaCacheStatus.PARTIAL
                    scope.launch {
                        db.cachedAreaDao().upsert(entity.copy(status = status.name, lastRefreshedAt = System.currentTimeMillis()))
                        log(
                            LogStage.CACHE,
                            if (errors == 0) LogStatus.SUCCESS else LogStatus.WARNING,
                            prefs.centerLabel,
                            if (errors == 0) "Cached $estTiles tiles offline" else "Cached with $errors tile error(s)"
                        )
                    }
                    _tileCacheProgress.value = TileCacheProgress(
                        isDownloading = false,
                        areaLabel = prefs.centerLabel,
                        tilesDone = estTiles,
                        tilesTotal = estTiles,
                        failedTiles = errors,
                        statusText = if (errors == 0) "Area ready offline!" else "Cached ($errors errors)"
                    )
                }
            )
        }
        return Result.success(entity)
    }

    suspend fun deleteCachedArea(areaKey: String) {
        db.cachedAreaDao().deleteByKey(areaKey)
    }

    suspend fun clearAllCache() {
        db.placeDao().clearAllUnsaved()
        db.summaryDao().clearAll()
        db.cachedAreaDao().clearAll()
        db.scoutLogDao().clearAll()
        OsmTileCacheHelper.clearTileCache(context)
        log(LogStage.CACHE, LogStatus.INFO, "Storage", "Cleared cached areas, tile archive, and logs")
    }

    suspend fun clearLogs() {
        db.scoutLogDao().clearAll()
    }

    // --- Multi-Day Offline Trip Itinerary Planner ---
    suspend fun ensureDefaultTrip(): Long {
        val existing = db.tripDao().getAllTripsSnapshot()
        if (existing.isNotEmpty()) return existing.first().id
        val prefs = prefsRepo.preferencesFlow.first()
        val cal = java.util.Calendar.getInstance()
        val utc = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH))
        }
        return db.tripDao().insertTrip(
            TripEntity(
                title = "${prefs.centerLabel} Trip",
                areaLabel = prefs.centerLabel,
                startDateEpochDay = utc.timeInMillis / 86_400_000L,
                dayCount = 3
            )
        )
    }

    suspend fun createTrip(
        title: String,
        areaLabel: String,
        startDateEpochDay: Long,
        dayCount: Int,
        notes: String = ""
    ): Long {
        val id = db.tripDao().insertTrip(
            TripEntity(
                title = title.trim().ifBlank { "$areaLabel Trip" },
                areaLabel = areaLabel.trim().ifBlank { "Travel Plan" },
                startDateEpochDay = startDateEpochDay,
                dayCount = dayCount.coerceIn(1, 21),
                notes = notes.trim()
            )
        )
        log(LogStage.CACHE, LogStatus.INFO, title, "Created $dayCount-day offline itinerary")
        return id
    }

    suspend fun updateTrip(
        tripId: Long,
        title: String,
        areaLabel: String,
        startDateEpochDay: Long,
        dayCount: Int,
        notes: String = ""
    ) {
        val safeDays = dayCount.coerceIn(1, 21)
        db.tripDao().updateTrip(tripId, title.trim(), areaLabel.trim(), startDateEpochDay, safeDays, notes.trim())
        // Reschedule reminders if start date changed
        val trip = db.tripDao().getTripById(tripId) ?: return
        db.itineraryDao().getItemsForTripSnapshot(tripId).forEach { item ->
            syncReminderForItem(trip, item)
        }
    }

    suspend fun addDayToTrip(tripId: Long): Int {
        val trip = db.tripDao().getTripById(tripId) ?: return 1
        val nextDays = (trip.dayCount + 1).coerceAtMost(21)
        db.tripDao().updateDayCount(tripId, nextDays)
        return nextDays
    }

    suspend fun deleteTrip(tripId: Long) {
        val items = db.itineraryDao().getItemsForTripSnapshot(tripId)
        items.forEach { ItineraryReminderScheduler.cancelReminder(context, it.id) }
        db.packingDao().clearForTrip(tripId)
        db.expenseDao().clearForTrip(tripId)
        db.travelNoteDao().clearForTrip(tripId)
        db.tripDao().deleteTrip(tripId)
    }

    // --- Category-Based Smart Packing List ---
    suspend fun addPackingItem(
        tripId: Long,
        category: String,
        name: String,
        quantity: Int = 1,
        isEssential: Boolean = false,
        notes: String = "",
        existingId: Long = 0L
    ): Long {
        return db.packingDao().upsert(
            PackingItemEntity(
                id = existingId,
                tripId = tripId,
                category = category,
                name = name.trim(),
                quantity = quantity.coerceIn(1, 99),
                isEssential = isEssential,
                notes = notes.trim()
            )
        )
    }

    suspend fun togglePackingItem(id: Long, packed: Boolean) {
        db.packingDao().setPacked(id, packed)
    }

    suspend fun updatePackingQuantity(id: Long, quantity: Int) {
        db.packingDao().setQuantity(id, quantity.coerceIn(1, 99))
    }

    suspend fun togglePackingEssential(id: Long, essential: Boolean) {
        db.packingDao().setEssential(id, essential)
    }

    suspend fun deletePackingItem(id: Long) {
        db.packingDao().deleteById(id)
    }

    suspend fun resetPackingList(tripId: Long) {
        db.packingDao().resetPackedForTrip(tripId)
    }

    suspend fun clearPackingCategory(tripId: Long, category: String) {
        db.packingDao().clearCategoryForTrip(tripId, category)
    }

    suspend fun applyPackingTemplate(
        tripId: Long,
        template: PackingTemplate,
        replaceExisting: Boolean
    ): Int {
        val dayCount = if (tripId > 0L) db.tripDao().getTripById(tripId)?.dayCount ?: 3 else 3
        if (replaceExisting) {
            db.packingDao().clearForTrip(tripId)
        }
        val existingNames = db.packingDao().getForTripSnapshot(tripId)
            .map { it.name.lowercase() }
            .toSet()
        val generated = PackingCatalog.instantiateTemplate(template, tripId, dayCount)
            .filter { replaceExisting || it.name.lowercase() !in existingNames }
        if (generated.isNotEmpty()) {
            db.packingDao().insertAll(generated)
        }
        log(LogStage.CACHE, LogStatus.INFO, template.title, "Applied ${generated.size} packing items ($dayCount days)")
        return generated.size
    }

    suspend fun formatPackingChecklistText(tripId: Long): String = withContext(Dispatchers.IO) {
        val tripTitle = if (tripId > 0L) db.tripDao().getTripById(tripId)?.title ?: "Trip" else "General Trip"
        val items = db.packingDao().getForTripSnapshot(tripId)
        val grouped = items.groupBy { it.category }
        buildString {
            appendLine("Roam Scout Packing List — $tripTitle")
            appendLine("Packed: ${items.count { it.isPacked }} / ${items.size}")
            appendLine()
            PackingCatalog.categories.forEach { cat ->
                val list = grouped[cat].orEmpty()
                if (list.isNotEmpty()) {
                    appendLine("[$cat]")
                    list.forEach { item ->
                        val mark = if (item.isPacked) "[x]" else "[ ]"
                        val qty = if (item.quantity > 1) " x${item.quantity}" else ""
                        val star = if (item.isEssential) " *" else ""
                        appendLine("  $mark ${item.name}$qty$star")
                    }
                    appendLine()
                }
            }
        }.trim()
    }

    suspend fun scheduleItineraryItem(
        existingId: Long = 0L,
        tripId: Long,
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
    ): Pair<Long, Boolean> {
        val trip = db.tripDao().getTripById(tripId) ?: return 0L to false
        val safeStart = startMinuteOfDay.coerceIn(0, 1410)
        val safeEnd = endMinuteOfDay.coerceAtLeast(safeStart + 15).coerceAtMost(1439)
        val safeDay = dayIndex.coerceIn(1, trip.dayCount)
        val existingDayItems = db.itineraryDao().getItemsForDaySnapshot(tripId, safeDay)
        val triggerAt = if (reminderEnabled) {
            ItineraryReminderScheduler.computeTriggerMillis(
                startDateEpochDay = trip.startDateEpochDay,
                dayIndex = safeDay,
                startMinuteOfDay = safeStart,
                minutesBefore = reminderMinutesBefore
            )
        } else 0L

        val item = ItineraryItemEntity(
            id = existingId,
            tripId = tripId,
            dayIndex = safeDay,
            placeId = placeId,
            title = title.trim(),
            category = category,
            subType = subType,
            startMinuteOfDay = safeStart,
            endMinuteOfDay = safeEnd,
            notes = notes.trim(),
            reminderEnabled = reminderEnabled,
            reminderMinutesBefore = reminderMinutesBefore.coerceIn(0, 240),
            reminderTriggerAtMillis = triggerAt,
            sortOrder = existingDayItems.size,
            isCompleted = if (existingId != 0L) db.itineraryDao().getItemById(existingId)?.isCompleted ?: false else false
        )
        val id = db.itineraryDao().upsertItem(item)
        // Auto-save linked place for offline resilience
        if (!placeId.isNullOrBlank()) {
            db.placeDao().setSaved(placeId, true)
        }
        val scheduled = syncReminderForItem(trip, item.copy(id = id))
        return id to scheduled
    }

    private fun syncReminderForItem(trip: TripEntity, item: ItineraryItemEntity): Boolean {
        if (!item.reminderEnabled) {
            ItineraryReminderScheduler.cancelReminder(context, item.id)
            return false
        }
        val triggerAt = ItineraryReminderScheduler.computeTriggerMillis(
            startDateEpochDay = trip.startDateEpochDay,
            dayIndex = item.dayIndex,
            startMinuteOfDay = item.startMinuteOfDay,
            minutesBefore = item.reminderMinutesBefore
        )
        val hour = item.startMinuteOfDay / 60
        val min = item.startMinuteOfDay % 60
        val timeLabel = String.format(Locale.US, "%02d:%02d", hour, min)
        val subtitle = "Day ${item.dayIndex} at $timeLabel${if (item.notes.isNotBlank()) " · ${item.notes}" else ""}"
        return ItineraryReminderScheduler.scheduleReminder(
            context = context,
            itemId = item.id,
            title = item.title,
            subtitle = subtitle,
            placeId = item.placeId,
            triggerAtMillis = triggerAt
        )
    }

    suspend fun toggleItineraryCompleted(itemId: Long, completed: Boolean) {
        db.itineraryDao().setCompleted(itemId, completed)
    }

    suspend fun moveItineraryItemToDay(itemId: Long, newDayIndex: Int) {
        val item = db.itineraryDao().getItemById(itemId) ?: return
        val trip = db.tripDao().getTripById(item.tripId) ?: return
        val clampedDay = newDayIndex.coerceIn(1, trip.dayCount)
        db.itineraryDao().moveToDay(itemId, clampedDay)
        syncReminderForItem(trip, item.copy(dayIndex = clampedDay))
    }

    suspend fun shiftItineraryTime(itemId: Long, deltaMinutes: Int) {
        val item = db.itineraryDao().getItemById(itemId) ?: return
        val trip = db.tripDao().getTripById(item.tripId) ?: return
        val duration = (item.endMinuteOfDay - item.startMinuteOfDay).coerceAtLeast(15)
        val newStart = (item.startMinuteOfDay + deltaMinutes).coerceIn(0, 1439 - duration)
        val newEnd = (newStart + duration).coerceAtMost(1439)
        val updated = item.copy(startMinuteOfDay = newStart, endMinuteOfDay = newEnd, updatedAt = System.currentTimeMillis())
        db.itineraryDao().upsertItem(updated)
        syncReminderForItem(trip, updated)
    }

    suspend fun deleteItineraryItem(itemId: Long) {
        ItineraryReminderScheduler.cancelReminder(context, itemId)
        db.itineraryDao().deleteItem(itemId)
    }

    suspend fun exportItineraryJson(): String = withContext(Dispatchers.IO) {
        val prefs = prefsRepo.preferencesFlow.first()
        val saved = db.placeDao().getSavedPlacesSnapshot().ifEmpty { db.placeDao().getAllPlacesSnapshot().take(25) }
        val trips = db.tripDao().getAllTripsSnapshot()
        val items = db.itineraryDao().getAllItemsSnapshot()
        val root = JSONObject()
        root.put("exportedAt", System.currentTimeMillis())
        root.put("areaLabel", prefs.centerLabel)

        val tripsArr = JSONArray()
        trips.forEach { trip ->
            val tObj = JSONObject().apply {
                put("id", trip.id)
                put("title", trip.title)
                put("areaLabel", trip.areaLabel)
                put("startDateEpochDay", trip.startDateEpochDay)
                put("dayCount", trip.dayCount)
            }
            val stopsArr = JSONArray()
            items.filter { it.tripId == trip.id }.forEach { stop ->
                stopsArr.put(
                    JSONObject().apply {
                        put("dayIndex", stop.dayIndex)
                        put("title", stop.title)
                        put("category", stop.category)
                        put("startMinuteOfDay", stop.startMinuteOfDay)
                        put("endMinuteOfDay", stop.endMinuteOfDay)
                        put("notes", stop.notes)
                        put("reminderEnabled", stop.reminderEnabled)
                        put("reminderMinutesBefore", stop.reminderMinutesBefore)
                    }
                )
            }
            tObj.put("stops", stopsArr)
            tripsArr.put(tObj)
        }
        root.put("trips", tripsArr)

        val arr = JSONArray()
        saved.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("category", p.category)
                    put("lat", p.lat)
                    put("lon", p.lon)
                    put("cuisine", p.cuisine)
                    put("website", p.website)
                    put("openingHours", p.openingHours)
                    put("notes", p.shortDescription)
                }
            )
        }
        root.put("savedPlaces", arr)
        root.toString(2)
    }

    suspend fun importModelUri(uri: Uri): Result<String> {
        return llmEngine.importModelFromUri(uri).mapCatching { (path, name) ->
            prefsRepo.setLlmModel(path, name)
            val prefs = prefsRepo.preferencesFlow.first()
            llmEngine.loadModelIfConfigured(prefs)
            name
        }
    }

    suspend fun downloadModelUrl(url: String): Result<String> {
        prefsRepo.setLlmDownloadUrl(url)
        return llmEngine.downloadModelFromUrl(url) { path, name ->
            prefsRepo.setLlmModel(path, name)
            val prefs = prefsRepo.preferencesFlow.first()
            llmEngine.loadModelIfConfigured(prefs)
        }.map { it.second }
    }

    suspend fun removeActiveModel() {
        val prefs = prefsRepo.preferencesFlow.first()
        if (prefs.llmModelPath.isNotBlank()) {
            llmEngine.deleteStoredModel(prefs.llmModelPath)
        }
        llmEngine.unloadModel()
        prefsRepo.setLlmModel("", "")
    }

    // --- Offline Trip Expense Tracker & Local Currency Rates ---
    suspend fun upsertExpense(
        tripId: Long,
        title: String,
        category: String,
        amount: Double,
        currencyCode: String,
        dayIndex: Int,
        notes: String,
        existingId: Long = 0L
    ): Long {
        return db.expenseDao().upsert(
            ExpenseEntity(
                id = existingId,
                tripId = tripId,
                title = title.trim(),
                category = category,
                amount = amount.coerceAtLeast(0.0),
                currencyCode = currencyCode.trim().uppercase(Locale.US).ifBlank { "USD" },
                dayIndex = dayIndex.coerceAtLeast(1),
                notes = notes.trim(),
                spentAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteExpense(id: Long) {
        db.expenseDao().deleteById(id)
    }

    suspend fun saveCurrencyRate(code: String, name: String, symbol: String, unitsPerUsd: Double) {
        val cleanCode = code.trim().uppercase(Locale.US)
        if (cleanCode.length !in 2..5 || unitsPerUsd <= 0.0) return
        db.currencyRateDao().upsert(
            CurrencyRateEntity(
                code = cleanCode,
                name = name.trim().ifBlank { cleanCode },
                symbol = symbol.trim().ifBlank { cleanCode },
                unitsPerUsd = unitsPerUsd,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteCurrencyRate(code: String) {
        val clean = code.trim().uppercase(Locale.US)
        if (clean == "USD") return
        db.currencyRateDao().deleteByCode(clean)
    }

    suspend fun resetDefaultCurrencyRates() {
        db.currencyRateDao().insertAll(ExpenseCatalog.defaultCurrencies)
    }

    suspend fun formatExpensesSummaryText(tripId: Long, homeCurrency: String): String = withContext(Dispatchers.IO) {
        val trip = if (tripId > 0L) db.tripDao().getTripById(tripId) else null
        val expenses = db.expenseDao().getForTripSnapshot(tripId)
        val rates = ExpenseCatalog.rateMap(db.currencyRateDao().getAllSnapshot())
        val sb = StringBuilder()
        sb.appendLine("Roam Scout Expense Summary — ${trip?.title ?: "General Trip"}")
        sb.appendLine("Base currency: $homeCurrency (offline rates)")
        sb.appendLine()
        if (expenses.isEmpty()) {
            sb.appendLine("No expenses recorded yet.")
            return@withContext sb.toString()
        }
        val grandTotal = expenses.sumOf {
            ExpenseCatalog.convert(it.amount, it.currencyCode, homeCurrency, rates)
        }
        sb.appendLine("Total Spend: ${ExpenseCatalog.formatMoney(grandTotal, homeCurrency, rates)} (${expenses.size} entries)")
        sb.appendLine()
        sb.appendLine("By Category:")
        ExpenseCatalog.computeCategoryBreakdown(expenses, homeCurrency, rates).forEach { row ->
            val pct = (row.percentage * 100f).toInt()
            sb.appendLine("- ${row.category}: ${ExpenseCatalog.formatMoney(row.totalInHome, homeCurrency, rates)} ($pct%, ${row.count})")
        }
        sb.appendLine()
        sb.appendLine("Items:")
        expenses.forEach { e ->
            val orig = ExpenseCatalog.formatMoney(e.amount, e.currencyCode, rates)
            val conv = ExpenseCatalog.convert(e.amount, e.currencyCode, homeCurrency, rates)
            val convStr = if (e.currencyCode.equals(homeCurrency, ignoreCase = true)) ""
            else " (~${ExpenseCatalog.formatMoney(conv, homeCurrency, rates)})"
            sb.appendLine("• [Day ${e.dayIndex}] ${e.title} (${e.category}): $orig$convStr")
        }
        sb.toString()
    }

    // --- Offline Quick Notes & Travel Tips ---
    suspend fun upsertTravelNote(
        tripId: Long,
        category: String,
        title: String,
        content: String,
        referenceCode: String,
        isPinned: Boolean,
        existingId: Long = 0L
    ): Long {
        return db.travelNoteDao().upsert(
            TravelNoteEntity(
                id = existingId,
                tripId = tripId,
                category = category,
                title = title.trim(),
                content = content.trim(),
                referenceCode = referenceCode.trim(),
                isPinned = isPinned,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun toggleTravelNotePinned(id: Long, pinned: Boolean) {
        db.travelNoteDao().setPinned(id, pinned)
    }

    suspend fun deleteTravelNote(id: Long) {
        db.travelNoteDao().deleteById(id)
    }

    suspend fun formatTravelNotesText(tripId: Long): String = withContext(Dispatchers.IO) {
        val trip = if (tripId > 0L) db.tripDao().getTripById(tripId) else null
        val notes = db.travelNoteDao().getForTripSnapshot(tripId)
        val sb = StringBuilder()
        sb.appendLine("Roam Scout Travel Notes — ${trip?.title ?: "General Offline Notes"}")
        sb.appendLine()
        if (notes.isEmpty()) {
            sb.appendLine("No notes saved yet.")
            return@withContext sb.toString()
        }
        notes.forEach { n ->
            val pinPrefix = if (n.isPinned) "[PINNED] " else ""
            sb.appendLine("$pinPrefix${n.title} (${n.category})")
            if (n.referenceCode.isNotBlank()) {
                sb.appendLine("Ref / Phone: ${n.referenceCode}")
            }
            if (n.content.isNotBlank()) {
                sb.appendLine(n.content)
            }
            sb.appendLine()
        }
        sb.toString()
    }

    // --- 5-Day Offline-Cached Weather Forecast ---
    suspend fun refreshWeatherForecast(force: Boolean = false): Result<List<WeatherForecastEntity>> {
        val prefs = prefsRepo.preferencesFlow.first()
        val areaKey = WeatherClient.makeWeatherAreaKey(prefs.centerLat, prefs.centerLon)
        val cached = db.weatherForecastDao().getForAreaSnapshot(areaKey)
        val isFresh = cached.isNotEmpty() && (System.currentTimeMillis() - cached.maxOf { it.fetchedAt }) < 3L * 60L * 60L * 1000L

        if (!force && isFresh) return Result.success(cached)
        if (networkStatus.value.effectiveOffline) {
            return if (cached.isNotEmpty()) Result.success(cached)
            else Result.failure(IllegalStateException("Offline mode active — no cached forecast for ${prefs.centerLabel} yet."))
        }

        val res = weatherClient.fetchFiveDayForecast(prefs.centerLat, prefs.centerLon, prefs.centerLabel)
        return res.fold(
            onSuccess = { days ->
                if (days.isNotEmpty()) {
                    db.weatherForecastDao().deleteForArea(areaKey)
                    db.weatherForecastDao().upsertAll(days)
                    log(
                        LogStage.CACHE,
                        LogStatus.SUCCESS,
                        prefs.centerLabel,
                        "Cached 5-day weather forecast (${days.first().conditionLabel})"
                    )
                }
                Result.success(days)
            },
            onFailure = { err ->
                log(
                    LogStage.CACHE,
                    LogStatus.WARNING,
                    prefs.centerLabel,
                    "Weather refresh failed: ${err.message?.take(80)}"
                )
                if (cached.isNotEmpty()) Result.success(cached) else Result.failure(err)
            }
        )
    }

    // --- Tour Mode, Pit Stops, Live Data Lifecycle & Trip Story Studio ---
    fun enabledPitStopCategories(prefs: AppPreferences): Set<String> = buildSet {
        if (prefs.tourShowWashrooms) add("WASHROOM")
        if (prefs.tourShowFuelEv) add("FUEL")
        if (prefs.tourShowRestAreas) add("REST_AREA")
        if (prefs.tourShowShops) add("SHOPPING")
        if (prefs.tourShowMedical) add("MEDICAL")
        if (prefs.tourShowParking) add("PARKING")
    }

    suspend fun discoverPitStopsAround(lat: Double, lon: Double, radiusKm: Double? = null): Result<Int> {
        val prefs = prefsRepo.preferencesFlow.first()
        if (networkStatus.value.effectiveOffline) {
            return Result.failure(IllegalStateException("Offline mode active — showing cached pit stops."))
        }
        val enabled = enabledPitStopCategories(prefs)
        if (enabled.isEmpty()) return Result.success(0)
        val searchRadius = (radiusKm ?: maxOf(prefs.radiusKm, 4.0)).coerceIn(1.0, 12.0)

        val started = System.currentTimeMillis()
        val result = geoClient.discoverPitStops(
            centerLat = lat,
            centerLon = lon,
            radiusKm = searchRadius,
            enabledCategories = enabled,
            timeoutSec = prefs.perSiteTimeoutSec
        )
        return result.fold(
            onSuccess = { (pitStops, source) ->
                val savedIds = db.placeDao().getSavedPlacesSnapshot().map { it.id }.toSet()
                val preserved = pitStops.map { p -> p.copy(isSaved = p.id in savedIds) }
                if (prefs.tourKeepLiveOnly) {
                    db.placeDao().clearAllUnsaved()
                }
                if (preserved.isNotEmpty()) {
                    db.placeDao().upsertPlaces(preserved)
                }
                log(
                    LogStage.TOUR,
                    LogStatus.SUCCESS,
                    source.substringAfter("://").substringBefore('/'),
                    "Scouted ${preserved.size} road-trip pit stop(s) within ${String.format(Locale.US, "%.1f", searchRadius)} km",
                    latencyMs = System.currentTimeMillis() - started
                )
                Result.success(preserved.size)
            },
            onFailure = { err ->
                log(LogStage.TOUR, LogStatus.WARNING, "Pit Stops", "Pit-stop scan failed: ${err.message?.take(80)}")
                Result.failure(err)
            }
        )
    }

    suspend fun clearLiveDiscoveryOnly(): Unit = withContext(Dispatchers.IO) {
        db.placeDao().clearAllUnsaved()
        db.summaryDao().clearAll()
        db.scoutLogDao().clearAll()
        log(
            LogStage.CACHE,
            LogStatus.INFO,
            "Live Data",
            "Cleared temporary live places & summaries. Saved places, plans & recorded tours kept safe."
        )
    }

    suspend fun startTourSession(title: String, startAreaLabel: String): Long = withContext(Dispatchers.IO) {
        val prefs = prefsRepo.preferencesFlow.first()
        val cleanTitle = title.trim().ifBlank { "Tour · $startAreaLabel" }
        val id = db.tourDao().upsertSession(
            TourSessionEntity(
                title = cleanTitle,
                startAreaLabel = startAreaLabel.ifBlank { prefs.centerLabel },
                endAreaLabel = startAreaLabel.ifBlank { prefs.centerLabel },
                startedAt = System.currentTimeMillis(),
                status = "RECORDING"
            )
        )
        log(LogStage.TOUR, LogStatus.INFO, cleanTitle, "Started live tour recording")
        id
    }

    suspend fun recordTourBreadcrumb(
        sessionId: Long,
        lat: Double,
        lon: Double,
        speedMps: Float,
        totalDistanceKm: Double,
        durationMinutes: Int,
        stopCount: Int
    ) = withContext(Dispatchers.IO) {
        db.tourDao().insertPoint(
            TourPointEntity(
                sessionId = sessionId,
                lat = lat,
                lon = lon,
                speedMps = speedMps,
                recordedAt = System.currentTimeMillis()
            )
        )
        val label = prefsRepo.preferencesFlow.first().centerLabel
        db.tourDao().updateSessionProgress(sessionId, totalDistanceKm, durationMinutes, stopCount, label)
    }

    suspend fun logTourMoment(
        sessionId: Long,
        placeId: String?,
        placeName: String,
        category: String,
        subType: String,
        lat: Double,
        lon: Double,
        note: String,
        photoUri: String
    ): Long = withContext(Dispatchers.IO) {
        val id = db.tourDao().upsertMoment(
            TourMomentEntity(
                sessionId = sessionId,
                placeId = placeId,
                placeName = placeName.trim().ifBlank { "Tour Stop" },
                category = category.uppercase(Locale.US),
                subType = subType,
                lat = lat,
                lon = lon,
                note = note.trim(),
                photoUri = photoUri,
                visitedAt = System.currentTimeMillis()
            )
        )
        val session = db.tourDao().getSessionById(sessionId)
        val stops = db.tourDao().getMomentsForSessionSnapshot(sessionId).size
        if (session != null) {
            db.tourDao().updateSessionProgress(
                sessionId,
                session.totalDistanceKm,
                session.durationMinutes,
                stops,
                session.endAreaLabel
            )
        }
        log(LogStage.TOUR, LogStatus.SUCCESS, placeName, "Logged stop in tour story${if (photoUri.isNotBlank()) " with photo" else ""}")
        id
    }

    suspend fun deleteTourMoment(momentId: Long) = withContext(Dispatchers.IO) {
        db.tourDao().deleteMoment(momentId)
    }

    suspend fun finishTourSession(
        sessionId: Long,
        totalDistanceKm: Double,
        durationMinutes: Int,
        autoClearLive: Boolean
    ): TourSessionEntity? = withContext(Dispatchers.IO) {
        val prefs = prefsRepo.preferencesFlow.first()
        val endLabel = reverseGeocodeLabel(prefs.centerLat, prefs.centerLon)
        val stops = db.tourDao().getMomentsForSessionSnapshot(sessionId).size
        db.tourDao().finishSession(
            sessionId = sessionId,
            endedAt = System.currentTimeMillis(),
            distKm = totalDistanceKm,
            durMin = durationMinutes,
            stops = stops,
            endLabel = endLabel
        )
        val session = db.tourDao().getSessionById(sessionId)
        if (session != null) {
            val moments = db.tourDao().getMomentsForSessionSnapshot(sessionId)
            val generated = storyGenerator.generateStoryScript(session, moments, prefs)
            db.tourDao().updateStoryScript(sessionId, generated.script, generated.engineLabel)
            log(LogStage.STORY, LogStatus.SUCCESS, session.title, "Drafted trip story via ${generated.engineLabel}")
        }
        if (autoClearLive) {
            clearLiveDiscoveryOnly()
        }
        db.tourDao().getSessionById(sessionId)
    }

    suspend fun deleteTourSession(sessionId: Long) = withContext(Dispatchers.IO) {
        db.tourDao().deleteSession(sessionId)
    }

    suspend fun generateTourStoryScript(sessionId: Long): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = prefsRepo.preferencesFlow.first()
            val session = db.tourDao().getSessionById(sessionId) ?: error("Tour session not found")
            val moments = db.tourDao().getMomentsForSessionSnapshot(sessionId)
            val generated = storyGenerator.generateStoryScript(session, moments, prefs)
            db.tourDao().updateStoryScript(sessionId, generated.script, generated.engineLabel)
            log(LogStage.STORY, LogStatus.SUCCESS, session.title, "Generated narration script (${generated.engineLabel})")
            generated.engineLabel
        }
    }

    suspend fun saveCustomTourStoryScript(sessionId: Long, script: String) = withContext(Dispatchers.IO) {
        db.tourDao().updateStoryScript(sessionId, script.trim(), "Edited Script")
    }

    suspend fun exportTripCollage(sessionId: Long): Result<java.io.File> = withContext(Dispatchers.IO) {
        val session = db.tourDao().getSessionById(sessionId)
            ?: return@withContext Result.failure(IllegalStateException("Tour session not found"))
        val points = db.tourDao().getPointsForSessionSnapshot(sessionId)
        val moments = db.tourDao().getMomentsForSessionSnapshot(sessionId)
        val res = LocalMediaExporter.renderTripCollagePng(context, session, points, moments)
        res.onSuccess { file ->
            db.tourDao().updateCollagePath(sessionId, file.absolutePath)
            log(LogStage.STORY, LogStatus.SUCCESS, session.title, "Saved trip collage PNG (${file.length() / 1024} KB)")
        }
        res
    }

    suspend fun exportTripVideo(
        sessionId: Long,
        onProgress: (Float, String) -> Unit
    ): Result<java.io.File> = withContext(Dispatchers.IO) {
        val session = db.tourDao().getSessionById(sessionId)
            ?: return@withContext Result.failure(IllegalStateException("Tour session not found"))
        val points = db.tourDao().getPointsForSessionSnapshot(sessionId)
        val moments = db.tourDao().getMomentsForSessionSnapshot(sessionId)
        val res = LocalMediaExporter.renderTripVideoMp4(context, session, points, moments, onProgress)
        res.onSuccess { file ->
            db.tourDao().updateVideoPath(sessionId, file.absolutePath)
            log(LogStage.STORY, LogStatus.SUCCESS, session.title, "Rendered MP4 story video (${file.length() / 1024} KB)")
        }.onFailure { err ->
            log(LogStage.STORY, LogStatus.ERROR, session.title, "Video render failed: ${err.message?.take(90)}")
        }
        res
    }
}
