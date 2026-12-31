package com.example.data.tour

import com.example.data.expense.ExpenseCatalog
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.TollCheckpointEntity
import com.example.data.local.WeatherForecastEntity
import com.example.data.model.AppPreferences
import com.example.data.model.FoodSpecsCatalog
import com.example.data.remote.OverpassNominatimClient
import java.util.Locale
import kotlin.math.roundToInt

enum class SuggestionKind {
    BEST_NOW,
    SAVED_NEXT,
    MEAL_MATCH,
    WEATHER_PICK,
    TOP_SIGHT,
    TOP_STAY,
    PIT_STOP,
    TOLL_AHEAD
}

data class MasterSuggestion(
    val id: String,
    val kind: SuggestionKind,
    val badge: String,
    val title: String,
    val reason: String,
    val category: String,
    val subType: String,
    val lat: Double,
    val lon: Double,
    val distanceKm: Double,
    val etaMinutes: Int,
    val score: Double,
    val isToll: Boolean = false,
    val place: PlaceEntity? = null,
    val toll: TollCheckpointEntity? = null
)

/**
 * Pure-JVM, deterministic Master Suggestions engine.
 * Combines live GPS distance, speed, time of day, weather forecast, active menu/dietary
 * preferences, saved/itinerary stops, upcoming tolls, and authentic ratings (never fabricates).
 */
object MasterSuggestionsEngine {

    private val indoorSubTypes = listOf(
        "museum", "gallery", "mall", "cafe", "coffee", "restaurant", "fast food",
        "food court", "hotel", "hostel", "resort", "library", "cinema", "shopping",
        "temple", "church", "mosque", "bakery"
    )
    private val outdoorSubTypes = listOf(
        "park", "garden", "viewpoint", "beach", "lake", "waterfall", "trail",
        "zoo", "monument", "square", "promenade", "hill", "forest"
    )

