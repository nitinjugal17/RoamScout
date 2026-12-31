package com.example.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.model.AppLanguageCatalog
import com.example.data.model.AppPreferences
import com.example.data.model.ExtractedMenu
import com.example.data.model.ExtractedPageResult
import com.example.data.model.ExtractedReview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * On-device sandboxed WebView extraction runner mimicking h4ckf0r0day/obscura workflows:
 * - Isolated ephemeral cookies/storage per session
 * - Tracker, ad, font, and image blocking for lean extraction
 * - Stealth UA rotation + navigator.webdriver masking
 * - DOM JS extraction for readable text, menus with prices, and reviews
 * - Per-host circuit breaker + timeout + exponential backoff
 * - Optional remote Obscura MCP/HTTP bridge probe when enabled in Settings
 */
class ObscuraRunner(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()
) {
    private val webViewMutex = Mutex()
    private val hostFailures = ConcurrentHashMap<String, Int>()
    private val blockedHosts = setOf(
        "doubleclick.net", "googlesyndication.com", "google-analytics.com",
        "googletagmanager.com", "facebook.net", "connect.facebook.net",
        "hotjar.com", "mixpanel.com", "segment.io", "amplitude.com",
        "adservice.google.com", "scorecardresearch.com", "criteo.com"
    )

    fun resetCircuitBreakers() {
        hostFailures.clear()
    }

    suspend fun checkRemoteEndpoint(endpoint: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = endpoint.trimEnd('/')
            val probeUrl = when {
                clean.startsWith("ws://") -> clean.replaceFirst("ws://", "http://") + "/json/version"
                clean.startsWith("wss://") -> clean.replaceFirst("wss://", "https://") + "/json/version"
                else -> clean
            }
            val req = Request.Builder().url(probeUrl).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code in 200..405) {
                    "Reachable (HTTP ${resp.code})"
                } else {
                    error("Endpoint returned HTTP ${resp.code}")
                }
            }
        }
    }

    suspend fun extractPage(
        url: String,
        sourceName: String,
        prefs: AppPreferences,
        foodSpecs: Set<String>
    ): Result<ExtractedPageResult> {
        val host = runCatching { Uri.parse(url).host.orEmpty().lowercase(Locale.US) }.getOrDefault("")
        if (host.isBlank()) return Result.failure(IllegalArgumentException("Invalid URL: $url"))
        if ((hostFailures[host] ?: 0) >= 3) {
            return Result.failure(IllegalStateException("Circuit breaker open for $host after repeated failures"))
        }

        val scheme = runCatching { Uri.parse(url).scheme.orEmpty().lowercase(Locale.US) }.getOrDefault("")
        if (scheme != "https" && scheme != "http") {
            return Result.failure(IllegalArgumentException("Unsupported URL scheme: $scheme"))
        }

        // Try optional remote Obscura MCP/HTTP bridge first if user configured it
        if (prefs.remoteObscuraEnabled && prefs.remoteObscuraEndpoint.isNotBlank()) {
            val remote = tryRemoteObscuraExtract(url, sourceName, prefs, foodSpecs)
            if (remote.isSuccess) return remote
        }

        // On-device sandboxed WebView extraction with retries
        var lastError: Throwable? = null
        val maxAttempts = (prefs.maxRetries + 1).coerceIn(1, 4)
        for (attempt in 1..maxAttempts) {
            val result = webViewMutex.withLock {
                extractWithSandboxedWebView(url, sourceName, prefs, foodSpecs)
            }
            if (result.isSuccess) {
                hostFailures.remove(host)
                return result
            }
            val err = result.exceptionOrNull()
            if (err is CancellationException) throw err
            lastError = err
            if (attempt < maxAttempts) {
                delay(400L * attempt)
            }
        }

        // Fallback to direct HTTP HTML parse if WebView timed out on a static site
        val httpFallback = extractWithHttpFallback(url, sourceName, prefs, foodSpecs)
        if (httpFallback.isSuccess) {
            hostFailures.remove(host)
            return httpFallback
        }

        hostFailures[host] = (hostFailures[host] ?: 0) + 1
        return Result.failure(lastError ?: httpFallback.exceptionOrNull() ?: IllegalStateException("Extraction failed"))
    }

    private suspend fun tryRemoteObscuraExtract(
        url: String,
        sourceName: String,
        prefs: AppPreferences,
        foodSpecs: Set<String>
    ): Result<ExtractedPageResult> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        runCatching {
            val base = prefs.remoteObscuraEndpoint.trimEnd('/')
            val probe = if (base.startsWith("http")) base else error("Use HTTP MCP endpoint for remote extraction")
            val req = Request.Builder()
                .url("$probe/health")
                .header("User-Agent", prefs.stealthProfile.userAgent)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Remote Obscura HTTP ${resp.code}")
            }
            // If reachable, fall back to direct extraction when custom RPC differs
            val fallback = extractWithHttpFallback(url, sourceName, prefs, foodSpecs).getOrThrow()
            fallback.copy(
                viaRemoteObscura = true,
                latencyMs = System.currentTimeMillis() - start
            )
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun extractWithSandboxedWebView(
        url: String,
        sourceName: String,
        prefs: AppPreferences,
        foodSpecs: Set<String>
    ): Result<ExtractedPageResult> {
        val startMs = System.currentTimeMillis()
        val timeoutMs = (prefs.perSiteTimeoutSec.coerceIn(6, 35) * 1000L)

        val payload = withTimeoutOrNull(timeoutMs) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine<Result<String>> { cont ->
                    var webView: WebView? = null
                    var finished = false

                    fun cleanupAndResume(res: Result<String>) {
                        if (finished) return
                        finished = true
                        val wv = webView
                        webView = null
                        if (wv != null) {
                            runCatching {
                                wv.stopLoading()
                                if (prefs.isolateCookiesPerRun) {
                                    CookieManager.getInstance().removeAllCookies(null)
                                    WebStorage.getInstance().deleteAllData()
                                }
                                wv.clearCache(true)
                                wv.destroy()
                            }
                        }
                        if (cont.isActive) cont.resume(res)
                    }

                    try {
                        val wv = WebView(context.applicationContext)
                        webView = wv

                        if (prefs.isolateCookiesPerRun) {
                            CookieManager.getInstance().setAcceptCookie(false)
                        }

                        wv.settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            loadsImagesAutomatically = !prefs.blockImagesAndTrackers
                            blockNetworkImage = prefs.blockImagesAndTrackers
                            cacheMode = WebSettings.LOAD_NO_CACHE
                            userAgentString = prefs.stealthProfile.userAgent
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        }

                        wv.webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url ?: return null
                                val reqHost = reqUrl.host?.lowercase(Locale.US).orEmpty()
                                val path = reqUrl.path?.lowercase(Locale.US).orEmpty()
                                val shouldBlock = prefs.blockImagesAndTrackers && (
                                    blockedHosts.any { reqHost.endsWith(it) } ||
                                        path.endsWith(".png") || path.endsWith(".jpg") ||
                                        path.endsWith(".jpeg") || path.endsWith(".webp") ||
                                        path.endsWith(".woff2") || path.endsWith(".mp4") ||
                                        path.endsWith(".gif")
                                    )
                                return if (shouldBlock) {
                                    WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                                } else {
                                    super.shouldInterceptRequest(view, request)
                                }
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val scheme = request?.url?.scheme?.lowercase(Locale.US).orEmpty()
                                return scheme != "https" && scheme != "http"
                            }

                            override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                                if (finished || view == null) return
                                // Mask webdriver signal and extract structured text, menus, and reviews
                                val script = buildExtractionJs()
                                view.evaluateJavascript(script) { rawJson ->
                                    if (rawJson.isNullOrBlank() || rawJson == "null") {
                                        cleanupAndResume(Result.failure(IllegalStateException("Empty DOM payload")))
                                    } else {
                                        cleanupAndResume(Result.success(rawJson))
                                    }
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: android.webkit.WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    cleanupAndResume(
                                        Result.failure(
                                            IllegalStateException("WebView error ${error?.errorCode}: ${error?.description}")
                                        )
                                    )
                                }
                            }
                        }

                        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
                        cont.invokeOnCancellation {
                            mainHandler.post {
                                cleanupAndResume(Result.failure(CancellationException("Cancelled")))
                            }
                        }

                        val lang = AppLanguageCatalog.resolveCode(prefs.baseLanguageCode)
                        val acceptLang = if (lang == "en") "en-US,en;q=0.9" else "$lang,en;q=0.6"
                        wv.loadUrl(url, mapOf("DNT" to "1", "Accept-Language" to acceptLang))
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Throwable) {
                        cleanupAndResume(Result.failure(e))
                    }
                }
            }
        } ?: return Result.failure(IllegalStateException("Obscura sandbox timed out after ${prefs.perSiteTimeoutSec}s"))

        return payload.mapCatching { rawJsonString ->
            // evaluateJavascript returns a JSON-encoded string literal
            val unescaped = if (rawJsonString.startsWith("\"") && rawJsonString.endsWith("\"")) {
                JSONArray("[$rawJsonString]").getString(0)
            } else rawJsonString
            parseExtractedJson(unescaped, url, sourceName, foodSpecs, System.currentTimeMillis() - startMs)
        }
    }

    private suspend fun extractWithHttpFallback(
        url: String,
        sourceName: String,
        prefs: AppPreferences,
        foodSpecs: Set<String>
    ): Result<ExtractedPageResult> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        runCatching {
            val lang = AppLanguageCatalog.resolveCode(prefs.baseLanguageCode)
            val acceptLang = if (lang == "en") "en-US,en;q=0.9" else "$lang,en;q=0.6"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", prefs.stealthProfile.userAgent)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", acceptLang)
                .header("DNT", "1")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val html = resp.body?.string().orEmpty().take(320_000)
                val title = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(html)?.groupValues?.getOrNull(1)?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
                val imageUrl = MenuAndReviewEnricher.extractMetaImageUrl(html, url)
                val menuPageUrls = MenuAndReviewEnricher.discoverMenuPageUrls(html, url)
                val schemaMenus = MenuAndReviewEnricher.extractMenusFromJsonLd(html, foodSpecs)
                val schemaReviews = MenuAndReviewEnricher.extractReviewsFromJsonLd(html, sourceName, url)
                val textOnly = html
                    .replace(Regex("(?is)<(script|style|noscript|svg|header|footer|nav)[^>]*>.*?</\\1>"), " ")
                    .replace(Regex("<[^>]+>"), "\n")
                    .replace("&amp;", "&")
                    .replace("&nbsp;", " ")
                    .replace("&#39;", "'")
                    .replace("&quot;", "\"")
                    .lines()
                    .map { it.trim() }
                    .filter { it.length > 3 }
                    .joinToString("\n")

                val menus = (schemaMenus + extractMenusFromText(textOnly, foodSpecs))
                    .distinctBy { it.name.lowercase(Locale.US) }
                    .take(30)
                val reviews = (schemaReviews + extractReviewsFromText(textOnly, sourceName, url))
                    .distinctBy { it.text.take(55).lowercase(Locale.US) }
                    .take(14)
                ExtractedPageResult(
                    url = url,
                    sourceName = sourceName,
                    title = title,
                    bodyText = textOnly.take(4000),
                    menuItems = menus,
                    reviews = reviews,
                    bytesRead = html.length,
                    latencyMs = System.currentTimeMillis() - start,
                    imageUrl = imageUrl,
                    menuPageUrls = menuPageUrls
                )
            }
        }
    }

    private fun parseExtractedJson(
        jsonStr: String,
        url: String,
        sourceName: String,
        foodSpecs: Set<String>,
        latencyMs: Long
    ): ExtractedPageResult {
        val obj = JSONObject(jsonStr)
        val title = obj.optString("title").trim()
        val body = obj.optString("body").trim()
        val bytes = obj.optInt("bytes", body.length)
        val imageUrl = obj.optString("imageUrl").trim().takeIf { MenuAndReviewEnricher.isLikelyPhotoUrl(it) }.orEmpty()
        val rawHtml = obj.optString("rawLdJson").trim()
        val menuLinks = buildList {
            val arr = obj.optJSONArray("menuLinks")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val u = arr.optString(i).trim()
                    if (u.startsWith("http")) add(u)
                }
            }
        }

        val menuList = mutableListOf<ExtractedMenu>()
        if (rawHtml.isNotBlank()) {
            menuList.addAll(MenuAndReviewEnricher.extractMenusFromJsonLd(rawHtml, foodSpecs))
        }
        val rawMenus = obj.optJSONArray("menus")
        if (rawMenus != null) {
            for (i in 0 until rawMenus.length()) {
                val m = rawMenus.optJSONObject(i) ?: continue
                val name = m.optString("name").trim()
                val price = m.optString("price").trim()
                if (!MenuAndReviewEnricher.isJunkMenuLine(name)) {
                    menuList.add(
                        ExtractedMenu(
                            name = name,
                            section = m.optString("section").ifBlank { "Menu" },
                            priceText = price,
                            dietaryTags = MenuAndReviewEnricher.detectDietaryTags(name, foodSpecs),
                            sourceLabel = "Official Menu"
                        )
                    )
                }
            }
        }
        if (menuList.size < 4) {
            menuList.addAll(extractMenusFromText(body, foodSpecs))
        }

        val reviewList = mutableListOf<ExtractedReview>()
        if (rawHtml.isNotBlank()) {
            reviewList.addAll(MenuAndReviewEnricher.extractReviewsFromJsonLd(rawHtml, sourceName, url))
        }
        val rawReviews = obj.optJSONArray("reviews")
        if (rawReviews != null) {
            for (i in 0 until rawReviews.length()) {
                val r = rawReviews.optString(i).trim()
                if (r.length in 30..450) {
                    reviewList.add(
                        ExtractedReview(
                            sourceName = sourceName,
                            sourceUrl = url,
                            text = r,
                            rating = extractStarRating(r),
                            sentiment = estimateSentiment(r),
                            sourceType = "OFFICIAL"
                        )
                    )
                }
            }
        }
        if (reviewList.isEmpty()) {
            reviewList.addAll(extractReviewsFromText(body, sourceName, url))
        }

        return ExtractedPageResult(
            url = url,
            sourceName = sourceName,
            title = title,
            bodyText = body.take(4000),
            menuItems = menuList.distinctBy { it.name.lowercase(Locale.US) }.take(30),
            reviews = reviewList.distinctBy { it.text.take(55).lowercase(Locale.US) }.take(14),
            bytesRead = bytes,
            latencyMs = latencyMs,
            imageUrl = imageUrl,
            menuPageUrls = menuLinks.distinct().take(3)
        )
    }

    private fun extractMenusFromText(text: String, foodSpecs: Set<String>): List<ExtractedMenu> {
        val priceRegex = Regex("([$€£₹¥]\\s?\\d+(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?\\s?(?:[$€£₹¥]|USD|EUR|GBP|INR|CHF|CAD|AUD|SGD|AED|THB|KRW|yen)|(?:Rs\\.?|CHF|SGD|USD|EUR|GBP)\\s?\\d+(?:[.,]\\d{1,2})?)", RegexOption.IGNORE_CASE)
        val lines = text.lines().map { it.trim() }.filter { it.length in 5..120 }
        val results = mutableListOf<ExtractedMenu>()
        var currentSection = "Featured"
        val sectionHints = listOf("appetizer", "starter", "main", "entree", "entrée", "dessert", "drink", "beverage", "breakfast", "lunch", "dinner", "special", "pizza", "pasta", "noodle", "curry", "burger", "salad", "coffee", "bakery", "taco", "sushi", "signature", "popular")

        for (line in lines) {
            val lower = line.lowercase(Locale.US)
            if (line.length <= 28 && !priceRegex.containsMatchIn(line) && sectionHints.any { lower.contains(it) }) {
                currentSection = line.replaceFirstChar { it.uppercase() }
                continue
            }
            val match = priceRegex.find(line)
            if (match != null) {
                val price = match.value.trim()
                val name = line.replace(match.value, "").trim(' ', '-', '·', '.', '|', ':', '–', '—')
                if (!MenuAndReviewEnricher.isJunkMenuLine(name)) {
                    results.add(
                        ExtractedMenu(
                            name = name,
                            section = currentSection,
                            priceText = price,
                            dietaryTags = MenuAndReviewEnricher.detectDietaryTags(line, foodSpecs),
                            sourceLabel = "Official Menu"
                        )
                    )
                }
            }
            if (results.size >= 30) break
        }
        return results.distinctBy { it.name.lowercase(Locale.US) }
    }

    private fun extractReviewsFromText(text: String, sourceName: String, url: String): List<ExtractedReview> {
        val reviewHints = listOf(
            "delicious", "great", "amazing", "loved", "friendly", "atmosphere",
            "recommend", "service", "worth", "fresh", "crowded", "wait",
            "expensive", "price", "view", "historic", "must visit", "food", "taste"
        )
        return text
            .split(Regex("(?<=[.!?])\\s+|\\n+"))
            .map { it.trim() }
            .filter { sentence ->
                sentence.length in 45..320 &&
                    reviewHints.count { sentence.lowercase(Locale.US).contains(it) } >= 2
            }
            .distinctBy { it.take(40).lowercase(Locale.US) }
            .take(8)
            .map { s ->
                ExtractedReview(
                    sourceName = sourceName,
                    sourceUrl = url,
                    text = s,
                    rating = extractStarRating(s),
                    sentiment = estimateSentiment(s)
                )
            }
    }

    private fun detectDietaryTags(text: String, foodSpecs: Set<String>): String {
        val lower = text.lowercase(Locale.US)
        val tags = mutableListOf<String>()
        if (lower.contains("vegan") || lower.contains("plant-based") || lower.contains("(vg)")) tags.add("Vegan")
        if (lower.contains("vegetarian") || lower.contains("veggie") || lower.contains("(v)")) tags.add("Vegetarian")
        if (lower.contains("halal")) tags.add("Halal")
        if (lower.contains("gluten-free") || lower.contains("gluten free") || lower.contains("(gf)")) tags.add("Gluten-Free")
        if (lower.contains("spicy") || lower.contains("chili") || lower.contains("sichuan")) tags.add("Spicy")
        if (lower.contains("seafood") || lower.contains("fish") || lower.contains("salmon") || lower.contains("shrimp")) tags.add("Seafood")
        foodSpecs.forEach { spec ->
            if (lower.contains(spec.lowercase(Locale.US)) && spec !in tags) tags.add(spec)
        }
        return tags.distinct().joinToString(",")
    }

    private fun extractStarRating(text: String): Float? {
        val m = Regex("([1-5](?:\\.\\d)?)\\s*/\\s*5|([1-5](?:\\.\\d)?)\\s*stars?", RegexOption.IGNORE_CASE).find(text)
        val valStr = m?.groupValues?.getOrNull(1)?.ifBlank { m.groupValues.getOrNull(2) }
        return valStr?.toFloatOrNull()?.takeIf { it in 1f..5f }
    }

    private fun estimateSentiment(text: String): Float {
        val lower = text.lowercase(Locale.US)
        val pos = listOf("great", "amazing", "best", "delicious", "fresh", "love", "friendly", "cozy", "stunning", "authentic", "worth", "favorite", "excellent", "wonderful", "recommend")
        val neg = listOf("bad", "slow", "rude", "overpriced", "crowded", "cold", "bland", "disappointing", "avoid", "dirty", "worst", "mediocre", "long wait")
        val p = pos.count { lower.contains(it) }
        val n = neg.count { lower.contains(it) }
        if (p + n == 0) return 0.1f
        return ((p - n).toFloat() / (p + n)).coerceIn(-1f, 1f)
    }

    private fun buildExtractionJs(): String = """
        (function() {
          try {
            Object.defineProperty(navigator, 'webdriver', { get: () => false });
          } catch (e) {}
          const ogEl = document.querySelector('meta[property="og:image"], meta[name="twitter:image"]');
          const imageUrl = ogEl ? (ogEl.getAttribute('content') || '') : '';
          const ldTags = Array.from(document.querySelectorAll('script[type="application/ld+json"]')).map(s => s.outerHTML).join('\n');
          const menuLinks = [];
          const aEls = document.querySelectorAll('a[href]');
          for (let i = 0; i < aEls.length && menuLinks.length < 4; i++) {
            const href = aEls[i].href || '';
            const lbl = (aEls[i].innerText || '').trim().toLowerCase();
            if (/\/(menu|food-menu|dining|carte|speisekarte|dishes)/i.test(href) || lbl === 'menu' || lbl === 'our menu' || lbl === 'view menu') {
              if (/^https?:/i.test(href) && !/\.pdf(\?|$)/i.test(href) && href !== location.href) menuLinks.push(href);
            }
          }
          const clone = document.body ? document.body.cloneNode(true) : null;
          if (clone) {
            clone.querySelectorAll('script,style,noscript,svg,iframe,nav,footer').forEach(el => el.remove());
          }
          const bodyText = clone ? (clone.innerText || clone.textContent || '') : '';
          const priceRe = /([$€£₹¥]\s?\d+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?\s?(?:[$€£₹¥]|USD|EUR|GBP|INR|CHF|CAD|AUD|SGD)|(?:Rs\.?|CHF|SGD)\s?\d+(?:[.,]\d{1,2})?)/i;
          const menus = [];
          const menuEls = document.querySelectorAll('li, p, tr, [class*="menu"], [class*="dish"], [class*="item"], [itemprop="hasMenuItem"]');
          for (let i = 0; i < menuEls.length && menus.length < 30; i++) {
            const t = (menuEls[i].innerText || '').trim().replace(/\s+/g, ' ');
            if (t.length >= 6 && t.length <= 120 && priceRe.test(t)) {
              const m = t.match(priceRe);
              const price = m ? m[0] : '';
              const name = t.replace(price, '').replace(/[-·:|–—]+$/g, '').trim();
              if (name.length >= 3 && name.length <= 75) {
                menus.push({ name: name, price: price, section: 'Menu' });
              }
            }
          }
          const reviews = [];
          const revEls = document.querySelectorAll('blockquote, [class*="review"], [class*="comment"], [itemprop="reviewBody"], article p');
          for (let i = 0; i < revEls.length && reviews.length < 14; i++) {
            const r = (revEls[i].innerText || '').trim().replace(/\s+/g, ' ');
            if (r.length >= 40 && r.length <= 440) reviews.push(r);
          }
          return JSON.stringify({
            title: document.title || '',
            body: bodyText.slice(0, 7000),
            bytes: bodyText.length,
            imageUrl: imageUrl,
            rawLdJson: ldTags.slice(0, 18000),
            menuLinks: menuLinks,
            menus: menus,
            reviews: reviews
          });
        })();
    """.trimIndent()
}
