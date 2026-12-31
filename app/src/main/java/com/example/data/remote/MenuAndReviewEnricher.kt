package com.example.data.remote

import com.example.data.local.ReviewSnippetEntity
import com.example.data.model.ExtractedMenu
import com.example.data.model.ExtractedReview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

/**
 * Shared enrichment helpers for collating multi-source reviews (Google Reviews,
 * TripAdvisor, Yelp, Zomato, Eater, Michelin, Reddit, official websites), extracting
 * real menu items (Schema.org JSON-LD, sub-page /menu discovery, broad currency regex,
 * and review-mined dish mentions), and resolving real venue photos (og:image, JSON-LD image).
 */
object MenuAndReviewEnricher {

    private val junkMenuTokens = listOf(
        "gift card", "delivery fee", "minimum order", "copyright", "privacy",
        "cookie", "shipping", "subtotal", "total ", "service charge", "reservation deposit",
        "cancellation", "ticket adult", "parking fee", "subscribe", "newsletter", "all rights"
    )

    private val dishDictionary = listOf(
        // Italian / Pizza / Pasta
        "margherita pizza", "pepperoni pizza", "truffle pasta", "carbonara", "cacio e pepe",
        "lasagna", "bolognese", "ravioli", "gnocchi", "risotto", "tiramisu", "gelato",
        "bruschetta", "burrata", "focaccia", "cannoli", "calzone", "pesto pasta", "fettuccine alfredo",
        // Japanese / Asian
        "tonkotsu ramen", "shoyu ramen", "miso ramen", "ramen", "gyoza", "takoyaki", "okonomiyaki",
        "sushi", "sashimi", "nigiri", "omakase", "tempura", "katsu curry", "chicken katsu", "udon",
        "soba", "bibimbap", "kimchi fried rice", "bulgogi", "korean bbq", "pad thai", "green curry",
        "red curry", "massaman curry", "tom yum", "pho", "banh mi", "spring rolls", "dumplings",
        "dim sum", "xiao long bao", "bao buns", "peking duck", "fried rice", "chow mein", "kung pao",
        // Indian / South Asian
        "butter chicken", "chicken tikka masala", "tikka masala", "biryani", "garlic naan", "naan",
        "masala dosa", "dosa", "idli", "samosa", "chole bhature", "paneer tikka", "palak paneer",
        "dal makhani", "tandoori chicken", "pani puri", "chaat", "gulab jamun", "mango lassi",
        // Mexican / Latin
        "al pastor tacos", "birria tacos", "fish tacos", "street tacos", "tacos", "burrito",
        "quesadilla", "enchiladas", "guacamole", "ceviche", "churros", "empanadas", "nachos",
        // Mediterranean / Middle Eastern
        "hummus", "falafel", "shawarma", "kebab", "baba ganoush", "shakshuka", "baklava",
        "gyro", "spanakopita", "tzatziki", "lamb chops", "grilled octopus",
        // Bakery / Cafe / Breakfast / Western
        "croissant", "almond croissant", "pain au chocolat", "sourdough", "avocado toast",
        "eggs benedict", "french toast", "pancakes", "waffles", "bagel", "flat white", "cappuccino",
        "matcha latte", "iced latte", "espresso", "cold brew", "chai latte", "cheesecake",
        "crème brûlée", "creme brulee", "chocolate cake", "macaron", "cinnamon roll", "brioche",
        "smashed burger", "cheeseburger", "wagyu burger", "burger", "lobster roll", "fish and chips",
        "clam chowder", "french onion soup", "steak frites", "ribeye", "caesar salad", "cobb salad",
        "fried chicken", "bbq ribs", "brisket", "oysters", "paella", "patatas bravas", "tapas"
    ).sortedByDescending { it.length }

