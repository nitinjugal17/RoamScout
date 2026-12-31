package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.PlaceEntity
import com.example.data.local.SummaryEntity
import com.example.data.model.AppPreferences
import com.example.data.model.DistanceUnit
import com.example.data.model.FoodSpecsCatalog
import com.example.data.model.NominatimSuggestion
import com.example.data.model.StealthProfile
import com.example.data.model.SummaryEngine
import com.example.ui.Formatters
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.PositiveEmeraldContainer
import com.example.ui.theme.positiveContainerColor
import com.example.ui.theme.positiveContentColor
import com.example.ui.theme.slateBannerContainerColor
import com.example.ui.theme.slateBannerContentColor
import java.util.Locale

@Composable
fun GuardedDrawableImage(
    drawableRes: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(drawableRes) else null
    AsyncImage(
        model = drawableRes,
        contentDescription = contentDescription,
        placeholder = previewPainter,
        error = previewPainter,
        modifier = modifier,
        contentScale = contentScale
    )
}

@Composable
fun PlacePhotoThumbnail(
    imageUrl: String,
    category: String,
    subType: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val style = PlaceTypeVisuals.forPlace(category, subType)
    var loadFailed by remember(imageUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        style.containerColor,
                        style.color.copy(alpha = 0.22f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = style.icon,
            contentDescription = if (imageUrl.isNotBlank() && !loadFailed) null else contentDescription,
            tint = style.color,
            modifier = Modifier.size(26.dp)
        )
        if (imageUrl.isNotBlank() && !loadFailed) {
            AsyncImage(
                model = imageUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun AutoSummaryHeroCard(
    summary: SummaryEntity?,
    areaLabel: String,
    activeSpecs: Set<String>,
    customKeyword: String,
    isOffline: Boolean,
    isScanning: Boolean,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLlm = summary?.engineUsed == SummaryEngine.MEDIAPIPE_LLM.name
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("auto_summary_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Auto Summary",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = summary?.title ?: "$areaLabel Digest",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = if (isLlm) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = if (isLlm) "MediaPipe LLM" else "On-Device Digest",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isLlm) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (summary != null) {
                                Text(
                                    text = Formatters.relativeTime(summary.generatedAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onRefreshClick,
                    enabled = !isScanning,
                    modifier = Modifier.testTag("refresh_summary_button")
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.TravelExplore,
                            contentDescription = "Deep Scout area",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = summary?.overview ?: if (isOffline) {
                    "Offline mode is active. Switch online briefly to discover sights, food spots, menus, and multi-source reviews."
                } else {
                    "Tap Scan Area or Deep Scout to collate tourist landmarks, recent food menus, and visitor reviews automatically."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            val picks = summary?.topPicks?.lines()?.filter { it.isNotBlank() }.orEmpty()
            if (picks.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                picks.take(3).forEach { pick ->
                    val isFood = pick.startsWith("Food:")
                    Row(
                        modifier = Modifier.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isFood) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = pick,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val mustTry = summary?.mustTry?.lines()?.filter { it.isNotBlank() }.orEmpty()
            if (mustTry.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Recent menu picks: ${mustTry.take(3).joinToString(" · ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (activeSpecs.isNotEmpty() || customKeyword.isNotBlank()) {
                val note = summary?.foodSpecMatch.orEmpty()
                if (note.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceCard(
    place: PlaceEntity,
    unit: DistanceUnit,
    activeSpecs: Set<String>,
    onClick: () -> Unit,
    onToggleSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = PlaceTypeVisuals.forPlace(place.category, place.subType)
    val dietaryList = remember(place.dietaryTags) {
        place.dietaryTags.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }
    var expanded by remember(place.id) { mutableStateOf(false) }
    val hasExtraPreview = place.address.isNotBlank() || place.openingHours.isNotBlank() || place.website.isNotBlank()
    val bookmarkScale by animateFloatAsState(
        targetValue = if (place.isSaved) 1.18f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "bookmark_scale"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("place_card_${place.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (expanded) 1.5.dp else 1.dp,
            color = if (expanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (expanded) 3.dp else 1.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PlacePhotoThumbnail(
                imageUrl = place.imageUrl,
                category = place.category,
                subType = place.subType,
                contentDescription = place.name,
                modifier = Modifier.size(72.dp)
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        PlaceTypeBadge(
                            category = place.category,
                            subType = place.subType,
                            compact = true
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = place.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = buildString {
                                append(place.subType)
                                if (place.cuisine.isNotBlank()) append(" · ${place.cuisine}")
                                if (place.priceLevel.isNotBlank()) append(" · ${place.priceLevel}")
                                append(" · ${Formatters.distance(place.distanceKm, unit)}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onToggleSave,
                        modifier = Modifier.testTag("save_place_${place.id}")
                    ) {
                        Icon(
                            imageVector = if (place.isSaved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (place.isSaved) "Remove from saved" else "Save for offline",
                            tint = if (place.isSaved) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.scale(bookmarkScale)
                        )
                    }
                }

                val redundantDesc = remember(place.shortDescription, place.subType, place.cuisine, place.dietaryTags) {
                    val desc = place.shortDescription.trim()
                    if (desc.isBlank()) true
                    else {
                        val stripped = desc
                            .replace(place.subType, "", ignoreCase = true)
                            .replace(place.cuisine, "", ignoreCase = true)
                            .replace(Regex("[·,\\-–—\\s]+"), " ")
                            .trim()
                        val remaining = place.dietaryTags.split(",")
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                            .fold(stripped) { acc, tag -> acc.replace(tag, "", ignoreCase = true) }
                            .replace(Regex("[·,\\-–—\\s]+"), "")
                        remaining.length < 3
                    }
                }
                if (!redundantDesc) {
                    Text(
                        text = place.shortDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                } else {
                    Spacer(Modifier.height(6.dp))
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Only show star icon for real Google/user ratings; otherwise label as metadata info score
                    if (place.ratingSignal > 0f) {
                        val hasRealRating = place.googleRatingCount > 0 || place.reviewCount > 0
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = if (hasRealRating) Icons.Rounded.Star else Icons.Rounded.Info,
                                    contentDescription = if (hasRealRating) "Rating" else "Details completeness score",
                                    tint = if (hasRealRating) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = when {
                                        place.googleRatingCount > 0 -> String.format(Locale.US, "%.1f (%,d)", place.ratingSignal, place.googleRatingCount)
                                        place.reviewCount > 0 -> String.format(Locale.US, "%.1f", place.ratingSignal)
                                        else -> String.format(Locale.US, "Info %.1f", place.ratingSignal)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasRealRating) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (place.menuCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestaurantMenu,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "${place.menuCount} ${if (place.menuCount == 1) "dish" else "dishes"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    if (place.reviewCount > 0) {
                        Surface(
                            color = positiveContainerColor(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RateReview,
                                    contentDescription = null,
                                    tint = positiveContentColor(),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "${place.reviewCount} ${if (place.reviewCount == 1) "source" else "sources"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = positiveContentColor()
                                )
                            }
                        }
                    }

                    dietaryList.take(2).forEach { tag ->
                        val isActiveMatch = activeSpecs.any { it.equals(tag, ignoreCase = true) }
                        Surface(
                            color = if (isActiveMatch) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActiveMatch) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (hasExtraPreview) {
                        Surface(
                            onClick = { expanded = !expanded },
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("expand_place_${place.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (expanded) "Less" else "Quick info",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Icon(
                                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (expanded) "Collapse quick info" else "Expand quick info",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (place.address.isNotBlank()) {
                    Text(
                        text = place.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (place.openingHours.isNotBlank()) {
                    Text(
                        text = "Hours: ${place.openingHours}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (place.website.isNotBlank()) "Website available for Obscura scout" else "Offline cache ready",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(
                        onClick = onClick,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Details")
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
fun StatusPill(
    isOffline: Boolean,
    forcedOffline: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (isOffline) slateBannerContainerColor() else positiveContainerColor(),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("offline_status_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isOffline) Icons.Rounded.CloudOff else Icons.Rounded.Wifi,
                contentDescription = if (isOffline) "Offline mode" else "Online",
                tint = if (isOffline) slateBannerContentColor() else positiveContentColor(),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = when {
                    forcedOffline -> "Offline"
                    isOffline -> "No Net"
                    else -> "Online"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (isOffline) slateBannerContentColor() else positiveContentColor()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AreaPickerBottomSheet(
    prefs: AppPreferences,
    suggestions: List<NominatimSuggestion>,
    isSearching: Boolean,
    onSearch: (String) -> Unit,
    onSelectArea: (Double, Double, String) -> Unit,
    onUseRecentLocation: () -> Unit,
    onRadiusChange: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable { mutableStateOf("") }
    var radiusSlider by remember(prefs.radiusKm) { mutableFloatStateOf(prefs.radiusKm.toFloat()) }

    val quickCities = remember {
        listOf(
            Triple("Tokyo (Shibuya)", 35.6595, 139.7004),
            Triple("Lisbon (Baixa)", 38.7117, -9.1393),
            Triple("New York (SoHo)", 40.7233, -74.0030),
            Triple("Kyoto (Gion)", 35.0037, 135.7786),
            Triple("London (Soho)", 51.5136, -0.1365),
            Triple("Mumbai (Colaba)", 18.9067, 72.8147)
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "Set Approximate Area",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Choose a neighborhood or radius. Exact GPS coordinates are rounded in approximate privacy mode.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onSearch(it)
                },
                label = { Text("Search city or neighborhood") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (isSearching) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            query = ""
                            onSearch("")
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("area_search_input")
            )

            Spacer(Modifier.height(10.dp))

            FilledTonalButton(
                onClick = {
                    onUseRecentLocation()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("use_recent_location_button")
            ) {
                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Use Recent Device Location")
            }

            Spacer(Modifier.height(8.dp))
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val gmapsInstalled = remember(ctx) {
                com.example.data.remote.GoogleMapsIntentHelper.isGoogleMapsInstalled(ctx)
            }
            OutlinedButton(
                onClick = {
                    com.example.data.remote.GoogleMapsIntentHelper.openGoogleMapsAppForPicking(ctx)
                    onDismiss()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("pick_from_gmaps_button")
            ) {
                Icon(Icons.Rounded.LocationSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (gmapsInstalled) "Open Google Maps & Share Pin" else "Open Google Maps (Web)")
            }
            Text(
                text = "Tip: In Google Maps, tap any pin or your blue dot → Share → Roam Scout to import that exact location.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp)
            )

            if (suggestions.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Column(modifier = Modifier.fillMaxWidth()) {
                    suggestions.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectArea(item.lat, item.lon, item.shortName)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.LocationSearching, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.shortName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    item.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Search radius", style = MaterialTheme.typography.titleSmall)
                Text(
                    Formatters.distance(radiusSlider.toDouble(), prefs.distanceUnit),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = radiusSlider,
                onValueChange = { radiusSlider = it },
                onValueChangeFinished = { onRadiusChange(radiusSlider.toDouble()) },
                valueRange = 0.5f..15f,
                steps = 28,
                modifier = Modifier.testTag("area_radius_slider")
            )

            Spacer(Modifier.height(8.dp))
            Text("Quick travel hubs", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))

            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickCities.forEach { (label, lat, lon) ->
                    Surface(
                        onClick = {
                            onSelectArea(lat, lon, label)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeOnboardingDialog(
    onUseLocation: (foodSpecs: Set<String>, avoidTags: Set<String>, spicePreference: String) -> Unit,
    onPickAreaManually: (foodSpecs: Set<String>, avoidTags: Set<String>, spicePreference: String) -> Unit
) {
    var selectedDiet by remember { mutableStateOf(emptySet<String>()) }
    var selectedAvoid by remember { mutableStateOf(emptySet<String>()) }
    var selectedSpice by remember { mutableStateOf("Any") }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(164.dp)
                            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    ) {
                        GuardedDrawableImage(
                            drawableRes = R.drawable.img_hero_atlas,
                            contentDescription = "Roam Scout coastal atlas illustration",
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                                    )
                                )
                        )
                    }

                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = "Welcome to Roam Scout",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Discover nearby sights and food with real photos, collated Google & web reviews, and extracted menus.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "Quick Menu Preferences (optional)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FoodSpecsCatalog.presets.take(8).forEach { spec ->
                                val active = spec in selectedDiet
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        selectedDiet = if (active) selectedDiet - spec else selectedDiet + spec
                                    },
                                    label = { Text(spec) },
                                    leadingIcon = if (active) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Avoid / Allergens",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FoodSpecsCatalog.avoidPresets.take(6).forEach { avoid ->
                                val active = avoid in selectedAvoid
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        selectedAvoid = if (active) selectedAvoid - avoid else selectedAvoid + avoid
                                    },
                                    label = { Text(avoid) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Spice Preference",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FoodSpecsCatalog.spiceLevels.forEach { level ->
                                FilterChip(
                                    selected = selectedSpice == level,
                                    onClick = { selectedSpice = level },
                                    label = { Text(level) }
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { onUseLocation(selectedDiet, selectedAvoid, selectedSpice) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("onboarding_location_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Use Approximate Location")
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onPickAreaManually(selectedDiet, selectedAvoid, selectedSpice) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("onboarding_skip_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Choose a City Manually")
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomFoodSpecDialog(
    currentKeyword: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(currentKeyword) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Food Specification") },
        text = {
            Column {
                Text(
                    "Enter any dish, cuisine, or dietary preference (e.g. ramen, kosher, nut-free, dosa, brunch). Roam Scout prioritizes matching menus & reviews.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Keyword or cuisine") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(text)
                onDismiss()
            }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SandboxBrowserDialog(
    url: String,
    title: String,
    stealthProfile: StealthProfile,
    isolateCookies: Boolean,
    onDismiss: () -> Unit,
    extractionJs: String? = null,
    onExtractPage: ((currentUrl: String, rawJson: String) -> Unit)? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var currentUrl by remember { mutableStateOf(url) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.tertiary)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Obscura Sandbox · $title",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (onExtractPage != null && !extractionJs.isNullOrBlank()) {
                        FilledTonalButton(
                            onClick = {
                                val wv = webViewRef ?: return@FilledTonalButton
                                wv.evaluateJavascript(extractionJs) { rawJson ->
                                    if (!rawJson.isNullOrBlank() && rawJson != "null") {
                                        onExtractPage(currentUrl, rawJson)
                                    }
                                }
                            },
                            enabled = !isLoading,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("sandbox_extract_save_button")
                        ) {
                            Text("Save Details", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    IconButton(onClick = {
                        runCatching {
                            val ext = android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse(currentUrl)
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(ext)
                        }
                    }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open in browser",
                            tint = MaterialTheme.colorScheme.onTertiary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close sandbox browser",
                            tint = MaterialTheme.colorScheme.onTertiary
                        )
                    }
                }
                AnimatedVisibility(visible = isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (loadError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Could not load page: $loadError",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
                DisposableEffect(Unit) {
                    onDispose {
                        webViewRef?.apply {
                            stopLoading()
                            clearHistory()
                            clearFormData()
                            clearCache(true)
                            destroy()
                        }
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewRef = this
                            // Isolate third-party cookies for this WebView only without clearing global app cookies
                            runCatching {
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, !isolateCookies)
                            }
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                userAgentString = stealthProfile.userAgent
                                cacheMode = WebSettings.LOAD_NO_CACHE
                                allowFileAccess = false
                                allowContentAccess = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: android.webkit.WebResourceRequest?
                                ): Boolean {
                                    val scheme = request?.url?.scheme?.lowercase(java.util.Locale.US).orEmpty()
                                    return scheme != "https" && scheme != "http"
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: android.webkit.SslErrorHandler?,
                                    error: android.net.http.SslError?
                                ) {
                                    handler?.cancel()
                                    isLoading = false
                                    loadError = "TLS certificate error (${error?.primaryError ?: -1})"
                                }

                                override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                                    isLoading = false
                                    if (!loadedUrl.isNullOrBlank()) currentUrl = loadedUrl
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: android.webkit.WebResourceRequest?,
                                    error: android.webkit.WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        isLoading = false
                                        loadError = error?.description?.toString() ?: "Connection error"
                                    }
                                }
                            }
                            val safeUrl = url.trim()
                            if (safeUrl.startsWith("https://", true) || safeUrl.startsWith("http://", true)) {
                                loadUrl(safeUrl)
                            } else {
                                isLoading = false
                                loadError = "Unsupported URL scheme"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
