package com.example.data.remote

import com.example.BuildConfig
import com.example.data.local.PlaceEntity
import com.example.data.local.ReviewSnippetEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

data class GooglePlacesResult(
    val places: List<PlaceEntity>,
    val reviews: List<ReviewSnippetEntity>
)

data class GooglePlaceEnrichment(
    val imageUrl: String = "",
    val rating: Float? = null,
    val userRatingCount: Int = 0,
    val websiteUri: String = "",
    val googleMapsUri: String = "",
    val openingHours: String = "",
    val phone: String = "",
    val address: String = "",
    val priceLevel: String = "",
    val reviews: List<ReviewSnippetEntity> = emptyList()
)

/**
 * Optional enrichment client backed by Google Places API (New) v1.
 * Automatically activates when MAPS_API_KEY is configured in AI Studio Secrets.
 * Gracefully returns empty results when unconfigured or offline so existing
 * OpenStreetMap, Wikipedia, Wikivoyage, Reddit, web search, and Obscura pipelines always work.
 */
class GooglePlacesClient(
    private val httpClient: OkHttpClient = OverpassNominatimClient.defaultClient()
) {
    companion object {
        private const val NEARBY_URL = "https://places.googleapis.com/v1/places:searchNearby"
        private const val TEXT_SEARCH_URL = "https://places.googleapis.com/v1/places:searchText"
        private const val FIELD_MASK =
            "places.id,places.displayName,places.location,places.types,places.primaryTypeDisplayName," +
                "places.rating,places.userRatingCount,places.priceLevel,places.formattedAddress,places.editorialSummary," +
                "places.websiteUri,places.googleMapsUri,places.regularOpeningHours.weekdayDescriptions," +
                "places.nationalPhoneNumber,places.reviews,places.photos"

        fun isConfigured(): Boolean {
            val key = runCatching { BuildConfig.MAPS_API_KEY }.getOrDefault("").trim()
            return key.isNotBlank() && !key.startsWith("MY_")
        }

        private fun apiKey(): String = runCatching { BuildConfig.MAPS_API_KEY }.getOrDefault("").trim()

        fun buildPhotoUrl(photoName: String, maxWidthPx: Int = 800): String {
            val key = apiKey()
            if (photoName.isBlank() || key.isBlank()) return ""
            return "https://places.googleapis.com/v1/$photoName/media?maxWidthPx=$maxWidthPx&key=$key"
        }

        private fun formatPriceLevel(raw: String): String = when (raw) {
            "PRICE_LEVEL_FREE" -> "Free"
            "PRICE_LEVEL_INEXPENSIVE" -> "$"
            "PRICE_LEVEL_MODERATE" -> "$$"
            "PRICE_LEVEL_EXPENSIVE" -> "$$$"
            "PRICE_LEVEL_VERY_EXPENSIVE" -> "$$$$"
            else -> ""
        }
    }

    suspend fun discoverNearby(
        centerLat: Double,
        centerLon: Double,
        radiusKm: Double,
        areaKey: String,
        langCode: String,
        foodSpecs: Set<String> = emptySet()
    ): Result<GooglePlacesResult> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.success(GooglePlacesResult(emptyList(), emptyList()))
        }
        runCatching {
            val radiusMeters = (radiusKm * 1000.0).coerceIn(500.0, 20000.0)
            val allPlaces = mutableListOf<PlaceEntity>()
            val allReviews = mutableListOf<ReviewSnippetEntity>()

            val touristBody = JSONObject().apply {
                put("includedTypes", JSONArray(listOf("tourist_attraction", "museum", "art_gallery", "park", "historical_landmark")))
                put("maxResultCount", 20)
                put("languageCode", langCode.ifBlank { "en" })
                put(
                    "locationRestriction",
                    JSONObject().put(
                        "circle",
                        JSONObject()
                            .put("center", JSONObject().put("latitude", centerLat).put("longitude", centerLon))
                            .put("radius", radiusMeters)
                    )
                )
            }

            val foodBody = JSONObject().apply {
                put("includedTypes", JSONArray(listOf("restaurant", "cafe", "bakery", "bar")))
                put("maxResultCount", 20)
                put("languageCode", langCode.ifBlank { "en" })
                put(
                    "locationRestriction",
                    JSONObject().put(
                        "circle",
                        JSONObject()
                            .put("center", JSONObject().put("latitude", centerLat).put("longitude", centerLon))
                            .put("radius", radiusMeters)
                    )
                )
            }

            val touristRes = executeNearbyCall(touristBody, "TOURIST", centerLat, centerLon, areaKey, foodSpecs)
            val foodRes = executeNearbyCall(foodBody, "FOOD", centerLat, centerLon, areaKey, foodSpecs)

            allPlaces.addAll(touristRes.places)
            allReviews.addAll(touristRes.reviews)
            allPlaces.addAll(foodRes.places)
            allReviews.addAll(foodRes.reviews)

            GooglePlacesResult(
                places = allPlaces.distinctBy { it.id },
                reviews = allReviews
            )
        }
    }

    suspend fun fetchGoogleEnrichmentForPlace(
        place: PlaceEntity,
        cityLabel: String,
        langCode: String
    ): Result<GooglePlaceEnrichment?> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.success(null)
        }
        runCatching {
            val payload = JSONObject().apply {
                put("textQuery", "${place.name} ${cityLabel.substringBefore(",")}".trim())
                put("pageSize", 1)
                put("languageCode", langCode.ifBlank { "en" })
                put(
                    "locationBias",
                    JSONObject().put(
                        "circle",
                        JSONObject()
                            .put("center", JSONObject().put("latitude", place.lat).put("longitude", place.lon))
                            .put("radius", 1500.0)
                    )
                )
            }
            val req = Request.Builder()
                .url(TEXT_SEARCH_URL)
                .header("X-Goog-Api-Key", apiKey())
                .header("X-Goog-FieldMask", FIELD_MASK)
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Google Places HTTP ${resp.code}")
                val root = JSONObject(resp.body?.string().orEmpty())
                val arr = root.optJSONArray("places") ?: return@withContext Result.success(null)
                if (arr.length() == 0) return@withContext Result.success(null)
                val obj = arr.getJSONObject(0)
                val photoName = obj.optJSONArray("photos")?.optJSONObject(0)?.optString("name").orEmpty()
                val hoursArr = obj.optJSONObject("regularOpeningHours")?.optJSONArray("weekdayDescriptions")
                val mapsUri = obj.optString("googleMapsUri").trim()
                val editorial = obj.optJSONObject("editorialSummary")?.optString("text")?.trim().orEmpty()
                val rating = obj.optDouble("rating", Double.NaN).takeIf { !it.isNaN() }?.toFloat()?.coerceIn(1f, 5f)
                val revs = buildList {
                    if (editorial.isNotBlank()) {
                        add(
                            ReviewSnippetEntity(
                                placeId = place.id,
                                sourceName = "Google Editorial",
                                sourceUrl = mapsUri.ifBlank { obj.optString("websiteUri") },
                                text = editorial,
                                rating = rating,
                                sentiment = ((rating ?: 4f) - 3.0f) / 2.0f,
                                sourceType = "GOOGLE"
                            )
                        )
                    }
                    addAll(parseReviewsFromPlaceJson(obj, place.id, mapsUri))
                }
                GooglePlaceEnrichment(
                    imageUrl = buildPhotoUrl(photoName),
                    rating = rating,
                    userRatingCount = obj.optInt("userRatingCount", 0),
                    websiteUri = obj.optString("websiteUri").trim(),
                    googleMapsUri = mapsUri,
                    openingHours = if (hoursArr != null && hoursArr.length() > 0) hoursArr.optString(0).trim() else "",
                    phone = obj.optString("nationalPhoneNumber").trim(),
                    address = obj.optString("formattedAddress").trim(),
                    priceLevel = formatPriceLevel(obj.optString("priceLevel")),
                    reviews = revs
                )
            }
        }
    }

    suspend fun fetchGoogleReviewsForPlace(
        place: PlaceEntity,
        cityLabel: String,
        langCode: String
    ): Result<List<ReviewSnippetEntity>> =
        fetchGoogleEnrichmentForPlace(place, cityLabel, langCode).map { it?.reviews.orEmpty() }

    private fun executeNearbyCall(
        payload: JSONObject,
        defaultCategory: String,
        centerLat: Double,
        centerLon: Double,
        areaKey: String,
        foodSpecs: Set<String>
    ): GooglePlacesResult {
        val req = Request.Builder()
            .url(NEARBY_URL)
            .header("X-Goog-Api-Key", apiKey())
            .header("X-Goog-FieldMask", FIELD_MASK)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Google Places HTTP ${resp.code}")
            }
            val root = JSONObject(resp.body?.string().orEmpty())
            val arr = root.optJSONArray("places") ?: return GooglePlacesResult(emptyList(), emptyList())
            val places = mutableListOf<PlaceEntity>()
            val reviews = mutableListOf<ReviewSnippetEntity>()

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val gId = obj.optString("id").trim()
                val name = obj.optJSONObject("displayName")?.optString("text")?.trim().orEmpty()
                val loc = obj.optJSONObject("location") ?: continue
                if (gId.isBlank() || name.isBlank()) continue

                val lat = loc.optDouble("latitude", Double.NaN)
                val lon = loc.optDouble("longitude", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue

                val entityId = "gplace_$gId"
                val typesArr = obj.optJSONArray("types")
                val types = buildList {
                    if (typesArr != null) {
                        for (t in 0 until typesArr.length()) add(typesArr.optString(t))
                    }
                }
                val isFood = defaultCategory == "FOOD" || types.any {
                    it.contains("restaurant") || it.contains("cafe") || it.contains("bakery") || it.contains("bar")
                }
                val subType = obj.optJSONObject("primaryTypeDisplayName")?.optString("text")?.ifBlank { null }
                    ?: if (isFood) "Restaurant" else "Attraction"

                val cuisine = if (isFood) {
                    types.firstOrNull { it.endsWith("_restaurant") }
                        ?.removeSuffix("_restaurant")
                        ?.replace('_', ' ')
                        ?.replaceFirstChar { it.uppercase() }
                        .orEmpty()
                } else ""

                val rating = obj.optDouble("rating", 4.0).toFloat().coerceIn(1.0f, 5.0f)
                val userRatingCount = obj.optInt("userRatingCount", 0)
                val priceLevel = formatPriceLevel(obj.optString("priceLevel"))
                val editorial = obj.optJSONObject("editorialSummary")?.optString("text")?.trim().orEmpty()
                val address = obj.optString("formattedAddress").trim()
                val website = obj.optString("websiteUri").trim()
                val mapsUri = obj.optString("googleMapsUri").trim()
                val phone = obj.optString("nationalPhoneNumber").trim()
                val photoName = obj.optJSONArray("photos")?.optJSONObject(0)?.optString("name").orEmpty()
                val imageUrl = buildPhotoUrl(photoName)
                val hoursArr = obj.optJSONObject("regularOpeningHours")?.optJSONArray("weekdayDescriptions")
                val openingHours = if (hoursArr != null && hoursArr.length() > 0) {
                    hoursArr.optString(0).trim()
                } else ""

                val dist = OverpassNominatimClient.distanceKm(centerLat, centerLon, lat, lon)
                val placeReviews = parseReviewsFromPlaceJson(obj, entityId, fallbackMapsUri = mapsUri)
                if (editorial.isNotBlank()) {
                    reviews.add(
                        ReviewSnippetEntity(
                            placeId = entityId,
                            sourceName = "Google Editorial",
                            sourceUrl = mapsUri.ifBlank { website },
                            text = editorial,
                            rating = rating,
                            sentiment = ((rating - 3.0f) / 2.0f).coerceIn(-1f, 1f),
                            sourceType = "GOOGLE"
                        )
                    )
                }
                reviews.addAll(placeReviews)

                val matchedTags = foodSpecs.filter { spec ->
                    "$name $cuisine $editorial $subType".contains(spec, ignoreCase = true)
                }

                places.add(
                    PlaceEntity(
                        id = entityId,
                        name = name,
                        category = if (isFood) "FOOD" else "TOURIST",
                        subType = subType,
                        lat = lat,
                        lon = lon,
                        distanceKm = dist,
                        cuisine = cuisine,
                        dietaryTags = matchedTags.joinToString(","),
                        address = address,
                        openingHours = openingHours,
                        website = website,
                        wikipediaTitle = "",
                        phone = phone,
                        ratingSignal = rating,
                        reviewCount = placeReviews.size + (if (editorial.isNotBlank()) 1 else 0),
                        menuCount = 0,
                        shortDescription = editorial.ifBlank {
                            buildString {
                                append(subType)
                                if (userRatingCount > 0) append(" · Google ${String.format(Locale.US, "%.1f", rating)} ($userRatingCount)")
                                if (cuisine.isNotBlank()) append(" · $cuisine")
                                if (priceLevel.isNotBlank()) append(" · $priceLevel")
                            }
                        },
                        isSaved = false,
                        areaKey = areaKey,
                        imageUrl = imageUrl,
                        googleRatingCount = userRatingCount,
                        googleMapsUri = mapsUri,
                        priceLevel = priceLevel
                    )
                )
            }
            return GooglePlacesResult(places, reviews)
        }
    }

    private fun parseReviewsFromPlaceJson(
        obj: JSONObject,
        placeId: String,
        fallbackMapsUri: String = ""
    ): List<ReviewSnippetEntity> {
        val mapsUri = obj.optString("googleMapsUri").ifBlank { fallbackMapsUri }
        val arr = obj.optJSONArray("reviews") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length().coerceAtMost(5)) {
                val r = arr.optJSONObject(i) ?: continue
                val text = r.optJSONObject("text")?.optString("text")?.trim()
                    ?: r.optJSONObject("originalText")?.optString("text")?.trim()
                    ?: ""
                if (text.length < 15) continue
                val rating = r.optDouble("rating", 4.0).toFloat().coerceIn(1f, 5f)
                val author = r.optJSONObject("authorAttribution")?.optString("displayName")?.trim().orEmpty()
                val timeDesc = r.optString("relativePublishTimeDescription").trim()
                add(
                    ReviewSnippetEntity(
                        placeId = placeId,
                        sourceName = "Google Reviews",
                        sourceUrl = mapsUri,
                        text = text.take(480),
                        rating = rating,
                        sentiment = ((rating - 3.0f) / 2.0f).coerceIn(-1f, 1f),
                        authorName = author,
                        relativeTime = timeDesc,
                        sourceType = "GOOGLE"
                    )
                )
            }
        }
    }
}
