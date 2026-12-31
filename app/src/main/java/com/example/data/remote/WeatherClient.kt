package com.example.data.remote

import com.example.data.local.WeatherForecastEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Keyless 5-day daily weather forecast client backed by Open-Meteo.
 * Returns normalized entities ready for offline caching in Room.
 */
class WeatherClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        fun makeWeatherAreaKey(lat: Double, lon: Double): String {
            return String.format(Locale.US, "%.2f_%.2f", lat, lon)
        }

        fun formatTemp(tempC: Double, useFahrenheit: Boolean): String {
            if (!tempC.isFinite()) return "--°"
            val value = if (useFahrenheit) (tempC * 9.0 / 5.0) + 32.0 else tempC
            return "${value.roundToInt()}°"
        }

        fun describeWmoCode(code: Int): String = when (code) {
            0 -> "Clear Sky"
            1 -> "Mainly Clear"
            2 -> "Partly Cloudy"
            3 -> "Overcast"
            45, 48 -> "Foggy"
            51, 53, 55 -> "Light Drizzle"
            56, 57 -> "Freezing Drizzle"
            61 -> "Light Rain"
            63 -> "Moderate Rain"
            65 -> "Heavy Rain"
            66, 67 -> "Freezing Rain"
            71, 73, 75 -> "Snow"
            77 -> "Snow Grains"
            80, 81 -> "Rain Showers"
            82 -> "Heavy Showers"
            85, 86 -> "Snow Showers"
            95 -> "Thunderstorm"
            96, 99 -> "Storm & Hail"
            else -> "Variable"
        }

        fun isOutdoorIdeal(code: Int, precipProb: Int, windKmh: Double, tempMaxC: Double): Boolean {
            val dry = code <= 3 || (code in 45..48 && precipProb < 30)
            return dry && precipProb < 35 && windKmh < 32.0 && tempMaxC in 10.0..34.0
        }

        fun buildPlanningTip(code: Int, precipProb: Int, windKmh: Double, tempMaxC: Double, tempMinC: Double): String {
            return when {
                code >= 95 -> "Storm risk — prioritize indoor museums, galleries, and covered dining reservations."
                code in 71..77 || code in 85..86 -> "Snowy conditions — warm footwear advised; cozy indoor cafés and local stews shine."
                code in 61..67 || code in 80..82 || precipProb >= 55 -> "High rain chance ($precipProb%) — schedule indoor sights & covered restaurants; bring an umbrella."
                code in 51..57 || precipProb >= 35 -> "Light drizzle possible — keep a rain layer handy and mix outdoor walks with indoor stops."
                windKmh >= 35.0 -> "Windy (${windKmh.roundToInt()} km/h) — viewpoints may feel gusty; choose sheltered dining seating."
                tempMaxC >= 34.0 -> "Very warm afternoon — tour outdoor sights early morning and opt for shaded/AC dining midday."
                tempMaxC <= 6.0 -> "Chilly day (low ${tempMinC.roundToInt()}°C) — layer up for walks and book warm indoor spots for lunch."
                else -> "Great outdoor weather — ideal for walking tours, viewpoints, and patio or street-food dining."
            }
        }
    }

    suspend fun fetchFiveDayForecast(
        lat: Double,
        lon: Double,
        locationLabel: String
    ): Result<List<WeatherForecastEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,wind_speed_10m_max&timezone=auto&forecast_days=5",
                lat,
                lon
            )
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", OverpassNominatimClient.USER_AGENT)
                .header("Accept", "application/json")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Weather service HTTP ${resp.code}")
                }
                val root = JSONObject(resp.body?.string().orEmpty())
                val daily = root.optJSONObject("daily") ?: throw IOException("Missing daily forecast data")
                val times = daily.optJSONArray("time") ?: throw IOException("Missing forecast dates")
                val codes = daily.optJSONArray("weather_code")
                val maxTemps = daily.optJSONArray("temperature_2m_max")
                val minTemps = daily.optJSONArray("temperature_2m_min")
                val precips = daily.optJSONArray("precipitation_probability_max")
                val winds = daily.optJSONArray("wind_speed_10m_max")

                val areaKey = makeWeatherAreaKey(lat, lon)
                val now = System.currentTimeMillis()
                val count = times.length().coerceAtMost(5)
                buildList {
                    for (i in 0 until count) {
                        val dateIso = times.optString(i).trim()
                        if (dateIso.isBlank()) continue
                        val code = codes?.optInt(i, 0) ?: 0
                        val tMax = maxTemps?.optDouble(i, Double.NaN)?.takeIf { it.isFinite() } ?: 20.0
                        val tMin = minTemps?.optDouble(i, Double.NaN)?.takeIf { it.isFinite() } ?: 12.0
                        val precip = precips?.optInt(i, 0)?.coerceIn(0, 100) ?: 0
                        val wind = winds?.optDouble(i, Double.NaN)?.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
                        add(
                            WeatherForecastEntity(
                                areaKey = areaKey,
                                locationLabel = locationLabel,
                                dateIso = dateIso,
                                weatherCode = code,
                                conditionLabel = describeWmoCode(code),
                                tempMaxC = tMax,
                                tempMinC = tMin,
                                precipProbPercent = precip,
                                windMaxKmh = wind,
                                planningTip = buildPlanningTip(code, precip, wind, tMax, tMin),
                                isOutdoorIdeal = isOutdoorIdeal(code, precip, wind, tMax),
                                fetchedAt = now
                            )
                        )
                    }
                }
            }
        }
    }
}
