package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.data.local.ScoutLogEntity
import com.example.data.local.SummaryEntity
import com.example.data.local.TripEntity
import com.example.data.model.AppPreferences
import com.example.data.model.FoodSpecsCatalog
import com.example.data.model.LogStatus
import com.example.data.model.NetworkStatus
import com.example.data.model.SummaryEngine
import com.example.data.remote.GoogleMapsIntentHelper
import com.example.data.remote.GooglePlacesClient
import com.example.data.remote.TravelPlatformCatalog
import com.example.data.remote.TravelPlatformLink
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
import com.example.ui.theme.positiveContainerColor
import com.example.ui.theme.positiveContentColor
import com.example.ui.theme.warningContainerColor
import com.example.ui.theme.warningContentColor
import java.util.Locale

private enum class MenuFilterMode(val label: String) {
    ALL("All"),
    MATCHES("Matches Prefs"),
    CAUTION("Caution")
}

private enum class ReviewSourceFilter(val label: String) {
    ALL("All"),
    GOOGLE("Google"),
    OTA("Booking/OTA"),
    WEB("Web"),
    COMMUNITY("Community"),
    GUIDES("Guides")
}

private fun ReviewSnippetEntity.matchesFilter(filter: ReviewSourceFilter): Boolean = when (filter) {
    ReviewSourceFilter.ALL -> true
    ReviewSourceFilter.GOOGLE -> sourceType == "GOOGLE" || sourceName.contains("Google", ignoreCase = true)
    ReviewSourceFilter.OTA -> sourceType in setOf("OTA", "TRIPADVISOR")
    ReviewSourceFilter.WEB -> sourceType in setOf("TRIPADVISOR", "YELP", "WEB", "OFFICIAL", "OTA")
    ReviewSourceFilter.COMMUNITY -> sourceType == "REDDIT" || sourceName.contains("Reddit", ignoreCase = true)
    ReviewSourceFilter.GUIDES -> sourceType in setOf("WIKIPEDIA", "WIKIDATA", "WIKIVOYAGE")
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
    placeLogs: List<ScoutLogEntity> = emptyList(),
    onBack: () -> Unit,
    onToggleSave: (String, Boolean) -> Unit,
    onRunObscuraCheck: (String) -> Unit,
    onSetWebsiteAndScout: (String, String) -> Unit = { _, _ -> },
    onRegenerateSummary: (String) -> Unit,
    onOpenMenuPrefs: () -> Unit = {},
    extractionJs: String? = null,
    onExtractSandboxPage: ((placeId: String, url: String, rawJson: String) -> Unit)? = null,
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
    var sandboxUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var showScheduleSheet by rememberSaveable { mutableStateOf(false) }
    var showStreetView by rememberSaveable { mutableStateOf(false) }
    var showWebsiteDialog by rememberSaveable { mutableStateOf(false) }
    var websiteDraft by remember(place?.id, place?.website) { mutableStateOf(place?.website.orEmpty()) }
    var websiteError by remember { mutableStateOf<String?>(null) }
    var menuFilter by rememberSaveable { mutableStateOf(MenuFilterMode.ALL) }
    var reviewFilter by rememberSaveable { mutableStateOf(ReviewSourceFilter.ALL) }

    if (place == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Place not found in cache",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "It may have been cleared from live discoveries. Return to Explore to scan again.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Go Back")
                }
            }
        }
        return
    }

    sandboxUrl?.let { targetUrl ->
        SandboxBrowserDialog(
            url = targetUrl,
            title = place.name,
            stealthProfile = prefs.stealthProfile,
            isolateCookies = prefs.isolateCookiesPerRun,
            onDismiss = { sandboxUrl = null },
            extractionJs = extractionJs,
            onExtractPage = if (onExtractSandboxPage != null) {
                { currentUrl, rawJson -> onExtractSandboxPage(place.id, currentUrl, rawJson) }
            } else null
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

    if (showWebsiteDialog) {
        AlertDialog(
            onDismissRequest = {
                websiteError = null
                showWebsiteDialog = false
            },
            title = { Text(if (place.website.isBlank()) "Add Official Website" else "Edit Official Website") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter the venue's website or menu URL so Obscura can extract dishes, prices, hours, photos, and Schema.org details.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = websiteDraft,
                        onValueChange = {
                            websiteDraft = it
                            websiteError = null
                        },
                        label = { Text("Website URL") },
                        placeholder = { Text("https://example.com/menu") },
                        singleLine = true,
                        isError = websiteError != null,
                        supportingText = websiteError?.let { msg -> { Text(msg) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_website_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = websiteDraft.trim()
                        val normalized = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                            trimmed
                        } else "https://$trimmed"
                        val uri = runCatching { java.net.URI(normalized) }.getOrNull()
                        val host = uri?.host.orEmpty()
                        if (trimmed.isBlank() || host.isBlank() || !host.contains(".")) {
                            websiteError = "Enter a valid website domain (e.g., example.com)"
                        } else {
                            showWebsiteDialog = false
                            websiteError = null
                            onSetWebsiteAndScout(place.id, normalized)
                        }
                    },
                    modifier = Modifier.testTag("detail_website_save_button")
                ) {
                    Text("Save & Scout")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        websiteError = null
                        showWebsiteDialog = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    val isFood = place.category == "FOOD"
    val bannerRes = if (isFood) R.drawable.img_food_banner else R.drawable.img_landmark_banner

    val travelLinks = remember(place.id, place.name, place.category, place.subType, prefs.centerLabel) {
        TravelPlatformCatalog.linksForPlace(
            placeName = place.name,
            cityLabel = prefs.centerLabel,
            category = place.category,
            subType = place.subType,
            lat = place.lat,
            lon = place.lon
        )
    }

    val latestDiagnostic = remember(placeLogs) {
        placeLogs.firstOrNull {
            it.status == LogStatus.WARNING.name ||
                it.message.contains("No official website", ignoreCase = true) ||
                it.message.contains("bot-verification", ignoreCase = true) ||
                it.message.contains("HTTP 202", ignoreCase = true) ||
                it.message.contains("HTTP 403", ignoreCase = true)
        } ?: placeLogs.firstOrNull()
    }

    val evaluatedMenus = remember(menus, prefs.activeFoodSpecs, prefs.avoidTags, prefs.customFoodKeyword, prefs.spicePreference) {
        menus.map { item ->
            val rawText = "${item.name} ${item.description} ${item.section} ${item.dietaryTags}"
            val hay = rawText.lowercase(Locale.ROOT)
            val avoidedHits = prefs.avoidTags.filter { avoidTag ->
                FoodSpecsCatalog.matchesAvoidTag(rawText, avoidTag)
            }
            val matchesDiet = prefs.activeFoodSpecs.any { spec ->
                hay.contains(spec.lowercase(Locale.ROOT))
            }
            val matchesKeyword = prefs.customFoodKeyword.isNotBlank() &&
                hay.contains(prefs.customFoodKeyword.lowercase(Locale.ROOT))
            val matchesSpice = when (prefs.spicePreference) {
                "Spicy" -> Regex("""\b(spicy|chili|chilli|masala|jalapeno|sichuan|hot)\b""").containsMatchIn(hay)
                "Mild" -> Regex("""\b(mild|gentle|non-spicy|no spice)\b""").containsMatchIn(hay)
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

    val overviewBlock: @Composable (Boolean, Boolean) -> Unit = { cappedHero, shortHeight ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DetailHeroBanner(
                place = place,
                bannerRes = bannerRes,
                prefs = prefs,
                cappedForWide = cappedHero,
                shortHeight = shortHeight,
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
                        Icon(Icons.AutoMirrored.Rounded.EventNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (scheduledSlots.isEmpty()) "Add to Itinerary" else "Schedule Again")
                    }

                    val inspectTarget = place.menuUrl.ifBlank { place.website }
                    if (inspectTarget.isNotBlank()) {
                        OutlinedButton(
                            onClick = { sandboxUrl = inspectTarget },
                            enabled = !networkStatus.effectiveOffline,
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
                    if (place.address.isNotBlank()) MetaRow(Icons.Rounded.LocationOn, place.address)
                    if (place.openingHours.isNotBlank()) MetaRow(Icons.Rounded.Schedule, place.openingHours)
                    if (place.phone.isNotBlank()) MetaRow(Icons.Rounded.Phone, place.phone)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Rounded.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (place.website.isNotBlank()) {
                                    place.website.removePrefix("https://").removePrefix("http://").removeSuffix("/")
                                } else {
                                    "No official website listed on map data"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (place.website.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = {
                                websiteDraft = place.website
                                websiteError = null
                                showWebsiteDialog = true
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("detail_edit_website_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (place.website.isBlank()) "Add URL" else "Edit", style = MaterialTheme.typography.labelMedium)
                        }
                    }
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

            // Compare Live Prices, Deals & Reviews across MakeMyTrip, Agoda, Booking, TripAdvisor, etc.
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("travel_platforms_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Column {
                            Text(
                                text = when (place.category) {
                                    "STAY" -> "Compare on Booking Sites"
                                    "FOOD" -> "Menus & Reviews on Dining Sites"
                                    else -> "Tickets, Deals & Travel Sites"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (networkStatus.effectiveOffline) {
                                    "Offline — reconnect to open live booking/review sites in the Sandbox Browser."
                                } else {
                                    "Opens in Sandbox Browser — tap Save Details to cache prices & reviews offline."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        travelLinks.forEach { link ->
                            OutlinedButton(
                                onClick = { sandboxUrl = link.url },
                                enabled = !networkStatus.effectiveOffline,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("platform_link_${link.id}")
                            ) {
                                Text(link.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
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
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = positiveContentColor(), modifier = Modifier.size(16.dp))
                                Text(p, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    summary?.cons?.lines()?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }?.let { cons ->
                        Spacer(Modifier.height(6.dp))
                        cons.forEach { c ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                                Icon(Icons.Rounded.ThumbDown, contentDescription = null, tint = warningContentColor(), modifier = Modifier.size(16.dp))
                                Text(c, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (!summary?.foodSpecMatch.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = summary.foodSpecMatch,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    latestDiagnostic?.let { diag ->
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = if (diag.status == LogStatus.WARNING.name) warningContainerColor().copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_obscura_diagnostic")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (diag.status == LogStatus.WARNING.name) Icons.Rounded.WarningAmber else Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = if (diag.status == LogStatus.WARNING.name) warningContentColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Last Obscura check: ${diag.message}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (diag.status == LogStatus.WARNING.name) warningContentColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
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
        val shortHeight = maxHeight < 480.dp

        if (twoPane) {
            Row(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    item { overviewBlock(true, shortHeight) }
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
                        travelLinks = travelLinks,
                        latestDiagnostic = latestDiagnostic,
                        isOffline = networkStatus.effectiveOffline,
                        onOpenMenuPrefs = onOpenMenuPrefs,
                        onOpenSandboxUrl = { sandboxUrl = it },
                        onOpenWebsiteDialog = {
                            websiteDraft = place.website
                            websiteError = null
                            showWebsiteDialog = true
                        }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 36.dp)
            ) {
                item { overviewBlock(false, shortHeight) }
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
                    travelLinks = travelLinks,
                    latestDiagnostic = latestDiagnostic,
                    isOffline = networkStatus.effectiveOffline,
                    onOpenMenuPrefs = onOpenMenuPrefs,
                    onOpenSandboxUrl = { sandboxUrl = it },
                    onOpenWebsiteDialog = {
                        websiteDraft = place.website
                        websiteError = null
                        showWebsiteDialog = true
                    }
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
    shortHeight: Boolean,
    onBack: () -> Unit,
    onToggleSave: () -> Unit
) {
    var remoteFailed by remember(place.imageUrl) { mutableStateOf(false) }
    val heroHeight = when {
        shortHeight -> 175.dp
        cappedForWide -> 250.dp
        else -> 240.dp
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds()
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
                    if (place.ratingSignal > 0f) {
                        append(" · ")
                        if (place.googleRatingCount > 0) {
                            append(String.format(Locale.US, "%.1f★ (%,d Google %s)", place.ratingSignal, place.googleRatingCount, if (place.googleRatingCount == 1) "review" else "reviews"))
                        } else if (place.reviewCount > 0) {
                            append(String.format(Locale.US, "%.1f★ (%d %s)", place.ratingSignal, place.reviewCount, if (place.reviewCount == 1) "source" else "sources"))
                        } else {
                            append(String.format(Locale.US, "Info %.1f", place.ratingSignal))
                        }
                    } else if (place.reviewCount > 0) {
                        append(" · ${place.reviewCount} ${if (place.reviewCount == 1) "source" else "sources"}")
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
    travelLinks: List<TravelPlatformLink>,
    latestDiagnostic: ScoutLogEntity?,
    isOffline: Boolean,
    onOpenMenuPrefs: () -> Unit,
    onOpenSandboxUrl: (String) -> Unit,
    onOpenWebsiteDialog: () -> Unit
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
                                    MenuFilterMode.MATCHES -> positiveContainerColor()
                                    MenuFilterMode.CAUTION -> MaterialTheme.colorScheme.errorContainer
                                    MenuFilterMode.ALL -> MaterialTheme.colorScheme.secondaryContainer
                                },
                                selectedLabelColor = when (mode) {
                                    MenuFilterMode.MATCHES -> positiveContentColor()
                                    MenuFilterMode.CAUTION -> MaterialTheme.colorScheme.onErrorContainer
                                    MenuFilterMode.ALL -> MaterialTheme.colorScheme.onSecondaryContainer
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
                    if (allMenus.isEmpty()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = when {
                                    place.website.isBlank() && place.menuUrl.isBlank() ->
                                        "No menu listed in OpenStreetMap for this venue. Add its official website URL or open a dining site below and tap 'Save Details' in the Sandbox Browser."
                                    latestDiagnostic?.message?.contains("bot-verification", ignoreCase = true) == true ->
                                        "The venue website blocked automated extraction with a bot check. Open it or a dining site below in the Sandbox Browser and tap 'Save Details'."
                                    else ->
                                        "No structured dishes were found on the site yet. Tap 'Refresh Menu & Reviews' or browse a dining platform below and tap 'Save Details'."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenWebsiteDialog,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (place.website.isBlank()) "Add Website URL" else "Edit Website URL", style = MaterialTheme.typography.labelMedium)
                                }
                                travelLinks.filter { it.id in setOf("zomato", "swiggy", "google_reviews", "eazydiner") }
                                    .take(3)
                                    .forEach { link ->
                                        OutlinedButton(
                                            onClick = { onOpenSandboxUrl(link.url) },
                                            enabled = !isOffline,
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text(link.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                        }
                                    }
                            }
                        }
                    } else {
                        Text(
                            text = "No dishes match the selected '${menuFilter.label}' filter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        } else {
            items(filteredMenus, key = { "menu_${it.item.id}" }) { evaluated ->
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
                            evaluated.isPreferred -> positiveContentColor().copy(alpha = 0.55f)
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
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .widthIn(max = 120.dp)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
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
                                Surface(color = positiveContainerColor(), shape = RoundedCornerShape(6.dp)) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = positiveContentColor(), modifier = Modifier.size(12.dp))
                                        Text("Matches prefs", style = MaterialTheme.typography.labelSmall, color = positiveContentColor())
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
            val otaCount = allReviews.count { it.matchesFilter(ReviewSourceFilter.OTA) }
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
                        val hasRealRating = place.ratingSignal > 0f && (place.googleRatingCount > 0 || place.reviewCount > 0)
                        Text(
                            text = if (hasRealRating) String.format(Locale.US, "%.1f ★", place.ratingSignal) else "$positivePct% +",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (place.googleRatingCount > 0) {
                                String.format(Locale.US, "%,d Google %s", place.googleRatingCount, if (place.googleRatingCount == 1) "rating" else "ratings")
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
                        if (googleCount > 0) SourcePill("Google $googleCount", positiveContainerColor(), positiveContentColor())
                        if (otaCount > 0) SourcePill("OTA $otaCount", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                        if (webCount > 0) SourcePill("Web $webCount", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                        if (communityCount > 0) SourcePill("Reddit $communityCount", warningContainerColor(), warningContentColor())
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
                if (allReviews.isEmpty()) {
                    val reasons = buildList {
                        if (place.website.isBlank() && place.menuUrl.isBlank()) add("no official website on OpenStreetMap")
                        if (!GooglePlacesClient.isConfigured()) add("Google Places API key is not configured")
                        if (latestDiagnostic?.message?.contains("bot", ignoreCase = true) == true ||
                            latestDiagnostic?.message?.contains("202") == true ||
                            latestDiagnostic?.message?.contains("403") == true
                        ) {
                            add("public search/review sites blocked headless scraping")
                        }
                    }
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = buildString {
                                append("No public reviews extracted automatically yet")
                                if (reasons.isNotEmpty()) append(" (${reasons.joinToString(" · ")})")
                                append(". Open a site below in the Sandbox Browser and tap 'Save Details' to store reviews offline.")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            travelLinks.take(3).forEach { link ->
                                OutlinedButton(
                                    onClick = { onOpenSandboxUrl(link.url) },
                                    enabled = !isOffline,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(link.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                            }
                            if (place.website.isBlank()) {
                                OutlinedButton(
                                    onClick = onOpenWebsiteDialog,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Add Website", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "No reviews in the '${reviewFilter.label}' filter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    } else {
        items(filteredReviews, key = { "review_${it.id}" }) { rev ->
            val isPositive = rev.sentiment >= 0.1f
            val (badgeBg, badgeFg) = when (rev.sourceType) {
                "GOOGLE" -> positiveContainerColor() to positiveContentColor()
                "OTA" -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                "TRIPADVISOR", "YELP", "WEB" -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                "REDDIT" -> warningContainerColor() to warningContentColor()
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
                            color = if (isPositive) positiveContainerColor() else warningContainerColor(),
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
                                    tint = if (isPositive) positiveContentColor() else warningContentColor(),
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = rev.rating?.let { String.format(Locale.US, "%.1f/5", it) }
                                        ?: if (isPositive) "Positive" else "Mixed",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isPositive) positiveContentColor() else warningContentColor()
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
                            enabled = !isOffline,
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
