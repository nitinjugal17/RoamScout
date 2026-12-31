package com.example.data.model

enum class PlaceCategory {
    TOURIST,
    FOOD,
    WASHROOM,
    FUEL,
    REST_AREA,
    SHOPPING,
    MEDICAL,
    PARKING
}

enum class SummaryEngine(val label: String) {
    MEDIAPIPE_LLM("MediaPipe LLM"),
    EXTRACTIVE_LOCAL("Local Extractive")
}

enum class LogStage(val label: String) {
    DISCOVERY("Discovery"),
    OBSCURA_WEB("Obscura"),
    MENU("Menu"),
    REVIEW("Review"),
    LLM("Local LLM"),
    CACHE("Cache"),
    TOUR("Tour Mode"),
    STORY("Trip Story"),
    TOLL("Toll Tracker")
}

enum class LogStatus {
    SUCCESS,
    INFO,
    WARNING,
    ERROR
}

enum class AreaCacheStatus {
    READY,
    DOWNLOADING,
    PARTIAL,
    ERROR
}

enum class LlmBackend(val label: String) {
    CPU("CPU (Universal)"),
    GPU("GPU (OpenCL)")
}

enum class DistanceUnit(val shortLabel: String) {
    KM("km"),
    MI("mi")
}

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class StealthProfile(val label: String, val userAgent: String) {
    MOBILE_CHROME(
        label = "Mobile Chrome",
        userAgent = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    ),
    DESKTOP_SAFARI(
        label = "Desktop Safari",
        userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15"
    ),
    MINIMAL_READER(
        label = "Minimal Reader",
        userAgent = "Mozilla/5.0 (X11; Linux x86_64; rv:132.0) Gecko/20100101 Firefox/132.0"
    )
}

object FoodSpecsCatalog {
    val presets = listOf(
        "Vegetarian",
        "Vegan",
        "Halal",
        "Kosher",
        "Gluten-Free",
        "Street Food",
        "Budget",
        "Seafood",
        "Spicy",
        "Café & Bakery",
        "Late Night",
        "High Protein"
    )
    val avoidPresets = listOf(
        "No Nuts",
        "No Dairy",
        "No Gluten",
        "No Pork",
        "No Beef",
        "No Shellfish",
        "No Eggs",
        "No Alcohol"
    )
    val spiceLevels = listOf("Any", "Mild", "Medium", "Spicy")
    val priceTiers = listOf("Any", "Budget", "Moderate", "Fine Dining")
    val cuisinePresets = listOf(
        "Italian",
        "Japanese",
        "Indian",
        "Mexican",
        "Thai",
        "Mediterranean",
        "Chinese",
        "French",
        "American",
        "Cafe"
    )

    fun avoidKeywordsFor(tag: String): List<String> = when (tag) {
        "No Nuts" -> listOf("peanut", "peanuts", "almond", "almonds", "cashew", "cashews", "walnut", "walnuts", "pistachio", "hazelnut", "pecan", "macadamia", "nut", "nuts")
        "No Dairy" -> listOf("cheese", "butter", "cream", "milk", "yogurt", "paneer", "parmesan", "mozzarella", "dairy", "ghee")
        "No Gluten" -> listOf("wheat", "bread", "pasta", "noodle", "noodles", "flour", "barley", "croissant", "pizza", "burger", "gluten")
        "No Pork" -> listOf("pork", "bacon", "ham", "prosciutto", "pepperoni", "sausage", "lard", "pancetta", "chorizo")
        "No Beef" -> listOf("beef", "steak", "brisket", "veal", "wagyu", "sirloin", "ribeye")
        "No Shellfish" -> listOf("shrimp", "prawn", "prawns", "crab", "lobster", "oyster", "oysters", "mussel", "mussels", "clam", "clams", "scallop", "scallops", "squid", "calamari")
        "No Eggs" -> listOf("egg", "eggs", "omelet", "omelette", "frittata", "mayo", "mayonnaise", "meringue")
        "No Alcohol" -> listOf("wine", "beer", "vodka", "rum", "whiskey", "bourbon", "sake", "brandy", "cocktail", "prosecco", "gin", "tequila")
        else -> listOf(tag.lowercase(java.util.Locale.ROOT).removePrefix("no ").trim())
    }

