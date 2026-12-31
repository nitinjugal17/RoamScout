package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Streetview
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ItineraryItemEntity
import com.example.data.local.MenuItemEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.ReviewSnippetEntity
import com.example.data.local.SummaryEntity
import com.example.data.local.TripEntity
import com.example.data.model.AppPreferences
import com.example.data.model.FoodSpecsCatalog
import com.example.data.model.NetworkStatus
import com.example.data.model.SummaryEngine
import com.example.data.remote.GoogleMapsIntentHelper
import com.example.ui.Formatters
import com.example.ui.components.GuardedDrawableImage
import com.example.ui.components.PlaceTypeBadge
import com.example.ui.components.SandboxBrowserDialog
import com.example.ui.components.ScheduleStopBottomSheet
import com.example.ui.components.StreetViewExplorerSheet
import com.example.ui.components.StreetViewTarget
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.PositiveEmeraldContainer
import com.example.ui.theme.WarningGold
import com.example.ui.theme.WarningGoldContainer
import java.util.Locale

private enum class MenuFilterMode(val label: String) {
    ALL("All"),
    MATCHES("Matches Prefs"),
    CAUTION("Caution")
}

private enum class ReviewSourceFilter(val label: String) {
    ALL("All"),
    GOOGLE("Google"),
    WEB("Web"),
    COMMUNITY("Community"),
    GUIDES("Guides")
}

