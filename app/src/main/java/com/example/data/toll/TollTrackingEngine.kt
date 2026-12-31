package com.example.data.toll

import com.example.data.expense.ExpenseCatalog
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.TollCheckpointEntity
import java.util.Locale
import kotlin.math.roundToLong

enum class VehicleClass(
    val label: String,
    val multiplier: Double,
    val osmKeys: List<String>
) {
    CAR("Car / Sedan", 1.0, listOf("motorcar", "car")),
    SUV_VAN("SUV / Van", 1.35, listOf("suv", "van", "minivan")),
    MOTORCYCLE("Motorcycle", 0.6, listOf("motorcycle", "moped")),
    TRUCK_RV("Truck / RV", 2.2, listOf("hgv", "truck", "motorhome", "rv")),
    EV_PASS("EV / Pass", 0.85, listOf("ev", "electric"))
}

data class ParsedTollFee(
    val amount: Double,
    val currencyCode: String,
    val isEstimated: Boolean,
    val sourceNote: String
)

data class TollProximityAlert(
    val checkpoint: TollCheckpointEntity,
    val distanceMeters: Double,
    val estimatedFee: Double,
    val currencyCode: String,
    val isApproaching: Boolean,
    val isCrossing: Boolean
)

data class RouteTollEstimate(
    val checkpointsAlongRoute: List<TollCheckpointEntity>,
    val totalInHomeCurrency: Double,
    val homeCurrencyCode: String,
    val verifiedCount: Int,
    val estimatedCount: Int
)

/**
 * Pure, testable toll parsing, geofence hysteresis, deduplication, and route cost estimator.
 * Avoids double-charging during stop-and-go plaza traffic or GPS jitter.
 */
