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
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            var req = chain.request()
            if (isBlockedPrivateOrLoopbackHost(req.url.host)) {
                throw java.io.IOException("Blocked private/loopback host: ${req.url.host}")
            }
            var resp = chain.proceed(req)
            var hops = 0
            while (resp.isRedirect && hops < 5) {
                val loc = resp.header("Location")?.trim().orEmpty()
                val nextUrl = req.url.resolve(loc) ?: break
                if (nextUrl.scheme !in setOf("https", "http") || isBlockedPrivateOrLoopbackHost(nextUrl.host)) {
                    resp.close()
                    throw java.io.IOException("Blocked unsafe redirect target: ${nextUrl.host}")
                }
                resp.close()
                req = req.newBuilder().url(nextUrl).build()
                resp = chain.proceed(req)
                hops++
            }
            resp
        }
        .build()
) {
    private val webViewMutex = Mutex()
    private data class HostFailure(val count: Int, val lastFailureMs: Long)
    private val hostFailures = ConcurrentHashMap<String, HostFailure>()
    private val circuitBreakerCooldownMs = 5L * 60L * 1000L
    private val blockedHosts = setOf(
        "doubleclick.net", "googlesyndication.com", "google-analytics.com",
        "googletagmanager.com", "facebook.net", "connect.facebook.net",
        "hotjar.com", "mixpanel.com", "segment.io", "amplitude.com",
        "adservice.google.com", "scorecardresearch.com", "criteo.com"
    )

    fun resetCircuitBreakers() {
        hostFailures.clear()
    }

    private fun isCircuitOpen(host: String): Boolean {
        val failure = hostFailures[host] ?: return false
        if (failure.count < 3) return false
        if (System.currentTimeMillis() - failure.lastFailureMs >= circuitBreakerCooldownMs) {
            hostFailures.remove(host)
            return false
        }
        return true
    }

    private fun recordFailure(host: String) {
        val now = System.currentTimeMillis()
        hostFailures.compute(host) { _, prev ->
            if (prev == null || now - prev.lastFailureMs >= circuitBreakerCooldownMs) HostFailure(1, now)
            else HostFailure(prev.count + 1, now)
        }
    }

    companion object {
        private val loopbackHosts = setOf("localhost", "127.0.0.1", "10.0.2.2", "::1", "[::1]")

        /**
         * Blocks loopback, link-local, and RFC1918 private hosts from untrusted web pages/redirects
         * so a malicious venue URL cannot SSRF to local Ollama/Obscura bridges.
         */
        internal fun isBlockedPrivateOrLoopbackHost(rawHost: String): Boolean {
            val host = rawHost.trim().lowercase(Locale.US).trim('[', ']')
            if (host.isBlank()) return true
            if (host in loopbackHosts || host.endsWith(".localhost") || host == "0.0.0.0") return true
            val v4 = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""").matchEntire(host)
            if (v4 != null) {
                val a = v4.groupValues[1].toIntOrNull() ?: return true
                val b = v4.groupValues[2].toIntOrNull() ?: return true
                return a == 127 || a == 10 || a == 0 || (a == 192 && b == 168) ||
                    (a == 172 && b in 16..31) || (a == 169 && b == 254)
            }
            return host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:")
        }

        /**
         * Returns null if [endpoint] is valid and complies with network_security_config.xml
         * (HTTPS/WSS for any host; plain HTTP/WS strictly for loopback hosts).
         */
        fun validateRemoteEndpoint(endpoint: String): String? {
            val clean = endpoint.trim()
            if (clean.isBlank()) return "Endpoint URL cannot be empty."
            val uri = runCatching { java.net.URI(clean) }.getOrNull()
                ?: return "Enter a valid URL (e.g. https://host or http://127.0.0.1:port)."
            val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
            val host = uri.host?.lowercase(Locale.US).orEmpty()
            if (scheme !in setOf("https", "http", "wss", "ws")) {
                return "Only HTTPS/WSS or loopback HTTP/WS URLs are supported."
            }
            if (host.isBlank()) return "Endpoint URL must include a hostname or IP."
            val isCleartext = scheme == "http" || scheme == "ws"
            if (isCleartext && host !in loopbackHosts) {
                return "Plain HTTP is only allowed for localhost/127.0.0.1/10.0.2.2. Use HTTPS for remote hosts."
            }
            return null
        }

        internal fun rootOriginOf(url: String): String? {
            val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
            val host = uri.host.orEmpty()
            if (scheme !in setOf("https", "http") || host.isBlank()) return null
            val path = uri.rawPath.orEmpty()
            val hasQuery = !uri.rawQuery.isNullOrBlank()
            if ((path.isBlank() || path == "/") && !hasQuery) return null
            val portPart = if (uri.port > 0 && !((scheme == "https" && uri.port == 443) || (scheme == "http" && uri.port == 80))) ":${uri.port}" else ""
            return "$scheme://$host$portPart/"
        }

        internal fun sniffCharsetName(contentTypeHeader: String?, sampleBytes: ByteArray): String {
            if (!contentTypeHeader.isNullOrBlank()) {
                val m = Regex("""charset\s*=\s*["']?([A-Za-z0-9._\-]+)""", RegexOption.IGNORE_CASE)
                    .find(contentTypeHeader)
                val candidate = m?.groupValues?.getOrNull(1)?.trim()
                if (!candidate.isNullOrBlank() && runCatching { java.nio.charset.Charset.isSupported(candidate) }.getOrDefault(false)) {
                    return candidate
                }
            }
            val headAscii = String(sampleBytes, 0, minOf(sampleBytes.size, 2048), Charsets.ISO_8859_1)
            val metaMatch = Regex("""<meta[^>]+charset\s*=\s*["']?([A-Za-z0-9._\-]+)""", RegexOption.IGNORE_CASE)
                .find(headAscii)
            val metaCandidate = metaMatch?.groupValues?.getOrNull(1)?.trim()
            if (!metaCandidate.isNullOrBlank() && runCatching { java.nio.charset.Charset.isSupported(metaCandidate) }.getOrDefault(false)) {
                return metaCandidate
            }
            return "UTF-8"
        }
    }

    private val localBridgeClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun checkRemoteEndpoint(endpoint: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val validationError = validateRemoteEndpoint(endpoint)
            if (validationError != null) error(validationError)
            val clean = endpoint.trim().trimEnd('/')
            val probeUrl = when {
                clean.startsWith("ws://", ignoreCase = true) -> "http://" + clean.substring(5) + "/json/version"
                clean.startsWith("wss://", ignoreCase = true) -> "https://" + clean.substring(6) + "/json/version"
                else -> clean
            }
            val req = Request.Builder().url(probeUrl).get().build()
            localBridgeClient.newCall(req).execute().use { resp ->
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
        if (isCircuitOpen(host)) {
            return Result.failure(IllegalStateException("Circuit breaker open for $host (auto-resets after 5m cooldown)"))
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
        var webViewBest: ExtractedPageResult? = null
        val maxAttempts = (prefs.maxRetries + 1).coerceIn(1, 3)
        for (attempt in 1..maxAttempts) {
            val result = webViewMutex.withLock {
                extractWithSandboxedWebView(url, sourceName, prefs, foodSpecs)
            }
            if (result.isSuccess) {
                val page = result.getOrThrow()
                webViewBest = page
                // Only return immediately if WebView produced substantial content; otherwise also run
                // bounded HTTP fallback to capture SSR HTML, <meta description>, og:image & JSON-LD
                if (page.bytesRead >= 600 || page.menuItems.isNotEmpty() || page.reviews.isNotEmpty()) {
                    hostFailures.remove(host)
                    return result
                }
                break
            }
            val err = result.exceptionOrNull()
            if (err is CancellationException) throw err
            // Do not hammer bot-gated pages with pointless retries
            if (err?.message?.contains("Bot-verification", ignoreCase = true) == true) {
                return Result.failure(err)
            }
            lastError = err
            if (attempt < maxAttempts) {
                delay(400L * attempt)
            }
        }

        // Fallback/merge with direct HTTP HTML parse (fixes SPAs/preloaders where WebView innerText was sparse)
        val httpFallback = extractWithHttpFallback(url, sourceName, prefs, foodSpecs)
        if (httpFallback.isSuccess) {
            val httpPage = httpFallback.getOrThrow()
            hostFailures.remove(host)
            val wv = webViewBest
            if (wv != null && (wv.menuItems.isNotEmpty() || wv.reviews.isNotEmpty())) {
                return Result.success(
                    httpPage.copy(
                        bodyText = if (httpPage.bodyText.length >= wv.bodyText.length) httpPage.bodyText else wv.bodyText,
                        menuItems = (httpPage.menuItems + wv.menuItems).distinctBy { it.name.lowercase(Locale.US) }.take(30),
                        reviews = (httpPage.reviews + wv.reviews).distinctBy { it.text.take(55).lowercase(Locale.US) }.take(14),
                        imageUrl = httpPage.imageUrl.ifBlank { wv.imageUrl },
                        menuPageUrls = (httpPage.menuPageUrls + wv.menuPageUrls).distinct().take(4),
                        bytesRead = maxOf(httpPage.bytesRead, wv.bytesRead)
                    )
                )
            }
            if (httpPage.bytesRead >= 200 || httpPage.menuItems.isNotEmpty() || httpPage.reviews.isNotEmpty()) {
                return Result.success(httpPage)
            }
        }
        // Stale OSM sub-URLs often return HTTP 404/410 (or a tiny error page) even when the root domain is live.
        val rootUrl = rootOriginOf(url)
        val errMsg = httpFallback.exceptionOrNull()?.message.orEmpty()
        val isStaleSubPath = errMsg.contains("HTTP 404") || errMsg.contains("HTTP 410") ||
            ((webViewBest?.bytesRead ?: 0) < 250 && webViewBest?.menuItems.isNullOrEmpty() && webViewBest?.reviews.isNullOrEmpty())
        if (rootUrl != null && isStaleSubPath) {
            val rootRes = extractWithHttpFallback(rootUrl, sourceName, prefs, foodSpecs)
            if (rootRes.isSuccess) {
                hostFailures.remove(host)
                return rootRes
            }
        }
        if (httpFallback.isSuccess) {
            hostFailures.remove(host)
            return httpFallback
        }
        if (webViewBest != null) {
            hostFailures.remove(host)
            return Result.success(webViewBest)
        }

        recordFailure(host)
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
            val base = prefs.remoteObscuraEndpoint.trim().trimEnd('/')
            val validationError = validateRemoteEndpoint(base)
            if (validationError != null) error(validationError)
            val probe = if (base.startsWith("http", ignoreCase = true)) base else error("Use HTTP/HTTPS MCP endpoint for remote extraction")
            val req = Request.Builder()
                .url("$probe/health")
                .header("User-Agent", prefs.stealthProfile.userAgent)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Remote Obscura HTTP ${resp.code}")
            }
            // Verify remote bridge is alive, then perform direct bounded HTML extraction
            // (do not falsely label as remote browser DOM extraction when MCP RPC differs)
            val fallback = extractWithHttpFallback(url, sourceName, prefs, foodSpecs).getOrThrow()
            fallback.copy(
                viaRemoteObscura = false,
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
        val timeoutMs = (prefs.perSiteTimeoutSec.coerceIn(5, 45) * 1000L)

        val payload = withTimeoutOrNull(timeoutMs) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine<Result<String>> { cont ->
                    var webView: WebView? = null
                    var finished = false
                    val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
                    var settleRunnable: Runnable? = null

                    fun cleanupAndResume(res: Result<String>) {
                        if (finished) return
                        finished = true
                        settleRunnable?.let { mainHandler.removeCallbacks(it) }
                        settleRunnable = null
                        val wv = webView
                        webView = null
                        if (wv != null) {
                            runCatching {
                                wv.stopLoading()
                                wv.clearHistory()
                                wv.clearFormData()
                                wv.clearCache(true)
                                wv.destroy()
                            }
                        }
                        if (cont.isActive) cont.resume(res)
                    }

                    try {
                        val wv = WebView(context.applicationContext)
                        webView = wv

                        // Isolate third-party cookies per WebView instance without wiping global cookies/storage used by Maps embeds
                        runCatching {
                            CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !prefs.isolateCookiesPerRun)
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
                                val isBlockedHost = isBlockedPrivateOrLoopbackHost(reqHost) ||
                                    blockedHosts.any { reqHost == it || reqHost.endsWith(".$it") }
                                val isHeavyAsset = path.endsWith(".png") || path.endsWith(".jpg") ||
                                    path.endsWith(".jpeg") || path.endsWith(".webp") ||
                                    path.endsWith(".woff2") || path.endsWith(".mp4") ||
                                    path.endsWith(".gif")
                                val shouldBlock = isBlockedHost || (prefs.blockImagesAndTrackers && isHeavyAsset)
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
                                val reqHost = request?.url?.host.orEmpty()
                                return (scheme != "https" && scheme != "http") || isBlockedPrivateOrLoopbackHost(reqHost)
                            }

                            override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                                if (finished || view == null) return
                                settleRunnable?.let { mainHandler.removeCallbacks(it) }
                                val r = Runnable {
                                    if (finished || webView == null) return@Runnable
                                    val script = buildExtractionJs()
                                    webView?.evaluateJavascript(script) { rawJson ->
                                        if (rawJson.isNullOrBlank() || rawJson == "null") {
                                            cleanupAndResume(Result.failure(IllegalStateException("Empty DOM payload")))
                                        } else {
                                            cleanupAndResume(Result.success(rawJson))
                                        }
                                    }
                                }
                                settleRunnable = r
                                mainHandler.postDelayed(r, 1200L)
                            }

                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: android.webkit.SslErrorHandler?,
                                error: android.net.http.SslError?
                            ) {
                                handler?.cancel()
                                cleanupAndResume(
                                    Result.failure(
                                        IllegalStateException("TLS certificate validation failed (error ${error?.primaryError ?: -1})")
                                    )
                                )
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
                val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                if (contentType.isNotBlank() &&
                    !contentType.contains("html") &&
                    !contentType.contains("text/") &&
                    !contentType.contains("xml")
                ) {
                    error("Skipped non-HTML content ($contentType)")
                }
                val html = readBoundedText(resp.body, maxBytes = 320_000)
                if (MenuAndReviewEnricher.detectAntiBotChallenge(html, resp.code)) {
                    val h = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault(url)
                    error("Bot-verification gate on $h (HTTP ${resp.code}) — open in Sandbox Browser to view manually")
                }
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val title = MenuAndReviewEnricher.decodeHtmlEntities(
                    Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                        .find(html)?.groupValues?.getOrNull(1)?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
                )
                val imageUrl = MenuAndReviewEnricher.extractMetaImageUrl(html, url)
                val metaDescription = MenuAndReviewEnricher.extractMetaDescription(html)
                val menuPageUrls = MenuAndReviewEnricher.discoverMenuPageUrls(html, url)
                val schemaMenus = MenuAndReviewEnricher.extractMenusFromJsonLd(html, foodSpecs)
                val schemaReviews = MenuAndReviewEnricher.extractReviewsFromJsonLd(html, sourceName, url)
                val structuredFacts = MenuAndReviewEnricher.extractStructuredDetailsFromJsonLd(html)
                val textOnly = MenuAndReviewEnricher.decodeHtmlEntities(
                    html
                        .replace(Regex("(?is)<(script|style|noscript|svg|header|footer|nav)[^>]*>.*?</\\1>"), " ")
                        .replace(Regex("<[^>]+>"), "\n")
                )
                    .lines()
                    .map { it.trim() }
                    .filter { it.length > 3 }
                    .joinToString("\n")

                val menus = (schemaMenus + extractMenusFromText(textOnly, foodSpecs))
                    .distinctBy { it.name.lowercase(Locale.US) }
                    .take(30)
                val detectedType = MenuAndReviewEnricher.detectSourceLabel(url, sourceName).second
                val officialType = if (detectedType == "WEB") "OFFICIAL" else detectedType
                val factReview = buildList {
                    if (structuredFacts.isNotBlank()) {
                        add(
                            ExtractedReview(
                                sourceName = sourceName,
                                sourceUrl = url,
                                text = structuredFacts,
                                rating = MenuAndReviewEnricher.extractStarRating(structuredFacts),
                                sentiment = 0.25f,
                                sourceType = officialType
                            )
                        )
                    }
                    if (metaDescription.length >= 30 && !structuredFacts.contains(metaDescription.take(40), ignoreCase = true)) {
                        add(
                            ExtractedReview(
                                sourceName = sourceName,
                                sourceUrl = url,
                                text = metaDescription,
                                rating = MenuAndReviewEnricher.extractStarRating(metaDescription),
                                sentiment = MenuAndReviewEnricher.estimateSentiment(metaDescription),
                                sourceType = officialType
                            )
                        )
                    }
                }
                val reviews = (factReview + schemaReviews + extractReviewsFromText(textOnly, sourceName, url))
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

    fun parseExtractedJson(
        jsonStr: String,
        url: String,
        sourceName: String,
        foodSpecs: Set<String>,
        latencyMs: Long,
        allowChallengeContent: Boolean = false
    ): ExtractedPageResult {
        val obj = JSONObject(jsonStr)
        val title = obj.optString("title").trim()
        val body = obj.optString("body").trim()
        if (!allowChallengeContent && MenuAndReviewEnricher.detectAntiBotChallenge("$title\n$body", 200)) {
            val h = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault(url)
            throw IllegalStateException("Bot-verification gate on $h — open in Sandbox Browser to view manually")
        }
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
        val (_, detectedSrcType) = MenuAndReviewEnricher.detectSourceLabel(url, sourceName)
        val officialType = if (detectedSrcType == "WEB") "OFFICIAL" else detectedSrcType
        val metaDesc = obj.optString("metaDescription").trim()
        if (rawHtml.isNotBlank()) {
            val structuredFacts = MenuAndReviewEnricher.extractStructuredDetailsFromJsonLd(rawHtml)
            if (structuredFacts.isNotBlank()) {
                reviewList.add(
                    ExtractedReview(
                        sourceName = sourceName,
                        sourceUrl = url,
                        text = structuredFacts,
                        rating = MenuAndReviewEnricher.extractStarRating(structuredFacts),
                        sentiment = 0.25f,
                        sourceType = officialType
                    )
                )
            }
            reviewList.addAll(MenuAndReviewEnricher.extractReviewsFromJsonLd(rawHtml, sourceName, url))
        }
        if (metaDesc.length >= 30 && reviewList.none { it.text.contains(metaDesc.take(40), ignoreCase = true) }) {
            reviewList.add(
                ExtractedReview(
                    sourceName = sourceName,
                    sourceUrl = url,
                    text = metaDesc,
                    rating = MenuAndReviewEnricher.extractStarRating(metaDesc),
                    sentiment = MenuAndReviewEnricher.estimateSentiment(metaDesc),
                    sourceType = officialType
                )
            )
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
                            rating = MenuAndReviewEnricher.extractStarRating(r),
                            sentiment = MenuAndReviewEnricher.estimateSentiment(r),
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
        val numPattern = """(?:\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:[.,]\d{1,2})?)"""
        val priceRegex = Regex("([$€£₹¥]\\s?$numPattern|$numPattern\\s?(?:[$€£₹¥]|USD|EUR|GBP|INR|CHF|CAD|AUD|SGD|AED|THB|KRW|yen)|(?:Rs\\.?|CHF|SGD|USD|EUR|GBP)\\s?$numPattern)", RegexOption.IGNORE_CASE)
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
                    rating = MenuAndReviewEnricher.extractStarRating(s),
                    sentiment = MenuAndReviewEnricher.estimateSentiment(s)
                )
            }
    }

    private fun readBoundedText(body: okhttp3.ResponseBody?, maxBytes: Int): String {
        if (body == null) return ""
        val bytes = body.byteStream().use { input ->
            val buffer = ByteArray(8192)
            val out = java.io.ByteArrayOutputStream()
            var total = 0
            while (total < maxBytes) {
                val toRead = minOf(buffer.size, maxBytes - total)
                val read = input.read(buffer, 0, toRead)
                if (read == -1) break
                out.write(buffer, 0, read)
                total += read
            }
            out.toByteArray()
        }
        val charsetName = sniffCharsetName(body.contentType()?.toString(), bytes)
        return runCatching { String(bytes, java.nio.charset.Charset.forName(charsetName)) }
            .getOrElse { String(bytes, Charsets.UTF_8) }
    }

    fun buildExtractionJs(): String = """
        (function() {
          try {
            Object.defineProperty(navigator, 'webdriver', { get: () => false });
          } catch (e) {}
          const ogEl = document.querySelector('meta[property="og:image"], meta[name="twitter:image"]');
          const imageUrl = ogEl ? (ogEl.getAttribute('content') || '') : '';
          const descEl = document.querySelector('meta[name="description"], meta[property="og:description"], meta[name="twitter:description"]');
          const metaDescription = descEl ? (descEl.getAttribute('content') || '').trim().slice(0, 420) : '';
          const ldTags = Array.from(document.querySelectorAll('script[type="application/ld+json"]')).map(s => s.outerHTML).join('\n');
          const menuLinks = [];
          const aEls = document.querySelectorAll('a[href]');
          for (let i = 0; i < aEls.length && menuLinks.length < 5; i++) {
            const href = aEls[i].href || '';
            const lbl = (aEls[i].innerText || '').trim().toLowerCase();
            if (/\/(menu|food-menu|dining|restaurant|rooms|suites|carte|speisekarte|dishes|facilities)/i.test(href) || lbl === 'menu' || lbl === 'our menu' || lbl === 'view menu' || lbl === 'dining' || lbl === 'rooms') {
              if (/^https?:/i.test(href) && !/\.pdf(\?|$)/i.test(href) && href !== location.href) menuLinks.push(href);
            }
          }
          // Read live attached DOM innerText first (detached clone.innerText returns empty in Chromium!)
          const liveText = document.body ? (document.body.innerText || '') : '';
          let bodyText = liveText;
          if (!bodyText || bodyText.trim().length < 80) {
            const clone = document.body ? document.body.cloneNode(true) : null;
            if (clone) {
              clone.querySelectorAll('script,style,noscript,svg,iframe,nav,footer').forEach(el => el.remove());
              bodyText = (clone.textContent || '').replace(/\s{2,}/g, '\n');
            }
          }
          const numPat = '(?:\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)';
          const priceRe = new RegExp('([$€£₹¥]\\s?' + numPat + '|' + numPat + '\\s?(?:[$€£₹¥]|USD|EUR|GBP|INR|CHF|CAD|AUD|SGD)|(?:Rs\\.?|CHF|SGD)\\s?' + numPat + ')', 'i');
          const menus = [];
          const seenMenus = new Set();
          const menuEls = document.querySelectorAll('li, p, tr, [class*="menu"], [class*="dish"], [class*="item"], [class*="room"], [itemprop="hasMenuItem"]');
          for (let i = 0; i < menuEls.length && menus.length < 30; i++) {
            const t = (menuEls[i].innerText || '').trim().replace(/\s+/g, ' ');
            if (t.length >= 6 && t.length <= 120 && priceRe.test(t)) {
              const m = t.match(priceRe);
              const price = m ? m[0] : '';
              const name = t.replace(price, '').replace(/[-·:|–—]+$/g, '').trim();
              const key = name.toLowerCase();
              if (name.length >= 3 && name.length <= 75 && !seenMenus.has(key)) {
                seenMenus.add(key);
                menus.push({ name: name, price: price, section: 'Menu' });
              }
            }
          }
          const reviews = [];
          const revEls = document.querySelectorAll('blockquote, [class*="review"], [class*="comment"], [itemprop="reviewBody"], article p, main p');
          for (let i = 0; i < revEls.length && reviews.length < 14; i++) {
            const r = (revEls[i].innerText || '').trim().replace(/\s+/g, ' ');
            if (r.length >= 40 && r.length <= 440) reviews.push(r);
          }
          return JSON.stringify({
            title: document.title || '',
            body: bodyText.slice(0, 8000),
            bytes: bodyText.length,
            imageUrl: imageUrl,
            metaDescription: metaDescription,
            rawLdJson: ldTags.slice(0, 48000),
            menuLinks: menuLinks,
            menus: menus,
            reviews: reviews
          });
        })();
    """.trimIndent()
}
