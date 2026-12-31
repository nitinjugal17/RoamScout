package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.DistanceUnit
import com.example.data.model.LlmBackend
import com.example.data.model.StealthProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.roamDataStore: DataStore<Preferences> by preferencesDataStore(name = "roam_scout_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DISTANCE_UNIT = stringPreferencesKey("distance_unit")
        val CENTER_LAT = doublePreferencesKey("center_lat")
        val CENTER_LON = doublePreferencesKey("center_lon")
        val CENTER_LABEL = stringPreferencesKey("center_label")
        val RADIUS_KM = doublePreferencesKey("radius_km")
        val APPROX_ONLY = booleanPreferencesKey("approx_location_only")
        val AUTO_DISCOVER = booleanPreferencesKey("auto_discover_on_launch")
        val AUTO_SUMMARIZE = booleanPreferencesKey("auto_summarize_always")
        val FOOD_SPECS = stringSetPreferencesKey("active_food_specs")
        val CUSTOM_FOOD_KEYWORD = stringPreferencesKey("custom_food_keyword")
        val AVOID_TAGS = stringSetPreferencesKey("avoid_food_tags")
        val SPICE_PREF = stringPreferencesKey("spice_preference")
        val PRICE_PREF = stringPreferencesKey("price_preference")
        val PREFERRED_CUISINES = stringSetPreferencesKey("preferred_cuisines")
        val MENU_PREFS_PROMPTED = booleanPreferencesKey("menu_prefs_prompted")

        val STEALTH_PROFILE = stringPreferencesKey("stealth_profile")
        val BLOCK_IMAGES_TRACKERS = booleanPreferencesKey("block_images_trackers")
        val ISOLATE_COOKIES = booleanPreferencesKey("isolate_cookies")
        val PER_SITE_TIMEOUT = intPreferencesKey("per_site_timeout_sec")
        val MAX_RETRIES = intPreferencesKey("max_retries")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent_jobs")
        val REMOTE_OBSCURA_ENABLED = booleanPreferencesKey("remote_obscura_enabled")
        val REMOTE_OBSCURA_ENDPOINT = stringPreferencesKey("remote_obscura_endpoint")

        val LLM_MODEL_PATH = stringPreferencesKey("llm_model_path")
        val LLM_MODEL_NAME = stringPreferencesKey("llm_model_name")
        val LLM_BACKEND = stringPreferencesKey("llm_backend")
        val LLM_MAX_TOKENS = intPreferencesKey("llm_max_tokens")
        val LLM_TEMPERATURE = floatPreferencesKey("llm_temperature")
        val LLM_DOWNLOAD_URL = stringPreferencesKey("llm_download_url")

        val TILE_CACHE_QUOTA_MB = intPreferencesKey("tile_cache_quota_mb")
        val CACHE_MIN_ZOOM = intPreferencesKey("cache_min_zoom")
        val CACHE_MAX_ZOOM = intPreferencesKey("cache_max_zoom")
        val HOME_CURRENCY_CODE = stringPreferencesKey("home_currency_code")
        val DAILY_SPENDING_LIMIT = doublePreferencesKey("daily_spending_limit")
        val BASE_LANGUAGE_CODE = stringPreferencesKey("base_language_code")
        val AUTO_TRANSLATE_OBSCURA = booleanPreferencesKey("auto_translate_obscura")

        val TOUR_MODE_ENABLED = booleanPreferencesKey("tour_mode_enabled")
        val TOUR_AUTO_SCAN_KM = doublePreferencesKey("tour_auto_scan_km")
        val TOUR_BREAK_INTERVAL_MIN = intPreferencesKey("tour_break_interval_min")
        val TOUR_KEEP_LIVE_ONLY = booleanPreferencesKey("tour_keep_live_only")
        val TOUR_AUTO_CLEAR_ON_STOP = booleanPreferencesKey("tour_auto_clear_on_stop")
        val TOUR_SHOW_WASHROOMS = booleanPreferencesKey("tour_show_washrooms")
        val TOUR_SHOW_FUEL_EV = booleanPreferencesKey("tour_show_fuel_ev")
        val TOUR_SHOW_REST_AREAS = booleanPreferencesKey("tour_show_rest_areas")
        val TOUR_SHOW_SHOPS = booleanPreferencesKey("tour_show_shops")
        val TOUR_SHOW_MEDICAL = booleanPreferencesKey("tour_show_medical")
        val TOUR_SHOW_PARKING = booleanPreferencesKey("tour_show_parking")
        val OLLAMA_ENDPOINT = stringPreferencesKey("ollama_endpoint")
        val OLLAMA_MODEL_NAME = stringPreferencesKey("ollama_model_name")
        val TOLL_AUTO_ADD = booleanPreferencesKey("toll_auto_add_enabled")
        val TOLL_VEHICLE_CLASS = stringPreferencesKey("toll_vehicle_class")
        val TOLL_TRIGGER_RADIUS_M = intPreferencesKey("toll_trigger_radius_m")
        val TOLL_COOLDOWN_MIN = intPreferencesKey("toll_cooldown_min")
        val TOLL_FALLBACK_FEE_USD = doublePreferencesKey("toll_fallback_fee_usd")
        val TOLL_NOTIFY_APPROACH = booleanPreferencesKey("toll_notify_approach")
    }

    val preferencesFlow: Flow<AppPreferences> = context.roamDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { p ->
            AppPreferences(
                onboardingDone = p[Keys.ONBOARDING_DONE] ?: false,
                offlineMode = p[Keys.OFFLINE_MODE] ?: false,
                themeMode = runCatching { AppThemeMode.valueOf(p[Keys.THEME_MODE] ?: "SYSTEM") }
                    .getOrDefault(AppThemeMode.SYSTEM),
                distanceUnit = runCatching { DistanceUnit.valueOf(p[Keys.DISTANCE_UNIT] ?: "KM") }
                    .getOrDefault(DistanceUnit.KM),
                centerLat = p[Keys.CENTER_LAT] ?: 37.7749,
                centerLon = p[Keys.CENTER_LON] ?: -122.4194,
                centerLabel = p[Keys.CENTER_LABEL] ?: "San Francisco",
                radiusKm = (p[Keys.RADIUS_KM] ?: 3.0).coerceIn(0.5, 15.0),
                approximateLocationOnly = p[Keys.APPROX_ONLY] ?: true,
                autoDiscoverOnLaunch = p[Keys.AUTO_DISCOVER] ?: true,
                autoSummarizeAlways = p[Keys.AUTO_SUMMARIZE] ?: true,
                activeFoodSpecs = p[Keys.FOOD_SPECS] ?: emptySet(),
                customFoodKeyword = p[Keys.CUSTOM_FOOD_KEYWORD] ?: "",
                avoidTags = p[Keys.AVOID_TAGS] ?: emptySet(),
                spicePreference = p[Keys.SPICE_PREF] ?: "Any",
                pricePreference = p[Keys.PRICE_PREF] ?: "Any",
                preferredCuisines = p[Keys.PREFERRED_CUISINES] ?: emptySet(),
                menuPrefsPrompted = p[Keys.MENU_PREFS_PROMPTED] ?: false,
                stealthProfile = runCatching {
                    StealthProfile.valueOf(p[Keys.STEALTH_PROFILE] ?: "MOBILE_CHROME")
                }.getOrDefault(StealthProfile.MOBILE_CHROME),
                blockImagesAndTrackers = p[Keys.BLOCK_IMAGES_TRACKERS] ?: true,
                isolateCookiesPerRun = p[Keys.ISOLATE_COOKIES] ?: true,
                perSiteTimeoutSec = (p[Keys.PER_SITE_TIMEOUT] ?: 15).coerceIn(5, 45),
                maxRetries = (p[Keys.MAX_RETRIES] ?: 2).coerceIn(0, 5),
                maxConcurrentJobs = (p[Keys.MAX_CONCURRENT] ?: 3).coerceIn(1, 6),
                remoteObscuraEnabled = p[Keys.REMOTE_OBSCURA_ENABLED] ?: false,
                remoteObscuraEndpoint = p[Keys.REMOTE_OBSCURA_ENDPOINT] ?: "http://127.0.0.1:3000",
                llmModelPath = p[Keys.LLM_MODEL_PATH] ?: "",
                llmModelName = p[Keys.LLM_MODEL_NAME] ?: "",
                llmBackend = runCatching { LlmBackend.valueOf(p[Keys.LLM_BACKEND] ?: "CPU") }
                    .getOrDefault(LlmBackend.CPU),
                llmMaxTokens = (p[Keys.LLM_MAX_TOKENS] ?: 384).coerceIn(128, 1024),
                llmTemperature = (p[Keys.LLM_TEMPERATURE] ?: 0.35f).coerceIn(0.0f, 1.0f),
                llmDownloadUrl = p[Keys.LLM_DOWNLOAD_URL] ?: "",
                tileCacheQuotaMb = (p[Keys.TILE_CACHE_QUOTA_MB] ?: 500).coerceIn(50, 2000),
                cacheMinZoom = (p[Keys.CACHE_MIN_ZOOM] ?: 12).coerceIn(10, 15),
                cacheMaxZoom = (p[Keys.CACHE_MAX_ZOOM] ?: 15).coerceIn(12, 17),
                homeCurrencyCode = (p[Keys.HOME_CURRENCY_CODE] ?: "USD").uppercase(),
                dailySpendingLimit = (p[Keys.DAILY_SPENDING_LIMIT] ?: 0.0).coerceAtLeast(0.0),
                baseLanguageCode = p[Keys.BASE_LANGUAGE_CODE] ?: "system",
                autoTranslateObscura = p[Keys.AUTO_TRANSLATE_OBSCURA] ?: true,
                tourModeEnabled = p[Keys.TOUR_MODE_ENABLED] ?: false,
                tourAutoScanKm = (p[Keys.TOUR_AUTO_SCAN_KM] ?: 1.0).coerceIn(0.3, 5.0),
                tourBreakIntervalMin = (p[Keys.TOUR_BREAK_INTERVAL_MIN] ?: 90).coerceIn(20, 240),
                tourKeepLiveOnly = p[Keys.TOUR_KEEP_LIVE_ONLY] ?: false,
                tourAutoClearOnStop = p[Keys.TOUR_AUTO_CLEAR_ON_STOP] ?: false,
                tourShowWashrooms = p[Keys.TOUR_SHOW_WASHROOMS] ?: true,
                tourShowFuelEv = p[Keys.TOUR_SHOW_FUEL_EV] ?: true,
                tourShowRestAreas = p[Keys.TOUR_SHOW_REST_AREAS] ?: true,
                tourShowShops = p[Keys.TOUR_SHOW_SHOPS] ?: true,
                tourShowMedical = p[Keys.TOUR_SHOW_MEDICAL] ?: true,
                tourShowParking = p[Keys.TOUR_SHOW_PARKING] ?: true,
                ollamaEndpoint = p[Keys.OLLAMA_ENDPOINT] ?: "",
                ollamaModelName = p[Keys.OLLAMA_MODEL_NAME] ?: "llama3.2:1b",
                tollAutoAddEnabled = p[Keys.TOLL_AUTO_ADD] ?: true,
                tollVehicleClass = p[Keys.TOLL_VEHICLE_CLASS] ?: "CAR",
                tollTriggerRadiusMeters = (p[Keys.TOLL_TRIGGER_RADIUS_M] ?: 180).coerceIn(80, 500),
                tollCooldownMinutes = (p[Keys.TOLL_COOLDOWN_MIN] ?: 15).coerceIn(5, 120),
                tollFallbackFeeUsd = (p[Keys.TOLL_FALLBACK_FEE_USD] ?: 3.50).coerceIn(0.25, 100.0),
                tollNotifyOnApproach = p[Keys.TOLL_NOTIFY_APPROACH] ?: true
            )
        }

    suspend fun setOnboardingDone(done: Boolean) = edit { it[Keys.ONBOARDING_DONE] = done }
    suspend fun setOfflineMode(offline: Boolean) = edit { it[Keys.OFFLINE_MODE] = offline }
    suspend fun setThemeMode(mode: AppThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setDistanceUnit(unit: DistanceUnit) = edit { it[Keys.DISTANCE_UNIT] = unit.name }
    suspend fun setCenter(lat: Double, lon: Double, label: String) = edit {
        if (lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0) {
            it[Keys.CENTER_LAT] = lat
            it[Keys.CENTER_LON] = lon
        }
        it[Keys.CENTER_LABEL] = label
    }
    suspend fun setRadiusKm(km: Double) = edit {
        if (km.isFinite()) it[Keys.RADIUS_KM] = km.coerceIn(0.5, 15.0)
    }
    suspend fun setApproximateOnly(enabled: Boolean) = edit { it[Keys.APPROX_ONLY] = enabled }
    suspend fun setAutoDiscover(enabled: Boolean) = edit { it[Keys.AUTO_DISCOVER] = enabled }
    suspend fun setAutoSummarize(enabled: Boolean) = edit { it[Keys.AUTO_SUMMARIZE] = enabled }

    suspend fun toggleFoodSpec(spec: String) = edit {
        val current = it[Keys.FOOD_SPECS]?.toMutableSet() ?: mutableSetOf()
        if (!current.add(spec)) current.remove(spec)
        it[Keys.FOOD_SPECS] = current
    }

    suspend fun setFoodSpecs(specs: Set<String>) = edit { it[Keys.FOOD_SPECS] = specs }
    suspend fun setCustomFoodKeyword(keyword: String) = edit { it[Keys.CUSTOM_FOOD_KEYWORD] = keyword.trim() }
    suspend fun toggleAvoidTag(tag: String) = edit {
        val current = it[Keys.AVOID_TAGS]?.toMutableSet() ?: mutableSetOf()
        if (!current.add(tag)) current.remove(tag)
        it[Keys.AVOID_TAGS] = current
    }
    suspend fun setAvoidTags(tags: Set<String>) = edit { it[Keys.AVOID_TAGS] = tags }
    suspend fun setSpicePreference(spice: String) = edit { it[Keys.SPICE_PREF] = spice.ifBlank { "Any" } }
    suspend fun setPricePreference(price: String) = edit { it[Keys.PRICE_PREF] = price.ifBlank { "Any" } }
    suspend fun togglePreferredCuisine(cuisine: String) = edit {
        val current = it[Keys.PREFERRED_CUISINES]?.toMutableSet() ?: mutableSetOf()
        if (!current.add(cuisine)) current.remove(cuisine)
        it[Keys.PREFERRED_CUISINES] = current
    }
    suspend fun setPreferredCuisines(cuisines: Set<String>) = edit { it[Keys.PREFERRED_CUISINES] = cuisines }
    suspend fun setMenuPrefsPrompted(prompted: Boolean) = edit { it[Keys.MENU_PREFS_PROMPTED] = prompted }
    suspend fun resetMenuPreferences() = edit {
        it[Keys.FOOD_SPECS] = emptySet()
        it[Keys.CUSTOM_FOOD_KEYWORD] = ""
        it[Keys.AVOID_TAGS] = emptySet()
        it[Keys.SPICE_PREF] = "Any"
        it[Keys.PRICE_PREF] = "Any"
        it[Keys.PREFERRED_CUISINES] = emptySet()
    }

    suspend fun setStealthProfile(profile: StealthProfile) = edit { it[Keys.STEALTH_PROFILE] = profile.name }
    suspend fun setBlockImagesAndTrackers(enabled: Boolean) = edit { it[Keys.BLOCK_IMAGES_TRACKERS] = enabled }
    suspend fun setIsolateCookies(enabled: Boolean) = edit { it[Keys.ISOLATE_COOKIES] = enabled }
    suspend fun setPerSiteTimeout(seconds: Int) = edit { it[Keys.PER_SITE_TIMEOUT] = seconds.coerceIn(5, 45) }
    suspend fun setMaxRetries(retries: Int) = edit { it[Keys.MAX_RETRIES] = retries.coerceIn(0, 5) }
    suspend fun setMaxConcurrentJobs(jobs: Int) = edit { it[Keys.MAX_CONCURRENT] = jobs.coerceIn(1, 6) }
    suspend fun setRemoteObscuraEnabled(enabled: Boolean) = edit { it[Keys.REMOTE_OBSCURA_ENABLED] = enabled }
    suspend fun setRemoteObscuraEndpoint(endpoint: String) = edit { it[Keys.REMOTE_OBSCURA_ENDPOINT] = endpoint.trim() }

    suspend fun setLlmModel(path: String, name: String) = edit {
        it[Keys.LLM_MODEL_PATH] = path
        it[Keys.LLM_MODEL_NAME] = name
    }
    suspend fun setLlmBackend(backend: LlmBackend) = edit { it[Keys.LLM_BACKEND] = backend.name }
    suspend fun setLlmMaxTokens(tokens: Int) = edit { it[Keys.LLM_MAX_TOKENS] = tokens.coerceIn(128, 1024) }
    suspend fun setLlmTemperature(temp: Float) = edit {
        if (temp.isFinite()) it[Keys.LLM_TEMPERATURE] = temp.coerceIn(0f, 1f)
    }
    suspend fun setLlmDownloadUrl(url: String) = edit { it[Keys.LLM_DOWNLOAD_URL] = url.trim() }

    suspend fun setTileCacheQuotaMb(mb: Int) = edit { it[Keys.TILE_CACHE_QUOTA_MB] = mb.coerceIn(50, 2000) }
    suspend fun setCacheZoomRange(minZ: Int, maxZ: Int) = edit {
        val safeMin = minZ.coerceIn(10, 15)
        it[Keys.CACHE_MIN_ZOOM] = safeMin
        it[Keys.CACHE_MAX_ZOOM] = maxZ.coerceIn(safeMin + 1, 17)
    }
    suspend fun setHomeCurrencyCode(code: String) = edit {
        it[Keys.HOME_CURRENCY_CODE] = code.trim().uppercase().ifBlank { "USD" }
    }
    suspend fun setDailySpendingLimit(limit: Double) = edit {
        if (limit.isFinite()) it[Keys.DAILY_SPENDING_LIMIT] = limit.coerceAtLeast(0.0)
    }
    suspend fun setBaseLanguageCode(code: String) = edit {
        it[Keys.BASE_LANGUAGE_CODE] = code.trim().lowercase().ifBlank { "system" }
    }
    suspend fun setAutoTranslateObscura(enabled: Boolean) = edit {
        it[Keys.AUTO_TRANSLATE_OBSCURA] = enabled
    }

    suspend fun setTourModeEnabled(enabled: Boolean) = edit { it[Keys.TOUR_MODE_ENABLED] = enabled }
    suspend fun setTourAutoScanKm(km: Double) = edit {
        if (km.isFinite()) it[Keys.TOUR_AUTO_SCAN_KM] = km.coerceIn(0.3, 5.0)
    }
    suspend fun setTourBreakIntervalMin(min: Int) = edit { it[Keys.TOUR_BREAK_INTERVAL_MIN] = min.coerceIn(20, 240) }
    suspend fun setTourKeepLiveOnly(enabled: Boolean) = edit { it[Keys.TOUR_KEEP_LIVE_ONLY] = enabled }
    suspend fun setTourAutoClearOnStop(enabled: Boolean) = edit { it[Keys.TOUR_AUTO_CLEAR_ON_STOP] = enabled }
    suspend fun setTourShowWashrooms(enabled: Boolean) = edit { it[Keys.TOUR_SHOW_WASHROOMS] = enabled }
    suspend fun setTourShowFuelEv(enabled: Boolean) = edit { it[Keys.TOUR_SHOW_FUEL_EV] = enabled }
    suspend fun setTourShowRestAreas(enabled: Boolean) = edit { it[Keys.TOUR_SHOW_REST_AREAS] = enabled }
    suspend fun setTourShowShops(enabled: Boolean) = edit { it[Keys.TOUR_SHOW_SHOPS] = enabled }
    suspend fun setTourShowMedical(enabled: Boolean) = edit { it[Keys.TOUR_SHOW_MEDICAL] = enabled }
    suspend fun setTourShowParking(enabled: Boolean) = edit { it[Keys.TOUR_SHOW_PARKING] = enabled }
    suspend fun setOllamaConfig(endpoint: String, modelName: String) = edit {
        it[Keys.OLLAMA_ENDPOINT] = endpoint.trim()
        it[Keys.OLLAMA_MODEL_NAME] = modelName.trim().ifBlank { "llama3.2:1b" }
    }
    suspend fun setTollAutoAddEnabled(enabled: Boolean) = edit { it[Keys.TOLL_AUTO_ADD] = enabled }
    suspend fun setTollVehicleClass(code: String) = edit { it[Keys.TOLL_VEHICLE_CLASS] = code.trim().uppercase().ifBlank { "CAR" } }
    suspend fun setTollTriggerRadiusMeters(meters: Int) = edit { it[Keys.TOLL_TRIGGER_RADIUS_M] = meters.coerceIn(80, 500) }
    suspend fun setTollCooldownMinutes(min: Int) = edit { it[Keys.TOLL_COOLDOWN_MIN] = min.coerceIn(5, 120) }
    suspend fun setTollFallbackFeeUsd(amountUsd: Double) = edit {
        if (amountUsd.isFinite()) it[Keys.TOLL_FALLBACK_FEE_USD] = amountUsd.coerceIn(0.25, 100.0)
    }
    suspend fun setTollNotifyOnApproach(enabled: Boolean) = edit { it[Keys.TOLL_NOTIFY_APPROACH] = enabled }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.roamDataStore.edit(block)
    }
}