private fun ReviewSnippetEntity.matchesFilter(filter: ReviewSourceFilter): Boolean = when (filter) {
    ReviewSourceFilter.ALL -> true
    ReviewSourceFilter.GOOGLE -> sourceType == "GOOGLE" || sourceName.contains("Google", ignoreCase = true)
    ReviewSourceFilter.WEB -> sourceType in setOf("TRIPADVISOR", "YELP", "WEB", "OFFICIAL")
    ReviewSourceFilter.COMMUNITY -> sourceType == "REDDIT" || sourceName.contains("Reddit", ignoreCase = true)
    ReviewSourceFilter.GUIDES -> sourceType in setOf("WIKIPEDIA", "WIKIVOYAGE")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceDetailScreen(
    place: PlaceEntity?,
    menus: List<MenuItemEntity>,
    reviews: List<ReviewSnippetEntity>,
    summary: SummaryEntity?,
    prefs: AppPreferences,
    networkStatus: NetworkStatus,
    trips: List<TripEntity> = emptyList(),
    activeTrip: TripEntity? = null,
    selectedDayIndex: Int = 1,
    scheduledSlots: List<ItineraryItemEntity> = emptyList(),
    onBack: () -> Unit,
    onToggleSave: (String, Boolean) -> Unit,
    onRunObscuraCheck: (String) -> Unit,
    onRegenerateSummary: (String) -> Unit,
    onOpenMenuPrefs: () -> Unit = {},
    onScheduleStop: (
        existingId: Long,
        tripId: Long?,
        dayIndex: Int,
        placeId: String?,
        title: String,
        category: String,
        subType: String,
        startMinuteOfDay: Int,
        endMinuteOfDay: Int,
        notes: String,
        reminderEnabled: Boolean,
        reminderMinutesBefore: Int
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var sandboxUrl by remember { mutableStateOf<String?>(null) }
    var showScheduleSheet by remember { mutableStateOf(false) }
    var showStreetView by remember { mutableStateOf(false) }
    var menuFilter by remember { mutableStateOf(MenuFilterMode.ALL) }
    var reviewFilter by remember { mutableStateOf(ReviewSourceFilter.ALL) }

    if (place == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Place not found in cache.")
        }
        return
    }

    sandboxUrl?.let { targetUrl ->
        SandboxBrowserDialog(
            url = targetUrl,
            title = place.name,
            stealthProfile = prefs.stealthProfile,
            isolateCookies = prefs.isolateCookiesPerRun,
            onDismiss = { sandboxUrl = null }
        )
    }

    if (showScheduleSheet) {
        ScheduleStopBottomSheet(
            trips = trips,
            initialTrip = activeTrip,
            initialDayIndex = selectedDayIndex,
            places = listOf(place),
            preselectedPlace = place,
            onSave = onScheduleStop,
            onDismiss = { showScheduleSheet = false }
        )
    }

    if (showStreetView) {
        StreetViewExplorerSheet(
            initialTarget = StreetViewTarget.fromPlace(place),
            upcomingTargets = emptyList(),
            isOffline = networkStatus.effectiveOffline,
            onDismiss = { showStreetView = false }
        )
    }

    val isFood = place.category == "FOOD"
    val bannerRes = if (isFood) R.drawable.img_food_banner else R.drawable.img_landmark_banner

    val evaluatedMenus = remember(menus, prefs.activeFoodSpecs, prefs.avoidTags, prefs.customFoodKeyword, prefs.spicePreference) {
        menus.map { item ->
            val hay = "${item.name} ${item.description} ${item.section} ${item.dietaryTags}".lowercase(Locale.US)
            val avoidedHits = prefs.avoidTags.filter { avoidTag ->
                FoodSpecsCatalog.avoidKeywordsFor(avoidTag).any { kw -> hay.contains(kw) }
            }
            val matchesDiet = prefs.activeFoodSpecs.any { spec ->
                hay.contains(spec.lowercase(Locale.US))
            }
            val matchesKeyword = prefs.customFoodKeyword.isNotBlank() &&
                hay.contains(prefs.customFoodKeyword.lowercase(Locale.US))
            val matchesSpice = when (prefs.spicePreference) {
                "Spicy" -> hay.contains("spicy") || hay.contains("chili") || hay.contains("masala")
                "Mild" -> !hay.contains("spicy") && !hay.contains("chili") && !hay.contains("jalapeno")
                else -> false
            }
            EvaluatedMenuItem(
                item = item,
                isPreferred = (matchesDiet || matchesKeyword || matchesSpice) && avoidedHits.isEmpty(),
                avoidedHits = avoidedHits
            )
        }
    }

    val filteredMenus = remember(evaluatedMenus, menuFilter) {
        when (menuFilter) {
            MenuFilterMode.ALL -> evaluatedMenus
            MenuFilterMode.MATCHES -> evaluatedMenus.filter { it.isPreferred }
            MenuFilterMode.CAUTION -> evaluatedMenus.filter { it.avoidedHits.isNotEmpty() }
        }
    }

    val filteredReviews = remember(reviews, reviewFilter) {
        reviews.filter { it.matchesFilter(reviewFilter) }
    }

    val overviewBlock: @Composable (Boolean) -> Unit = { cappedHero ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DetailHeroBanner(
                place = place,
                bannerRes = bannerRes,
                prefs = prefs,
                cappedForWide = cappedHero,
                onBack = onBack,
                onToggleSave = { onToggleSave(place.id, place.isSaved) }
            )

            // Action Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { showScheduleSheet = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("detail_schedule_button")
                    ) {
                        Icon(Icons.Rounded.EventNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (scheduledSlots.isEmpty()) "Add to Itinerary" else "Schedule Again")
                    }

                    val inspectTarget = place.menuUrl.ifBlank { place.website }
                    if (inspectTarget.isNotBlank()) {
                        OutlinedButton(
                            onClick = { sandboxUrl = inspectTarget },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("detail_open_sandbox_button")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = "Open in sandbox browser", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (place.menuUrl.isNotBlank()) "Menu Page" else "Inspect")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onRunObscuraCheck(place.id) },
                        enabled = !networkStatus.effectiveOffline,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("detail_run_obscura_button")
                    ) {
                        Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isFood) "Refresh Menu & Reviews" else "Refresh Reviews", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = {
                            GoogleMapsIntentHelper.openPlaceOrArea(
                                context = context,
                                name = place.name,
                                address = place.address,
                                lat = place.lat,
                                lon = place.lon
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("detail_open_gmaps_button")
                    ) {
                        Icon(Icons.Rounded.Map, contentDescription = "Open in installed Google Maps app", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Maps")
                    }

                    FilledTonalIconButton(
                        onClick = { showStreetView = true },
                        modifier = Modifier.testTag("detail_street_view_button")
                    ) {
                        Icon(Icons.Rounded.Streetview, contentDescription = "Live Street View")
                    }

                    FilledTonalIconButton(
                        onClick = {
                            GoogleMapsIntentHelper.openDirections(
                                context = context,
                                name = place.name,
                                lat = place.lat,
                                lon = place.lon
                            )
                        },
                        modifier = Modifier.testTag("detail_directions_button")
                    ) {
                        Icon(Icons.Rounded.Directions, contentDescription = "Directions in Google Maps")
                    }
                }

                if (scheduledSlots.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            scheduledSlots.forEach { slot ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Day ${slot.dayIndex} · ${Formatters.formatMinuteOfDay(slot.startMinuteOfDay)} – ${Formatters.formatMinuteOfDay(slot.endMinuteOfDay)}${if (slot.reminderEnabled) " (${Formatters.reminderLabel(slot.reminderMinutesBefore)})" else ""}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Metadata Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (place.address.isNotBlank()) MetaRow(Icons.Rounded.Language, place.address)
                    if (place.openingHours.isNotBlank()) MetaRow(Icons.Rounded.Schedule, place.openingHours)
                    if (place.phone.isNotBlank()) MetaRow(Icons.Rounded.Phone, place.phone)
                    MetaRow(
                        Icons.Rounded.Star,
                        buildString {
                            if (place.priceLevel.isNotBlank()) append("Price ${place.priceLevel} · ")
                            append(String.format(Locale.US, "%.5f, %.5f · Cached %s", place.lat, place.lon, Formatters.relativeTime(place.lastSyncedAt)))
                        }
                    )
                    if (place.dietaryTags.isNotBlank()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            place.dietaryTags.split(",").filter { it.isNotBlank() }.forEach { tag ->
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = tag.trim(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Automatic Summary Digest Card
            val isLlm = summary?.engineUsed == SummaryEngine.MEDIAPIPE_LLM.name
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("place_summary_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Collated Digest", style = MaterialTheme.typography.titleMedium)
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isLlm) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = if (isLlm) "MediaPipe LLM" else "On-Device",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = summary?.overview ?: place.shortDescription,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    summary?.pros?.lines()?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }?.let { pros ->
                        Spacer(Modifier.height(10.dp))
                        pros.forEach { p ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = PositiveEmerald, modifier = Modifier.size(16.dp))
                                Text(p, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    summary?.cons?.lines()?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }?.let { cons ->
                        Spacer(Modifier.height(6.dp))
                        cons.forEach { c ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                                Icon(Icons.Rounded.ThumbDown, contentDescription = null, tint = WarningGold, modifier = Modifier.size(16.dp))
                                Text(c, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (!summary?.foodSpecMatch.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = summary?.foodSpecMatch.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onRegenerateSummary(place.id) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("regenerate_place_summary_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Re-summarize Locally")
                    }
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val twoPane = maxWidth >= 840.dp

        if (twoPane) {
            Row(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    item { overviewBlock(true) }
                }
                LazyColumn(
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 36.dp)
                ) {
                    menuAndReviewItems(
                        isFood = isFood,
                        place = place,
                        allMenus = evaluatedMenus,
                        filteredMenus = filteredMenus,
                        menuFilter = menuFilter,
                        onSelectMenuFilter = { menuFilter = it },
                        allReviews = reviews,
                        filteredReviews = filteredReviews,
                        reviewFilter = reviewFilter,
                        onSelectReviewFilter = { reviewFilter = it },
                        onOpenMenuPrefs = onOpenMenuPrefs,
                        onOpenSandboxUrl = { sandboxUrl = it }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 36.dp)
            ) {
                item { overviewBlock(false) }
                item { Spacer(Modifier.height(14.dp)) }
                menuAndReviewItems(
                    isFood = isFood,
                    place = place,
                    allMenus = evaluatedMenus,
                    filteredMenus = filteredMenus,
                    menuFilter = menuFilter,
                    onSelectMenuFilter = { menuFilter = it },
                    allReviews = reviews,
                    filteredReviews = filteredReviews,
                    reviewFilter = reviewFilter,
                    onSelectReviewFilter = { reviewFilter = it },
                    onOpenMenuPrefs = onOpenMenuPrefs,
                    onOpenSandboxUrl = { sandboxUrl = it }
                )
            }
        }
    }
}

private data class EvaluatedMenuItem(
    val item: MenuItemEntity,
    val isPreferred: Boolean,
    val avoidedHits: List<String>
)

@Composable
private fun DetailHeroBanner(
    place: PlaceEntity,
    bannerRes: Int,
    prefs: AppPreferences,
    cappedForWide: Boolean,
    onBack: () -> Unit,
    onToggleSave: () -> Unit
) {
    var remoteFailed by remember(place.imageUrl) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 190.dp, max = if (cappedForWide) 250.dp else 260.dp)
            .aspectRatio(if (cappedForWide) 16f / 8f else 16f / 9f)
    ) {
        GuardedDrawableImage(
            drawableRes = bannerRes,
            contentDescription = place.name,
            modifier = Modifier.fillMaxSize()
        )
        if (place.imageUrl.isNotBlank() && !remoteFailed) {
            AsyncImage(
                model = place.imageUrl,
                contentDescription = place.name,
                contentScale = ContentScale.Crop,
                onError = { remoteFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x66000000), Color.Transparent, Color(0xD80A1D20))
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.48f)) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("detail_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
            }
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.48f)) {
                IconButton(
                    onClick = onToggleSave,
                    modifier = Modifier.testTag("detail_save_button")
                ) {
                    Icon(
                        imageVector = if (place.isSaved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "Save place",
                        tint = if (place.isSaved) Color(0xFFF6B26B) else Color.White
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(16.dp)
        ) {
            PlaceTypeBadge(
                category = place.category,
                subType = buildString {
                    append(place.subType)
                    if (place.cuisine.isNotBlank()) append(" · ${place.cuisine}")
                    if (place.priceLevel.isNotBlank()) append(" · ${place.priceLevel}")
                }
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = place.name,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(Formatters.distance(place.distanceKm, prefs.distanceUnit))
                    append(" · ")
                    append(String.format(Locale.US, "%.1f★", place.ratingSignal))
                    if (place.googleRatingCount > 0) {
                        append(String.format(Locale.US, " (%,d Google reviews)", place.googleRatingCount))
                    } else if (place.reviewCount > 0) {
                        append(" (${place.reviewCount} sources)")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.92f)
            )
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.menuAndReviewItems(
    isFood: Boolean,
    place: PlaceEntity,
    allMenus: List<EvaluatedMenuItem>,
    filteredMenus: List<EvaluatedMenuItem>,
    menuFilter: MenuFilterMode,
    onSelectMenuFilter: (MenuFilterMode) -> Unit,
    allReviews: List<ReviewSnippetEntity>,
    filteredReviews: List<ReviewSnippetEntity>,
    reviewFilter: ReviewSourceFilter,
    onSelectReviewFilter: (ReviewSourceFilter) -> Unit,
    onOpenMenuPrefs: () -> Unit,
    onOpenSandboxUrl: (String) -> Unit
) {
    // Menu Section
    if (isFood || allMenus.isNotEmpty()) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.RestaurantMenu, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Text("Menu & Dishes (${allMenus.size})", style = MaterialTheme.typography.titleMedium)
                }
                OutlinedButton(
                    onClick = onOpenMenuPrefs,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("detail_menu_prefs_button")
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Menu Prefs")
                }
            }
        }

        if (allMenus.isNotEmpty()) {
            item {
                val matchCount = allMenus.count { it.isPreferred }
                val cautionCount = allMenus.count { it.avoidedHits.isNotEmpty() }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(MenuFilterMode.entries) { mode ->
                        val count = when (mode) {
                            MenuFilterMode.ALL -> allMenus.size
                            MenuFilterMode.MATCHES -> matchCount
                            MenuFilterMode.CAUTION -> cautionCount
                        }
                        FilterChip(
                            selected = menuFilter == mode,
                            onClick = { onSelectMenuFilter(mode) },
                            label = { Text("${mode.label} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = when (mode) {
                                    MenuFilterMode.MATCHES -> PositiveEmeraldContainer
                                    MenuFilterMode.CAUTION -> MaterialTheme.colorScheme.errorContainer
                                    MenuFilterMode.ALL -> MaterialTheme.colorScheme.secondaryContainer
                                }
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("menu_filter_${mode.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (filteredMenus.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = if (allMenus.isEmpty()) {
                            "No menu items extracted yet. Tap 'Refresh Menu & Reviews' online to scan the venue website, /menu sub-page, Schema.org menu, and dish mentions inside Google & web reviews."
                        } else {
                            "No dishes match the selected '${menuFilter.label}' filter."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(filteredMenus, key = { it.item.id }) { evaluated ->
                val item = evaluated.item
                val hasCaution = evaluated.avoidedHits.isNotEmpty()
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (hasCaution) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                        else MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(
                        width = if (evaluated.isPreferred || hasCaution) 1.25.dp else 1.dp,
                        color = when {
                            hasCaution -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                            evaluated.isPreferred -> PositiveEmerald.copy(alpha = 0.55f)
                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = buildString {
                                        append(item.section)
                                        if (item.sourceLabel.isNotBlank()) append(" · ${item.sourceLabel}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (item.priceText.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = item.priceText,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (item.description.isNotBlank()) {
                            Text(
                                text = item.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (evaluated.isPreferred) {
                                Surface(color = PositiveEmeraldContainer, shape = RoundedCornerShape(6.dp)) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = PositiveEmerald, modifier = Modifier.size(12.dp))
                                        Text("Matches prefs", style = MaterialTheme.typography.labelSmall, color = PositiveEmerald)
                                    }
                                }
                            }
                            if (hasCaution) {
                                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(6.dp)) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(12.dp))
                                        Text(
                                            text = "Flag: ${evaluated.avoidedHits.joinToString(", ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                            item.dietaryTags.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(3).forEach { tag ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }

    // Collated Reviews Consensus Header
    item {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.RateReview, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Collated Reviews & Sources (${allReviews.size})", style = MaterialTheme.typography.titleMedium)
        }
    }

    if (allReviews.isNotEmpty()) {
        item {
            val googleCount = allReviews.count { it.matchesFilter(ReviewSourceFilter.GOOGLE) }
            val webCount = allReviews.count { it.matchesFilter(ReviewSourceFilter.WEB) }
            val communityCount = allReviews.count { it.matchesFilter(ReviewSourceFilter.COMMUNITY) }
            val guideCount = allReviews.count { it.matchesFilter(ReviewSourceFilter.GUIDES) }
            val positivePct = (allReviews.count { it.sentiment >= 0.1f } * 100) / allReviews.size.coerceAtLeast(1)

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = String.format(Locale.US, "%.1f ★", place.ratingSignal),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (place.googleRatingCount > 0) {
                                String.format(Locale.US, "%,d Google ratings", place.googleRatingCount)
                            } else "$positivePct% positive tone",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (googleCount > 0) SourcePill("Google $googleCount", PositiveEmeraldContainer, PositiveEmerald)
                        if (webCount > 0) SourcePill("Web $webCount", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                        if (communityCount > 0) SourcePill("Reddit $communityCount", WarningGoldContainer, WarningGold)
                        if (guideCount > 0) SourcePill("Guides $guideCount", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }

        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ReviewSourceFilter.entries) { filter ->
                    val count = allReviews.count { it.matchesFilter(filter) }
                    if (filter == ReviewSourceFilter.ALL || count > 0) {
                        FilterChip(
                            selected = reviewFilter == filter,
                            onClick = { onSelectReviewFilter(filter) },
                            label = { Text("${filter.label} ($count)") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("review_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }

    if (filteredReviews.isEmpty()) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = if (allReviews.isEmpty()) {
                        "No reviews collated yet. Tap 'Refresh Menu & Reviews' online to pull Google Reviews (when configured), TripAdvisor/Yelp/web reviews, Reddit, Wikipedia, and Wikivoyage."
                    } else {
                        "No reviews in the '${reviewFilter.label}' filter."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    } else {
        items(filteredReviews, key = { it.id }) { rev ->
            val isPositive = rev.sentiment >= 0.1f
            val (badgeBg, badgeFg) = when (rev.sourceType) {
                "GOOGLE" -> PositiveEmeraldContainer to PositiveEmerald
                "TRIPADVISOR", "YELP", "WEB" -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                "REDDIT" -> WarningGoldContainer to WarningGold
                else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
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
                            SourcePill(rev.sourceName, badgeBg, badgeFg)
                            if (rev.authorName.isNotBlank()) {
                                Text(
                                    text = rev.authorName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            color = if (isPositive) PositiveEmeraldContainer else WarningGoldContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPositive) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbDown,
                                    contentDescription = null,
                                    tint = if (isPositive) PositiveEmerald else WarningGold,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = rev.rating?.let { String.format(Locale.US, "%.1f/5", it) }
                                        ?: if (isPositive) "Positive" else "Mixed",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isPositive) PositiveEmerald else WarningGold
                                )
                            }
                        }
                    }
                    if (rev.relativeTime.isNotBlank()) {
                        Text(
                            text = rev.relativeTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = rev.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (rev.sourceUrl.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = { onOpenSandboxUrl(rev.sourceUrl) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open source in sandbox")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourcePill(text: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun MetaRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