    private val sourceDomainLabels = listOf(
        "tripadvisor" to ("TripAdvisor" to "TRIPADVISOR"),
        "yelp." to ("Yelp" to "YELP"),
        "google." to ("Google Reviews" to "GOOGLE"),
        "maps.app.goo.gl" to ("Google Reviews" to "GOOGLE"),
        "zomato." to ("Zomato" to "WEB"),
        "swiggy." to ("Swiggy Dineout" to "WEB"),
        "opentable." to ("OpenTable" to "WEB"),
        "resy." to ("Resy" to "WEB"),
        "eater." to ("Eater" to "WEB"),
        "michelin." to ("Michelin Guide" to "WEB"),
        "timeout." to ("Time Out" to "WEB"),
        "lonelyplanet." to ("Lonely Planet" to "WEB"),
        "reddit." to ("Reddit" to "REDDIT"),
        "theinfatuation." to ("The Infatuation" to "WEB"),
        "foursquare." to ("Foursquare" to "WEB")
    )

    fun normalizePlaceName(name: String): String {
        val decomposed = Normalizer.normalize(name.trim(), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.US)
            .removePrefix("the ")
            .replace(Regex("[^a-z0-9 ]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun isRelevantToPlace(text: String, placeName: String): Boolean {
        val normText = normalizePlaceName(text)
        val normPlace = normalizePlaceName(placeName)
        if (normPlace.isBlank()) return false
        if (normText.contains(normPlace)) return true
        val coreTokens = normPlace.split(" ").filter {
            it.length >= 3 && it !in setOf("restaurant", "cafe", "bakery", "bar", "hotel", "museum", "park", "the", "and")
        }
        if (coreTokens.isEmpty()) return normText.contains(normPlace.take(6))
        val hits = coreTokens.count { normText.contains(it) }
        return if (coreTokens.size <= 2) hits == coreTokens.size else hits >= 2
    }

    fun detectSourceLabel(url: String, defaultLabel: String = "Web Review"): Pair<String, String> {
        val lower = url.lowercase(Locale.US)
        sourceDomainLabels.forEach { (needle, pair) ->
            if (lower.contains(needle)) return pair
        }
        val host = runCatching {
            URI(url).host.orEmpty().removePrefix("www.").substringBefore('.')
        }.getOrDefault("")
        val formatted = host.replaceFirstChar { it.uppercase() }.takeIf { it.length in 3..22 } ?: defaultLabel
        return formatted to "WEB"
    }

    fun detectDietaryTags(text: String, foodSpecs: Set<String>): String {
        val lower = text.lowercase(Locale.US)
        val tags = mutableListOf<String>()
        if (lower.contains("vegan") || lower.contains("plant-based") || lower.contains("(vg)")) tags.add("Vegan")
        if (lower.contains("vegetarian") || lower.contains("veggie") || lower.contains("(v)") || lower.contains("paneer")) tags.add("Vegetarian")
        if (lower.contains("halal")) tags.add("Halal")
        if (lower.contains("kosher")) tags.add("Kosher")
        if (lower.contains("gluten-free") || lower.contains("gluten free") || lower.contains("(gf)")) tags.add("Gluten-Free")
        if (lower.contains("spicy") || lower.contains("chili") || lower.contains("sichuan") || lower.contains("jalapeno") || lower.contains("masala")) tags.add("Spicy")
        if (lower.contains("seafood") || lower.contains("fish") || lower.contains("salmon") || lower.contains("shrimp") || lower.contains("lobster") || lower.contains("prawn") || lower.contains("octopus")) tags.add("Seafood")
        if (lower.contains("high protein") || lower.contains("grilled chicken") || lower.contains("steak") || lower.contains("eggs")) tags.add("High Protein")
        foodSpecs.forEach { spec ->
            if (spec.isNotBlank() && lower.contains(spec.lowercase(Locale.US)) && spec !in tags) tags.add(spec)
        }
        return tags.distinct().joinToString(",")
    }

    fun extractMetaImageUrl(html: String, baseUrl: String): String {
        val patterns = listOf(
            Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:image["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+name=["']twitter:image(?::src)?["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+name=["']twitter:image(?::src)?["']""", RegexOption.IGNORE_CASE)
        )
        for (p in patterns) {
            val raw = p.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val resolved = resolveHttpUrl(raw, baseUrl)
            if (isLikelyPhotoUrl(resolved)) return resolved
        }
        // Fallback to JSON-LD image
        val ldBlocks = Regex("""<script[^>]+type=["']application/ld\+json["'][^>]*>(.*?)</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(html)
        for (m in ldBlocks) {
            val rawJson = m.groupValues.getOrNull(1)?.trim().orEmpty()
            val img = findJsonLdImage(rawJson)
            val resolved = resolveHttpUrl(img, baseUrl)
            if (isLikelyPhotoUrl(resolved)) return resolved
        }
        return ""
    }

    fun isLikelyPhotoUrl(url: String): Boolean {
        if (!url.startsWith("https://")) return false
        val lower = url.lowercase(Locale.US)
        if (lower.endsWith(".svg") || lower.endsWith(".ico") || lower.contains("favicon") || lower.contains("logo") && lower.contains("icon")) return false
        if (lower.contains("placeholder") || lower.contains("1x1") || lower.contains("spacer")) return false
        return true
    }

    private fun resolveHttpUrl(candidate: String, baseUrl: String): String {
        val clean = candidate.trim().replace("&amp;", "&")
        if (clean.isBlank()) return ""
        return runCatching {
            when {
                clean.startsWith("https://") -> clean
                clean.startsWith("//") -> "https:$clean"
                clean.startsWith("http://") -> clean.replaceFirst("http://", "https://")
                else -> URI(baseUrl).resolve(clean).toString().replaceFirst("http://", "https://")
            }
        }.getOrDefault("")
    }

    private fun findJsonLdImage(rawJson: String): String {
        return runCatching {
            val trimmed = rawJson.trim()
            val root: Any = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
            extractImageRecursive(root)
        }.getOrDefault("")
    }

    private fun extractImageRecursive(node: Any?): String {
        when (node) {
            is String -> if (node.startsWith("http")) return node
            is JSONArray -> {
                for (i in 0 until node.length().coerceAtMost(8)) {
                    val found = extractImageRecursive(node.opt(i))
                    if (found.isNotBlank()) return found
                }
            }
            is JSONObject -> {
                val img = node.opt("image")
                val found = extractImageRecursive(img)
                if (found.isNotBlank()) return found
                val graph = node.optJSONArray("@graph")
                if (graph != null) return extractImageRecursive(graph)
            }
        }
        return ""
    }

    fun discoverMenuPageUrls(html: String, baseUrl: String): List<String> {
        val baseHost = runCatching { URI(baseUrl).host?.lowercase(Locale.US).orEmpty() }.getOrDefault("")
        val hrefRegex = Regex("""<a[^>]+href=["']([^"'#]+)["'][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val hints = listOf("/menu", "food-menu", "dinner-menu", "lunch-menu", "/dining", "/carte", "/speisekarte", "/menue", "/dishes", "/eat")
        val found = linkedSetOf<String>()
        for (m in hrefRegex.findAll(html)) {
            val href = m.groupValues.getOrNull(1).orEmpty().trim()
            val label = m.groupValues.getOrNull(2).orEmpty().replace(Regex("<[^>]+>"), "").trim().lowercase(Locale.US)
            if (href.isBlank() || href.startsWith("mailto:") || href.startsWith("tel:") || href.endsWith(".pdf", true)) continue
            val resolved = resolveHttpUrl(href, baseUrl)
            if (resolved.isBlank() || resolved == baseUrl) continue
            val targetHost = runCatching { URI(resolved).host?.lowercase(Locale.US).orEmpty() }.getOrDefault("")
            val isMenuLike = hints.any { resolved.lowercase(Locale.US).contains(it) } ||
                label in setOf("menu", "our menu", "view menu", "food", "food menu", "dining", "la carte", "carte")
            val sameDomainOrMenuPlatform = targetHost == baseHost ||
                targetHost.contains("toasttab.com") || targetHost.contains("getbento.com") ||
                targetHost.contains("square.site") || targetHost.contains("menupages.com")
            if (isMenuLike && sameDomainOrMenuPlatform) {
                found.add(resolved)
                if (found.size >= 3) break
            }
        }
        return found.toList()
    }

    fun extractMenusFromJsonLd(html: String, foodSpecs: Set<String>): List<ExtractedMenu> {
        val blocks = Regex("""<script[^>]+type=["']application/ld\+json["'][^>]*>(.*?)</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(html)
        val out = mutableListOf<ExtractedMenu>()
        for (m in blocks) {
            val raw = m.groupValues.getOrNull(1)?.trim().orEmpty()
            if (raw.isBlank()) continue
            runCatching {
                val root: Any = if (raw.startsWith("[")) JSONArray(raw) else JSONObject(raw)
                walkJsonLdForMenus(root, "Featured", foodSpecs, out)
            }
        }
        return out.distinctBy { it.name.lowercase(Locale.US) }.take(30)
    }

    private fun walkJsonLdForMenus(
        node: Any?,
        currentSection: String,
        foodSpecs: Set<String>,
        out: MutableList<ExtractedMenu>
    ) {
        if (out.size >= 36 || node == null) return
        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) walkJsonLdForMenus(node.opt(i), currentSection, foodSpecs, out)
            }
            is JSONObject -> {
                val typeStr = node.optString("@type").lowercase(Locale.US)
                val secName = if (typeStr.contains("menusection")) {
                    node.optString("name").ifBlank { currentSection }
                } else currentSection

                if (typeStr.contains("menuitem")) {
                    val name = node.optString("name").trim()
                    val desc = node.optString("description").replace(Regex("\\s+"), " ").trim().take(160)
                    val offers = node.optJSONObject("offers")
                    val priceVal = offers?.optString("price").orEmpty().ifBlank { offers?.optDouble("price", Double.NaN)?.takeIf { !it.isNaN() }?.toString().orEmpty() }
                    val currency = offers?.optString("priceCurrency").orEmpty()
                    val priceText = when {
                        priceVal.isNotBlank() && currency.isNotBlank() -> "$currency $priceVal".trim()
                        priceVal.isNotBlank() -> priceVal
                        else -> ""
                    }
                    val dietRaw = node.opt("suitableForDiet")?.toString().orEmpty()
                    val imgRaw = extractImageRecursive(node.opt("image"))
                    if (name.length in 3..80 && !isJunkMenuLine(name)) {
                        out.add(
                            ExtractedMenu(
                                name = name,
                                section = currentSection.take(36),
                                priceText = priceText,
                                dietaryTags = detectDietaryTags("$name $desc $dietRaw", foodSpecs),
                                description = desc,
                                sourceLabel = "Schema.org Menu",
                                imageUrl = imgRaw.takeIf { isLikelyPhotoUrl(it) }.orEmpty()
                            )
                        )
                    }
                }
                val keys = listOf("@graph", "hasMenu", "hasMenuSection", "hasMenuItem", "itemListElement", "mainEntity")
                keys.forEach { k ->
                    if (node.has(k)) walkJsonLdForMenus(node.opt(k), secName, foodSpecs, out)
                }
            }
        }
    }

    fun extractReviewsFromJsonLd(html: String, defaultSourceName: String, url: String): List<ExtractedReview> {
        val blocks = Regex("""<script[^>]+type=["']application/ld\+json["'][^>]*>(.*?)</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(html)
        val out = mutableListOf<ExtractedReview>()
        for (m in blocks) {
            val raw = m.groupValues.getOrNull(1)?.trim().orEmpty()
            if (raw.isBlank()) continue
            runCatching {
                val root: Any = if (raw.startsWith("[")) JSONArray(raw) else JSONObject(raw)
                walkJsonLdForReviews(root, defaultSourceName, url, out)
            }
        }
        return out.distinctBy { it.text.take(60).lowercase(Locale.US) }.take(12)
    }

    private fun walkJsonLdForReviews(
        node: Any?,
        defaultSourceName: String,
        url: String,
        out: MutableList<ExtractedReview>
    ) {
        if (out.size >= 16 || node == null) return
        when (node) {
            is JSONArray -> for (i in 0 until node.length()) walkJsonLdForReviews(node.opt(i), defaultSourceName, url, out)
            is JSONObject -> {
                val typeStr = node.optString("@type").lowercase(Locale.US)
                if (typeStr == "review" || node.has("reviewBody")) {
                    val body = node.optString("reviewBody").replace(Regex("\\s+"), " ").trim().take(480)
                    if (body.length >= 25) {
                        val authorObj = node.opt("author")
                        val authorName = when (authorObj) {
                            is JSONObject -> authorObj.optString("name").trim()
                            is String -> authorObj.trim()
                            else -> ""
                        }
                        val ratingVal = node.optJSONObject("reviewRating")?.optDouble("ratingValue", Double.NaN)
                            ?.takeIf { !it.isNaN() && it in 1.0..5.0 }?.toFloat()
                        val published = node.optString("datePublished").trim().take(16)
                        val (_, srcType) = detectSourceLabel(url, defaultSourceName)
                        out.add(
                            ExtractedReview(
                                sourceName = defaultSourceName,
                                sourceUrl = url,
                                text = body,
                                rating = ratingVal,
                                sentiment = ratingVal?.let { ((it - 3f) / 2f).coerceIn(-1f, 1f) } ?: estimateSentiment(body),
                                authorName = authorName,
                                relativeTime = published,
                                sourceType = if (srcType == "WEB") "OFFICIAL" else srcType
                            )
                        )
                    }
                }
                listOf("@graph", "review", "reviews", "mainEntity").forEach { k ->
                    if (node.has(k)) walkJsonLdForReviews(node.opt(k), defaultSourceName, url, out)
                }
            }
        }
    }

    fun isJunkMenuLine(name: String): Boolean {
        val lower = name.lowercase(Locale.US)
        if (lower.length < 3 || lower.length > 78) return true
        if (junkMenuTokens.any { lower.contains(it) }) return true
        if (lower.count { it.isLetter() } < 3) return true
        return false
    }

    /**
     * Extracts real dishes explicitly mentioned inside collated Google Reviews, Reddit posts,
     * TripAdvisor/Yelp snippets, and web reviews so restaurants without scrapeable menu pages
     * still surface authentic must-try dishes.
     */
    fun mineDishesFromReviews(
        reviews: List<ReviewSnippetEntity>,
        placeCategory: String,
        foodSpecs: Set<String>
    ): List<ExtractedMenu> {
        if (placeCategory != "FOOD" || reviews.isEmpty()) return emptyList()
        val counts = linkedMapOf<String, Int>()
        val sampleContext = mutableMapOf<String, String>()
        val sourceUrlMap = mutableMapOf<String, String>()
        val sectionMap = mutableMapOf<String, String>()

        for (rev in reviews) {
            val lower = rev.text.lowercase(Locale.US)
            // Dictionary-based exact dish hits
            for (dish in dishDictionary) {
                val pattern = Regex("""\b${Regex.escape(dish)}\b""")
                if (pattern.containsMatchIn(lower)) {
                    // Avoid double-counting substrings like "ramen" when "tonkotsu ramen" already hit
                    val alreadyLonger = counts.keys.any { existing -> existing != dish && existing.contains(dish) }
                    if (!alreadyLonger) {
                        val display = dish.split(" ").joinToString(" ") { w ->
                            w.replaceFirstChar { it.uppercase() }
                        }
                        counts[dish] = (counts[dish] ?: 0) + 1
                        sampleContext.putIfAbsent(dish, extractShortSentenceAround(rev.text, dish))
                        sourceUrlMap.putIfAbsent(dish, rev.sourceUrl)
                        sectionMap.putIfAbsent(dish, sectionForDish(dish))
                        // If a shorter substring was added earlier, remove it in favor of the specific dish
                        val shorterKeys = counts.keys.filter { it != dish && dish.contains(it) }
                        shorterKeys.forEach { counts.remove(it) }
                    }
                }
            }
        }

        return counts.entries
            .sortedByDescending { it.value }
            .take(12)
            .map { (key, count) ->
                val display = key.split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
                val ctx = sampleContext[key].orEmpty()
                ExtractedMenu(
                    name = display,
                    section = sectionMap[key] ?: "Mentioned Picks",
                    priceText = if (count >= 2) "$count mentions" else "",
                    dietaryTags = detectDietaryTags("$display $ctx", foodSpecs),
                    description = ctx,
                    sourceLabel = "Mentioned in Reviews",
                    imageUrl = ""
                )
            }
    }

    private fun extractShortSentenceAround(text: String, keyword: String): String {
        val sentence = text.split(Regex("(?<=[.!?])\\s+"))
            .firstOrNull { it.contains(keyword, ignoreCase = true) }
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            .orEmpty()
        return if (sentence.length <= 130) sentence else sentence.take(127).substringBeforeLast(' ') + "…"
    }

    private fun sectionForDish(dish: String): String = when {
        listOf("croissant", "cake", "tiramisu", "gelato", "cannoli", "churros", "baklava", "cheesecake", "macaron", "gulab jamun", "creme brulee", "crème brûlée", "cinnamon roll").any { dish.contains(it) } -> "Desserts & Bakery"
        listOf("latte", "espresso", "cappuccino", "flat white", "cold brew", "lassi").any { dish.contains(it) } -> "Drinks & Coffee"
        listOf("soup", "salad", "bruschetta", "hummus", "gyoza", "dumplings", "samosa", "spring rolls", "guacamole", "nachos", "oysters").any { dish.contains(it) } -> "Starters & Sides"
        else -> "Popular Dishes"
    }

    fun deduplicateReviews(reviews: List<ReviewSnippetEntity>): List<ReviewSnippetEntity> {
        val seen = mutableSetOf<String>()
        return reviews.filter { r ->
            val key = r.text.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), " ")
                .trim()
                .take(65)
            key.length >= 12 && seen.add("${r.sourceType}:$key")
        }
    }

    /**
     * Fetches real public web snippets mentioning the place across Google Reviews mirrors,
     * TripAdvisor, Yelp, Zomato, Eater, Michelin, and travel blogs via DuckDuckGo HTML search.
     * Gracefully returns empty list if rate-limited or offline.
     */
    suspend fun fetchWebReviewsFromSearch(
        httpClient: OkHttpClient,
        placeName: String,
        cityLabel: String,
        isFood: Boolean
    ): Result<List<ExtractedReview>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanCity = cityLabel.substringBefore(",").trim()
            val intentTerms = if (isFood) "reviews menu" else "reviews guide"
            val query = URLEncoder.encode("\"$placeName\" $cleanCity $intentTerms", "UTF-8")
            val url = "https://lite.duckduckgo.com/lite/?q=$query"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
                .header("Accept", "text/html")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext Result.success(emptyList())
                val html = resp.body?.string().orEmpty().take(200_000)
                parseDuckDuckGoLite(html, placeName)
            }
        }
    }

    private fun parseDuckDuckGoLite(html: String, placeName: String): List<ExtractedReview> {
        val linkRegex = Regex("""<a[^>]+class=['"]result-link['"][^>]+href=['"]([^'"]+)['"][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val snippetRegex = Regex("""<td[^>]+class=['"]result-snippet['"][^>]*>(.*?)</td>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val links = linkRegex.findAll(html).toList()
        val snippets = snippetRegex.findAll(html).toList()
        val results = mutableListOf<ExtractedReview>()

        val count = minOf(links.size, snippets.size, 8)
        for (i in 0 until count) {
            val rawHref = links[i].groupValues.getOrNull(1).orEmpty()
            val cleanUrl = unwrapDuckDuckGoUrl(rawHref)
            val title = stripHtml(links[i].groupValues.getOrNull(2).orEmpty())
            val snippet = stripHtml(snippets[i].groupValues.getOrNull(1).orEmpty())
            val combined = "$title — $snippet".trim(' ', '—', '-')
            if (snippet.length < 30 || !isRelevantToPlace("$title $snippet", placeName)) continue
            val (sourceName, sourceType) = detectSourceLabel(cleanUrl, "Web Review")
            results.add(
                ExtractedReview(
                    sourceName = sourceName,
                    sourceUrl = cleanUrl,
                    text = combined.take(450),
                    rating = extractStarRating(combined),
                    sentiment = estimateSentiment(combined),
                    sourceType = sourceType
                )
            )
        }
        return results
    }

    private fun unwrapDuckDuckGoUrl(rawHref: String): String {
        val decoded = rawHref.replace("&amp;", "&")
        if (decoded.contains("uddg=")) {
            val encodedTarget = decoded.substringAfter("uddg=").substringBefore("&")
            return runCatching { java.net.URLDecoder.decode(encodedTarget, "UTF-8") }.getOrDefault(decoded)
        }
        return if (decoded.startsWith("http")) decoded else "https:$decoded"
    }

    private fun stripHtml(raw: String): String {
        return raw
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractStarRating(text: String): Float? {
        val m = Regex("""([1-5](?:\.\d)?)\s*/\s*5|([1-5](?:\.\d)?)\s*(?:out of 5|stars?)""", RegexOption.IGNORE_CASE).find(text)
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
}
