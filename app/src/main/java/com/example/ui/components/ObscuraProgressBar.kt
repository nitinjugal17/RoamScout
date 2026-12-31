package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.NetworkStatus
import com.example.data.model.ScoutProgress
import com.example.ui.theme.positiveContentColor
import com.example.ui.theme.warningContentColor

/**
 * Always-visible slim Obscura status & live progress bar rendered across every
 * screen beneath the connectivity banner. Tapping opens the Obscura Scout Lab.
 */
@Composable
fun ObscuraPersistentProgressBar(
    progress: ScoutProgress,
    networkStatus: NetworkStatus,
    remoteObscuraEnabled: Boolean,
    totalPlaces: Int,
    totalMenus: Int,
    totalReviews: Int,
    onOpenScoutLab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isScanning = progress.isScanning
    val fraction = if (progress.totalJobs > 0) {
        (progress.completedJobs.toFloat() / progress.totalJobs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val percent = (fraction * 100f).toInt()
    val hasLastRun = !isScanning && progress.activeTask.isNotBlank() && progress.activeTask != "Done"
    val cleanHost = progress.currentUrl
        .substringAfter("://", missingDelimiterValue = progress.currentUrl)
        .substringBefore('/')
        .take(36)

    val posColor = positiveContentColor()
    val warnColor = warningContentColor()
    val statusColor = when {
        isScanning -> MaterialTheme.colorScheme.secondary
        networkStatus.effectiveOffline -> MaterialTheme.colorScheme.outline
        hasLastRun && (progress.activeTask.contains("fail", true) || progress.activeTask.contains("error", true)) -> MaterialTheme.colorScheme.error
        hasLastRun -> posColor
        remoteObscuraEnabled -> warnColor
        else -> posColor
    }

    val pulseAlpha = if (isScanning) {
        val transition = rememberInfiniteTransition(label = "obscura_bar_pulse")
        val alpha by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(750, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot_alpha"
        )
        alpha
    } else 1f

    val primaryText = when {
        isScanning -> progress.activeTask.ifBlank { "Obscura scanning..." }
        networkStatus.effectiveOffline -> "Obscura · Offline (cached mode)"
        progress.activeTask == "Completed" || progress.activeTask.startsWith("Completed") -> {
            val detail = buildList {
                if (progress.menusExtracted > 0) add("${progress.menusExtracted} ${if (progress.menusExtracted == 1) "menu" else "menus"}")
                if (progress.reviewsCollated > 0) add("${progress.reviewsCollated} ${if (progress.reviewsCollated == 1) "review" else "reviews"}")
            }.joinToString(" · ")
            if (detail.isNotBlank()) "Obscura · Done ($detail)" else "Obscura · Scan complete"
        }
        remoteObscuraEnabled -> "Obscura · Remote bridge ready"
        else -> "Obscura · Ready"
    }

    val rightSummary = when {
        isScanning && progress.totalJobs > 0 -> "${progress.completedJobs}/${progress.totalJobs} · $percent%"
        isScanning -> "Live"
        else -> "$totalPlaces ${if (totalPlaces == 1) "spot" else "spots"} · $totalMenus ${if (totalMenus == 1) "dish" else "dishes"} · $totalReviews rev"
    }

    val containerColor = if (isScanning) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.52f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable(onClick = onOpenScoutLab)
            .semantics {
                contentDescription = if (isScanning) {
                    "Obscura active: $primaryText, $rightSummary"
                } else {
                    "Obscura status: $primaryText, $totalPlaces spots, $totalMenus menus, $totalReviews reviews"
                }
            }
            .testTag("obscura_persistent_progress_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (isScanning) 7.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .alpha(pulseAlpha)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Icon(
                    imageVector = when {
                        isScanning -> Icons.Rounded.Radar
                        networkStatus.effectiveOffline -> Icons.Rounded.CloudOff
                        progress.activeTask.startsWith("Completed") -> Icons.Rounded.CheckCircle
                        else -> Icons.Rounded.Radar
                    },
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(15.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = primaryText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isScanning) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isScanning && (cleanHost.isNotBlank() || progress.menusExtracted > 0 || progress.reviewsCollated > 0)) {
                        val sub = buildList {
                            if (cleanHost.isNotBlank()) add(cleanHost)
                            if (progress.menusExtracted > 0) add("+${progress.menusExtracted} menus")
                            if (progress.reviewsCollated > 0) add("+${progress.reviewsCollated} reviews")
                        }.joinToString(" · ")
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isScanning) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = rightSummary,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isScanning) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isScanning) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            if (isScanning) {
                if (progress.totalJobs > 0 && progress.completedJobs > 0) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        color = MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .testTag("obscura_progress_indicator")
                    )
                } else {
                    LinearProgressIndicator(
                        color = MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .testTag("obscura_progress_indicator")
                    )
                }
            } else {
                val trackFraction = when {
                    progress.totalJobs > 0 && progress.completedJobs > 0 -> fraction
                    hasLastRun -> 1f
                    else -> 0f
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                ) {
                    if (trackFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(trackFraction)
                                .height(2.dp)
                                .background(statusColor.copy(alpha = 0.7f))
                        )
                    }
                }
            }
        }
    }
}
