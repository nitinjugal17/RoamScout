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
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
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

        // Fallback to any map handler or Google Maps web URL
        val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$encodedLabel")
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
        val navUri = Uri.parse(String.format(Locale.US, "google.navigation:q=%.5f,%.5f", lat, lon))
        val navIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
            setPackage(GOOGLE_MAPS_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching { context.startActivity(navIntent) }.isSuccess
        if (opened) return

        val webDir = Uri.parse(
            String.format(Locale.US, "https://www.google.com/maps/dir/?api=1&destination=%.5f,%.5f&destination_place_id=&travelmode=walking", lat, lon)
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
        if (urlMatch != null && (urlMatch.contains("goo.gl") || urlMatch.contains("google.com/maps") || urlMatch.contains("maps.google"))) {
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

    private suspend fun resolveRedirectUrl(shortUrl: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(shortUrl)
                .header("User-Agent", OverpassNominatimClient.USER_AGENT)
                .get()
                .build()
            redirectClient.newCall(req).execute().use { resp ->
                resp.request.url.toString()
            }
        }.getOrNull()
    }

    internal fun parseTextForLocation(raw: String): SharedMapsLocation? {
        val text = raw.trim()

        // 1. geo:lat,lon?q=lat,lon(Label) or geo:lat,lon
        val geoMatch = Regex("""geo:(-?\d+\.\d+),(-?\d+\.\d+)(?:\?[^#\s]*)?""", RegexOption.IGNORE_CASE).find(text)
        if (geoMatch != null) {
            val lat = geoMatch.groupValues[1].toDoubleOrNull()
            val lon = geoMatch.groupValues[2].toDoubleOrNull()
            val labelMatch = Regex("""\(([^)]+)\)""").find(text)
            val label = labelMatch?.groupValues?.get(1)?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            if (lat != null && lon != null && isValidCoord(lat, lon)) {
                return SharedMapsLocation(lat, lon, label?.takeIf { it.isNotBlank() }, text)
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
        return lat in -90.0..90.0 && lon in -180.0..180.0
    }
}
