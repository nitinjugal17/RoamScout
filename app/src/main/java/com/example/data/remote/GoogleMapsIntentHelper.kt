package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class SharedMapsLocation(
    val lat: Double? = null,
    val lon: Double? = null,
    val queryLabel: String? = null,
    val rawUrl: String? = null
)

/**
 * Integrates directly with the user's installed Google Maps app (when present)
 * for viewing pins, launching turn-by-turn directions, and receiving shared
 * pins or "Your location" from Google Maps back into Roam Scout.
 */
object GoogleMapsIntentHelper {
    const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

    private val redirectClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                var req = chain.request()
                var resp = chain.proceed(req)
                var hops = 0
                while (resp.isRedirect && hops < 5) {
                    val loc = resp.header("Location")?.trim().orEmpty()
                    val resolved = req.url.resolve(loc)?.toString().orEmpty()
                    if (resolved.isBlank() || !isAllowedMapsRedirectUrl(resolved)) {
                        return@addInterceptor resp
                    }
                    resp.close()
                    req = req.newBuilder().url(resolved).build()
                    resp = chain.proceed(req)
                    hops++
                }
                resp
            }
            .build()
    }

    fun isGoogleMapsInstalled(context: Context): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(GOOGLE_MAPS_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun openPlaceOrArea(
        context: Context,
        name: String,
        address: String = "",
        lat: Double,
        lon: Double
    ) {
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return
        val label = listOf(name, address).filter { it.isNotBlank() }.joinToString(" ").trim()
        val encodedLabel = Uri.encode(label.ifBlank { name })
        val geoUri = Uri.parse(
            String.format(Locale.US, "geo:%.5f,%.5f?q=%.5f,%.5f(%s)", lat, lon, lat, lon, encodedLabel)
        )
        val appIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            setPackage(GOOGLE_MAPS_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching { context.startActivity(appIntent) }.isSuccess
        if (opened) return

        // Fallback to any map handler or Google Maps web URL (include coordinates so ambiguous names still pinpoint correctly)
        val queryParam = if (lat.isFinite() && lon.isFinite()) {
            String.format(Locale.US, "%.5f,%.5f", lat, lon)
        } else encodedLabel
        val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$queryParam")
        val fallback = Intent(Intent.ACTION_VIEW, webUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }

    fun openDirections(
        context: Context,
        name: String,
        lat: Double,
        lon: Double
    ) {
        if (!lat.isFinite() || !lon.isFinite()) return
        val navUri = Uri.parse(String.format(Locale.US, "google.navigation:q=%.5f,%.5f", lat, lon))
        val navIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
            setPackage(GOOGLE_MAPS_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching { context.startActivity(navIntent) }.isSuccess
        if (opened) return

        val webDir = Uri.parse(
            String.format(Locale.US, "https://www.google.com/maps/dir/?api=1&destination=%.5f,%.5f&travelmode=walking", lat, lon)
        )
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, webDir).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun openStreetView(
        context: Context,
        lat: Double,
        lon: Double,
        headingDeg: Int = 0
    ) {
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return
        val h = ((headingDeg % 360) + 360) % 360
        val panoUri = Uri.parse(
            String.format(Locale.US, "google.streetview:cbll=%.6f,%.6f&cbp=1,%d,,0,0", lat, lon, h)
        )
        val appIntent = Intent(Intent.ACTION_VIEW, panoUri).apply {
            setPackage(GOOGLE_MAPS_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching { context.startActivity(appIntent) }.isSuccess
        if (opened) return

        val webPano = Uri.parse(
            String.format(Locale.US, "https://www.google.com/maps/@?api=1&map_action=pano&viewpoint=%.6f,%.6f&heading=%d&pitch=0", lat, lon, h)
        )
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, webPano).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun openGoogleMapsAppForPicking(context: Context): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(GOOGLE_MAPS_PACKAGE)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching { context.startActivity(launchIntent) }.isSuccess
        }
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(web) }.isSuccess
    }

    fun openDeviceLocationSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    suspend fun extractLocationFromIntent(intent: Intent?): SharedMapsLocation? {
        if (intent == null) return null
        val action = intent.action ?: return null

        val rawPayload = when (action) {
            Intent.ACTION_SEND -> if (intent.type?.startsWith("text/") == true) {
                intent.getStringExtra(Intent.EXTRA_TEXT)
            } else null
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        }?.trim().orEmpty()

        if (rawPayload.isBlank()) return null

        // Direct parse first (covers geo:, full maps URLs, raw coordinates)
        parseTextForLocation(rawPayload)?.let { parsed ->
            if (parsed.lat != null && parsed.lon != null) return parsed
        }

        // If payload contains a short Google Maps link (maps.app.goo.gl / goo.gl/maps), resolve redirect
        val urlMatch = Regex("""https?://\S+""").find(rawPayload)?.value
        if (urlMatch != null && isAllowedMapsRedirectUrl(urlMatch)) {
            val resolvedUrl = resolveRedirectUrl(urlMatch)
            if (resolvedUrl != null) {
                parseTextForLocation(resolvedUrl)?.let { parsed ->
                    val label = parsed.queryLabel ?: extractHumanTitleFromShareText(rawPayload)
                    return parsed.copy(queryLabel = label, rawUrl = resolvedUrl)
                }
            }
            val fallbackLabel = extractHumanTitleFromShareText(rawPayload)
            if (!fallbackLabel.isNullOrBlank()) {
                return SharedMapsLocation(queryLabel = fallbackLabel, rawUrl = urlMatch)
            }
        }

        return parseTextForLocation(rawPayload)
    }

    internal fun isAllowedMapsRedirectUrl(rawUrl: String): Boolean {
        val uri = runCatching { java.net.URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!"https".equals(uri.scheme, ignoreCase = true)) return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        val path = uri.rawPath.orEmpty().lowercase(Locale.US)
        if (host == "maps.app.goo.gl") return true
        if (host == "goo.gl") return path.startsWith("/maps")
        val isGoogleDomain = host == "google.com" ||
            host == "www.google.com" ||
            host == "maps.google.com" ||
            Regex("""^(maps\.|www\.)?google\.[a-z]{2,3}(\.[a-z]{2})?$""").matches(host)
        if (!isGoogleDomain) return false
        return host.startsWith("maps.") || path.startsWith("/maps")
    }

    private suspend fun resolveRedirectUrl(shortUrl: String): String? = withContext(Dispatchers.IO) {
        if (!isAllowedMapsRedirectUrl(shortUrl)) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url(shortUrl)
                .header("User-Agent", OverpassNominatimClient.USER_AGENT)
                .get()
                .build()
            redirectClient.newCall(req).execute().use { resp ->
                val finalUrl = resp.request.url
                if (!finalUrl.isHttps) return@use null
                val finalStr = finalUrl.toString()
                if (isAllowedMapsRedirectUrl(finalStr)) finalStr else null
            }
        }.getOrNull()
    }

    internal fun parseTextForLocation(raw: String): SharedMapsLocation? {
        val text = raw.trim()

        // 1. geo:lat,lon?q=lat,lon(Label) or geo:0,0?q=lat,lon(Label)
        val geoMatch = Regex("""geo:(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)(?:\?[^#\s]*)?""", RegexOption.IGNORE_CASE).find(text)
        if (geoMatch != null) {
            val baseLat = geoMatch.groupValues[1].toDoubleOrNull()
            val baseLon = geoMatch.groupValues[2].toDoubleOrNull()
            val labelMatch = Regex("""\(([^)]+)\)""").find(text)
            val label = labelMatch?.groupValues?.get(1)?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            val queryCoordMatch = Regex("""[?&]q=(-?\d+(?:\.\d+)?)(?:%2C|,)\s*(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE).find(text)
            val qLat = queryCoordMatch?.groupValues?.get(1)?.toDoubleOrNull()
            val qLon = queryCoordMatch?.groupValues?.get(2)?.toDoubleOrNull()
            // Google Maps frequently shares geo:0,0?q=ACTUAL_LAT,ACTUAL_LON(Name)
            val isNullIsland = baseLat == 0.0 && baseLon == 0.0
            if (isNullIsland && qLat != null && qLon != null && isValidCoord(qLat, qLon)) {
                return SharedMapsLocation(qLat, qLon, label?.takeIf { it.isNotBlank() }, text)
            }
            if (!isNullIsland && baseLat != null && baseLon != null && isValidCoord(baseLat, baseLon)) {
                return SharedMapsLocation(baseLat, baseLon, label?.takeIf { it.isNotBlank() }, text)
            }
            if (!label.isNullOrBlank()) {
                return SharedMapsLocation(null, null, label, text)
            }
        }

        // 2. Place name in /maps/place/<name>/
        val placeName = Regex("""/maps/place/([^/@?]+)""").find(text)?.groupValues?.get(1)
            ?.let { runCatching { URLDecoder.decode(it.replace("+", " "), "UTF-8") }.getOrNull() }
            ?.trim()
            ?.takeIf { it.isNotBlank() }

        // 3. Google Maps !3dLAT!4dLON (exact pin coordinates)
        val bangMatch = Regex("""!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)""").find(text)
        if (bangMatch != null) {
            val lat = bangMatch.groupValues[1].toDoubleOrNull()
            val lon = bangMatch.groupValues[2].toDoubleOrNull()
            if (lat != null && lon != null && isValidCoord(lat, lon)) {
                return SharedMapsLocation(lat, lon, placeName, text)
            }
        }

        // 4. @lat,lon
        val atMatch = Regex("""@(-?\d+\.\d+),(-?\d+\.\d+)""").find(text)
        if (atMatch != null) {
            val lat = atMatch.groupValues[1].toDoubleOrNull()
            val lon = atMatch.groupValues[2].toDoubleOrNull()
            if (lat != null && lon != null && isValidCoord(lat, lon)) {
                return SharedMapsLocation(lat, lon, placeName, text)
            }
        }

        // 5. query=lat,lon / q=lat,lon / ll=lat,lon
        val paramMatch = Regex("""[?&](?:q|query|ll)=(-?\d+\.\d+)(?:%2C|,)\s*(-?\d+\.\d+)""", RegexOption.IGNORE_CASE).find(text)
        if (paramMatch != null) {
            val lat = paramMatch.groupValues[1].toDoubleOrNull()
            val lon = paramMatch.groupValues[2].toDoubleOrNull()
            if (lat != null && lon != null && isValidCoord(lat, lon)) {
                return SharedMapsLocation(lat, lon, placeName ?: extractHumanTitleFromShareText(text), text)
            }
        }

        // 6. Plain lat, lon coordinates anywhere in text
        val plainMatch = Regex("""(-?\d{1,2}\.\d{3,}),\s*(-?\d{1,3}\.\d{3,})""").find(text)
        if (plainMatch != null) {
            val lat = plainMatch.groupValues[1].toDoubleOrNull()
            val lon = plainMatch.groupValues[2].toDoubleOrNull()
            if (lat != null && lon != null && isValidCoord(lat, lon)) {
                return SharedMapsLocation(lat, lon, placeName ?: extractHumanTitleFromShareText(text), text)
            }
        }

        return null
    }

    private fun extractHumanTitleFromShareText(raw: String): String? {
        val withoutUrls = raw.replace(Regex("""https?://\S+"""), "")
            .replace("Dropped pin", "", ignoreCase = true)
            .replace("Shared location", "", ignoreCase = true)
            .lines()
            .map { it.trim() }
            .firstOrNull { it.length in 3..80 && !it.matches(Regex("-?\\d+(\\.\\d+)?,\\s*-?\\d+(\\.\\d+)?")) }
        return withoutUrls?.takeIf { it.isNotBlank() }
    }

    private fun isValidCoord(lat: Double, lon: Double): Boolean {
        return lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0
    }
}
