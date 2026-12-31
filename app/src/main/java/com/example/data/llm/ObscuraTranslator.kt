package com.example.data.llm

import com.example.data.model.AppLanguageCatalog
import com.example.data.model.ExtractedPageResult
import com.example.data.model.ExtractedReview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class TranslatedPageOutcome(
    val page: ExtractedPageResult,
    val detectedLanguage: String?,
    val targetLanguage: String,
    val translatedItemsCount: Int,
    val engineUsed: String
)

data class TranslatedSnippetOutcome(
    val snippet: ExtractedReview,
    val detectedLanguage: String?,
    val targetLanguage: String,
    val wasTranslated: Boolean,
    val engineUsed: String
)

/**
 * Detects the language of Obscura-extracted pages, menus, and review snippets and converts
 * non-base-language content into the app's configured base language:
 *  1. On-device MediaPipe/LiteRT LLM when loaded (100% offline/private)
 *  2. Keyless HTTPS translation fallback (MyMemory) when online and no LLM is loaded
 *  3. Graceful passthrough when offline with no local LLM
 */
class ObscuraTranslator(
    private val llmEngine: LocalLlmEngine,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    // Bounded LRU translation cache so memory stays small across long trips
    private val maxCacheEntries = 500
    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, String>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
            return size > maxCacheEntries
        }
    }
    @Volatile
    private var webTranslateCooldownUntilMs = 0L

    private fun cacheGet(key: String): String? = synchronized(cacheLock) { cache[key] }
    private fun cachePut(key: String, value: String) = synchronized(cacheLock) { cache[key] = value }

    fun detectLanguage(sample: String): String? {
        val text = sample.trim()
        if (text.length < 4) return null

        var hiraganaKatakana = 0
        var cjkIdeographs = 0
        var hangul = 0
        var cyrillic = 0
        var devanagari = 0
        var arabic = 0
        var thai = 0
        var greek = 0
        var hebrew = 0
        var letters = 0

        for (ch in text) {
            when (ch) {
                in '\u3040'..'\u30FF', in '\u31F0'..'\u31FF' -> hiraganaKatakana++
                in '\u4E00'..'\u9FFF', in '\u3400'..'\u4DBF' -> cjkIdeographs++
                in '\uAC00'..'\uD7AF', in '\u1100'..'\u11FF' -> hangul++
                in '\u0400'..'\u04FF' -> cyrillic++
                in '\u0900'..'\u097F' -> devanagari++
                in '\u0600'..'\u06FF' -> arabic++
                in '\u0E00'..'\u0E7F' -> thai++
                in '\u0370'..'\u03FF' -> greek++
                in '\u0590'..'\u05FF' -> hebrew++
            }
            if (ch.isLetter()) letters++
        }

        if (letters == 0) return null

        return when {
            hiraganaKatakana >= 2 -> "ja"
            hangul >= 2 -> "ko"
            cjkIdeographs >= 2 -> "zh"
            devanagari >= 2 -> "hi"
            arabic >= 2 -> "ar"
            thai >= 2 -> "th"
            cyrillic >= 3 -> "ru"
            greek >= 3 -> "el"
            hebrew >= 2 -> "he"
            else -> detectLatinLanguage(text)
        }
    }

    private fun detectLatinLanguage(text: String): String? {
        val words = text.lowercase(Locale.US)
            .split(Regex("[^\\p{L}']+"))
            .filter { it.length >= 2 }
        if (words.size < 4) return null

        val scores = mapOf(
            "en" to countMatches(words, enWords),
            "es" to countMatches(words, esWords) + accentedScore(text, "ñ¿¡"),
            "fr" to countMatches(words, frWords) + accentedScore(text, "œçêèéàù"),
            "de" to countMatches(words, deWords) + accentedScore(text, "ßäöü"),
            "it" to countMatches(words, itWords),
            "pt" to countMatches(words, ptWords) + accentedScore(text, "ãõç")
        )
        val best = scores.maxByOrNull { it.value } ?: return null
        val runnerUp = scores.entries.filter { it.key != best.key }.maxOfOrNull { it.value } ?: 0
        return if (best.value >= 2 && best.value > runnerUp) best.key else null
    }

    private fun countMatches(words: List<String>, vocab: Set<String>): Int {
        return words.count { it in vocab }
    }

    private fun accentedScore(text: String, chars: String): Int {
        return text.lowercase(Locale.US).count { it in chars }.coerceAtMost(3)
    }

    suspend fun translatePageToBaseLanguage(
        page: ExtractedPageResult,
        configuredBaseLang: String,
        isOffline: Boolean
    ): TranslatedPageOutcome {
        val targetLang = AppLanguageCatalog.resolveCode(configuredBaseLang)
        val sample = buildString {
            append(page.title).append(' ')
            append(page.bodyText.take(600)).append(' ')
            page.reviews.take(3).forEach { append(it.text).append(' ') }
            page.menuItems.take(5).forEach { append(it.name).append(' ') }
        }
        val detected = detectLanguage(sample)
        if (detected == null || detected == targetLang) {
            return TranslatedPageOutcome(
                page = page,
                detectedLanguage = detected,
                targetLanguage = targetLang,
                translatedItemsCount = 0,
                engineUsed = "none"
            )
        }

        val srcName = AppLanguageCatalog.displayNameFor(detected)
        val tgtName = AppLanguageCatalog.displayNameFor(targetLang)
        var engineUsed = "none"
        var translatedCount = 0
        var remoteCallsLeft = 16 // bound per-page HTTP translation latency & preserve quota

        suspend fun tx(input: String, maxChars: Int = 450, preserveTail: Boolean = false): String {
            val cleanFull = input.trim()
            val clean = cleanFull.take(maxChars)
            if (clean.length < 2) return input
            val cacheKey = "$detected->$targetLang:$clean"
            val isCached = cacheGet(cacheKey) != null
            if (!isCached && !llmEngine.status.value.isLoaded) {
                if (remoteCallsLeft <= 0) return input
                remoteCallsLeft--
            }
            val (out, engine) = translateTextWithEngine(clean, detected, targetLang, srcName, tgtName, isOffline)
            if (out != clean && engine != "none") {
                engineUsed = engine
                translatedCount++
                return if (preserveTail && cleanFull.length > maxChars) {
                    "$out\n\n${cleanFull.substring(maxChars).trimStart()}"
                } else out
            }
            return input
        }

        val newTitle = if (page.title.isNotBlank()) tx(page.title, 180) else page.title
        val newBody = if (page.bodyText.isNotBlank()) tx(page.bodyText, 480, preserveTail = true) else page.bodyText

        val newMenus = page.menuItems.map { item ->
            val translatedName = tx(item.name, 120)
            val translatedSection = if (item.section.isNotBlank()) tx(item.section, 40) else item.section
            item.copy(name = translatedName, section = translatedSection)
        }

        val badge = "${detected.uppercase(Locale.US)}→${targetLang.uppercase(Locale.US)}"
        val newReviews = page.reviews.map { rev ->
            val translatedText = tx(rev.text, 450, preserveTail = true)
            val changed = translatedText != rev.text.trim()
            rev.copy(
                text = translatedText,
                sourceName = if (changed && !rev.sourceName.contains("→")) "${rev.sourceName} ($badge)" else rev.sourceName
            )
        }

        return TranslatedPageOutcome(
            page = page.copy(
                title = newTitle,
                bodyText = newBody,
                menuItems = newMenus,
                reviews = newReviews
            ),
            detectedLanguage = detected,
            targetLanguage = targetLang,
            translatedItemsCount = translatedCount,
            engineUsed = engineUsed
        )
    }

    suspend fun translateSnippetToBaseLanguage(
        snippet: ExtractedReview,
        configuredBaseLang: String,
        isOffline: Boolean
    ): TranslatedSnippetOutcome {
        val targetLang = AppLanguageCatalog.resolveCode(configuredBaseLang)
        val detected = detectLanguage(snippet.text)
        if (detected == null || detected == targetLang) {
            return TranslatedSnippetOutcome(snippet, detected, targetLang, false, "none")
        }
        val srcName = AppLanguageCatalog.displayNameFor(detected)
        val tgtName = AppLanguageCatalog.displayNameFor(targetLang)
        val clean = snippet.text.trim().take(450)
        val (translated, engine) = translateTextWithEngine(clean, detected, targetLang, srcName, tgtName, isOffline)
        val changed = translated != clean && engine != "none"
        val badge = "${detected.uppercase(Locale.US)}→${targetLang.uppercase(Locale.US)}"
        return TranslatedSnippetOutcome(
            snippet = if (changed) snippet.copy(
                text = translated,
                sourceName = "${snippet.sourceName} ($badge)"
            ) else snippet,
            detectedLanguage = detected,
            targetLanguage = targetLang,
            wasTranslated = changed,
            engineUsed = engine
        )
    }

    private suspend fun translateTextWithEngine(
        text: String,
        sourceCode: String,
        targetCode: String,
        sourceName: String,
        targetName: String,
        isOffline: Boolean
    ): Pair<String, String> {
        val cacheKey = "$sourceCode->$targetCode:$text"
        cacheGet(cacheKey)?.let { return it to "cache" }

        // 1. Prefer private on-device MediaPipe LLM if loaded
        val llmResult = llmEngine.translateText(text, sourceName, targetName)
        if (!llmResult.isNullOrBlank()) {
            cachePut(cacheKey, llmResult)
            return llmResult to "Local LLM"
        }

        // 2. Fallback to HTTPS MyMemory translation when online & not in quota cooldown
        if (!isOffline && System.currentTimeMillis() >= webTranslateCooldownUntilMs) {
            val webResult = translateViaMyMemory(text, sourceCode, targetCode)
            if (!webResult.isNullOrBlank()) {
                cachePut(cacheKey, webResult)
                return webResult to "Online Translate"
            }
        }

        return text to "none"
    }

    private suspend fun translateViaMyMemory(
        text: String,
        sourceCode: String,
        targetCode: String
    ): String? = withContext(Dispatchers.IO) {
        try {
            val encodedText = URLEncoder.encode(text.take(450), "UTF-8")
            val langPair = URLEncoder.encode("$sourceCode|$targetCode", "UTF-8")
            val url = "https://api.mymemory.translated.net/get?q=$encodedText&langpair=$langPair"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", com.example.data.remote.OverpassNominatimClient.USER_AGENT)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 429 || resp.code == 403) {
                    webTranslateCooldownUntilMs = System.currentTimeMillis() + 5L * 60L * 1000L
                    return@withContext null
                }
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                if (json.optBoolean("quotaFinished", false)) {
                    webTranslateCooldownUntilMs = System.currentTimeMillis() + 15L * 60L * 1000L
                    return@withContext null
                }
                val rawTranslated = json.optJSONObject("responseData")
                    ?.optString("translatedText")
                    ?.trim()
                    .orEmpty()
                val translated = com.example.data.remote.MenuAndReviewEnricher.decodeHtmlEntities(rawTranslated)
                if (translated.isBlank() || translated.startsWith("MYMEMORY WARNING", ignoreCase = true)) {
                    if (translated.startsWith("MYMEMORY WARNING", ignoreCase = true)) {
                        webTranslateCooldownUntilMs = System.currentTimeMillis() + 15L * 60L * 1000L
                    }
                    null
                } else {
                    translated
                }
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    private companion object {
        val enWords = setOf("the", "and", "with", "this", "that", "from", "have", "were", "great", "good", "very", "food", "place", "service", "menu", "fresh", "best", "nice", "they", "you")
        val esWords = setOf("el", "la", "los", "las", "del", "una", "por", "para", "con", "muy", "está", "son", "pero", "como", "más", "aquí", "bueno", "comida", "lugar", "excelente", "todo")
        val frWords = setOf("le", "la", "les", "des", "une", "est", "pour", "avec", "très", "dans", "sur", "pas", "plus", "vous", "nous", "bon", "c'est", "sans", "très", "carte")
        val deWords = setOf("der", "die", "das", "und", "ist", "ein", "eine", "mit", "für", "nicht", "sehr", "auf", "von", "auch", "sind", "hier", "essen", "gut", "aber", "zum")
        val itWords = setOf("il", "lo", "gli", "del", "della", "una", "che", "non", "per", "con", "molto", "sono", "alla", "più", "buono", "ottimo", "cibo", "posto", "servizio", "anche")
        val ptWords = setOf("os", "as", "uma", "por", "para", "com", "muito", "não", "está", "são", "mais", "mas", "dos", "das", "bom", "ótimo", "comida", "lugar", "aqui", "tudo")
    }
}
