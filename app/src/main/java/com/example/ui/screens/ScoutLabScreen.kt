package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ScoutLogEntity
import com.example.data.model.AppPreferences
import com.example.data.model.LogStatus
import com.example.data.model.NetworkStatus
import com.example.data.model.ScoutProgress
import com.example.ui.Formatters
import com.example.ui.components.SandboxBrowserDialog
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.PositiveEmeraldContainer
import com.example.ui.theme.WarningGold
import com.example.ui.theme.WarningGoldContainer
import com.example.ui.theme.positiveContainerColor
import com.example.ui.theme.positiveContentColor
import com.example.ui.theme.slateBannerContainerColor
import com.example.ui.theme.slateBannerContentColor
import com.example.ui.theme.warningContainerColor
import com.example.ui.theme.warningContentColor

@Composable
fun ScoutLabScreen(
    prefs: AppPreferences,
    networkStatus: NetworkStatus,
    progress: ScoutProgress,
    logs: List<ScoutLogEntity>,
    totalPlaces: Int,
    totalMenus: Int,
    totalReviews: Int,
    onRunDeepScout: () -> Unit,
    onResetCircuitBreakers: () -> Unit,
    onClearLogs: () -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var sandboxUrl by remember { mutableStateOf<String?>(null) }
    var showUrlPrompt by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("https://en.m.wikipedia.org/wiki/Special:Nearby") }
    var urlError by remember { mutableStateOf<String?>(null) }
    var selectedLogFilter by remember { mutableStateOf<LogStatus?>(null) }

    val filteredLogs = remember(logs, selectedLogFilter) {
        if (selectedLogFilter == null) logs
        else logs.filter { runCatching { LogStatus.valueOf(it.status) }.getOrNull() == selectedLogFilter }
    }

    if (showUrlPrompt) {
        AlertDialog(
            onDismissRequest = {
                urlError = null
                showUrlPrompt = false
            },
            title = { Text("Inspect URL in Sandbox") },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        urlError = null
                    },
                    label = { Text("HTTPS or HTTP URL") },
                    isError = urlError != null,
                    supportingText = urlError?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = urlInput.trim()
                    if (trimmed.startsWith("https://", true) || trimmed.startsWith("http://", true)) {
                        sandboxUrl = trimmed
                        urlError = null
                        showUrlPrompt = false
                    } else {
                        urlError = "Enter a valid http:// or https:// URL"
                    }
                }) { Text("Open Sandbox") }
            },
            dismissButton = {
                TextButton(onClick = {
                    urlError = null
                    showUrlPrompt = false
                }) { Text("Cancel") }
            }
        )
    }

    sandboxUrl?.let { targetUrl ->
        SandboxBrowserDialog(
            url = targetUrl,
            title = "Live Inspector",
            stealthProfile = prefs.stealthProfile,
            isolateCookies = prefs.isolateCookiesPerRun,
            onDismiss = { sandboxUrl = null }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("scout_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Obscura Scout Lab", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Hardened isolated WebView extraction runner & live telemetry",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Console Status Header Card with Animated Radar Pulse
        item {
            val radarTransition = rememberInfiniteTransition(label = "scout_radar")
            val pulse by radarTransition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1800, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "pulse"
            )

            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = slateBannerContainerColor()),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    // Subtle live radar ring background when actively scanning
                    if (progress.isScanning) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val center = Offset(size.width * 0.88f, size.height * 0.3f)
                            val maxR = size.maxDimension * 0.6f
                            for (i in 0..2) {
                                val phase = (pulse + i * 0.33f) % 1f
                                drawCircle(
                                    color = Color(0xFFF5A46C).copy(alpha = (1f - phase) * 0.32f),
                                    radius = maxR * phase,
                                    center = center,
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = Color(0xFFF5A46C)
                                )
                                Text(
                                    text = if (prefs.remoteObscuraEnabled) "Remote Obscura Bridge" else "On-Device Sandbox",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = slateBannerContentColor()
                                )
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = prefs.stealthProfile.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatTile("Places", "$totalPlaces")
                            StatTile("Menus", "$totalMenus")
                            StatTile("Reviews", "$totalReviews")
                            StatTile("Events", "${logs.size}")
                        }

                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = buildString {
                                append("Cookies: ${if (prefs.isolateCookiesPerRun) "Isolated" else "Shared"}")
                                append(" · Trackers: ${if (prefs.blockImagesAndTrackers) "Blocked" else "Allowed"}")
                                append(" · Timeout: ${prefs.perSiteTimeoutSec}s")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )

                        AnimatedVisibility(visible = progress.isScanning) {
                            Column(modifier = Modifier.padding(top = 12.dp)) {
                                Text(
                                    text = progress.activeTask,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFCE9DB),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = {
                                        if (progress.totalJobs > 0) {
                                            (progress.completedJobs.toFloat() / progress.totalJobs).coerceIn(0f, 1f)
                                        } else 0f
                                    },
                                    color = Color(0xFFF5A46C),
                                    trackColor = Color.White.copy(alpha = 0.2f),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onRunDeepScout()
                                },
                                enabled = !progress.isScanning && !networkStatus.effectiveOffline,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("scout_lab_run_button")
                            ) {
                                Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Deep Scout")
                            }

                            OutlinedButton(
                                onClick = { showUrlPrompt = true },
                                enabled = !networkStatus.effectiveOffline,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("scout_lab_open_url_button")
                            ) {
                                Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("URL")
                            }
                        }
                    }
                }
            }
        }

        // Actions Header + Interactive Filter Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Telemetry Logs (${filteredLogs.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    Row {
                        IconButton(onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onResetCircuitBreakers()
                        }) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset circuit breakers")
                        }
                        IconButton(onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClearLogs()
                        }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear logs")
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedLogFilter == null,
                            onClick = { selectedLogFilter = null },
                            label = { Text("All (${logs.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    items(LogStatus.entries) { status ->
                        val count = logs.count { runCatching { LogStatus.valueOf(it.status) }.getOrNull() == status }
                        FilterChip(
                            selected = selectedLogFilter == status,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedLogFilter = if (selectedLogFilter == status) null else status
                            },
                            label = { Text("${status.name.lowercase().replaceFirstChar { it.uppercase() }} ($count)") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        if (filteredLogs.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = if (selectedLogFilter == null) {
                            "No extraction events yet. Run Scan Area or Deep Scout to monitor HTTP statuses, latency, menu counts, and retry diagnostics."
                        } else {
                            "No ${selectedLogFilter?.name?.lowercase()} events recorded."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(filteredLogs, key = { it.id }) { log ->
                LogRow(log, modifier = Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f)
        )
    }
}

@Composable
private fun LogRow(log: ScoutLogEntity, modifier: Modifier = Modifier) {
    val status = runCatching { LogStatus.valueOf(log.status) }.getOrDefault(LogStatus.INFO)
    val (bg, fg, icon) = when (status) {
        LogStatus.SUCCESS -> Triple(positiveContainerColor(), positiveContentColor(), Icons.Rounded.CheckCircle)
        LogStatus.WARNING -> Triple(warningContainerColor(), warningContentColor(), Icons.Rounded.Warning)
        LogStatus.ERROR -> Triple(MaterialTheme.colorScheme.error.copy(alpha = 0.14f), MaterialTheme.colorScheme.error, Icons.Rounded.Error)
        LogStatus.INFO -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary, Icons.Rounded.Info)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(bg, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = status.name, tint = fg, modifier = Modifier.size(16.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${log.stage} · ${log.target}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = Formatters.relativeTime(log.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = log.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (log.latencyMs > 0 || log.bytesParsed > 0) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = buildString {
                            if (log.latencyMs > 0) append("${log.latencyMs} ms")
                            if (log.latencyMs > 0 && log.bytesParsed > 0) append(" · ")
                            if (log.bytesParsed > 0) append(Formatters.bytes(log.bytesParsed.toLong()))
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
