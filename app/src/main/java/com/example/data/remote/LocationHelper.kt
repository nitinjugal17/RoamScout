package com.example.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import com.example.data.model.NominatimSuggestion
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class SimpleLocation(
    val lat: Double,
    val lon: Double,
    val accuracyMeters: Float,
    val provider: String
)

class LocationHelper(private val context: Context) {

    fun isLocationEnabled(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { lm.isLocationEnabled }.getOrDefault(false)
        } else {
            runCatching {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }.getOrDefault(false)
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun getRecentLocation(approximateOnly: Boolean): SimpleLocation? {
        val fused = runCatching { LocationServices.getFusedLocationProviderClient(context) }.getOrNull()

        if (fused != null) {
            val last = withTimeoutOrNull(4500L) {
                suspendCancellableCoroutine<Location?> { cont ->
                    fused.lastLocation
                        .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                }
            }
            val isFresh = last != null && (System.currentTimeMillis() - last.time) in 0..300_000L
            if (isFresh && last != null) {
                return sanitize(last, approximateOnly, "Fused Cache")
            }

            // Prefer a fresh fix when last location is missing or stale (>5 min)
            val cts = CancellationTokenSource()
            val priority = if (approximateOnly) {
                Priority.PRIORITY_BALANCED_POWER_ACCURACY
            } else {
                Priority.PRIORITY_HIGH_ACCURACY
            }
            val fresh = withTimeoutOrNull(10000L) {
                suspendCancellableCoroutine<Location?> { cont ->
                    cont.invokeOnCancellation { cts.cancel() }
                    fused.getCurrentLocation(priority, cts.token)
                        .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                }
            }
            if (fresh != null) {
                return sanitize(fresh, approximateOnly, "Fused Live")
            }
            if (last != null) {
                return sanitize(last, approximateOnly, "Fused Last")
            }
        }

        // System LocationManager fallback
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = if (approximateOnly) {
            listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        } else {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        }
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull()
            if (loc != null) return sanitize(loc, approximateOnly, p)
        }
        return null
    }

    @Suppress("DEPRECATION")
    suspend fun reverseGeocodeAndroid(lat: Double, lon: Double, langCode: String = "en"): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!Geocoder.isPresent()) return@runCatching null
                val locale = Locale.forLanguageTag(langCode.ifBlank { "en" })
                val geocoder = Geocoder(context, locale)
                val list = geocoder.getFromLocation(lat, lon, 1)
                val addr = list?.firstOrNull() ?: return@runCatching null
                val neighborhood = addr.subLocality?.takeIf { it.isNotBlank() }
                val city = addr.locality?.takeIf { it.isNotBlank() }
                    ?: addr.subAdminArea?.takeIf { it.isNotBlank() }
                    ?: addr.adminArea?.takeIf { it.isNotBlank() }
                when {
                    neighborhood != null && city != null -> "$neighborhood, $city"
                    city != null -> city
                    else -> addr.getAddressLine(0)?.split(",")?.take(2)?.joinToString(",")?.trim()
                }?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }

    @Suppress("DEPRECATION")
    suspend fun searchAreaAndroid(query: String, langCode: String = "en"): List<NominatimSuggestion> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!Geocoder.isPresent()) return@runCatching emptyList()
                val locale = Locale.forLanguageTag(langCode.ifBlank { "en" })
                val geocoder = Geocoder(context, locale)
                val list = geocoder.getFromLocationName(query.trim(), 6).orEmpty()
                list.mapNotNull { addr ->
                    if (!addr.hasLatitude() || !addr.hasLongitude()) return@mapNotNull null
                    val display = addr.getAddressLine(0)
                        ?: listOfNotNull(addr.featureName, addr.locality, addr.countryName).joinToString(", ")
                    val short = addr.locality?.takeIf { it.isNotBlank() }
                        ?: addr.featureName?.takeIf { it.isNotBlank() }
                        ?: display.split(",").firstOrNull()?.trim().orEmpty()
                    if (short.isBlank()) return@mapNotNull null
                    NominatimSuggestion(
                        displayName = display.ifBlank { short },
                        shortName = short,
                        lat = addr.latitude,
                        lon = addr.longitude,
                        type = addr.countryCode?.ifBlank { "place" } ?: "place"
                    )
                }
            }.getOrDefault(emptyList())
        }

    private fun sanitize(location: Location, approximateOnly: Boolean, provider: String): SimpleLocation {
        return if (approximateOnly) {
            // Round to ~1.1km grid so exact home coordinates are never stored/queried when approx mode is enabled
            val lat = kotlin.math.round(location.latitude * 100.0) / 100.0
            val lon = kotlin.math.round(location.longitude * 100.0) / 100.0
            SimpleLocation(lat, lon, maxOf(location.accuracy, 500f), "$provider (Approx)")
        } else {
            SimpleLocation(location.latitude, location.longitude, location.accuracy, provider)
        }
    }
}
