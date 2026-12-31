package com.example.data.remote

import android.location.Location
import com.example.data.local.PlaceEntity
import com.example.data.model.ExtractedReview
import com.example.data.model.NominatimSuggestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class OverpassNominatimClient(
    private val httpClient: OkHttpClient = defaultClient()
) {
    private val overpassMirrors = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://overpass.private.coffee/api/interpreter"
    )

    companion object {
        const val USER_AGENT = "RoamScout/1.0 (Android Travel Companion)"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val result = FloatArray(1)
            Location.distanceBetween(lat1, lon1, lat2, lon2, result)
            return result[0] / 1000.0
        }

        fun makeAreaKey(lat: Double, lon: Double, radiusKm: Double): String {
            return String.format(Locale.US, "%.2f_%.2f_%.1f", lat, lon, radiusKm)
        }
    }

    suspend fun searchArea(query: String, langCode: String = "en"): Result<List<NominatimSuggestion>> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val lang = langCode.ifBlank { "en" }
            val url = "https://nominatim.openstreetmap.org/search?q=$encoded&format=jsonv2&limit=6&addressdetails=1&accept-language=$lang"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .header("Accept-Language", lang)
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Area search failed (HTTP ${response.code})")
                }
                val body = response.body?.string().orEmpty()
                val arr = org.json.JSONArray(body)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val display = obj.optString("display_name")
                        val short = obj.optString("name").ifBlank {
                            display.split(",").firstOrNull()?.trim().orEmpty()
                        }
                        add(
                            NominatimSuggestion(
                                displayName = display,
                                shortName = short,
                                lat = obj.optDouble("lat", 0.0),
                                lon = obj.optDouble("lon", 0.0),
                                type = obj.optString("type", "place")
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun reverseGeocode(lat: Double, lon: Double, langCode: String = "en"): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val lang = langCode.ifBlank { "en" }
            val url = String.format(
                Locale.US,
                "https://nominatim.openstreetmap.org/reverse?lat=%.5f&lon=%.5f&format=jsonv2&zoom=13&accept-language=%s",
                lat,
                lon,
                lang
            )
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", lang)
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Reverse geocode HTTP ${response.code}")
                val obj = JSONObject(response.body?.string().orEmpty())
                val addr = obj.optJSONObject("address")
                val neighborhood = addr?.optString("suburb")?.ifBlank { null }
                    ?: addr?.optString("neighbourhood")?.ifBlank { null }
                    ?: addr?.optString("quarter")?.ifBlank { null }
                val city = addr?.optString("city")?.ifBlank { null }
                    ?: addr?.optString("town")?.ifBlank { null }
                    ?: addr?.optString("village")?.ifBlank { null }
                    ?: addr?.optString("county")?.ifBlank { null }
                when {
                    neighborhood != null && city != null -> "$neighborhood, $city"
                    city != null -> city
                    else -> obj.optString("name").ifBlank {
                        String.format(Locale.US, "%.3f, %.3f", lat, lon)
                    }
                }
            }
        }
    }

    suspend fun discoverNearbyPlaces(
        centerLat: Double,
        centerLon: Double,
        radiusKm: Double,
        includeFood: Boolean,
        foodSpecs: Set<String>,
        customFoodKeyword: String,
        timeoutSec: Int
    ): Result<Pair<List<PlaceEntity>, String>> = withContext(Dispatchers.IO) {
        val radiusMeters = (radiusKm * 1000.0).toInt().coerceIn(500, 15000)
        val query = buildOverpassQuery(centerLat, centerLon, radiusMeters, includeFood)
        val areaKey = makeAreaKey(centerLat, centerLon, radiusKm)

        var lastError: Exception? = null
        for (endpoint in overpassMirrors) {
            try {
                val client = httpClient.newBuilder()
                    .readTimeout(timeoutSec.toLong().coerceIn(10, 35), TimeUnit.SECONDS)
                    .build()
                val req = Request.Builder()
                    .url(endpoint)
                    .header("User-Agent", USER_AGENT)
                    .post("data=${URLEncoder.encode(query, "UTF-8")}".toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                    .build()

                client.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Overpass mirror returned HTTP ${response.code}")
                    }
                    val raw = response.body?.string().orEmpty()
                    val places = parseOverpassJson(
                        raw = raw,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        areaKey = areaKey,
                        foodSpecs = foodSpecs,
                        customFoodKeyword = customFoodKeyword
                    )
                    if (places.isNotEmpty()) {
                        return@withContext Result.success(places to endpoint)
                    }
                    // Mirror returned 0 results — continue trying remaining mirrors
                    lastError = IOException("Empty Overpass response from ${endpoint.substringAfter("://").substringBefore('/')}")
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e
            }
        }
        if (lastError?.message?.startsWith("Empty Overpass response") == true) {
            Result.success(emptyList<PlaceEntity>() to overpassMirrors.last())
        } else {
            Result.failure(lastError ?: IOException("All OpenStreetMap Overpass mirrors failed"))
        }
    }

    /**
     * Discovers road-trip pit stops along the current position: washrooms (accessible, baby-change,
     * free/paid, gender-neutral, 24/7), fuel & EV charging stations, rest areas & service plazas,
     * break shops/convenience/supermarkets, pharmacies/clinics, and parking.
     */
    suspend fun discoverPitStops(
        centerLat: Double,
        centerLon: Double,
        radiusKm: Double,
        enabledCategories: Set<String>,
        timeoutSec: Int
    ): Result<Pair<List<PlaceEntity>, String>> = withContext(Dispatchers.IO) {
        if (enabledCategories.isEmpty()) {
            return@withContext Result.success(emptyList<PlaceEntity>() to "disabled")
        }
        val radiusMeters = (radiusKm * 1000.0).toInt().coerceIn(800, 15000)
        val areaKey = makeAreaKey(centerLat, centerLon, radiusKm)
        val query = buildPitStopQuery(centerLat, centerLon, radiusMeters, enabledCategories)

        var lastError: Exception? = null
        for (endpoint in overpassMirrors) {
            try {
                val client = httpClient.newBuilder()
                    .readTimeout(timeoutSec.toLong().coerceIn(10, 35), TimeUnit.SECONDS)
                    .build()
                val req = Request.Builder()
                    .url(endpoint)
                    .header("User-Agent", USER_AGENT)
                    .post("data=${URLEncoder.encode(query, "UTF-8")}".toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                    .build()

                client.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Pit-stop Overpass mirror returned HTTP ${response.code}")
                    }
                    val raw = response.body?.string().orEmpty()
                    val places = parsePitStopsJson(
                        raw = raw,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        areaKey = areaKey
                    )
                    if (places.isNotEmpty()) {
                        return@withContext Result.success(places to endpoint)
                    }
                    lastError = IOException("Empty pit-stop response from ${endpoint.substringAfter("://").substringBefore('/')}")
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e
            }
        }
        if (lastError?.message?.startsWith("Empty pit-stop response") == true) {
            Result.success(emptyList<PlaceEntity>() to overpassMirrors.last())
        } else {
            Result.failure(lastError ?: IOException("All Overpass mirrors failed for pit stops"))
        }
    }

    private fun buildPitStopQuery(
        lat: Double,
        lon: Double,
        radiusMeters: Int,
        enabled: Set<String>
    ): String {
        val clauses = buildList {
            if ("WASHROOM" in enabled) {
                add(String.format(Locale.US, """node["amenity"="toilets"](around:%d,%f,%f);""", radiusMeters, lat, lon))
                add(String.format(Locale.US, """way["amenity"="toilets"](around:%d,%f,%f);""", radiusMeters, lat, lon))
            }
            if ("FUEL" in enabled) {
                add(String.format(Locale.US, """node["amenity"~"^(fuel|charging_station)$"](around:%d,%f,%f);""", radiusMeters, lat, lon))
                add(String.format(Locale.US, """way["amenity"~"^(fuel|charging_station)$"](around:%d,%f,%f);""", radiusMeters, lat, lon))
            }
            if ("REST_AREA" in enabled) {
                add(String.format(Locale.US, """node["highway"~"^(rest_area|services)$"](around:%d,%f,%f);""", radiusMeters, lat, lon))
                add(String.format(Locale.US, """way["highway"~"^(rest_area|services)$"](around:%d,%f,%f);""", radiusMeters, lat, lon))
                add(String.format(Locale.US, """node["tourism"="picnic_site"](around:%d,%f,%f);""", radiusMeters, lat, lon))
            }
            if ("SHOPPING" in enabled) {
                add(String.format(Locale.US, """node["shop"~"^(convenience|supermarket|bakery|department_store)$"]["name"](around:%d,%f,%f);""", radiusMeters, lat, lon))
            }
            if ("MEDICAL" in enabled) {
                add(String.format(Locale.US, """node["amenity"~"^(pharmacy|clinic|hospital)$"]["name"](around:%d,%f,%f);""", radiusMeters, lat, lon))
            }
            if ("PARKING" in enabled) {
                add(String.format(Locale.US, """node["amenity"="parking"](around:%d,%f,%f);""", radiusMeters, lat, lon))
                add(String.format(Locale.US, """way["amenity"="parking"]["name"](around:%d,%f,%f);""", radiusMeters, lat, lon))
            }
        }
        return """
            [out:json][timeout:20];
            (
              ${clauses.joinToString("\n              ")}
            );
            out center tags 120;
        """.trimIndent()
    }

    private fun parsePitStopsJson(
        raw: String,
        centerLat: Double,
        centerLon: Double,
        areaKey: String
    ): List<PlaceEntity> {
        val root = JSONObject(raw)
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val seen = mutableSetOf<String>()
        val results = mutableListOf<PlaceEntity>()

        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val tags = el.optJSONObject("tags") ?: continue
            val lat = when {
                el.has("lat") -> el.optDouble("lat")
                el.optJSONObject("center") != null -> el.getJSONObject("center").optDouble("lat")
                else -> continue
            }
            val lon = when {
                el.has("lon") -> el.optDouble("lon")
                el.optJSONObject("center") != null -> el.getJSONObject("center").optDouble("lon")
                else -> continue
            }

            val amenity = tags.optString("amenity")
            val highway = tags.optString("highway")
            val tourism = tags.optString("tourism")
            val shop = tags.optString("shop")
            val hours = tags.optString("opening_hours")

            val (category, subType, fallbackName) = when {
                amenity == "toilets" -> {
                    val wcType = when {
                        tags.optString("wheelchair") == "yes" -> "Accessible WC"
                        tags.optString("changing_table") == "yes" -> "Family Washroom"
                        tags.optString("unisex") == "yes" -> "All-Gender WC"
                        else -> "Public Washroom"
                    }
                    Triple("WASHROOM", wcType, wcType)
                }
                amenity == "charging_station" -> Triple("FUEL", "EV Charger", "EV Charging Station")
                amenity == "fuel" -> Triple("FUEL", "Fuel Station", "Gas / Fuel Station")
                highway == "services" -> Triple("REST_AREA", "Service Plaza", "Highway Service Plaza")
                highway == "rest_area" -> Triple("REST_AREA", "Rest Area", "Roadside Rest Area")
                tourism == "picnic_site" -> Triple("REST_AREA", "Picnic Stop", "Picnic Break Stop")
                shop.isNotBlank() -> {
                    val label = when (shop) {
                        "convenience" -> "Convenience Store"
                        "supermarket" -> "Supermarket"
                        "bakery" -> "Bakery Stop"
                        else -> "Break Shop"
                    }
                    Triple("SHOPPING", label, label)
                }
                amenity == "pharmacy" -> Triple("MEDICAL", "Pharmacy", "Pharmacy")
                amenity == "clinic" -> Triple("MEDICAL", "Clinic", "Medical Clinic")
                amenity == "hospital" -> Triple("MEDICAL", "Hospital", "Hospital")
                amenity == "parking" -> Triple("PARKING", "Parking", "Parking Lot")
                else -> continue
            }

            val rawName = tags.optString("name").trim()
                .ifBlank { tags.optString("operator").trim().takeIf { it.isNotBlank() }?.let { "$it $fallbackName" } ?: fallbackName }
            val dedupeKey = "${category}_${rawName.lowercase(Locale.US)}_${String.format(Locale.US, "%.3f_%.3f", lat, lon)}"
            if (!seen.add(dedupeKey)) continue

            val pitTags = buildList {
                if (category == "WASHROOM") {
                    when (tags.optString("fee")) {
                        "no" -> add("Free")
                        "yes" -> add("Paid")
                    }
                    if (tags.optString("wheelchair") in listOf("yes", "designated")) add("Wheelchair WC")
                    if (tags.optString("changing_table") == "yes") add("Baby Change")
                    if (tags.optString("unisex") == "yes") add("Gender-Neutral")
                    if (tags.optString("access") == "customers") add("Customers")
                    if (tags.optString("drinkable") == "yes" || tags.optString("drinking_water") == "yes") add("Water")
                }
                if (category == "FUEL") {
                    if (amenity == "charging_station") add("EV Charge")
                    if (tags.optString("fuel:diesel") == "yes") add("Diesel")
                    if (tags.optString("fuel:octane_95") == "yes" || tags.optString("fuel:gasoline") == "yes") add("Petrol")
                    if (tags.optString("shop") == "yes" || tags.optString("convenience") == "yes") add("Mini-Mart")
                    if (tags.optString("toilets") == "yes") add("Has WC")
                }
                if (category == "REST_AREA") {
                    if (tags.optString("toilets") == "yes") add("Has WC")
                    if (tags.optString("picnic_table") == "yes") add("Picnic Tables")
                    if (tags.optString("drinking_water") == "yes") add("Water")
                }
                if (category == "PARKING") {
                    when (tags.optString("fee")) {
                        "no" -> add("Free Parking")
                        "yes" -> add("Paid")
                    }
                    if (tags.optString("supervised") == "yes") add("Guarded")
                    if (tags.optString("park_ride") == "yes") add("Park & Ride")
                }
                if (hours.contains("24/7")) add("24/7")
            }.distinct()

            val street = tags.optString("addr:street")
            val house = tags.optString("addr:housenumber")
            val city = tags.optString("addr:city")
            val address = listOfNotNull(
                "$house $street".trim().ifBlank { null },
                city.ifBlank { null }
            ).joinToString(", ")

            val dist = distanceKm(centerLat, centerLon, lat, lon)
            val desc = buildString {
                append(subType)
                if (pitTags.isNotEmpty()) append(" · ${pitTags.joinToString(" · ")}")
                else append(" · Road-trip pit stop")
            }

            val idPrefix = "${el.optString("type")}_${el.optLong("id")}"
            results.add(
                PlaceEntity(
                    id = "pit_${idPrefix}",
                    name = rawName,
                    category = category,
                    subType = subType,
                    lat = lat,
                    lon = lon,
                    distanceKm = dist,
                    cuisine = "",
                    dietaryTags = pitTags.joinToString(","),
                    address = address,
                    openingHours = hours,
                    website = normalizeUrl(tags.optString("website").ifBlank { tags.optString("contact:website") }),
                    wikipediaTitle = "",
                    phone = tags.optString("phone").ifBlank { tags.optString("contact:phone") },
                    ratingSignal = if (pitTags.size >= 2) 4.4f else 4.0f,
                    reviewCount = 0,
                    menuCount = 0,
                    shortDescription = desc,
                    isSaved = false,
                    areaKey = areaKey
                )
            )
        }

        // Balance across pit-stop categories, closest first
        return results
            .groupBy { it.category }
            .flatMap { (_, list) -> list.sortedBy { it.distanceKm }.take(12) }
            .sortedBy { it.distanceKm }
            .take(55)
    }

    /**
     * Resilient fallback discovery using Wikipedia GeoSearch API so changing location anywhere
     * on Earth returns real nearby landmarks even if Overpass mirrors rate-limit or fail.
     */
    suspend fun discoverViaWikipediaGeoSearch(
        centerLat: Double,
        centerLon: Double,
        radiusKm: Double,
        areaKey: String,
        langCode: String = "en"
    ): Result<List<PlaceEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val radiusMeters = (radiusKm * 1000.0).toInt().coerceIn(500, 10000)
            val safeLang = langCode.lowercase(Locale.US).take(2).takeIf { it.matches(Regex("[a-z]{2}")) } ?: "en"
            val hosts = listOf(safeLang, "en").distinct()
            var lastErr: Exception? = null

            for (hostLang in hosts) {
                try {
                    val url = String.format(
                        Locale.US,
                        "https://%s.wikipedia.org/w/api.php?action=query&generator=geosearch&ggscoord=%.5f|%.5f&ggsradius=%d&ggslimit=25&prop=pageimages|coordinates|description&piprop=thumbnail&pithumbsize=640&format=json",
                        hostLang,
                        centerLat,
                        centerLon,
                        radiusMeters
                    )
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/json")
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) throw IOException("Wikipedia GeoSearch HTTP ${resp.code}")
                        val root = JSONObject(resp.body?.string().orEmpty())
                        val pagesObj = root.optJSONObject("query")?.optJSONObject("pages")
                            ?: return@use emptyList<PlaceEntity>()
                        val keys = pagesObj.keys()
                        val parsed = buildList {
                            while (keys.hasNext()) {
                                val obj = pagesObj.optJSONObject(keys.next()) ?: continue
                                val pageId = obj.optLong("pageid", 0L)
                                val title = obj.optString("title").trim()
                                val coord = obj.optJSONArray("coordinates")?.optJSONObject(0) ?: continue
                                val lat = coord.optDouble("lat", Double.NaN)
                                val lon = coord.optDouble("lon", Double.NaN)
                                if (pageId == 0L || title.isBlank() || lat.isNaN() || lon.isNaN()) continue
                                val dist = distanceKm(centerLat, centerLon, lat, lon)
                                val thumb = obj.optJSONObject("thumbnail")?.optString("source")?.trim().orEmpty()
                                val wikiDesc = obj.optString("description").trim()
                                val lower = title.lowercase(Locale.US)
                                val isFood = listOf("restaurant", "café", "cafe", "bakery", "market", "bistro", "diner", "pub", "brewery", "ramen", "pizza", "food")
                                    .any { lower.contains(it) }
                                add(
                                    PlaceEntity(
                                        id = "wiki_${hostLang}_$pageId",
                                        name = title,
                                        category = if (isFood) "FOOD" else "TOURIST",
                                        subType = if (isFood) "Dining Landmark" else "Landmark",
                                        lat = lat,
                                        lon = lon,
                                        distanceKm = dist,
                                        cuisine = "",
                                        dietaryTags = "",
                                        address = "",
                                        openingHours = "",
                                        website = "https://$hostLang.wikipedia.org/?curid=$pageId",
                                        wikipediaTitle = title,
                                        phone = "",
                                        ratingSignal = 4.2f,
                                        reviewCount = 0,
                                        menuCount = 0,
                                        shortDescription = wikiDesc.ifBlank {
                                            "Landmark near center (${String.format(Locale.US, "%.1f", dist)} km away)"
                                        },
                                        isSaved = false,
                                        areaKey = areaKey,
                                        imageUrl = thumb
                                    )
                                )
                            }
                        }
                        if (parsed.isNotEmpty()) return@withContext Result.success(parsed)
                    }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    lastErr = e
                }
            }
            if (lastErr != null) throw lastErr else emptyList()
        }
    }

    private fun buildOverpassQuery(
        lat: Double,
        lon: Double,
        radiusMeters: Int,
        includeFood: Boolean
    ): String {
        val foodPart = if (includeFood) {
            """
            node["amenity"~"^(restaurant|cafe|bakery|fast_food|food_court|pub|bar)$"]["name"](around:$radiusMeters,$lat,$lon);
            way["amenity"~"^(restaurant|cafe|bakery|fast_food|food_court|pub|bar)$"]["name"](around:$radiusMeters,$lat,$lon);
            """.trimIndent()
        } else ""

        return String.format(
            Locale.US,
            """
            [out:json][timeout:20];
            (
              node["tourism"~"^(attraction|museum|viewpoint|gallery|artwork|theme_park)$"]["name"](around:%d,%f,%f);
              way["tourism"~"^(attraction|museum|viewpoint|gallery|artwork|theme_park)$"]["name"](around:%d,%f,%f);
              node["historic"~"^(monument|memorial|castle|ruins|archaeological_site)$"]["name"](around:%d,%f,%f);
              way["leisure"~"^(park|garden|nature_reserve)$"]["name"](around:%d,%f,%f);
              %s
            );
            out center tags 120;
            """.trimIndent(),
            radiusMeters, lat, lon,
            radiusMeters, lat, lon,
            radiusMeters, lat, lon,
            radiusMeters, lat, lon,
            foodPart
        )
    }

    private fun parseOverpassJson(
        raw: String,
        centerLat: Double,
        centerLon: Double,
        areaKey: String,
        foodSpecs: Set<String>,
        customFoodKeyword: String
    ): List<PlaceEntity> {
        val root = JSONObject(raw)
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val seenNames = mutableSetOf<String>()
        val results = mutableListOf<PlaceEntity>()

        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val tags = el.optJSONObject("tags") ?: continue
            val name = tags.optString("name").trim()
            if (name.length < 2) continue
            val normalizedKey = name.lowercase(Locale.US)
            if (!seenNames.add(normalizedKey)) continue

            val lat = when {
                el.has("lat") -> el.optDouble("lat")
                el.optJSONObject("center") != null -> el.getJSONObject("center").optDouble("lat")
                else -> continue
            }
            val lon = when {
                el.has("lon") -> el.optDouble("lon")
                el.optJSONObject("center") != null -> el.getJSONObject("center").optDouble("lon")
                else -> continue
            }

            val amenity = tags.optString("amenity")
            val tourism = tags.optString("tourism")
            val historic = tags.optString("historic")
            val leisure = tags.optString("leisure")

            val isFood = amenity in setOf("restaurant", "cafe", "bakery", "fast_food", "food_court", "pub", "bar")
            val category = if (isFood) "FOOD" else "TOURIST"
            val subType = when {
                isFood -> amenity.replace('_', ' ').replaceFirstChar { it.uppercase() }
                tourism.isNotBlank() -> tourism.replace('_', ' ').replaceFirstChar { it.uppercase() }
                historic.isNotBlank() -> historic.replace('_', ' ').replaceFirstChar { it.uppercase() }
                leisure.isNotBlank() -> leisure.replace('_', ' ').replaceFirstChar { it.uppercase() }
                else -> "Landmark"
            }

            val cuisine = tags.optString("cuisine")
                .replace(';', ',')
                .split(',')
                .map { it.trim().replace('_', ' ') }
                .filter { it.isNotBlank() }
                .joinToString(", ") { it.replaceFirstChar { c -> c.uppercase() } }

            val dietary = buildList {
                if (tags.optString("diet:vegetarian") in listOf("yes", "only")) add("Vegetarian")
                if (tags.optString("diet:vegan") in listOf("yes", "only")) add("Vegan")
                if (tags.optString("diet:halal") in listOf("yes", "only")) add("Halal")
                if (tags.optString("diet:gluten_free") in listOf("yes", "only")) add("Gluten-Free")
                if (amenity == "cafe" || amenity == "bakery") add("Café & Bakery")
                if (amenity == "fast_food") add("Street Food")
                val hours = tags.optString("opening_hours").lowercase(Locale.US)
                if (hours.contains("24/7") || hours.contains("23:") || hours.contains("00:") || hours.contains("02:")) {
                    add("Late Night")
                }
            }.distinct()

            val street = tags.optString("addr:street")
            val house = tags.optString("addr:housenumber")
            val city = tags.optString("addr:city")
            val address = listOfNotNull(
                "$house $street".trim().ifBlank { null },
                city.ifBlank { null }
            ).joinToString(", ")

            val website = tags.optString("website")
                .ifBlank { tags.optString("contact:website") }
            val menuUrlRaw = tags.optString("menu:url")
                .ifBlank { tags.optString("contact:menu") }
            val osmImageRaw = tags.optString("image").trim()
            val osmImageUrl = if (osmImageRaw.startsWith("https://") && MenuAndReviewEnricher.isLikelyPhotoUrl(osmImageRaw)) osmImageRaw else ""
            val wikiRaw = tags.optString("wikipedia")
            val wikiTitle = wikiRaw.substringAfter(":", wikiRaw).trim()
            val phone = tags.optString("phone").ifBlank { tags.optString("contact:phone") }
            val openingHours = tags.optString("opening_hours")
            val desc = tags.optString("description")
                .ifBlank {
                    buildString {
                        append(subType)
                        if (cuisine.isNotBlank()) append(" · $cuisine")
                        if (dietary.isNotEmpty()) append(" · ${dietary.joinToString(", ")}")
                    }
                }

            val dist = distanceKm(centerLat, centerLon, lat, lon)
            // Deterministic metadata completeness signal (no fake random ratings)
            val signalScore = computeCompletenessSignal(
                hasWebsite = website.isNotBlank() || menuUrlRaw.isNotBlank(),
                hasWiki = wikiTitle.isNotBlank(),
                hasHours = openingHours.isNotBlank(),
                hasCuisine = cuisine.isNotBlank(),
                hasDescription = tags.optString("description").isNotBlank(),
                matchesSpec = matchesFoodSpecs(name, cuisine, dietary, desc, foodSpecs, customFoodKeyword)
            )

            results.add(
                PlaceEntity(
                    id = "${el.optString("type")}_${el.optLong("id")}",
                    name = name,
                    category = category,
                    subType = subType,
                    lat = lat,
                    lon = lon,
                    distanceKm = dist,
                    cuisine = cuisine,
                    dietaryTags = dietary.joinToString(","),
                    address = address,
                    openingHours = openingHours,
                    website = normalizeUrl(website.ifBlank { menuUrlRaw }),
                    wikipediaTitle = wikiTitle,
                    phone = phone,
                    ratingSignal = signalScore,
                    reviewCount = 0,
                    menuCount = 0,
                    shortDescription = desc,
                    isSaved = false,
                    areaKey = areaKey,
                    imageUrl = osmImageUrl,
                    menuUrl = normalizeUrl(menuUrlRaw)
                )
            )
        }

        // Keep closest + richest spots (up to 65 total for clean map & fast local caching)
        return results
            .sortedWith(
                compareByDescending<PlaceEntity> { it.website.isNotBlank() || it.wikipediaTitle.isNotBlank() }
                    .thenBy { it.distanceKm }
            )
            .take(65)
    }

    private fun computeCompletenessSignal(
        hasWebsite: Boolean,
        hasWiki: Boolean,
        hasHours: Boolean,
        hasCuisine: Boolean,
        hasDescription: Boolean,
        matchesSpec: Boolean
    ): Float {
        var score = 3.6f
        if (hasWiki) score += 0.5f
        if (hasWebsite) score += 0.3f
        if (hasHours) score += 0.2f
        if (hasCuisine) score += 0.1f
        if (hasDescription) score += 0.15f
        if (matchesSpec) score += 0.1f
        return score.coerceIn(3.5f, 4.95f)
    }

    private fun matchesFoodSpecs(
        name: String,
        cuisine: String,
        dietary: List<String>,
        description: String,
        specs: Set<String>,
        custom: String
    ): Boolean {
        if (specs.isEmpty() && custom.isBlank()) return false
        val hay = "$name $cuisine ${dietary.joinToString(" ")} $description".lowercase(Locale.US)
        val specHit = specs.any { hay.contains(it.lowercase(Locale.US)) }
        val customHit = custom.isNotBlank() && hay.contains(custom.lowercase(Locale.US))
        return specHit || customHit
    }

    private fun normalizeUrl(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed
        else "https://$trimmed"
    }

    suspend fun fetchWikipediaSummary(titleOrQuery: String): Result<ExtractedReview> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = URLEncoder.encode(titleOrQuery.replace(" ", "_"), "UTF-8")
            val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$clean"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Wikipedia HTTP ${resp.code}")
                val obj = JSONObject(resp.body?.string().orEmpty())
                val extract = obj.optString("extract").trim()
                val pageUrl = obj.optJSONObject("content_urls")
                    ?.optJSONObject("mobile")
                    ?.optString("page")
                    ?.ifBlank { url } ?: url
                val imgUrl = obj.optJSONObject("originalimage")?.optString("source")?.trim()
                    ?.takeIf { it.startsWith("https://") }
                    ?: obj.optJSONObject("thumbnail")?.optString("source")?.trim()
                        ?.takeIf { it.startsWith("https://") }
                    ?: ""
                if (extract.isBlank()) throw IOException("Empty Wikipedia extract")
                ExtractedReview(
                    sourceName = "Wikipedia",
                    sourceUrl = pageUrl,
                    text = extract.take(700),
                    rating = null,
                    sentiment = 0.25f,
                    sourceType = "WIKIPEDIA",
                    imageUrl = imgUrl
                )
            }
        }
    }

    /**
     * Batch-resolves real Wikipedia thumbnail photos for up to 25 place names/titles in one request.
     * Returns map of normalizedTitle -> https thumbnail URL.
     */
    suspend fun fetchBatchWikipediaImages(titles: List<String>): Map<String, String> = withContext(Dispatchers.IO) {
        val cleaned = titles.map { it.trim() }.filter { it.length >= 3 }.distinct().take(25)
        if (cleaned.isEmpty()) return@withContext emptyMap()
        runCatching {
            val joined = URLEncoder.encode(cleaned.joinToString("|"), "UTF-8")
            val url = "https://en.wikipedia.org/w/api.php?action=query&titles=$joined&prop=pageimages&piprop=thumbnail&pithumbsize=640&redirects=1&format=json"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyMap()
                val query = JSONObject(resp.body?.string().orEmpty()).optJSONObject("query") ?: return@withContext emptyMap()
                val out = mutableMapOf<String, String>()
                val redirectMap = mutableMapOf<String, String>()
                query.optJSONArray("redirects")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val r = arr.optJSONObject(i) ?: continue
                        redirectMap[r.optString("to")] = r.optString("from")
                    }
                }
                val pages = query.optJSONObject("pages") ?: return@withContext emptyMap()
                val keys = pages.keys()
                while (keys.hasNext()) {
                    val page = pages.optJSONObject(keys.next()) ?: continue
                    val title = page.optString("title")
                    val thumb = page.optJSONObject("thumbnail")?.optString("source")?.trim().orEmpty()
                    if (thumb.startsWith("https://")) {
                        out[MenuAndReviewEnricher.normalizePlaceName(title)] = thumb
                        redirectMap[title]?.let { orig ->
                            out[MenuAndReviewEnricher.normalizePlaceName(orig)] = thumb
                        }
                    }
                }
                out
            }
        }.getOrDefault(emptyMap())
    }

    /**
     * Searches Wikimedia Commons for a real photo when a place has no Wikipedia article or Google Photo.
     */
    suspend fun fetchWikimediaCommonsImage(queryText: String): String = withContext(Dispatchers.IO) {
        if (queryText.trim().length < 3) return@withContext ""
        runCatching {
            val q = URLEncoder.encode(queryText.trim(), "UTF-8")
            val url = "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrnamespace=6&gsrsearch=$q&gsrlimit=3&prop=imageinfo&iiprop=url|mime&iiurlwidth=640&format=json"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext ""
                val pages = JSONObject(resp.body?.string().orEmpty()).optJSONObject("query")?.optJSONObject("pages")
                    ?: return@withContext ""
                val keys = pages.keys()
                while (keys.hasNext()) {
                    val info = pages.optJSONObject(keys.next())?.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                    val mime = info.optString("mime")
                    val thumb = info.optString("thumburl").ifBlank { info.optString("url") }
                    if (mime.startsWith("image/") && !mime.contains("svg") && thumb.startsWith("https://")) {
                        return@withContext thumb
                    }
                }
                ""
            }
        }.getOrDefault("")
    }

    suspend fun fetchWikivoyageSnippet(placeName: String, cityLabel: String): Result<ExtractedReview> =
        withContext(Dispatchers.IO) {
            runCatching {
                val query = URLEncoder.encode("$placeName ${cityLabel.substringBefore(",")}", "UTF-8")
                val url = "https://en.wikivoyage.org/w/api.php?action=query&list=search&srsearch=$query&srlimit=1&format=json"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Wikivoyage HTTP ${resp.code}")
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val results = obj.optJSONObject("query")?.optJSONArray("search")
                    if (results == null || results.length() == 0) {
                        throw IOException("No Wikivoyage match")
                    }
                    val item = results.getJSONObject(0)
                    val title = item.optString("title")
                    val rawSnippet = item.optString("snippet")
                        .replace(Regex("<[^>]+>"), "")
                        .replace("&quot;", "\"")
                        .replace("&#039;", "'")
                        .replace("&amp;", "&")
                        .trim()
                    if (rawSnippet.length < 25) throw IOException("Snippet too short")
                    val pageUrl = "https://en.wikivoyage.org/wiki/${URLEncoder.encode(title.replace(" ", "_"), "UTF-8")}"
                    ExtractedReview(
                        sourceName = "Wikivoyage",
                        sourceUrl = pageUrl,
                        text = "$title: $rawSnippet",
                        rating = null,
                        sentiment = 0.35f,
                        sourceType = "WIKIVOYAGE"
                    )
                }
            }
        }

    suspend fun fetchRedditOrForumDiscovery(placeName: String, city: String): Result<List<ExtractedReview>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanCity = city.substringBefore(",").trim()
                val q = URLEncoder.encode("\"$placeName\" $cleanCity", "UTF-8")
                val url = "https://www.reddit.com/search.json?q=$q&limit=6&sort=relevance&t=all"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "android:com.aistudio.roamscout.rvkptn:v2.0 (by /u/roamscout)")
                    .header("Accept", "application/json")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Community search HTTP ${resp.code}")
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val children = root.optJSONObject("data")?.optJSONArray("children")
                        ?: return@withContext Result.success(emptyList())
                    val list = mutableListOf<ExtractedReview>()
                    for (i in 0 until children.length()) {
                        val data = children.optJSONObject(i)?.optJSONObject("data") ?: continue
                        val title = data.optString("title").trim()
                        val selfText = data.optString("selftext").trim().take(280)
                        val permalink = "https://www.reddit.com${data.optString("permalink")}"
                        val sub = data.optString("subreddit_name_prefixed").ifBlank { "Community" }
                        val author = data.optString("author").takeIf { it.isNotBlank() && it != "[deleted]" }?.let { "u/$it" }.orEmpty()
                        val combined = if (selfText.length > 20) "$title — $selfText" else title
                        if (combined.length > 20 && MenuAndReviewEnricher.isRelevantToPlace(combined, placeName)) {
                            list.add(
                                ExtractedReview(
                                    sourceName = "Reddit ($sub)",
                                    sourceUrl = permalink,
                                    text = combined,
                                    rating = null,
                                    sentiment = estimateSentiment(combined),
                                    authorName = author,
                                    sourceType = "REDDIT"
                                )
                            )
                        }
                        if (list.size >= 4) break
                    }
                    list
                }
            }
        }

    suspend fun fetchWebReviews(placeName: String, city: String, isFood: Boolean): Result<List<ExtractedReview>> =
        MenuAndReviewEnricher.fetchWebReviewsFromSearch(httpClient, placeName, city, isFood)

    private fun estimateSentiment(text: String): Float {
        val lower = text.lowercase(Locale.US)
        val positive = listOf("great", "best", "love", "amazing", "delicious", "worth", "beautiful", "fresh", "friendly", "favorite", "must", "authentic", "cozy", "excellent", "wonderful")
        val negative = listOf("crowded", "expensive", "overpriced", "slow", "skip", "mediocre", "rude", "dirty", "worst", "disappointing", "long wait", "tourist trap", "bland")
        val posCount = positive.count { lower.contains(it) }
        val negCount = negative.count { lower.contains(it) }
        val total = posCount + negCount
        if (total == 0) return 0.1f
        return ((posCount - negCount).toFloat() / total.toFloat()).coerceIn(-1f, 1f)
    }

    fun isSameHostHash(url: String): String {
        val host = runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault("")
        return abs(host.hashCode()).toString(16)
    }
}