    fun buildSuggestions(
        places: List<PlaceEntity>,
        tolls: List<TollCheckpointEntity>,
        originLat: Double,
        originLon: Double,
        speedKmh: Float,
        hourOfDay: Int,
        prefs: AppPreferences,
        weatherToday: WeatherForecastEntity? = null,
        scheduledPlaceIds: Set<String> = emptySet(),
        rates: Map<String, CurrencyRateEntity> = ExpenseCatalog.rateMap(emptyList()),
        maxRadiusKm: Double = 8.0,
        maxSuggestions: Int = 7
    ): List<MasterSuggestion> {
        if (!originLat.isFinite() || !originLon.isFinite()) return emptyList()
        val safeSpeed = if (speedKmh >= 12f && speedKmh.isFinite()) speedKmh.toDouble().coerceAtMost(110.0) else 32.0
        val rainLikely = weatherToday != null && (weatherToday.precipProbPercent >= 50 || !weatherToday.isOutdoorIdeal)
        val isMovingFast = speedKmh >= 20f && speedKmh.isFinite()
        val isBreakfast = hourOfDay in 5..10
        val isLunch = hourOfDay in 11..14
        val isDinner = hourOfDay in 18..22
        val isLateNight = hourOfDay >= 22 || hourOfDay < 5

        val specs = buildSet {
            addAll(prefs.activeFoodSpecs.map { it.lowercase(Locale.ROOT) })
            if (prefs.customFoodKeyword.isNotBlank()) add(prefs.customFoodKeyword.lowercase(Locale.ROOT))
        }
        val cuisines = prefs.preferredCuisines.map { it.lowercase(Locale.ROOT) }.toSet()

        data class ScoredPlace(
            val place: PlaceEntity,
            val distKm: Double,
            val etaMin: Int,
            val score: Double,
            val hasRealRating: Boolean,
            val matchesDiet: Boolean,
            val matchesCuisine: Boolean,
            val isAvoided: Boolean,
            val isIndoor: Boolean,
            val isOutdoor: Boolean
        )

        val candidates = places
            .filter { it.name.isNotBlank() && it.lat.isFinite() && it.lon.isFinite() }
            .mapNotNull { p ->
                val dist = OverpassNominatimClient.distanceKm(originLat, originLon, p.lat, p.lon)
                if (!dist.isFinite() || dist > maxRadiusKm.coerceAtLeast(1.0)) return@mapNotNull null
                val etaMin = ((dist / safeSpeed) * 60.0).roundToInt().coerceAtLeast(1)
                val rawText = "${p.name} ${p.subType} ${p.cuisine} ${p.dietaryTags} ${p.shortDescription}"
                val hay = rawText.lowercase(Locale.ROOT)
                val subLower = p.subType.lowercase(Locale.ROOT)

                val hasRealRating = p.ratingSignal > 0f && (p.googleRatingCount > 0 || p.reviewCount > 0)
                val isAvoided = p.category == "FOOD" && prefs.avoidTags.any { FoodSpecsCatalog.matchesAvoidTag(rawText, it) }
                val matchesDiet = p.category == "FOOD" && specs.any { hay.contains(it) }
                val matchesCuisine = p.category == "FOOD" && cuisines.any { hay.contains(it) }
                val priceMatch = p.category == "FOOD" && when (prefs.pricePreference) {
                    "Budget" -> p.priceLevel in setOf("$", "Free")
                    "Moderate" -> p.priceLevel == "$$"
                    "Fine Dining" -> p.priceLevel in setOf("$$$", "$$$$")
                    else -> false
                }
                val isIndoor = indoorSubTypes.any { subLower.contains(it) } || p.category in setOf("FOOD", "STAY", "SHOPPING")
                val isOutdoor = outdoorSubTypes.any { subLower.contains(it) }

                var score = 100.0 - (dist * 12.0).coerceAtMost(70.0)
                if (hasRealRating) score += p.ratingSignal * 7.5
                if (p.reviewCount > 0) score += (p.reviewCount.coerceAtMost(10) * 1.4)
                if (p.menuCount > 0) score += (p.menuCount.coerceAtMost(8) * 1.2)
                if (p.isSaved) score += 22.0
                if (p.id in scheduledPlaceIds) score += 26.0
                if (matchesDiet) score += 24.0
                if (matchesCuisine) score += 14.0
                if (priceMatch) score += 8.0
                if (isAvoided) score -= 45.0

                // Time-of-day relevance
                if (isBreakfast && (subLower.contains("cafe") || subLower.contains("coffee") || subLower.contains("bakery"))) score += 18.0
                if ((isLunch || isDinner) && p.category == "FOOD") score += 16.0
                if (isLateNight && p.category in setOf("STAY", "FUEL", "MEDICAL")) score += 20.0
                if (!isLateNight && !isLunch && !isDinner && p.category == "TOURIST") score += 12.0

                // Weather relevance
                if (rainLikely) {
                    if (isIndoor) score += 14.0
                    if (isOutdoor) score -= 18.0
                } else if (weatherToday != null && isOutdoor) {
                    score += 12.0
                }

                // Moving-fast road-trip relevance
                if (isMovingFast && p.category in setOf("FUEL", "WASHROOM", "REST_AREA")) {
                    score += 20.0
                }

                ScoredPlace(p, dist, etaMin, score, hasRealRating, matchesDiet, matchesCuisine, isAvoided, isIndoor, isOutdoor)
            }
            .sortedByDescending { it.score }

        val picks = mutableListOf<MasterSuggestion>()
        val usedIds = mutableSetOf<String>()

        fun addPick(sp: ScoredPlace, kind: SuggestionKind, badge: String, reason: String) {
            if (picks.size >= maxSuggestions || sp.place.id in usedIds) return
            usedIds.add(sp.place.id)
            picks.add(
                MasterSuggestion(
                    id = sp.place.id,
                    kind = kind,
                    badge = badge,
                    title = sp.place.name,
                    reason = reason,
                    category = sp.place.category,
                    subType = sp.place.subType,
                    lat = sp.place.lat,
                    lon = sp.place.lon,
                    distanceKm = sp.distKm,
                    etaMinutes = sp.etaMin,
                    score = sp.score,
                    isToll = false,
                    place = sp.place.copy(distanceKm = sp.distKm)
                )
            )
        }

        fun distStr(km: Double): String =
            if (prefs.distanceUnit.name == "MI") String.format(Locale.US, "%.1f mi", km * 0.621371)
            else if (km < 1.0) "${(km * 1000).roundToInt()} m"
            else String.format(Locale.US, "%.1f km", km)

        fun ratingTag(sp: ScoredPlace): String? =
            if (sp.hasRealRating) String.format(Locale.US, "%.1f★", sp.place.ratingSignal) else null

        // 1. Saved / Scheduled Stop Next
        candidates.firstOrNull { it.place.id in scheduledPlaceIds || it.place.isSaved }?.let { sp ->
            val label = if (sp.place.id in scheduledPlaceIds) "On your itinerary" else "Saved bookmark"
            val parts = listOfNotNull(label, ratingTag(sp), distStr(sp.distKm))
            addPick(sp, SuggestionKind.SAVED_NEXT, if (sp.place.id in scheduledPlaceIds) "Planned Next" else "Saved Near", parts.joinToString(" · "))
        }

        // 2. Nearest Toll Ahead (especially important while driving or when tolls exist within 5 km)
        val nearestToll = tolls
            .filter { it.isAutoTrackEnabled && it.lat.isFinite() && it.lon.isFinite() }
            .mapNotNull { t ->
                val d = OverpassNominatimClient.distanceKm(originLat, originLon, t.lat, t.lon)
                if (d.isFinite() && d <= 5.0) t to d else null
            }
            .minByOrNull { it.second }

        if (nearestToll != null && (isMovingFast || nearestToll.second <= 3.0)) {
            val (toll, d) = nearestToll
            val feeFmt = ExpenseCatalog.formatMoney(toll.feeAmount, toll.currencyCode, rates)
            val etaMin = ((d / safeSpeed) * 60.0).roundToInt().coerceAtLeast(1)
            picks.add(
                MasterSuggestion(
                    id = "toll_${toll.id}",
                    kind = SuggestionKind.TOLL_AHEAD,
                    badge = "Toll Ahead",
                    title = toll.name,
                    reason = "${if (toll.isEstimated) "Est." else "Exact"} $feeFmt · ${distStr(d)}",
                    category = "TOLL",
                    subType = toll.tollType,
                    lat = toll.lat,
                    lon = toll.lon,
                    distanceKm = d,
                    etaMinutes = etaMin,
                    score = 95.0 - d * 5.0,
                    isToll = true,
                    toll = toll
                )
            )
            usedIds.add("toll_${toll.id}")
        }

        // 3. Meal / Diet Match
        candidates.firstOrNull {
            it.place.category == "FOOD" && !it.isAvoided && it.place.id !in usedIds && (it.matchesDiet || it.matchesCuisine || isBreakfast || isLunch || isDinner)
        }?.let { sp ->
            val mealLabel = when {
                sp.matchesDiet -> prefs.activeFoodSpecs.firstOrNull() ?: "Diet match"
                sp.matchesCuisine -> prefs.preferredCuisines.firstOrNull() ?: "Favorite cuisine"
                isBreakfast -> "Breakfast pick"
                isLunch -> "Lunch pick"
                isDinner -> "Dinner pick"
                else -> "Top bite"
            }
            val badge = if (sp.matchesDiet) "Diet Match" else if (isBreakfast) "Breakfast" else if (isLunch) "Lunch Pick" else if (isDinner) "Dinner Pick" else "Best Bite"
            addPick(sp, SuggestionKind.MEAL_MATCH, badge, listOfNotNull(mealLabel, ratingTag(sp), distStr(sp.distKm)).joinToString(" · "))
        }

        // 4. Weather-Aware Pick / Top Sight
        if (rainLikely) {
            candidates.firstOrNull { it.isIndoor && it.place.id !in usedIds && !it.isAvoided }?.let { sp ->
                val rainPct = weatherToday?.precipProbPercent ?: 60
                addPick(sp, SuggestionKind.WEATHER_PICK, "Rain-Safe", listOfNotNull("Indoor · ${rainPct}% rain", distStr(sp.distKm)).joinToString(" · "))
            }
        }
        candidates.firstOrNull { it.place.category == "TOURIST" && it.place.id !in usedIds }?.let { sp ->
            val tag = if (!rainLikely && sp.isOutdoor && weatherToday != null) "Great weather" else sp.place.subType
            addPick(sp, SuggestionKind.TOP_SIGHT, "Top Sight", listOfNotNull(tag, ratingTag(sp), distStr(sp.distKm)).joinToString(" · "))
        }

        // 5. Top Stay (when staying nearby or late night)
        candidates.firstOrNull { it.place.category == "STAY" && it.place.id !in usedIds }?.let { sp ->
            addPick(sp, SuggestionKind.TOP_STAY, "Top Stay", listOfNotNull(sp.place.subType, ratingTag(sp), distStr(sp.distKm)).joinToString(" · "))
        }

        // 6. Quick Pit Stop (Fuel / EV / Washroom / Medical)
        candidates.firstOrNull { it.place.category in setOf("FUEL", "WASHROOM", "REST_AREA", "MEDICAL") && it.place.id !in usedIds }?.let { sp ->
            addPick(sp, SuggestionKind.PIT_STOP, "Pit Stop", listOfNotNull(sp.place.subType, distStr(sp.distKm), "~${sp.etaMin}m").joinToString(" · "))
        }

        // 7. Fill remaining slot with overall Best Right Now
        candidates.firstOrNull { !it.isAvoided && it.place.id !in usedIds }?.let { sp ->
            addPick(sp, SuggestionKind.BEST_NOW, "Best Now", listOfNotNull(sp.place.subType, ratingTag(sp), distStr(sp.distKm)).joinToString(" · "))
        }

        return picks.take(maxSuggestions)
    }
}