class TollTrackingEngine(
    private var defaultTriggerRadiusMeters: Float = 180f,
    private var cooldownMinutes: Int = 15,
    private var approachRadiusMeters: Float = 2000f
) {
    private val lock = Any()
    private val enteredIds = mutableSetOf<Long>()
    private val approachedIds = mutableSetOf<Long>()
    private val lastCrossedMs = mutableMapOf<Long, Long>()

    fun updateConfig(triggerRadiusMeters: Int, cooldownMin: Int) {
        synchronized(lock) {
            defaultTriggerRadiusMeters = triggerRadiusMeters.toFloat().coerceIn(80f, 500f)
            cooldownMinutes = cooldownMin.coerceIn(5, 120)
        }
    }

    fun resetSessionState() {
        synchronized(lock) {
            enteredIds.clear()
            approachedIds.clear()
            lastCrossedMs.clear()
        }
    }

    fun clearCrossing(checkpointId: Long, previousCrossedAtMs: Long = 0L) {
        synchronized(lock) {
            enteredIds.remove(checkpointId)
            approachedIds.remove(checkpointId)
            if (previousCrossedAtMs > 0L) lastCrossedMs[checkpointId] = previousCrossedAtMs
            else lastCrossedMs.remove(checkpointId)
        }
    }

    fun seedLastCrossed(checkpoints: List<TollCheckpointEntity>) {
        synchronized(lock) {
            checkpoints.forEach { cp ->
                if (cp.lastCrossedAt > 0L) {
                    val prev = lastCrossedMs[cp.id] ?: 0L
                    if (cp.lastCrossedAt > prev) lastCrossedMs[cp.id] = cp.lastCrossedAt
                }
            }
        }
    }

    /**
     * Evaluates a live GPS fix against enabled toll checkpoints.
     * Returns newly triggered approach warnings and/or crossings with hysteresis + cooldown.
     */
    fun evaluateLocation(
        lat: Double,
        lon: Double,
        accuracyMeters: Float?,
        timestampMs: Long,
        checkpoints: List<TollCheckpointEntity>
    ): List<TollProximityAlert> = synchronized(lock) {
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
            return emptyList()
        }
        val allowCrossing = accuracyMeters == null || (accuracyMeters.isFinite() && accuracyMeters <= 120f)
        val cooldownMs = cooldownMinutes * 60_000L
        val alerts = mutableListOf<TollProximityAlert>()

        checkpoints.forEach { cp ->
            if (!cp.isAutoTrackEnabled) return@forEach
            if (!cp.lat.isFinite() || !cp.lon.isFinite()) return@forEach

            val distM = haversineMeters(lat, lon, cp.lat, cp.lon)
            if (!distM.isFinite()) return@forEach

            val rawTrigger = if (cp.triggerRadiusMeters.isFinite() && cp.triggerRadiusMeters > 0f) {
                cp.triggerRadiusMeters
            } else defaultTriggerRadiusMeters
            val triggerM = rawTrigger.coerceIn(80f, 500f).toDouble()
            val exitM = triggerM * 2.2
            val approachM = maxOf(approachRadiusMeters.toDouble(), triggerM * 4.0)

            // Release hysteresis lock once vehicle clearly leaves the toll zone
            if (distM > exitM) {
                enteredIds.remove(cp.id)
            }
            if (distM > approachM * 1.4) {
                approachedIds.remove(cp.id)
            }

            val lastCross = maxOf(lastCrossedMs[cp.id] ?: 0L, cp.lastCrossedAt)
            val cooldownElapsed = lastCross <= 0L || (timestampMs - lastCross) >= cooldownMs

            if (allowCrossing && distM <= triggerM && cp.id !in enteredIds && cooldownElapsed) {
                enteredIds.add(cp.id)
                approachedIds.add(cp.id)
                lastCrossedMs[cp.id] = timestampMs
                alerts.add(
                    TollProximityAlert(
                        checkpoint = cp,
                        distanceMeters = distM,
                        estimatedFee = cp.feeAmount.coerceAtLeast(0.0),
                        currencyCode = cp.currencyCode,
                        isApproaching = false,
                        isCrossing = true
                    )
                )
            } else if (distM <= approachM && distM > triggerM && cp.id !in approachedIds && cooldownElapsed) {
                approachedIds.add(cp.id)
                alerts.add(
                    TollProximityAlert(
                        checkpoint = cp,
                        distanceMeters = distM,
                        estimatedFee = cp.feeAmount.coerceAtLeast(0.0),
                        currencyCode = cp.currencyCode,
                        isApproaching = true,
                        isCrossing = false
                    )
                )
            }
        }
        return alerts
    }

    companion object {
        private val currencySymbolMap = listOf(
            "MX$" to "MXN",
            "A$" to "AUD",
            "C$" to "CAD",
            "S$" to "SGD",
            "CHF" to "CHF",
            "USD" to "USD",
            "EUR" to "EUR",
            "GBP" to "GBP",
            "INR" to "INR",
            "JPY" to "JPY",
            "AUD" to "AUD",
            "CAD" to "CAD",
            "SGD" to "SGD",
            "THB" to "THB",
            "KRW" to "KRW",
            "MXN" to "MXN",
            "RS." to "INR",
            "RS" to "INR",
            "₹" to "INR",
            "€" to "EUR",
            "£" to "GBP",
            "¥" to "JPY",
            "₩" to "KRW",
            "฿" to "THB",
            "$" to "USD"
        )

        /**
         * Parses OSM toll charge tags (`charge`, `fee`, `toll:charge`, `toll:fee`) with vehicle-class support.
         * Falls back to a clearly marked regional estimate when OSM tags omit pricing.
         */
        fun parseOsmTollFee(
            tags: Map<String, String>,
            fallbackCurrency: String,
            vehicleClass: VehicleClass,
            fallbackUsdAmount: Double = 3.50,
            rates: Map<String, CurrencyRateEntity> = ExpenseCatalog.rateMap(emptyList()),
            lat: Double = 0.0,
            lon: Double = 0.0,
            tollType: String = "BOOTH"
        ): ParsedTollFee {
            val cleanFallbackCurrency = fallbackCurrency.trim().uppercase(Locale.US).ifBlank { "USD" }
            val rawCandidates = listOfNotNull(
                tags["charge"],
                tags["toll:charge"],
                tags["toll:fee"],
                tags["fee"]
            ).map { it.trim() }.filter { it.isNotBlank() }

            for (raw in rawCandidates) {
                val lower = raw.lowercase(Locale.ROOT)
                if (lower == "no" || lower == "free" || lower == "0" || lower == "none") {
                    return ParsedTollFee(0.0, cleanFallbackCurrency, isEstimated = false, sourceNote = "OSM free/no toll")
                }
                if (lower == "yes") continue

                // Split semicolon-separated class-specific charges e.g. "car:5.50 USD; motorcycle:2.50 USD"
                val segments = raw.split(";").map { it.trim() }.filter { it.isNotBlank() }
                val hasMatchingClass = segments.firstOrNull { seg ->
                    val segLower = seg.lowercase(Locale.ROOT)
                    vehicleClass.osmKeys.any { key ->
                        Regex("""\b${Regex.escape(key)}\b""").containsMatchIn(segLower)
                    }
                }
                val hasAnyClassPrefix = segments.any { it.contains(":") }
                // Do not charge a CAR an unrelated motorcycle/truck fare when only other classes are listed
                if (hasAnyClassPrefix && hasMatchingClass == null) {
                    val genericSeg = segments.firstOrNull { !it.contains(":") } ?: continue
                    val detectedCurrency = detectCurrency(genericSeg) ?: cleanFallbackCurrency
                    val parsedValue = parseNumericFee(genericSeg) ?: continue
                    return ParsedTollFee(
                        amount = roundForCurrency(parsedValue * vehicleClass.multiplier, detectedCurrency),
                        currencyCode = detectedCurrency,
                        isEstimated = true,
                        sourceNote = "Estimated from OSM tag: $raw"
                    )
                }
                val matchedSegment = hasMatchingClass ?: segments.firstOrNull() ?: continue
                val detectedCurrency = detectCurrency(matchedSegment) ?: cleanFallbackCurrency
                val parsedValue = parseNumericFee(matchedSegment) ?: continue
                val adjusted = if (hasMatchingClass != null) parsedValue else roundForCurrency(parsedValue * vehicleClass.multiplier, detectedCurrency)
                return ParsedTollFee(
                    amount = adjusted,
                    currencyCode = detectedCurrency,
                    isEstimated = false,
                    sourceNote = "OSM tag: $raw"
                )
            }

            // Fallback regional estimate when OSM tags lack numeric charge
            val baseUsd = estimateBaseUsdByTypeAndRegion(tollType, lat, lon, fallbackUsdAmount)
            val scaledUsd = (baseUsd * vehicleClass.multiplier).coerceAtLeast(0.25)
            val converted = ExpenseCatalog.convert(scaledUsd, "USD", cleanFallbackCurrency, rates)
            return ParsedTollFee(
                amount = roundForCurrency(converted, cleanFallbackCurrency),
                currencyCode = cleanFallbackCurrency,
                isEstimated = true,
                sourceNote = "Estimated (${vehicleClass.label})"
            )
        }

        private fun parseNumericFee(text: String): Double? {
            val m = Regex("""(\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:[.,]\d{1,2})?)""").find(text) ?: return null
            val raw = m.groupValues[1]
            val normalized = when {
                raw.contains(",") && raw.contains(".") -> raw.replace(",", "")
                raw.contains(",") -> {
                    val after = raw.substringAfterLast(",")
                    if (after.length in 1..2 && raw.count { it == ',' } == 1) raw.replace(",", ".")
                    else raw.replace(",", "")
                }
                else -> raw
            }
            return normalized.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
        }

        private fun detectCurrency(text: String): String? {
            val upper = text.uppercase(Locale.US)
            for ((token, iso) in currencySymbolMap) {
                if (token.all { it.isLetter() || it == '.' }) {
                    if (Regex("""\b${Regex.escape(token)}\b""").containsMatchIn(upper)) return iso
                } else if (upper.contains(token)) {
                    return iso
                }
            }
            return null
        }

        private fun estimateBaseUsdByTypeAndRegion(
            tollType: String,
            lat: Double,
            lon: Double,
            defaultUsd: Double
        ): Double {
            val safeDefault = defaultUsd.takeIf { it.isFinite() && it > 0.0 } ?: 3.50
            val regionalFactor = when {
                lat in 6.0..37.0 && lon in 68.0..97.0 -> 0.45 // India NHAI plazas average lower USD equivalent
                lat in 30.0..46.0 && lon in 129.0..146.0 -> 1.85 // Japan expressways
                lat in 35.0..60.0 && lon in -10.0..25.0 -> 1.45 // Western Europe tolls
                lat in 24.0..50.0 && lon in -125.0..-66.0 -> 1.25 // North America bridges/turnpikes
                else -> 1.0
            }
            val typeFactor = when (tollType.uppercase(Locale.US)) {
                "BRIDGE", "TUNNEL" -> 1.45
                "FERRY" -> 2.4
                "GANTRY" -> 0.9
                else -> 1.0
            }
            return safeDefault * regionalFactor * typeFactor
        }

        fun roundForCurrency(amount: Double, currencyCode: String): Double {
            if (!amount.isFinite() || amount <= 0.0) return 0.0
            val code = currencyCode.trim().uppercase(Locale.US)
            return if (code in setOf("JPY", "KRW", "VND", "IDR", "CLP")) {
                amount.roundToLong().toDouble()
            } else {
                (amount * 100.0).roundToLong() / 100.0
            }
        }

        /**
         * Estimates total toll cost for checkpoints falling within [corridorRadiusKm] of any route waypoint.
         */
        fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            if (!lat1.isFinite() || !lon1.isFinite() || !lat2.isFinite() || !lon2.isFinite()) return Double.NaN
            val r = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val sinLat = kotlin.math.sin(dLat / 2.0)
            val sinLon = kotlin.math.sin(dLon / 2.0)
            val a = sinLat * sinLat +
                kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
                sinLon * sinLon
            val c = 2.0 * kotlin.math.atan2(kotlin.math.sqrt(a.coerceIn(0.0, 1.0)), kotlin.math.sqrt((1.0 - a).coerceIn(0.0, 1.0)))
            return r * c
        }

        fun estimateRouteTolls(
            checkpoints: List<TollCheckpointEntity>,
            waypoints: List<Pair<Double, Double>>,
            homeCurrencyCode: String,
            rates: Map<String, CurrencyRateEntity>,
            corridorRadiusKm: Double = 0.65
        ): RouteTollEstimate {
            if (checkpoints.isEmpty() || waypoints.isEmpty()) {
                return RouteTollEstimate(emptyList(), 0.0, homeCurrencyCode, 0, 0)
            }
            val corridorMeters = corridorRadiusKm * 1000.0
            val matched = checkpoints.filter { cp ->
                cp.isAutoTrackEnabled && waypoints.any { (wLat, wLon) ->
                    haversineMeters(cp.lat, cp.lon, wLat, wLon) <= corridorMeters
                }
            }
            val total = matched.sumOf {
                ExpenseCatalog.convert(it.feeAmount, it.currencyCode, homeCurrencyCode, rates)
            }
            return RouteTollEstimate(
                checkpointsAlongRoute = matched,
                totalInHomeCurrency = total,
                homeCurrencyCode = homeCurrencyCode,
                verifiedCount = matched.count { !it.isEstimated },
                estimatedCount = matched.count { it.isEstimated }
            )
        }
    }
}