    /**
     * Word-boundary allergen matching so "egg" does not flag "eggplant"/"veggie"
     * and "nut" does not flag "donut"/"butternut"/"minute"/"coconut".
     */
    fun matchesAvoidTag(text: String, tag: String): Boolean {
        val lower = text.lowercase(java.util.Locale.ROOT)
        return avoidKeywordsFor(tag).any { kw ->
            if (kw.isBlank()) false
            else Regex("""\b${Regex.escape(kw.trim())}\b""").containsMatchIn(lower)
        }
    }
}

data class AppLanguageOption(
    val code: String,
    val label: String,
    val englishName: String
)

object AppLanguageCatalog {
    val options: List<AppLanguageOption> = listOf(
        AppLanguageOption("system", "System", "System Default"),
        AppLanguageOption("en", "EN", "English"),
        AppLanguageOption("es", "ES", "Spanish"),
        AppLanguageOption("fr", "FR", "French"),
        AppLanguageOption("de", "DE", "German"),
        AppLanguageOption("it", "IT", "Italian"),
        AppLanguageOption("pt", "PT", "Portuguese"),
        AppLanguageOption("ja", "JA", "Japanese"),
        AppLanguageOption("ko", "KO", "Korean"),
        AppLanguageOption("zh", "ZH", "Chinese"),
        AppLanguageOption("hi", "HI", "Hindi"),
        AppLanguageOption("ar", "AR", "Arabic"),
        AppLanguageOption("ru", "RU", "Russian"),
        AppLanguageOption("th", "TH", "Thai")
    )

    fun resolveCode(configured: String): String {
        val clean = configured.trim().lowercase()
        val raw = if (clean.isBlank() || clean == "system") {
            java.util.Locale.getDefault().language.lowercase()
        } else clean
        return raw.substringBefore('-').substringBefore('_').ifBlank { "en" }
    }

    fun displayNameFor(code: String): String {
        val resolved = resolveCode(code)
        return options.firstOrNull { it.code == resolved }?.englishName
            ?: java.util.Locale.forLanguageTag(resolved).getDisplayLanguage(java.util.Locale.ENGLISH)
                .ifBlank { resolved.uppercase() }
    }
}

data class AppPreferences(
    val onboardingDone: Boolean = false,
    val offlineMode: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
    val centerLat: Double = 37.7749,
    val centerLon: Double = -122.4194,
    val centerLabel: String = "San Francisco",
    val radiusKm: Double = 3.0,
    val approximateLocationOnly: Boolean = true,
    val autoDiscoverOnLaunch: Boolean = true,
    val autoSummarizeAlways: Boolean = true,
    val activeFoodSpecs: Set<String> = emptySet(),
    val customFoodKeyword: String = "",
    val avoidTags: Set<String> = emptySet(),
    val spicePreference: String = "Any",
    val pricePreference: String = "Any",
    val preferredCuisines: Set<String> = emptySet(),
    val menuPrefsPrompted: Boolean = false,
    // Obscura Sandbox Runner Settings
    val stealthProfile: StealthProfile = StealthProfile.MOBILE_CHROME,
    val blockImagesAndTrackers: Boolean = true,
    val isolateCookiesPerRun: Boolean = true,
    val perSiteTimeoutSec: Int = 15,
    val maxRetries: Int = 2,
    val maxConcurrentJobs: Int = 3,
    val remoteObscuraEnabled: Boolean = false,
    val remoteObscuraEndpoint: String = "http://127.0.0.1:3000",
    // Local LLM Settings
    val llmModelPath: String = "",
    val llmModelName: String = "",
    val llmBackend: LlmBackend = LlmBackend.CPU,
    val llmMaxTokens: Int = 384,
    val llmTemperature: Float = 0.35f,
    val llmDownloadUrl: String = "",
    // Cache Quota
    val tileCacheQuotaMb: Int = 500,
    val cacheMinZoom: Int = 12,
    val cacheMaxZoom: Int = 15,
    // Expense Tracker
    val homeCurrencyCode: String = "USD",
    val dailySpendingLimit: Double = 0.0,
    // Language & Obscura Translation
    val baseLanguageCode: String = "system",
    val autoTranslateObscura: Boolean = true,
    // Tour Mode & Road-Trip Pit Stops
    val tourModeEnabled: Boolean = false,
    val tourAutoScanKm: Double = 1.0,
    val tourBreakIntervalMin: Int = 90,
    val tourKeepLiveOnly: Boolean = false,
    val tourAutoClearOnStop: Boolean = false,
    val tourShowWashrooms: Boolean = true,
    val tourShowFuelEv: Boolean = true,
    val tourShowRestAreas: Boolean = true,
    val tourShowShops: Boolean = true,
    val tourShowMedical: Boolean = true,
    val tourShowParking: Boolean = true,
    // Optional Local Ollama LLM for Trip Story Narration
    val ollamaEndpoint: String = "",
    val ollamaModelName: String = "llama3.2:1b",
    // Automated Route Toll Tracking & Cost Addition
    val tollAutoAddEnabled: Boolean = true,
    val tollVehicleClass: String = "CAR",
    val tollTriggerRadiusMeters: Int = 180,
    val tollCooldownMinutes: Int = 15,
    val tollFallbackFeeUsd: Double = 3.50,
    val tollNotifyOnApproach: Boolean = true
)

