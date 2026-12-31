package com.example.data.tour

import com.example.data.llm.LocalLlmEngine
import com.example.data.local.TourMomentEntity
import com.example.data.local.TourSessionEntity
import com.example.data.model.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class GeneratedStory(
    val script: String,
    val engineLabel: String
)

class TripStoryGenerator(
    private val localLlmEngine: LocalLlmEngine
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun generateStoryScript(
        session: TourSessionEntity,
        moments: List<TourMomentEntity>,
        prefs: AppPreferences
    ): GeneratedStory = withContext(Dispatchers.IO) {
        val prompt = buildStoryPrompt(session, moments)

        // 1. Try loaded on-device MediaPipe LLM first (completely offline, zero server required)
        if (localLlmEngine.status.value.isLoaded) {
            val mpResult = localLlmEngine.generateCustomText(prompt, maxChars = 1000)
            if (!mpResult.isNullOrBlank()) {
                return@withContext GeneratedStory(
                    script = mpResult.trim(),
                    engineLabel = "MediaPipe LLM"
                )
            }
        }

        // 2. Try user-configured local Ollama endpoint (HTTPS or loopback HTTP only)
        val endpoint = prefs.ollamaEndpoint.trim().trimEnd('/')
        if (endpoint.isNotBlank() && com.example.data.remote.ObscuraRunner.validateRemoteEndpoint(endpoint) == null) {
            val model = prefs.ollamaModelName.trim().ifBlank { "llama3.2:1b" }
            val ollamaText = runCatching { callOllama(endpoint, model, prompt) }
                .onFailure { err ->
                    android.util.Log.w("TripStoryGenerator", "Ollama call failed ($endpoint): ${err.message}")
                }
                .getOrNull()
            if (!ollamaText.isNullOrBlank()) {
                return@withContext GeneratedStory(
                    script = ollamaText.trim().take(1200),
                    engineLabel = "Ollama ($model)"
                )
            }
        }

        // 3. Always-available deterministic local narrative generator
        GeneratedStory(
            script = buildExtractiveStory(session, moments),
            engineLabel = "Local Narrative Engine"
        )
    }

    private fun callOllama(baseUrl: String, model: String, prompt: String): String? {
        val payload = JSONObject().apply {
            put("model", model)
            put("prompt", prompt)
            put("stream", false)
        }
        val req = Request.Builder()
            .url("$baseUrl/api/generate")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            val obj = JSONObject(body)
            return obj.optString("response").takeIf { it.isNotBlank() }
        }
    }

    private fun buildStoryPrompt(
        session: TourSessionEntity,
        moments: List<TourMomentEntity>
    ): String {
        val dateStr = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(session.startedAt))
        val stopsText = if (moments.isEmpty()) {
            "No individual stops logged yet."
        } else {
            moments.take(10).joinToString("; ") { m ->
                val note = if (m.note.isNotBlank()) " — \"${m.note.take(80)}\"" else ""
                "${m.placeName} (${m.subType.ifBlank { m.category }})$note"
            }
        }
        return """
            Write a warm, vivid 4-sentence travel story voiceover script for a short road-trip recap video.
            Trip Title: ${session.title}
            Date: $dateStr
            Route: ${session.startAreaLabel} to ${session.endAreaLabel.ifBlank { session.startAreaLabel }}
            Distance: ${String.format(Locale.US, "%.1f", session.totalDistanceKm)} km in ${session.durationMinutes} minutes.
            Recorded Stops: $stopsText
            Keep it concise, upbeat, and suitable as video subtitles. No markdown or hashtags.
        """.trimIndent()
    }

    private fun buildExtractiveStory(
        session: TourSessionEntity,
        moments: List<TourMomentEntity>
    ): String {
        val dateStr = SimpleDateFormat("MMMM d, yyyy", Locale.US).format(Date(session.startedAt))
        val endLabel = session.endAreaLabel.ifBlank { session.startAreaLabel }
        val distText = String.format(Locale.US, "%.1f km", session.totalDistanceKm)
        val durText = if (session.durationMinutes >= 60) {
            "${session.durationMinutes / 60}h ${session.durationMinutes % 60}m"
        } else "${session.durationMinutes} min"

        val sightCount = moments.count { it.category == "TOURIST" }
        val foodCount = moments.count { it.category == "FOOD" }
        val pitCount = moments.count { it.category !in setOf("TOURIST", "FOOD") }

        val firstHighlight = moments.firstOrNull()?.let {
            if (it.note.isNotBlank()) "${it.placeName} (\"${it.note.take(65)}\")" else it.placeName
        }
        val lastHighlight = moments.lastOrNull()?.takeIf { moments.size > 1 }?.placeName

        return buildString {
            append("On $dateStr, we set out on \"${session.title}\" from ${session.startAreaLabel} toward $endLabel, covering $distText in $durText. ")
            if (moments.isEmpty()) {
                append("Every kilometer was logged live along the road so the full route stays ready to revisit offline. ")
            } else {
                val breakdown = buildList {
                    if (sightCount > 0) add("$sightCount landmark${if (sightCount > 1) "s" else ""}")
                    if (foodCount > 0) add("$foodCount dining stop${if (foodCount > 1) "s" else ""}")
                    if (pitCount > 0) add("$pitCount road-trip pit stop${if (pitCount > 1) "s" else ""}")
                }.joinToString(", ")
                val stopWord = if (moments.size == 1) "stop" else "stops"
                append("Along the way, we captured ${moments.size} $stopWord ($breakdown)")
                if (firstHighlight != null) append(", kicking off with $firstHighlight")
                if (lastHighlight != null) append(" and wrapping up near $lastHighlight")
                append(". ")
            }
            append("Memories, route trails, and photos were stitched locally right on this device — ready to replay and share anytime.")
        }
    }
}
