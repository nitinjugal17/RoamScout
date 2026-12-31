package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CachedAreaEntity
import com.example.data.local.SummaryEntity
import com.example.data.model.AreaCacheStatus
import com.example.data.model.DistanceUnit
import com.example.data.model.NetworkStatus
import com.example.data.model.SummaryEngine
import com.example.data.remote.GoogleMapsIntentHelper
import com.example.ui.Formatters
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
import kotlinx.coroutines.delay

private enum class BannerMode {
    HIDDEN,
    NO_INTERNET,
    FORCED_OFFLINE,
    METERED,
    BACK_ONLINE
}

private enum class SummaryFilterTab(val label: String) {
    ALL("All"),
    AREAS("Areas"),
    PLACES("Places")
}

/**
 * Persistent top connectivity banner rendered across all destinations.
 * Automatically transitions between No Internet, Forced Offline, Metered, and
 * a brief "Back Online" recovery confirmation.
 */
@Composable
fun NetworkConnectivityBanner(
    networkStatus: NetworkStatus,
    cachedAreasCount: Int,
    storedSummariesCount: Int,
    onToggleOfflineMode: () -> Unit,
    onOpenCacheDetails: () -> Unit,
    modifier: Modifier = Modifier,
    onRetryConnectivity: () -> Unit = {}
) {
    var wasEffectiveOffline by remember { mutableStateOf(networkStatus.effectiveOffline) }
    var showBackOnline by remember { mutableStateOf(false) }
    var meteredDismissed by remember(networkStatus.transportType) { mutableStateOf(false) }

    LaunchedEffect(networkStatus.effectiveOffline) {
        if (wasEffectiveOffline && !networkStatus.effectiveOffline) {
            showBackOnline = true
            delay(3200L)
            showBackOnline = false
        } else if (networkStatus.effectiveOffline) {
            showBackOnline = false
        }
        wasEffectiveOffline = networkStatus.effectiveOffline
    }

    val mode = when {
        !networkStatus.isConnected -> BannerMode.NO_INTERNET
        networkStatus.isForcedOffline -> BannerMode.FORCED_OFFLINE
        showBackOnline -> BannerMode.BACK_ONLINE
        networkStatus.isMetered && !meteredDismissed -> BannerMode.METERED
        else -> BannerMode.HIDDEN
    }

    AnimatedVisibility(
        visible = mode != BannerMode.HIDDEN,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        val bgColor: Color
        val contentColor: Color
        val icon: ImageVector
        val headline: String
        val subtitle: String

        when (mode) {
            BannerMode.NO_INTERNET -> {
                bgColor = MaterialTheme.colorScheme.errorContainer
                contentColor = MaterialTheme.colorScheme.onErrorContainer
                icon = Icons.Rounded.WifiOff
                headline = "No internet connection"
                subtitle = "$cachedAreasCount local maps · $storedSummariesCount summaries ready"
            }
            BannerMode.FORCED_OFFLINE -> {
                bgColor = slateBannerContainerColor()
                contentColor = slateBannerContentColor()
                icon = Icons.Rounded.CloudOff
                headline = "Offline mode active"
                subtitle = "$cachedAreasCount local maps · $storedSummariesCount summaries cached"
            }
            BannerMode.METERED -> {
                bgColor = warningContainerColor()
                contentColor = warningContentColor()
                icon = Icons.Rounded.SignalCellularAlt
                headline = "Metered ${networkStatus.transportType} connection"
                subtitle = "Live maps may use mobile data"
            }
            BannerMode.BACK_ONLINE -> {
                bgColor = positiveContainerColor()
                contentColor = positiveContentColor()
                icon = Icons.Rounded.Wifi
                headline = "Back online"
                subtitle = "${networkStatus.transportType} connected · Live scouting ready"
            }
            BannerMode.HIDDEN -> {
                bgColor = MaterialTheme.colorScheme.surface
                contentColor = MaterialTheme.colorScheme.onSurface
                icon = Icons.Rounded.Wifi
                headline = ""
                subtitle = ""
            }
        }

        Surface(
            color = bgColor,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("network_connectivity_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = headline,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            enabled = mode != BannerMode.BACK_ONLINE,
                            onClick = onOpenCacheDetails
                        )
                        .padding(vertical = 6.dp)
                ) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (mode) {
                    BannerMode.NO_INTERNET -> {
                        TextButton(
                            onClick = onRetryConnectivity,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("network_banner_retry_button")
                        ) {
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = contentColor
                            )
                        }
                        TextButton(
                            onClick = onOpenCacheDetails,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("network_banner_cache_button")
                        ) {
                            Text(
                                text = "Cache",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = contentColor
                            )
                        }
                    }
                    BannerMode.FORCED_OFFLINE -> {
                        TextButton(
                            onClick = onToggleOfflineMode,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("network_banner_action_button")
                        ) {
                            Text(
                                text = "Go Online",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = contentColor
                            )
                        }
                    }
                    BannerMode.METERED -> {
                        TextButton(
                            onClick = onToggleOfflineMode,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("network_banner_action_button")
                        ) {
                            Text(
                                text = "Offline",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = contentColor
                            )
                        }
                        IconButton(onClick = { meteredDismissed = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss metered warning",
                                tint = contentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}

/**
 * Compact interactive indicator summarizing locally cached map areas and stored summaries.
 */
@Composable
fun OfflineDataCacheCard(
    cachedAreas: List<CachedAreaEntity>,
    summaries: List<SummaryEntity>,
    totalPlaces: Int,
    isOffline: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val areaSummaryCount = remember(summaries) { summaries.count { it.scopeKey.startsWith("area:") } }
    val placeSummaryCount = remember(summaries) { summaries.count { it.scopeKey.startsWith("place:") } }
    val readyMapsCount = remember(cachedAreas) {
        cachedAreas.count { it.status == AreaCacheStatus.READY.name }
    }
    val hasData = cachedAreas.isNotEmpty() || summaries.isNotEmpty() || totalPlaces > 0

    val accentColor = when {
        readyMapsCount > 0 && summaries.isNotEmpty() -> PositiveEmerald
        hasData -> WarningGold
        else -> MaterialTheme.colorScheme.outline
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isOffline) {
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("offline_cache_indicator_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accentColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (hasData) Icons.Rounded.OfflinePin else Icons.Rounded.Storage,
                            contentDescription = "Offline cache status",
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Offline Data Cache",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (hasData) {
                                "Ready offline · Tap to inspect stored items"
                            } else {
                                "No cached areas yet · Scout while online"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "View offline cache details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CacheMetricPill(
                    icon = Icons.Rounded.Map,
                    value = "${cachedAreas.size}",
                    label = if (cachedAreas.size == 1) "Local map" else "Local maps",
                    modifier = Modifier.weight(1f)
                )
                CacheMetricPill(
                    icon = Icons.Rounded.Summarize,
                    value = "${summaries.size}",
                    label = if (summaries.isEmpty()) "Summaries" else {
                        val aLabel = if (areaSummaryCount == 1) "area" else "areas"
                        val pLabel = if (placeSummaryCount == 1) "place" else "places"
                        "$areaSummaryCount $aLabel · $placeSummaryCount $pLabel"
                    },
                    modifier = Modifier.weight(1f)
                )
                CacheMetricPill(
                    icon = Icons.Rounded.Place,
                    value = "$totalPlaces",
                    label = if (totalPlaces == 1) "Spot" else "Spots",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CacheMetricPill(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Interactive bottom sheet listing every locally cached map region and stored summary.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OfflineCacheDetailSheet(
    cachedAreas: List<CachedAreaEntity>,
    summaries: List<SummaryEntity>,
    totalPlaces: Int,
    totalMenus: Int,
    totalReviews: Int,
    distanceUnit: DistanceUnit,
    networkStatus: NetworkStatus,
    onSelectArea: (CachedAreaEntity) -> Unit,
    onOpenPlaceSummary: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var summaryFilter by remember { mutableStateOf(SummaryFilterTab.ALL) }

    val filteredSummaries = remember(summaries, summaryFilter) {
        when (summaryFilter) {
            SummaryFilterTab.ALL -> summaries
            SummaryFilterTab.AREAS -> summaries.filter { it.scopeKey.startsWith("area:") }
            SummaryFilterTab.PLACES -> summaries.filter { it.scopeKey.startsWith("place:") }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("offline_cache_detail_sheet"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Offline Data Cache",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = if (networkStatus.effectiveOffline) {
                                "Active offline · Serving stored maps & summaries"
                            } else {
                                "Online via ${networkStatus.transportType} · Local copy synced"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (networkStatus.effectiveOffline) slateBannerContainerColor() else positiveContainerColor()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (networkStatus.effectiveOffline) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = if (networkStatus.effectiveOffline) slateBannerContentColor() else positiveContentColor(),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (networkStatus.effectiveOffline) "Offline" else "Online",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (networkStatus.effectiveOffline) slateBannerContentColor() else positiveContentColor()
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CacheMetricPill(
                        icon = Icons.Rounded.Map,
                        value = "${cachedAreas.size}",
                        label = "Local maps",
                        modifier = Modifier.weight(1f)
                    )
                    CacheMetricPill(
                        icon = Icons.Rounded.Summarize,
                        value = "${summaries.size}",
                        label = "Summaries",
                        modifier = Modifier.weight(1f)
                    )
                    CacheMetricPill(
                        icon = Icons.Rounded.Place,
                        value = "$totalPlaces",
                        label = "Saved/cached",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Text(
                            text = "$totalMenus menu items stored",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Text(
                            text = "$totalReviews review sources stored",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Local Map Areas
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Available Local Maps (${cachedAreas.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            if (cachedAreas.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "No local map regions cached yet",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Scout an area while online or save offline maps in the Google Maps app for offline road tiles.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(cachedAreas, key = { it.areaKey }) { area ->
                    val statusColor = when (area.status) {
                        AreaCacheStatus.READY.name -> PositiveEmerald
                        AreaCacheStatus.DOWNLOADING.name, AreaCacheStatus.PARTIAL.name -> WarningGold
                        else -> MaterialTheme.colorScheme.error
                    }
                    Surface(
                        onClick = {
                            onSelectArea(area)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = area.label,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${Formatters.distance(area.radiusKm, distanceUnit)} · ${area.placeCount} spots · ${Formatters.relativeTime(area.lastRefreshedAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = statusColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = area.status,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = {
                        GoogleMapsIntentHelper.openGoogleMapsAppForPicking(context)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Manage Offline Maps in Google Maps")
                }
                Text(
                    text = "Place pins, menus, reviews, and summaries stay inside Roam Scout. Offline road & satellite tiles are stored in the Google Maps app.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            // Stored Summaries
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Stored Summaries (${summaries.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SummaryFilterTab.entries) { tab ->
                        FilterChip(
                            selected = summaryFilter == tab,
                            onClick = { summaryFilter = tab },
                            label = { Text(tab.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            if (filteredSummaries.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No stored summaries in this filter yet. Run Scout on any area or place to generate an offline digest.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(filteredSummaries.take(30), key = { it.scopeKey }) { item ->
                    val isPlace = item.scopeKey.startsWith("place:")
                    val isLlm = item.engineUsed == SummaryEngine.MEDIAPIPE_LLM.name
                    Surface(
                        onClick = {
                            if (isPlace) {
                                onOpenPlaceSummary(item.scopeKey.removePrefix("place:"))
                                onDismiss()
                            }
                        },
                        enabled = isPlace,
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isLlm) Icons.Rounded.AutoAwesome else Icons.Rounded.Summarize,
                                        contentDescription = null,
                                        tint = if (isLlm) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isPlace) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = if (isPlace) "Place" else "Area",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isPlace) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = item.overview,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${if (isLlm) "MediaPipe LLM" else "On-Device Digest"} · ${item.sourceCount} ${if (item.sourceCount == 1) "source" else "sources"} · ${Formatters.relativeTime(item.generatedAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
