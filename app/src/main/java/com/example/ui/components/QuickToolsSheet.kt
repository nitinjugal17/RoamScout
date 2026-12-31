package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Clean single-page Tools & Shortcuts sheet reachable in 1 tap from the top bar so
 * Explore stays calm ("one window, one page, one clear option") while retaining every
 * single Roam Scout feature right at the user's fingertips.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickToolsSheet(
    cachedAreasCount: Int,
    storedSummariesCount: Int,
    totalPlaces: Int,
    activePrefCount: Int,
    expensesCount: Int,
    packingLabel: String,
    notesCount: Int,
    tourActive: Boolean,
    tourStoriesCount: Int = 0,
    isOfflineMode: Boolean,
    onDismiss: () -> Unit,
    onOpenTourMode: () -> Unit,
    onOpenStories: () -> Unit = onOpenTourMode,
    onOpenCacheDetails: () -> Unit,
    onOpenMenuPrefs: () -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenPacking: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenScoutLab: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleOfflineMode: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("quick_tools_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Roam Scout Tools",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "All trip, offline, extraction, and preference tools in one place.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))

            QuickToolRow(
                icon = Icons.Rounded.Route,
                title = if (tourActive) "Live Tour Map (Active)" else "Live Tour Map",
                subtitle = "Real-time nearby pins, radar, break timer & auto route tolls",
                badge = if (tourActive) "LIVE" else null,
                tint = if (tourActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                onClick = { onDismiss(); onOpenTourMode() },
                testTag = "tool_tour_mode"
            )
            QuickToolRow(
                icon = Icons.Rounded.RestaurantMenu,
                title = "Menu & Dietary Preferences",
                subtitle = "Filter dishes, allergens, spice level & cuisines",
                badge = activePrefCount.takeIf { it > 0 }?.toString(),
                tint = MaterialTheme.colorScheme.secondary,
                onClick = { onDismiss(); onOpenMenuPrefs() },
                testTag = "tool_menu_prefs"
            )
            QuickToolRow(
                icon = Icons.Rounded.OfflinePin,
                title = "Offline Data Cache",
                subtitle = "$cachedAreasCount local map ${if (cachedAreasCount == 1) "area" else "areas"} · $storedSummariesCount ${if (storedSummariesCount == 1) "summary" else "summaries"} · $totalPlaces ${if (totalPlaces == 1) "spot" else "spots"}",
                tint = MaterialTheme.colorScheme.primary,
                onClick = { onDismiss(); onOpenCacheDetails() },
                testTag = "tool_offline_cache"
            )
            QuickToolRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Trip Stories & Studio",
                subtitle = if (tourStoriesCount > 0) "$tourStoriesCount recorded trip ${if (tourStoriesCount == 1) "story" else "stories"} (collage & MP4)" else "Record a tour to create photo collages & MP4 videos",
                badge = tourStoriesCount.takeIf { it > 0 }?.toString(),
                tint = MaterialTheme.colorScheme.primary,
                onClick = { onDismiss(); onOpenStories() },
                testTag = "tool_trip_stories"
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            QuickToolRow(
                icon = Icons.Rounded.AccountBalanceWallet,
                title = "Expenses & Route Tolls",
                subtitle = "Splits, members, bulk edit, email reports & auto tolls",
                badge = expensesCount.takeIf { it > 0 }?.toString(),
                tint = MaterialTheme.colorScheme.secondary,
                onClick = { onDismiss(); onOpenExpenses() },
                testTag = "tool_expenses"
            )
            QuickToolRow(
                icon = Icons.Rounded.Luggage,
                title = "Packing List",
                subtitle = packingLabel.ifBlank { "Smart templates & trip checklist" },
                tint = MaterialTheme.colorScheme.primary,
                onClick = { onDismiss(); onOpenPacking() },
                testTag = "tool_packing"
            )
            QuickToolRow(
                icon = Icons.AutoMirrored.Rounded.StickyNote2,
                title = "Travel Notes & Refs",
                subtitle = "Bookings, confirmation codes & trip memos",
                badge = notesCount.takeIf { it > 0 }?.toString(),
                tint = MaterialTheme.colorScheme.tertiary,
                onClick = { onDismiss(); onOpenNotes() },
                testTag = "tool_notes"
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            QuickToolRow(
                icon = Icons.Rounded.Radar,
                title = "Obscura Scout Lab",
                subtitle = "Live extraction telemetry, circuit breakers & URL runner",
                tint = MaterialTheme.colorScheme.secondary,
                onClick = { onDismiss(); onOpenScoutLab() },
                testTag = "tool_scout_lab"
            )
            QuickToolRow(
                icon = Icons.Rounded.Settings,
                title = "Settings",
                subtitle = "Theme, units, language, AI model, Ollama & toll rules",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onDismiss(); onOpenSettings() },
                testTag = "tool_settings"
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = isOfflineMode,
                        role = Role.Switch,
                        onValueChange = { onToggleOfflineMode() }
                    )
                    .testTag("tool_offline_switch_row")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (isOfflineMode) Icons.Rounded.CloudOff else Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = if (isOfflineMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Offline Mode", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            if (isOfflineMode) "Using cached data only" else "Online discovery & live updates active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = isOfflineMode, onCheckedChange = null)
                }
            }
        }
    }
}

@Composable
private fun QuickToolRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    badge: String? = null,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!badge.isNullOrBlank()) {
                Surface(
                    color = tint.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = tint,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