data class NetworkStatus(
    val isConnected: Boolean = true,
    val isMetered: Boolean = false,
    val effectiveOffline: Boolean = false,
    val transportType: String = "Wi-Fi",
    val isForcedOffline: Boolean = false
)

data class ModelStatus(
    val isLoaded: Boolean = false,
    val isLoading: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val activeEngine: SummaryEngine = SummaryEngine.EXTRACTIVE_LOCAL,
    val modelFileName: String = "",
    val modelSizeBytes: Long = 0L,
    val statusMessage: String = "Using fast on-device extractive summarizer",
    val lastError: String? = null,
    val deviceRamMb: Long = 0L,
    val freeStorageMb: Long = 0L
)

data class ScoutProgress(
    val isScanning: Boolean = false,
    val activeTask: String = "",
    val completedJobs: Int = 0,
    val totalJobs: Int = 0,
    val currentUrl: String = "",
    val placesFound: Int = 0,
    val menusExtracted: Int = 0,
    val reviewsCollated: Int = 0
)

data class NominatimSuggestion(
    val displayName: String,
    val shortName: String,
    val lat: Double,
    val lon: Double,
    val type: String
)

data class TileCacheProgress(
    val isDownloading: Boolean = false,
    val areaLabel: String = "",
    val tilesDone: Int = 0,
    val tilesTotal: Int = 0,
    val failedTiles: Int = 0,
    val statusText: String = ""
)

data class ExtractedPageResult(
    val url: String,
    val sourceName: String,
    val title: String,
    val bodyText: String,
    val menuItems: List<ExtractedMenu>,
    val reviews: List<ExtractedReview>,
    val bytesRead: Int,
    val latencyMs: Long,
    val viaRemoteObscura: Boolean = false,
    val imageUrl: String = "",
    val menuPageUrls: List<String> = emptyList()
)

data class ExtractedMenu(
    val name: String,
    val section: String,
    val priceText: String,
    val dietaryTags: String,
    val description: String = "",
    val sourceLabel: String = "Official Menu",
    val imageUrl: String = ""
)

data class ExtractedReview(
    val sourceName: String,
    val sourceUrl: String,
    val text: String,
    val rating: Float?,
    val sentiment: Float,
    val authorName: String = "",
    val relativeTime: String = "",
    val sourceType: String = "WEB",
    val imageUrl: String = ""
)

data class ItineraryExport(
    val exportedAt: Long,
    val areaLabel: String,
    val places: List<ExportedPlace>
)

data class ExportedPlace(
    val id: String,
    val name: String,
    val category: String,
    val lat: Double,
    val lon: Double,
    val cuisine: String,
    val website: String,
    val openingHours: String,
    val notes: String
)
