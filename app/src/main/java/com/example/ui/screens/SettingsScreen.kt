package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.CachedAreaEntity
import com.example.data.model.AppLanguageCatalog
import com.example.data.model.AppPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.DistanceUnit
import com.example.data.model.LlmBackend
import com.example.data.model.ModelStatus
import com.example.data.model.StealthProfile
import com.example.ui.Formatters
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    prefs: AppPreferences,
    modelStatus: ModelStatus,
    cachedAreas: List<CachedAreaEntity>,
    tileCacheBytes: Long,
    remoteProbeStatus: String?,
    onSetOfflineMode: (Boolean) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetDistanceUnit: (DistanceUnit) -> Unit,
    onSetApproximateOnly: (Boolean) -> Unit,
    onSetAutoDiscover: (Boolean) -> Unit,
    onSetAutoSummarize: (Boolean) -> Unit,
    onSetStealthProfile: (StealthProfile) -> Unit,
    onSetBlockImagesTrackers: (Boolean) -> Unit,
    onSetIsolateCookies: (Boolean) -> Unit,
    onSetPerSiteTimeout: (Int) -> Unit,
    onSetMaxRetries: (Int) -> Unit,
    onSetMaxConcurrent: (Int) -> Unit,
    onSetRemoteObscuraEnabled: (Boolean) -> Unit,
    onSetRemoteObscuraEndpoint: (String) -> Unit,
    onProbeRemoteObscura: (String) -> Unit,
    onSetLlmBackend: (LlmBackend) -> Unit,
    onSetLlmMaxTokens: (Int) -> Unit,
    onSetLlmTemperature: (Float) -> Unit,
    onImportModel: (Uri) -> Unit,
    onDownloadModel: (String) -> Unit,
    onReloadModel: () -> Unit,
    onCancelModelDownload: () -> Unit = {},
    onRemoveModel: () -> Unit,
    onSetTileCacheQuotaMb: (Int) -> Unit,
    onDeleteCachedArea: (String) -> Unit,
    onClearAllCache: () -> Unit,
    onExportJson: suspend () -> String,
    onSetBaseLanguageCode: (String) -> Unit = {},
    onSetAutoTranslateObscura: (Boolean) -> Unit = {},
    onSetTourAutoScanKm: (Double) -> Unit = {},
    onSetTourBreakIntervalMin: (Int) -> Unit = {},
    onSetTourKeepLiveOnly: (Boolean) -> Unit = {},
    onSetTourAutoClearOnStop: (Boolean) -> Unit = {},
    onSetTourShowWashrooms: (Boolean) -> Unit = {},
    onSetTourShowFuelEv: (Boolean) -> Unit = {},
    onSetTourShowRestAreas: (Boolean) -> Unit = {},
    onSetTourShowShops: (Boolean) -> Unit = {},
    onSetTourShowMedical: (Boolean) -> Unit = {},
    onSetTourShowParking: (Boolean) -> Unit = {},
    onClearLiveDiscoveryOnly: () -> Unit = {},
    onSetOllamaConfig: (String, String) -> Unit = { _, _ -> },
    onSetTollAutoAddEnabled: (Boolean) -> Unit = {},
    onSetTollVehicleClass: (String) -> Unit = {},
    onSetTollTriggerRadiusMeters: (Int) -> Unit = {},
    onSetTollCooldownMinutes: (Int) -> Unit = {},
    onSetTollFallbackFeeUsd: (Double) -> Unit = {},
    onSetTollNotifyOnApproach: (Boolean) -> Unit = {},
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var modelUrl by remember(prefs.llmDownloadUrl) { mutableStateOf(prefs.llmDownloadUrl) }
    var remoteEndpoint by remember(prefs.remoteObscuraEndpoint) { mutableStateOf(prefs.remoteObscuraEndpoint) }
    var ollamaEndpoint by remember(prefs.ollamaEndpoint) { mutableStateOf(prefs.ollamaEndpoint) }
    var ollamaModel by remember(prefs.ollamaModelName) { mutableStateOf(prefs.ollamaModelName) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showClearLiveConfirm by remember { mutableStateOf(false) }
    var showRemoveModelConfirm by remember { mutableStateOf(false) }
    var areaPendingDelete by remember { mutableStateOf<CachedAreaEntity?>(null) }

    val modelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportModel(uri)
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Offline Cache?") },
            text = {
                Text("This removes downloaded map tiles, unsaved places, logs, and cached summaries. Your bookmarked places and imported LLM model remain safe.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllCache()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Clear Cache") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearLiveConfirm) {
        AlertDialog(
            onDismissRequest = { showClearLiveConfirm = false },
            title = { Text("Clear Live Discovery Data?") },
            text = {
                Text("Removes unsaved live discoveries now. Bookmarked places, itineraries, and recorded trip stories remain safe.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearLiveDiscoveryOnly()
                        showClearLiveConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Clear Live Data") }
            },
            dismissButton = {
                TextButton(onClick = { showClearLiveConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showRemoveModelConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveModelConfirm = false },
            title = { Text("Remove Local LLM Model?") },
            text = { Text("Deletes the imported or downloaded model weights from this device. Fast extractive summaries will continue to work.") },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveModel()
                        showRemoveModelConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveModelConfirm = false }) { Text("Cancel") }
            }
        )
    }

    areaPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { areaPendingDelete = null },
            title = { Text("Delete \"${target.label}\"?") },
            text = { Text("Removes cached places and metadata for this offline area. You can re-scan it anytime while online.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCachedArea(target.areaKey)
                        areaPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { areaPendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Settings & Model Hub", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Manage local MediaPipe LLM, Obscura sandbox, offline caching & privacy",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 1. LOCAL MEDIAPIPE LLM HUB
        item {
            SettingsSectionCard(
                icon = Icons.Rounded.AutoAwesome,
                title = "Local MediaPipe / LiteRT LLM",
                subtitle = modelStatus.statusMessage
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Device RAM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                String.format(Locale.US, "%.1f GB", modelStatus.deviceRamMb / 1024.0),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Free Storage", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                String.format(Locale.US, "%.1f GB", modelStatus.freeStorageMb / 1024.0),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }

                if (modelStatus.lastError != null) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = modelStatus.lastError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                AnimatedVisibility(visible = modelStatus.isDownloading || modelStatus.isLoading) {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        if (modelStatus.isDownloading && modelStatus.downloadProgress > 0f) {
                            LinearProgressIndicator(
                                progress = { modelStatus.downloadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                modelStatus.statusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f)
                            )
                            if (modelStatus.isDownloading) {
                                TextButton(onClick = onCancelModelDownload) {
                                    Text("Cancel")
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { modelPicker.launch(arrayOf("*/*")) },
                        enabled = !modelStatus.isDownloading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("import_llm_model_button")
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import .task")
                    }

                    if (prefs.llmModelPath.isNotBlank()) {
                        OutlinedButton(
                            onClick = onReloadModel,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reload model", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reload")
                        }
                        OutlinedButton(
                            onClick = { showRemoveModelConfirm = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove model", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Remove")
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                val trimmedModelUrl = modelUrl.trim()
                val modelUrlInvalid = trimmedModelUrl.isNotEmpty() && !trimmedModelUrl.startsWith("https://", ignoreCase = true)
                OutlinedTextField(
                    value = modelUrl,
                    onValueChange = { modelUrl = it },
                    label = { Text("Direct HTTPS model URL (.task / .litertlm)") },
                    placeholder = { Text("https://.../gemma-model.task") },
                    isError = modelUrlInvalid,
                    supportingText = if (modelUrlInvalid) {
                        { Text("URL must begin with https://") }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { onDownloadModel(trimmedModelUrl) },
                    enabled = trimmedModelUrl.startsWith("https://", ignoreCase = true) && !modelStatus.isDownloading,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("download_llm_model_button")
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Download Model Weights")
                }

                Spacer(Modifier.height(10.dp))
                Text("Inference Backend", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LlmBackend.entries.forEach { b ->
                        FilterChip(
                            selected = prefs.llmBackend == b,
                            onClick = { onSetLlmBackend(b) },
                            label = { Text(b.label) },
                            leadingIcon = { Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                LabeledSlider(
                    label = "Max output tokens",
                    valueText = "${prefs.llmMaxTokens}",
                    value = prefs.llmMaxTokens.toFloat(),
                    range = 128f..1024f,
                    onChange = { onSetLlmMaxTokens(it.roundToInt()) }
                )
                LabeledSlider(
                    label = "Temperature",
                    valueText = String.format(Locale.US, "%.2f", prefs.llmTemperature),
                    value = prefs.llmTemperature,
                    range = 0f..1f,
                    onChange = { onSetLlmTemperature(it) }
                )
            }
        }

        // 2. OBSCURA SANDBOX RUNNER
        item {
            SettingsSectionCard(
                icon = Icons.Rounded.Security,
                title = "Obscura Sandbox Runner",
                subtitle = "Headless WebView isolation, stealth headers & optional remote MCP/CDP bridge"
            ) {
                Text("Stealth User-Agent Profile", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StealthProfile.entries.forEach { p ->
                        FilterChip(
                            selected = prefs.stealthProfile == p,
                            onClick = { onSetStealthProfile(p) },
                            label = { Text(p.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                SwitchRow("Block images, fonts & trackers", "Faster low-bandwidth scraping", prefs.blockImagesAndTrackers, onSetBlockImagesTrackers)
                SwitchRow("Isolate cookies per run", "Blocks third-party cookies and clears cache/history per run", prefs.isolateCookiesPerRun, onSetIsolateCookies)

                LabeledSlider(
                    label = "Per-site timeout",
                    valueText = "${prefs.perSiteTimeoutSec}s",
                    value = prefs.perSiteTimeoutSec.toFloat(),
                    range = 5f..45f,
                    onChange = { onSetPerSiteTimeout(it.roundToInt()) }
                )
                LabeledSlider(
                    label = "Max retries per site",
                    valueText = "${prefs.maxRetries}",
                    value = prefs.maxRetries.toFloat(),
                    range = 0f..5f,
                    onChange = { onSetMaxRetries(it.roundToInt()) }
                )
                LabeledSlider(
                    label = "Max parallel HTTP jobs",
                    valueText = "${prefs.maxConcurrentJobs}",
                    value = prefs.maxConcurrentJobs.toFloat(),
                    range = 1f..6f,
                    onChange = { onSetMaxConcurrent(it.roundToInt()) }
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                SwitchRow(
                    "Use remote Obscura server",
                    "Optional self-hosted h4ckf0r0day/obscura CDP/MCP bridge",
                    prefs.remoteObscuraEnabled,
                    onSetRemoteObscuraEnabled
                )
                AnimatedVisibility(visible = prefs.remoteObscuraEnabled) {
                    val remoteError = remember(remoteEndpoint) {
                        if (remoteEndpoint.isBlank()) null
                        else com.example.data.remote.ObscuraRunner.validateRemoteEndpoint(remoteEndpoint)
                    }
                    Column {
                        OutlinedTextField(
                            value = remoteEndpoint,
                            onValueChange = {
                                remoteEndpoint = it
                                if (it.isBlank() || com.example.data.remote.ObscuraRunner.validateRemoteEndpoint(it) == null) {
                                    onSetRemoteObscuraEndpoint(it)
                                }
                            },
                            label = { Text("Obscura Endpoint URL") },
                            placeholder = { Text("http://127.0.0.1:3000") },
                            isError = remoteError != null,
                            supportingText = {
                                Text(remoteError ?: "Use HTTPS/WSS for remote hosts, or HTTP/WS for localhost/127.0.0.1.")
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onProbeRemoteObscura(remoteEndpoint) },
                                enabled = remoteEndpoint.isNotBlank() && remoteError == null,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Test Connection") }
                            if (!remoteProbeStatus.isNullOrBlank()) {
                                Text(
                                    remoteProbeStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. DISCOVERY, PRIVACY & APPEARANCE
        item {
            SettingsSectionCard(
                icon = Icons.Rounded.Palette,
                title = "Discovery, Privacy & Appearance",
                subtitle = "Control offline posture, approximate GPS rounding & theme"
            ) {
                SwitchRow("Force Offline Mode", "Serve only cached maps, places & summaries", prefs.offlineMode, onSetOfflineMode)
                SwitchRow("Approximate location only", "Rounds coordinates to ~1.1 km privacy grid", prefs.approximateLocationOnly, onSetApproximateOnly)
                SwitchRow("Auto-discover on launch", "Scan nearby spots automatically when online", prefs.autoDiscoverOnLaunch, onSetAutoDiscover)
                SwitchRow("Auto-summarize always", "Refresh local digest after every scan", prefs.autoSummarizeAlways, onSetAutoSummarize)

                Spacer(Modifier.height(6.dp))
                Text("Distance Units", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DistanceUnit.entries.forEach { u ->
                        FilterChip(
                            selected = prefs.distanceUnit == u,
                            onClick = { onSetDistanceUnit(u) },
                            label = { Text(if (u == DistanceUnit.KM) "Kilometers (km)" else "Miles (mi)") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text("Theme", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { m ->
                        FilterChip(
                            selected = prefs.themeMode == m,
                            onClick = { onSetThemeMode(m) },
                            label = { Text(m.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        // 3b. LANGUAGE & OBSCURA AUTO-TRANSLATION
        item {
            val resolvedName = AppLanguageCatalog.displayNameFor(prefs.baseLanguageCode)
            SettingsSectionCard(
                icon = Icons.Rounded.Translate,
                title = "Language & Obscura Translation",
                subtitle = "Base language: $resolvedName"
            ) {
                SwitchRow(
                    title = "Auto-translate foreign Obscura results",
                    subtitle = "Converts non-$resolvedName pages, menus & reviews automatically (Local LLM first, HTTPS fallback online)",
                    checked = prefs.autoTranslateObscura,
                    onCheckedChange = onSetAutoTranslateObscura
                )
                Spacer(Modifier.height(10.dp))
                Text("Base App Language", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppLanguageCatalog.options.forEach { option ->
                        FilterChip(
                            selected = prefs.baseLanguageCode.equals(option.code, ignoreCase = true),
                            onClick = { onSetBaseLanguageCode(option.code) },
                            label = { Text(option.label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("lang_chip_${option.code}")
                        )
                    }
                }
            }
        }

        // 4. OFFLINE CACHE & ITINERARY EXPORT
        item {
            SettingsSectionCard(
                icon = Icons.Rounded.Storage,
                title = "Offline Cache & Storage",
                subtitle = "Places, menus, reviews & plans stored locally · Road tiles live in Google Maps app"
            ) {
                LabeledSlider(
                    label = "Local cache quota",
                    valueText = "${prefs.tileCacheQuotaMb} MB",
                    value = prefs.tileCacheQuotaMb.toFloat(),
                    range = 50f..2000f,
                    onChange = { onSetTileCacheQuotaMb(it.roundToInt()) }
                )

                if (cachedAreas.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Cached Offline Areas (${cachedAreas.size})", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    cachedAreas.forEach { area ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.OfflinePin, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            area.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${area.placeCount} ${if (area.placeCount == 1) "spot" else "spots"} · ~${String.format(Locale.US, "%.2f", area.estimatedSizeMb)} MB · ${area.status}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { areaPendingDelete = area }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove cached area")
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val json = onExportJson()
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_SUBJECT, "Roam Scout Itinerary (${prefs.centerLabel})")
                                    putExtra(Intent.EXTRA_TEXT, json)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "Export Trip JSON"))
                                }.onFailure {
                                    android.widget.Toast.makeText(context, "No app available to share JSON", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("export_itinerary_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON")
                    }

                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("clear_cache_button")
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear Cache")
                    }
                }
            }
        }

        // Tour Mode, Pit Stops & Break Alerts
        item {
            SettingsSectionCard(
                icon = Icons.Rounded.Route,
                title = "Tour Mode & Pit Stops",
                subtitle = "Continuous scouting thresholds, break reminders & road-trip filters"
            ) {
                LabeledSlider(
                    label = "Auto-scan after moving",
                    valueText = "${String.format(Locale.US, "%.1f", prefs.tourAutoScanKm)} km",
                    value = prefs.tourAutoScanKm.toFloat(),
                    range = 0.5f..5f,
                    onChange = { onSetTourAutoScanKm(it.toDouble()) }
                )
                LabeledSlider(
                    label = "Break reminder interval",
                    valueText = "${prefs.tourBreakIntervalMin} min",
                    value = prefs.tourBreakIntervalMin.toFloat(),
                    range = 20f..240f,
                    onChange = { onSetTourBreakIntervalMin(it.roundToInt()) }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Pit-stop types to show in Tour Mode & Map",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = prefs.tourShowWashrooms,
                        onClick = { onSetTourShowWashrooms(!prefs.tourShowWashrooms) },
                        label = { Text("Washrooms") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_pit_washrooms")
                    )
                    FilterChip(
                        selected = prefs.tourShowFuelEv,
                        onClick = { onSetTourShowFuelEv(!prefs.tourShowFuelEv) },
                        label = { Text("Fuel / EV") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_pit_fuel")
                    )
                    FilterChip(
                        selected = prefs.tourShowRestAreas,
                        onClick = { onSetTourShowRestAreas(!prefs.tourShowRestAreas) },
                        label = { Text("Rest Areas") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_pit_rest")
                    )
                    FilterChip(
                        selected = prefs.tourShowShops,
                        onClick = { onSetTourShowShops(!prefs.tourShowShops) },
                        label = { Text("Break Shops") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_pit_shops")
                    )
                    FilterChip(
                        selected = prefs.tourShowMedical,
                        onClick = { onSetTourShowMedical(!prefs.tourShowMedical) },
                        label = { Text("Medical") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_pit_medical")
                    )
                    FilterChip(
                        selected = prefs.tourShowParking,
                        onClick = { onSetTourShowParking(!prefs.tourShowParking) },
                        label = { Text("Parking") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_pit_parking")
                    )
                }
            }
        }

        // Data Lifecycle (Live vs Recorded)
        item {
            SettingsSectionCard(
                icon = Icons.Rounded.Storage,
                title = "Live Data Lifecycle",
                subtitle = "Keep only live nearby data or auto-clear after each tour without losing recorded stories"
            ) {
                SwitchRow(
                    title = "Keep only live trip data",
                    subtitle = "Clears old unsaved places automatically before each new pit-stop scan",
                    checked = prefs.tourKeepLiveOnly,
                    onCheckedChange = onSetTourKeepLiveOnly
                )
                SwitchRow(
                    title = "Auto-clear live data when tour stops",
                    subtitle = "Keeps saved places, itineraries & recorded trip stories intact",
                    checked = prefs.tourAutoClearOnStop,
                    onCheckedChange = onSetTourAutoClearOnStop
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { showClearLiveConfirm = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("clear_live_data_button")
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear Live Data Now (Keep Stories)")
                }
            }
        }

        // Automated Route Tolls & Vehicle Class
        item {
            SettingsSectionCard(
                icon = Icons.Rounded.Toll,
                title = "Automated Route Tolls",
                subtitle = "Detect booths, gantries, bridges & ferries during Tour Mode and auto-add fees to expenses"
            ) {
                SwitchRow(
                    title = "Auto-add tolls when crossed",
                    subtitle = "Creates a linked 'Tolls & Fees' expense with undo support",
                    checked = prefs.tollAutoAddEnabled,
                    onCheckedChange = onSetTollAutoAddEnabled
                )
                SwitchRow(
                    title = "Approach warnings (2 km ahead)",
                    subtitle = "Show an alert banner before reaching a tracked toll plaza",
                    checked = prefs.tollNotifyOnApproach,
                    onCheckedChange = onSetTollNotifyOnApproach
                )
                Spacer(Modifier.height(6.dp))
                Text("Vehicle Class (scales estimated tariffs)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    com.example.data.toll.VehicleClass.entries.forEach { vc ->
                        FilterChip(
                            selected = prefs.tollVehicleClass.equals(vc.name, ignoreCase = true),
                            onClick = { onSetTollVehicleClass(vc.name) },
                            label = { Text(vc.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                LabeledSlider(
                    label = "Crossing trigger radius",
                    valueText = "${prefs.tollTriggerRadiusMeters} m",
                    value = prefs.tollTriggerRadiusMeters.toFloat(),
                    range = 80f..500f,
                    onChange = { onSetTollTriggerRadiusMeters(it.roundToInt()) }
                )
                LabeledSlider(
                    label = "Duplicate-guard cooldown",
                    valueText = "${prefs.tollCooldownMinutes} min",
                    value = prefs.tollCooldownMinutes.toFloat(),
                    range = 5f..120f,
                    onChange = { onSetTollCooldownMinutes(it.roundToInt()) }
                )
                LabeledSlider(
                    label = "Fallback tariff (when OSM omits price)",
                    valueText = String.format(Locale.US, "$%.2f USD eq.", prefs.tollFallbackFeeUsd),
                    value = prefs.tollFallbackFeeUsd.toFloat(),
                    range = 0.5f..25f,
                    onChange = { onSetTollFallbackFeeUsd(((it * 4f).roundToInt() / 4.0)) }
                )
            }
        }

        // Optional Local Ollama LLM for Trip Story Narration
        item {
            SettingsSectionCard(
                icon = Icons.Rounded.AutoAwesome,
                title = "Local Story LLM (Optional Ollama)",
                subtitle = "Pairs with built-in MediaPipe/extractive narration and local MP4 rendering"
            ) {
                val ollamaError = remember(ollamaEndpoint) {
                    if (ollamaEndpoint.isBlank()) null
                    else com.example.data.remote.ObscuraRunner.validateRemoteEndpoint(ollamaEndpoint)
                }
                OutlinedTextField(
                    value = ollamaEndpoint,
                    onValueChange = { ollamaEndpoint = it },
                    label = { Text("Ollama URL (HTTPS or loopback http://127.0.0.1:11434)") },
                    placeholder = { Text("http://127.0.0.1:11434") },
                    isError = ollamaError != null,
                    supportingText = {
                        Text(ollamaError ?: "Plain HTTP is restricted to localhost/127.0.0.1 for security; use HTTPS for LAN/remote hosts.")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ollama_endpoint_input")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = ollamaModel,
                    onValueChange = { ollamaModel = it },
                    label = { Text("Model Name") },
                    placeholder = { Text("llama3.2:1b") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ollama_model_input")
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onSetOllamaConfig(ollamaEndpoint, ollamaModel) },
                    enabled = ollamaError == null,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("save_ollama_config_button")
                ) {
                    Text("Save Narration Settings")
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(modifier = Modifier.padding(top = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(end = 8.dp), maxLines = 2)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
