package com.example.data.llm

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import com.example.data.local.MenuItemEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.ReviewSnippetEntity
import com.example.data.local.SummaryEntity
import com.example.data.model.AppPreferences
import com.example.data.model.LlmBackend
import com.example.data.model.ModelStatus
import com.example.data.model.SummaryEngine
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class LocalLlmEngine(private val context: Context) {

    private val modelDir = File(context.filesDir, "llm_models").apply { mkdirs() }
    private val inferenceMutex = Mutex()
    private val transferMutex = Mutex()
    private var llmInstance: LlmInference? = null
    private var activeModelPath: String? = null
    private var activeBackend: LlmBackend? = null
    private var activeMaxTokens: Int = -1
    @Volatile
    private var downloadCall: okhttp3.Call? = null
    @Volatile
    private var importCancelled = false

    fun cancelDownload() {
        importCancelled = true
        runCatching { downloadCall?.cancel() }
        downloadCall = null
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()

    private val _status = MutableStateFlow(initialStatus())
    val status: StateFlow<ModelStatus> = _status.asStateFlow()

    private fun initialStatus(): ModelStatus {
        val (ramMb, storageMb) = queryDeviceCapacity()
        return ModelStatus(
            deviceRamMb = ramMb,
            freeStorageMb = storageMb,
            statusMessage = "Ready · using fast on-device extractive summarizer until a .task model is loaded"
        )
    }

    fun refreshDeviceMetrics() {
        val (ramMb, storageMb) = queryDeviceCapacity()
        _status.update { it.copy(deviceRamMb = ramMb, freeStorageMb = storageMb) }
    }

    private fun queryDeviceCapacity(): Pair<Long, Long> {
        val ramMb = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return@runCatching 0L
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            info.totalMem / (1024L * 1024L)
        }.getOrDefault(0L)
        val freeMb = runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes / (1024L * 1024L)
        }.getOrDefault(0L)
        return ramMb to freeMb
    }

    suspend fun loadModelIfConfigured(prefs: AppPreferences): Result<Unit> = withContext(Dispatchers.IO) {
        val path = prefs.llmModelPath
        if (path.isBlank()) {
            unloadModel()
            return@withContext Result.success(Unit)
        }
        val file = File(path)
        if (!file.exists() || file.length() < 1024L) {
            _status.update {
                it.copy(
                    isLoaded = false,
                    isLoading = false,
                    activeEngine = SummaryEngine.EXTRACTIVE_LOCAL,
                    lastError = "Model file missing or incomplete. Falling back to extractive engine.",
                    statusMessage = "Model missing · using extractive summarizer"
                )
            }
            return@withContext Result.failure(IllegalStateException("Model file missing: $path"))
        }

        val targetMaxTokens = prefs.llmMaxTokens.coerceIn(128, 1024)
        inferenceMutex.withLock {
            if (activeModelPath == file.absolutePath &&
                activeBackend == prefs.llmBackend &&
                activeMaxTokens == targetMaxTokens &&
                llmInstance != null
            ) {
                return@withContext Result.success(Unit)
            }
            _status.update {
                it.copy(
                    isLoading = true,
                    lastError = null,
                    statusMessage = "Initializing MediaPipe LLM (${file.name})..."
                )
            }
            try {
                llmInstance?.close()
                llmInstance = null

                val builder = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(file.absolutePath)
                    .setMaxTokens(prefs.llmMaxTokens.coerceIn(128, 1024))

                if (prefs.llmBackend == LlmBackend.GPU) {
                    runCatching { builder.setPreferredBackend(LlmInference.Backend.GPU) }
                } else {
                    runCatching { builder.setPreferredBackend(LlmInference.Backend.CPU) }
                }

                val instance = LlmInference.createFromOptions(context, builder.build())
                llmInstance = instance
                activeModelPath = file.absolutePath
                activeBackend = prefs.llmBackend
                activeMaxTokens = targetMaxTokens

                _status.update {
                    it.copy(
                        isLoaded = true,
                        isLoading = false,
                        activeEngine = SummaryEngine.MEDIAPIPE_LLM,
                        modelFileName = file.name,
                        modelSizeBytes = file.length(),
                        lastError = null,
                        statusMessage = "Loaded ${file.name} (${prefs.llmBackend.label})"
                    )
                }
                Result.success(Unit)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                llmInstance = null
                activeModelPath = null
                activeBackend = null
                activeMaxTokens = -1
                val reason = t.message?.take(140) ?: t.javaClass.simpleName
                _status.update {
                    it.copy(
                        isLoaded = false,
                        isLoading = false,
                        activeEngine = SummaryEngine.EXTRACTIVE_LOCAL,
                        lastError = "MediaPipe init failed: $reason. Safe extractive fallback active.",
                        statusMessage = "Fallback active · $reason"
                    )
                }
                Result.failure(t)
            }
        }
    }

    suspend fun unloadModel() = withContext(Dispatchers.IO) {
        inferenceMutex.withLock {
            runCatching { llmInstance?.close() }
            llmInstance = null
            activeModelPath = null
            activeBackend = null
            activeMaxTokens = -1
            refreshDeviceMetrics()
            _status.update {
                it.copy(
                    isLoaded = false,
                    isLoading = false,
                    activeEngine = SummaryEngine.EXTRACTIVE_LOCAL,
                    modelFileName = "",
                    modelSizeBytes = 0L,
                    statusMessage = "No model loaded · using fast on-device extractive summarizer"
                )
            }
        }
    }

    suspend fun importModelFromUri(uri: Uri): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        if (!transferMutex.tryLock()) {
            return@withContext Result.failure(IllegalStateException("Another model import or download is already in progress."))
        }
        try {
            runCatching {
            val rawName = resolveDisplayName(uri) ?: "imported_model.task"
            val fileName = rawName
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "imported_model.task" }
            val lower = fileName.lowercase(Locale.US)
            if (!lower.endsWith(".task") && !lower.endsWith(".bin") && !lower.endsWith(".litertlm")) {
                error("Select a .task, .litertlm, or .bin MediaPipe LLM model file.")
            }

            _status.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = 0f,
                    lastError = null,
                    statusMessage = "Importing $fileName..."
                )
            }

            val destTemp = File(modelDir, "$fileName.part")
            val destFinal = File(modelDir, fileName)
            check(destFinal.canonicalPath.startsWith(modelDir.canonicalPath)) {
                "Invalid destination path."
            }
            if (fileName.startsWith(".") || fileName.contains("..")) {
                error("Invalid model file name.")
            }

            importCancelled = false
            val freeBytes = StatFs(modelDir.absolutePath).availableBytes
            val declaredSize = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
                } ?: -1L
            }.getOrDefault(-1L)
            if (declaredSize > 0 && freeBytes < declaredSize + (128L * 1024L * 1024L)) {
                error("Not enough free storage (need ${(declaredSize / (1024 * 1024)) + 128} MB free).")
            }

            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destTemp).use { out ->
                        val buf = ByteArray(64 * 1024)
                        var copied = 0L
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            if (!coroutineContext.isActive || importCancelled) {
                                error("Import cancelled")
                            }
                            out.write(buf, 0, read)
                            copied += read
                            _status.update { s ->
                                s.copy(
                                    downloadedBytes = copied,
                                    statusMessage = "Importing $fileName (${copied / (1024 * 1024)} MB)..."
                                )
                            }
                        }
                        out.flush()
                    }
                } ?: error("Unable to open selected file stream.")

                if (destTemp.length() < 1024L) {
                    error("Selected model file is empty or incomplete.")
                }
                if (destFinal.exists()) destFinal.delete()
                if (!destTemp.renameTo(destFinal)) {
                    error("Could not finalize imported model file.")
                }
            } catch (t: Throwable) {
                runCatching { destTemp.delete() }
                throw t
            }

            refreshDeviceMetrics()
            _status.update {
                it.copy(
                    isDownloading = false,
                    downloadProgress = 1f,
                    modelFileName = destFinal.name,
                    modelSizeBytes = destFinal.length(),
                    statusMessage = "Imported ${destFinal.name}. Tap Load to activate."
                )
            }
            destFinal.absolutePath to destFinal.name
        }.onFailure { err ->
            if (err is kotlinx.coroutines.CancellationException) throw err
            _status.update {
                it.copy(
                    isDownloading = false,
                    lastError = err.message,
                    statusMessage = "Import failed: ${err.message}"
                )
            }
        }
        } finally {
            transferMutex.unlock()
        }
    }

    suspend fun downloadModelFromUrl(
        url: String,
        onComplete: suspend (path: String, name: String) -> Unit
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        if (!transferMutex.tryLock()) {
            return@withContext Result.failure(IllegalStateException("Another model import or download is already in progress."))
        }
        try {
            runCatching {
            val trimmed = url.trim()
            if (!trimmed.startsWith("https://")) {
                error("Only HTTPS URLs are allowed for model downloads.")
            }
            val fileName = trimmed.substringAfterLast('/').substringBefore('?')
                .ifBlank { "local_llm.task" }
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trimStart('.')
                .ifBlank { "local_llm.task" }
            val lower = fileName.lowercase(Locale.US)
            if (!lower.endsWith(".task") && !lower.endsWith(".bin") && !lower.endsWith(".litertlm")) {
                error("URL must point to a .task, .litertlm, or .bin model file.")
            }

            _status.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    lastError = null,
                    statusMessage = "Connecting to download $fileName..."
                )
            }

            val req = Request.Builder().url(trimmed).build()
            val tempFile = File(modelDir, "$fileName.part")
            val finalFile = File(modelDir, fileName)
            check(finalFile.canonicalPath.startsWith(modelDir.canonicalPath)) {
                "Invalid destination path."
            }

            val call = httpClient.newCall(req)
            downloadCall = call
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
                    if (!resp.request.url.isHttps) error("Blocked insecure redirect to non-HTTPS URL.")
                    val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                    if (contentType.contains("text/html")) {
                        error("URL returned an HTML webpage instead of a model binary.")
                    }
                    val body = resp.body ?: error("Empty download response")
                    val total = body.contentLength()
                    val freeBytes = StatFs(modelDir.absolutePath).availableBytes
                    if (total > 0 && freeBytes < total + (128L * 1024L * 1024L)) {
                        error("Not enough free storage (need ${(total / (1024 * 1024)) + 128} MB free).")
                    }

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { out ->
                            val buffer = ByteArray(64 * 1024)
                            var read: Int
                            var totalRead = 0L
                            while (input.read(buffer).also { read = it } != -1) {
                                if (!coroutineContext.isActive) {
                                    error("Download cancelled")
                                }
                                out.write(buffer, 0, read)
                                totalRead += read
                                val prog = if (total > 0) (totalRead.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                _status.update { s ->
                                    s.copy(
                                        downloadProgress = prog,
                                        downloadedBytes = totalRead,
                                        totalBytes = total,
                                        statusMessage = "Downloading $fileName (${totalRead / (1024 * 1024)} MB)"
                                    )
                                }
                            }
                            out.flush()
                        }
                    }
                }
                if (tempFile.length() < 1024L) {
                    error("Downloaded file is empty or incomplete.")
                }
                if (finalFile.exists()) finalFile.delete()
                if (!tempFile.renameTo(finalFile)) error("Failed saving model file.")
            } catch (t: Throwable) {
                runCatching { tempFile.delete() }
                throw t
            } finally {
                if (downloadCall === call) downloadCall = null
            }
            refreshDeviceMetrics()
            _status.update {
                it.copy(
                    isDownloading = false,
                    downloadProgress = 1f,
                    modelFileName = finalFile.name,
                    modelSizeBytes = finalFile.length(),
                    statusMessage = "Downloaded ${finalFile.name}"
                )
            }
            onComplete(finalFile.absolutePath, finalFile.name)
            finalFile.absolutePath to finalFile.name
        }.onFailure { err ->
            if (err is kotlinx.coroutines.CancellationException) throw err
            _status.update {
                it.copy(
                    isDownloading = false,
                    lastError = err.message,
                    statusMessage = "Download failed: ${err.message}"
                )
            }
        }
        } finally {
            transferMutex.unlock()
        }
    }

    fun deleteStoredModel(path: String): Boolean {
        return runCatching {
            val f = File(path)
            val rootPrefix = modelDir.canonicalPath.trimEnd(File.separatorChar) + File.separator
            if (f.exists() && f.canonicalPath.startsWith(rootPrefix)) {
                f.delete()
            } else false
        }.getOrDefault(false)
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            val cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?: return@runCatching null
            try {
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } finally {
                cursor.close()
            }
        }.getOrNull()
    }

    suspend fun summarizeArea(
        areaKey: String,
        areaLabel: String,
        places: List<PlaceEntity>,
        menus: List<MenuItemEntity>,
        reviews: List<ReviewSnippetEntity>,
        prefs: AppPreferences
    ): SummaryEntity = withContext(Dispatchers.Default) {
        val specs = buildSet {
            addAll(prefs.activeFoodSpecs)
            if (prefs.customFoodKeyword.isNotBlank()) add(prefs.customFoodKeyword)
        }

        val tourists = places.filter { it.category == "TOURIST" }
        val foods = places.filter { it.category == "FOOD" }
        val matchingFoods = if (specs.isEmpty()) foods else foods.filter { p ->
            val hay = "${p.name} ${p.cuisine} ${p.dietaryTags} ${p.shortDescription}".lowercase(Locale.US)
            specs.any { hay.contains(it.lowercase(Locale.US)) }
        }

        // Try MediaPipe LLM if loaded (read llmInstance & isLoaded INSIDE inferenceMutex to avoid use-after-close native crash)
        if (_status.value.isLoaded) {
            val prompt = buildAreaPrompt(areaLabel, tourists.take(6), matchingFoods.take(6), menus.take(8), reviews.take(8), specs)
            val generated = try {
                inferenceMutex.withLock {
                    val llm = llmInstance
                    if (llm != null && _status.value.isLoaded) llm.generateResponse(prompt) else null
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }

            if (!generated.isNullOrBlank()) {
                return@withContext parseAreaLlmOutput(
                    scopeKey = "area:$areaKey",
                    areaLabel = areaLabel,
                    raw = generated,
                    specs = specs,
                    sourceCount = reviews.size + menus.size
                )
            }
        }

        // High-craft deterministic on-device extractive summary
        val topTourists = tourists.sortedByDescending { it.ratingSignal }.take(3)
        val topFoods = (if (matchingFoods.isNotEmpty()) matchingFoods else foods)
            .sortedByDescending { it.ratingSignal + (it.menuCount * 0.05f) }
            .take(3)

        val topPicks = buildList {
            topTourists.forEach { add("Sight: ${it.name} (${it.subType}, ${formatDist(it.distanceKm, prefs.distanceUnit)})") }
            topFoods.forEach { p ->
                val tag = p.cuisine.ifBlank { p.subType }
                add("Food: ${p.name} ($tag${if (p.dietaryTags.isNotBlank()) " · ${p.dietaryTags.replace(",", ", ")}" else ""})")
            }
        }

        val matchedMenus = if (specs.isEmpty()) menus.take(4) else menus.filter { m ->
            val hay = "${m.name} ${m.dietaryTags}".lowercase(Locale.ROOT)
            specs.any { hay.contains(it.lowercase(Locale.ROOT)) } &&
                prefs.avoidTags.none { avoid -> com.example.data.model.FoodSpecsCatalog.matchesAvoidTag(hay, avoid) }
        }.ifEmpty { menus }.take(4)

        val mustTry = matchedMenus.map { m ->
            if (m.priceText.isNotBlank()) "${m.name} (${m.priceText})" else m.name
        }

        val positiveSnippets = reviews.filter { it.sentiment >= 0.15f }.take(2).map { shortenSentence(it.text) }
        val cautionSnippets = reviews.filter { it.sentiment < 0f }.take(2).map { shortenSentence(it.text) }

        val extraPrefNotes = buildList {
            if (prefs.avoidTags.isNotEmpty()) add("Avoiding ${prefs.avoidTags.joinToString(", ")}")
            if (prefs.preferredCuisines.isNotEmpty()) add("Cuisines: ${prefs.preferredCuisines.joinToString(", ")}")
            if (prefs.spicePreference != "Any") add("Spice: ${prefs.spicePreference}")
            if (prefs.pricePreference != "Any") add("Budget: ${prefs.pricePreference}")
        }.joinToString(" · ")

        val specSummary = buildString {
            when {
                specs.isEmpty() -> append("No dietary filter active — showing top tourist & dining spots across $areaLabel.")
                matchingFoods.isNotEmpty() -> append("${matchingFoods.size} venue(s) match ${specs.joinToString(", ")}.")
                else -> append("No exact tag matches for ${specs.joinToString(", ")} yet — tap Deep Scout to scan live menus.")
            }
            if (extraPrefNotes.isNotBlank()) append(" $extraPrefNotes.")
        }

        val overview = if (places.isEmpty()) {
            "No cached sights or restaurants found within ${formatDist(prefs.radiusKm, prefs.distanceUnit)} of $areaLabel yet. Tap Scan Area while online or increase your search radius."
        } else buildString {
            append("Found ${tourists.size} tourist spots and ${foods.size} food venues around $areaLabel")
            if (reviews.isNotEmpty() || menus.isNotEmpty()) {
                append(", with ${menus.size} menu items and ${reviews.size} collated web/Google/community snippets cached offline.")
            } else {
                append(". Tap Deep Scout to crawl live menus and multi-source reviews via the Obscura sandbox.")
            }
        }

        SummaryEntity(
            scopeKey = "area:$areaKey",
            title = "$areaLabel Brief",
            overview = overview,
            topPicks = topPicks.joinToString("\n"),
            pros = positiveSnippets.ifEmpty {
                listOfNotNull(
                    topTourists.firstOrNull()?.let { "${it.name} stands out with rich local metadata." },
                    if (foods.count { it.website.isNotBlank() } > 0) "${foods.count { it.website.isNotBlank() }} dining spots expose live menu URLs." else null
                )
            }.joinToString("\n"),
            cons = cautionSnippets.ifEmpty {
                if (reviews.isEmpty()) listOf("Run Deep Scout online to collate crowd warnings and price critiques.")
                else listOf("Double-check seasonal opening hours before visiting.")
            }.joinToString("\n"),
            mustTry = mustTry.joinToString("\n"),
            foodSpecMatch = specSummary,
            engineUsed = SummaryEngine.EXTRACTIVE_LOCAL.name,
            sourceCount = reviews.size + menus.size + places.size
        )
    }

    suspend fun summarizePlace(
        place: PlaceEntity,
        menus: List<MenuItemEntity>,
        reviews: List<ReviewSnippetEntity>,
        prefs: AppPreferences
    ): SummaryEntity = withContext(Dispatchers.Default) {
        val specs = buildSet {
            addAll(prefs.activeFoodSpecs)
            if (prefs.customFoodKeyword.isNotBlank()) add(prefs.customFoodKeyword)
        }

        if (_status.value.isLoaded) {
            val prompt = buildPlacePrompt(place, menus.take(12), reviews.take(8), specs)
            val generated = try {
                inferenceMutex.withLock {
                    val llm = llmInstance
                    if (llm != null && _status.value.isLoaded) llm.generateResponse(prompt) else null
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
            if (!generated.isNullOrBlank()) {
                return@withContext SummaryEntity(
                    scopeKey = "place:${place.id}",
                    title = "${place.name} Digest",
                    overview = generated.trim().take(700),
                    topPicks = "",
                    pros = reviews.filter { it.sentiment > 0.1f }.take(2).joinToString("\n") { shortenSentence(it.text) },
                    cons = reviews.filter { it.sentiment < 0f }.take(2).joinToString("\n") { shortenSentence(it.text) },
                    mustTry = menus.take(4).joinToString("\n") { m -> if (m.priceText.isNotBlank()) "${m.name} (${m.priceText})" else m.name },
                    foodSpecMatch = matchSummaryText(place, menus, specs, prefs),
                    engineUsed = SummaryEngine.MEDIAPIPE_LLM.name,
                    sourceCount = reviews.size + menus.size
                )
            }
        }

        val pros = reviews.filter { it.sentiment >= 0.15f }
            .sortedByDescending { it.sentiment }
            .take(3)
            .map { "${it.sourceName}: ${shortenSentence(it.text)}" }
            .ifEmpty {
                buildList {
                    add("${place.subType} located ${formatDist(place.distanceKm, prefs.distanceUnit)} from your area center.")
                    if (place.openingHours.isNotBlank()) add("Published hours: ${place.openingHours}.")
                    if (place.website.isNotBlank()) add("Direct website available for menu & booking checks.")
                }
            }

        val cons = reviews.filter { it.sentiment < 0f }
            .take(2)
            .map { "${it.sourceName}: ${shortenSentence(it.text)}" }
            .ifEmpty {
                if (reviews.isEmpty()) listOf("No web reviews cached yet — tap Refresh Menu & Reviews while online.")
                else listOf("No major recurring complaints found across ${reviews.size} source(s).")
            }

        val mustTry = menus
            .sortedByDescending { m -> if (specs.any { m.dietaryTags.contains(it, ignoreCase = true) }) 1 else 0 }
            .take(5)
            .map { m -> if (m.priceText.isNotBlank()) "${m.name} — ${m.priceText}" else m.name }

        val overview = buildString {
            append(reviews.firstOrNull()?.let { shortenSentence(it.text) } ?: place.shortDescription)
            if (reviews.size > 1) append(" Collated across ${reviews.map { it.sourceName }.distinct().size} web source(s).")
            if (menus.isNotEmpty()) append(" Extracted ${menus.size} recent menu entries.")
        }

        SummaryEntity(
            scopeKey = "place:${place.id}",
            title = "${place.name} Digest",
            overview = overview,
            topPicks = "",
            pros = pros.joinToString("\n"),
            cons = cons.joinToString("\n"),
            mustTry = mustTry.joinToString("\n"),
            foodSpecMatch = matchSummaryText(place, menus, specs, prefs),
            engineUsed = SummaryEngine.EXTRACTIVE_LOCAL.name,
            sourceCount = reviews.size + menus.size
        )
    }

    private fun matchSummaryText(
        place: PlaceEntity,
        menus: List<MenuItemEntity>,
        specs: Set<String>,
        prefs: AppPreferences
    ): String {
        val hay = "${place.name} ${place.cuisine} ${place.dietaryTags} ${menus.joinToString(" ") { "${it.name} ${it.description} ${it.dietaryTags}" }}".lowercase(Locale.ROOT)
        val parts = mutableListOf<String>()
        if (specs.isNotEmpty()) {
            val matched = specs.filter { hay.contains(it.lowercase(Locale.ROOT)) }
            parts.add(if (matched.isNotEmpty()) "Matches: ${matched.joinToString(", ")}" else "No confirmed match for ${specs.joinToString(", ")}")
        }
        if (prefs.avoidTags.isNotEmpty() && menus.isNotEmpty()) {
            val flaggedCount = menus.count { m ->
                val mh = "${m.name} ${m.description} ${m.dietaryTags}"
                prefs.avoidTags.any { com.example.data.model.FoodSpecsCatalog.matchesAvoidTag(mh, it) }
            }
            if (flaggedCount > 0) parts.add("$flaggedCount dish(es) flagged for ${prefs.avoidTags.joinToString(", ")}")
        }
        if (prefs.spicePreference != "Any" && hay.contains(prefs.spicePreference.lowercase(Locale.ROOT))) {
            parts.add("Spice note: ${prefs.spicePreference}")
        }
        return parts.joinToString(" · ")
    }

    private fun buildAreaPrompt(
        areaLabel: String,
        tourists: List<PlaceEntity>,
        foods: List<PlaceEntity>,
        menus: List<MenuItemEntity>,
        reviews: List<ReviewSnippetEntity>,
        specs: Set<String>
    ): String = """
        Summarize the best tourist spots and dining choices in $areaLabel.
        Food specifications: ${if (specs.isEmpty()) "none" else specs.joinToString(", ")}.
        Tourist spots: ${tourists.joinToString("; ") { "${it.name} (${it.subType})" }}.
        Food venues: ${foods.joinToString("; ") { "${it.name} (${it.cuisine} ${it.dietaryTags})" }}.
        Menus: ${menus.joinToString("; ") { "${it.name} ${it.priceText}" }}.
        Reviews: ${reviews.joinToString(" | ") { it.text.take(140) }}.
        Reply concisely in 3-4 sentences highlighting best sights, best food matches, and practical tips.
    """.trimIndent()

    private fun buildPlacePrompt(
        place: PlaceEntity,
        menus: List<MenuItemEntity>,
        reviews: List<ReviewSnippetEntity>,
        specs: Set<String>
    ): String = """
        Summarize ${place.name} (${place.subType}, ${place.cuisine}).
        User food specs: ${if (specs.isEmpty()) "none" else specs.joinToString(", ")}.
        Menu items: ${menus.joinToString("; ") { "${it.name} ${it.priceText}" }}.
        Reviews: ${reviews.joinToString(" | ") { "${it.sourceName}: ${it.text.take(160)}" }}.
        Provide a crisp 3-sentence summary covering vibe, top dishes or highlights, and caveats.
    """.trimIndent()

    private fun parseAreaLlmOutput(
        scopeKey: String,
        areaLabel: String,
        raw: String,
        specs: Set<String>,
        sourceCount: Int
    ): SummaryEntity {
        val cleaned = raw.trim().take(800)
        return SummaryEntity(
            scopeKey = scopeKey,
            title = "$areaLabel Brief",
            overview = cleaned,
            topPicks = "",
            pros = "",
            cons = "",
            mustTry = "",
            foodSpecMatch = if (specs.isEmpty()) "" else "Tailored for: ${specs.joinToString(", ")}",
            engineUsed = SummaryEngine.MEDIAPIPE_LLM.name,
            sourceCount = sourceCount
        )
    }

    private fun shortenSentence(text: String): String {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        return if (clean.length <= 140) clean else clean.take(137).substringBeforeLast(' ') + "…"
    }

    suspend fun translateText(
        text: String,
        sourceLangName: String,
        targetLangName: String
    ): String? = withContext(Dispatchers.Default) {
        val clean = text.trim()
        if (clean.isEmpty() || !_status.value.isLoaded) return@withContext if (clean.isEmpty()) clean else null
        val prompt = """
            Translate the following $sourceLangName text into natural $targetLangName.
            Preserve prices, numbers, and proper venue names accurately.
            Reply with ONLY the translated text and no extra commentary.

            $clean
        """.trimIndent()
        val raw = try {
            inferenceMutex.withLock {
                val llm = llmInstance
                if (llm != null && _status.value.isLoaded) llm.generateResponse(prompt) else null
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }?.trim()
        raw?.takeIf { it.isNotBlank() && it.length < clean.length * 4 + 80 }
    }

    suspend fun generateCustomText(prompt: String, maxChars: Int = 900): String? = withContext(Dispatchers.Default) {
        if (!_status.value.isLoaded) return@withContext null
        val raw = try {
            inferenceMutex.withLock {
                val llm = llmInstance
                if (llm != null && _status.value.isLoaded) llm.generateResponse(prompt) else null
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }?.trim()
        raw?.takeIf { it.isNotBlank() }?.take(maxChars)
    }

    private fun formatDist(km: Double, unit: com.example.data.model.DistanceUnit): String =
        com.example.ui.Formatters.distance(km, unit)
}
