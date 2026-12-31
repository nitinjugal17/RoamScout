package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.ItineraryItemEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.TripEntity
import com.example.data.local.WeatherForecastEntity
import com.example.data.model.AppPreferences
import com.example.data.model.NetworkStatus
import com.example.ui.Formatters
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.runtime.LaunchedEffect
import com.example.ui.components.AddEditExpenseSheet
import com.example.ui.components.CreateOrEditTripDialog
import com.example.ui.components.DayExpenseLoggerCard
import com.example.ui.components.DayOverviewBar
import com.example.ui.components.DayPeriodHeader
import com.example.ui.components.DayStopFilter
import com.example.ui.components.ExpenseBreakdownChartCard
import com.example.ui.components.SavedSpotsOrganizerTray
import com.example.ui.components.ScheduleStopBottomSheet
import com.example.ui.components.WeatherForecastWidget
import com.example.ui.components.computeOverlapFixes
import com.example.ui.components.dayPeriodForMinute
import com.example.ui.components.selectStarterSpotsForDay
import com.example.ui.components.suggestTimeSlotForPlace
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.PositiveEmeraldContainer
import com.example.ui.theme.WarningGold
import com.example.ui.theme.WarningGoldContainer
import com.example.ui.theme.positiveContainerColor
import com.example.ui.theme.positiveContentColor
import com.example.ui.theme.warningContainerColor
import com.example.ui.theme.warningContentColor
import kotlinx.coroutines.launch

@Composable
fun ItineraryScreen(
    prefs: AppPreferences,
    trips: List<TripEntity>,
    activeTrip: TripEntity?,
    selectedDayIndex: Int,
    tripItems: List<ItineraryItemEntity>,
    allPlaces: List<PlaceEntity>,
    onSelectTrip: (Long) -> Unit,
    onSelectDay: (Int) -> Unit,
    onCreateTrip: (String, String, Long, Int, String) -> Unit,
    onUpdateTrip: (Long, String, String, Long, Int, String) -> Unit,
    onAddDay: () -> Unit,
    onDeleteTrip: (Long) -> Unit,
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
    ) -> Unit,
    onToggleCompleted: (Long, Boolean) -> Unit,
    onMoveToDay: (Long, Int) -> Unit,
    onShiftTime: (Long, Int) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onOpenPlace: (String) -> Unit,
    onExportJson: suspend () -> String,
    packingPackedCount: Int = 0,
    packingTotalCount: Int = 0,
    onOpenPackingList: () -> Unit = {},
    expenseTotalLabel: String = "",
    expenseCount: Int = 0,
    tripExpenses: List<ExpenseEntity> = emptyList(),
    currencyRates: List<CurrencyRateEntity> = emptyList(),
    tripMembers: List<com.example.data.local.TripMemberEntity> = emptyList(),
    onSaveExpense: (
        title: String,
        category: String,
        amount: Double,
        currencyCode: String,
        dayIndex: Int,
        notes: String,
        existingId: Long,
        paidByMemberId: Long?,
        splitMode: String,
        splitMemberIds: String,
        splitSharesJson: String,
        tags: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteExpense: (Long) -> Unit = {},
    onSetDailyLimit: (Double) -> Unit = {},
    onOpenExpenses: () -> Unit = {},
    notesCount: Int = 0,
    pinnedNotesCount: Int = 0,
    onOpenNotes: () -> Unit = {},
    weatherDays: List<WeatherForecastEntity> = emptyList(),
    isRefreshingWeather: Boolean = false,
    isOffline: Boolean = false,
    onRefreshWeather: () -> Unit = {},
    tourStoriesCount: Int = 0,
    onOpenStories: () -> Unit = {},
    onOpenTools: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showNewTripDialog by remember { mutableStateOf(false) }
    var editingTrip by remember { mutableStateOf<TripEntity?>(null) }
    var showDeleteTripConfirm by remember { mutableStateOf(false) }
    var showScheduleSheet by remember { mutableStateOf(false) }
    var preselectedPlace by remember { mutableStateOf<PlaceEntity?>(null) }
    var editingItem by remember { mutableStateOf<ItineraryItemEntity?>(null) }
    var dayFilter by remember { mutableStateOf(DayStopFilter.ALL) }
    LaunchedEffect(activeTrip?.id) {
        dayFilter = DayStopFilter.ALL
    }
    var showExpenseSheet by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var prefillExpenseTitle by remember { mutableStateOf("") }
    var prefillExpenseCategory by remember { mutableStateOf<String?>(null) }

    val savedPlaces = remember(allPlaces) {
        allPlaces.filter { it.isSaved }
            .sortedWith(compareBy({ it.category != "TOURIST" && it.category != "FOOD" }, { it.distanceKm }))
    }

    val scheduledPlaceIds = remember(tripItems) {
        tripItems.mapNotNull { it.placeId }.toSet()
    }

    val dayItems = remember(tripItems, selectedDayIndex) {
        tripItems.filter { it.dayIndex == selectedDayIndex }
            .sortedWith(compareBy({ it.startMinuteOfDay }, { it.sortOrder }))
    }

    val filteredDayItems = remember(dayItems, dayFilter) {
        when (dayFilter) {
            DayStopFilter.ALL -> dayItems
            DayStopFilter.TOURIST -> dayItems.filter { it.category == "TOURIST" }
            DayStopFilter.FOOD -> dayItems.filter { it.category == "FOOD" }
            DayStopFilter.CUSTOM -> dayItems.filter { it.category != "TOURIST" && it.category != "FOOD" }
        }
    }

    val groupedDayItems = remember(filteredDayItems) {
        filteredDayItems.groupBy { dayPeriodForMinute(it.startMinuteOfDay) }
    }

    val overlapsCount = remember(dayItems) {
        var count = 0
        for (i in 0 until dayItems.size - 1) {
            if (dayItems[i].endMinuteOfDay > dayItems[i + 1].startMinuteOfDay) {
                count++
            }
        }
        count
    }

    val completedCount = remember(tripItems) { tripItems.count { it.isCompleted } }
    val reminderCount = remember(tripItems) { tripItems.count { it.reminderEnabled } }

    fun quickAddPlaceToDay(place: PlaceEntity) {
        val (startMin, endMin) = suggestTimeSlotForPlace(dayItems, place.category)
        onScheduleStop(
            0L,
            activeTrip?.id,
            selectedDayIndex,
            place.id,
            place.name,
            place.category,
            place.subType,
            startMin,
            endMin,
            place.shortDescription.take(120),
            false,
            15
        )
    }

    fun autoFillCurrentDay() {
        val unscheduled = savedPlaces.filter { it.id !in scheduledPlaceIds }
        val picks = selectStarterSpotsForDay(unscheduled)
        if (picks.isEmpty()) return
        val working = dayItems.toMutableList()
        var sortSeed = working.size
        picks.forEach { place ->
            val (startMin, endMin) = suggestTimeSlotForPlace(working, place.category)
            onScheduleStop(
                0L,
                activeTrip?.id,
                selectedDayIndex,
                place.id,
                place.name,
                place.category,
                place.subType,
                startMin,
                endMin,
                place.shortDescription.take(120),
                false,
                15
            )
            working.add(
                ItineraryItemEntity(
                    id = -(sortSeed + 1L),
                    tripId = activeTrip?.id ?: 0L,
                    dayIndex = selectedDayIndex,
                    placeId = place.id,
                    title = place.name,
                    category = place.category,
                    subType = place.subType,
                    startMinuteOfDay = startMin,
                    endMinuteOfDay = endMin,
                    sortOrder = sortSeed++
                )
            )
        }
    }

    if (showNewTripDialog) {
        CreateOrEditTripDialog(
            initialTrip = null,
            defaultAreaLabel = prefs.centerLabel,
            onSave = onCreateTrip,
            onDismiss = { showNewTripDialog = false }
        )
    }

    editingTrip?.let { target ->
        val maxScheduledDay = remember(tripItems, target.id) {
            tripItems.filter { it.tripId == target.id }.maxOfOrNull { it.dayIndex } ?: 1
        }
        CreateOrEditTripDialog(
            initialTrip = target,
            defaultAreaLabel = target.areaLabel,
            maxScheduledDay = maxScheduledDay,
            onSave = { title, area, startDay, days, notes ->
                onUpdateTrip(target.id, title, area, startDay, days, notes)
            },
            onDismiss = { editingTrip = null }
        )
    }

    if (showDeleteTripConfirm && activeTrip != null) {
        AlertDialog(
            onDismissRequest = { showDeleteTripConfirm = false },
            title = { Text("Delete \"${activeTrip.title}\"?") },
            text = { Text("This removes all scheduled days, time slots, and pending reminders for this trip.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTrip(activeTrip.id)
                        showDeleteTripConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteTripConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showScheduleSheet || editingItem != null || preselectedPlace != null) {
        ScheduleStopBottomSheet(
            trips = trips,
            initialTrip = activeTrip,
            initialDayIndex = selectedDayIndex,
            places = allPlaces,
            preselectedPlace = preselectedPlace,
            editingItem = editingItem,
            onSave = onScheduleStop,
            onDismiss = {
                showScheduleSheet = false
                editingItem = null
                preselectedPlace = null
            }
        )
    }

    if (showExpenseSheet || editingExpense != null) {
        val currentEditing = editingExpense
        AddEditExpenseSheet(
            editing = currentEditing,
            defaultCurrencyCode = prefs.homeCurrencyCode,
            defaultDayIndex = selectedDayIndex,
            maxDays = (activeTrip?.dayCount ?: selectedDayIndex).coerceAtLeast(1),
            currencies = currencyRates,
            members = tripMembers,
            dailySpendingLimit = prefs.dailySpendingLimit,
            existingExpenses = tripExpenses,
            initialTitle = prefillExpenseTitle,
            initialCategory = prefillExpenseCategory,
            onSave = { title, category, amount, currencyCode, dayIdx, notes, payerId, splitMode, splitIds, sharesJson, tags ->
                onSaveExpense(
                    title,
                    category,
                    amount,
                    currencyCode,
                    dayIdx,
                    notes,
                    currentEditing?.id ?: 0L,
                    payerId,
                    splitMode,
                    splitIds,
                    sharesJson,
                    tags
                )
            },
            onDelete = if (currentEditing != null) {
                {
                    onDeleteExpense(currentEditing.id)
                    editingExpense = null
                    showExpenseSheet = false
                }
            } else null,
            onDismiss = {
                showExpenseSheet = false
                editingExpense = null
                prefillExpenseTitle = ""
                prefillExpenseCategory = null
            }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Trip Itinerary", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "Multi-day offline schedule & local reminders",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                val json = onExportJson()
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_SUBJECT, "Roam Scout Itinerary")
                                    putExtra(Intent.EXTRA_TEXT, json)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(intent, "Share Itinerary JSON"))
                                }.onFailure {
                                    android.widget.Toast.makeText(context, "No app available to share JSON", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.testTag("itinerary_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share itinerary JSON")
                    }
                    IconButton(
                        onClick = { showNewTripDialog = true },
                        modifier = Modifier.testTag("itinerary_new_trip_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create new trip")
                    }
                    IconButton(
                        onClick = onOpenTools,
                        modifier = Modifier.testTag("itinerary_tools_button")
                    ) {
                        Icon(Icons.Rounded.Apps, contentDescription = "Tools & Settings")
                    }
                }
            }

            // Trip Selector Chips
            if (trips.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(trips, key = { it.id }) { trip ->
                            FilterChip(
                                selected = activeTrip?.id == trip.id,
                                onClick = { onSelectTrip(trip.id) },
                                label = { Text(trip.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            // Saved Dining Spots & Attractions Organizer Tray is prioritized inside the day planner below

            if (activeTrip == null) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.EventNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                            }
                            Spacer(Modifier.height(14.dp))
                            Text("Plan your days offline", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Create a multi-day trip to organize discovered tourist spots, restaurants, custom time slots, and offline reminders.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = { showNewTripDialog = true },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("empty_create_trip_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Create First Trip")
                            }
                        }
                    }
                }
            } else {
                // Trip Summary Card
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(activeTrip.title, style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        "${activeTrip.areaLabel} · ${activeTrip.dayCount} ${if (activeTrip.dayCount == 1) "day" else "days"} · Starts ${Formatters.formatEpochDay(activeTrip.startDateEpochDay)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row {
                                    IconButton(onClick = { editingTrip = activeTrip }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit trip")
                                    }
                                    IconButton(onClick = { showDeleteTripConfirm = true }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete trip")
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(8.dp)) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Rounded.OfflinePin, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                        Text("${tripItems.size} ${if (tripItems.size == 1) "stop" else "stops"}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(8.dp)) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(14.dp))
                                        Text("$reminderCount ${if (reminderCount == 1) "alert" else "alerts"}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (tripItems.isNotEmpty()) {
                                    Surface(color = positiveContainerColor(), shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            "$completedCount/${tripItems.size} done",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = positiveContentColor(),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            if (tripItems.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                LinearProgressIndicator(
                                    progress = { (completedCount.toFloat() / tripItems.size.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }
                }

                // Multi-Day Selector Strip
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items((1..activeTrip.dayCount).toList()) { day ->
                            val count = tripItems.count { it.dayIndex == day }
                            val dateStr = Formatters.formatEpochDay(activeTrip.startDateEpochDay + day - 1, "MMM d")
                            val selected = selectedDayIndex == day
                            Surface(
                                onClick = { onSelectDay(day) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .heightIn(min = 54.dp)
                                    .testTag("day_tab_$day")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Day $day",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "$dateStr · $count",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (activeTrip.dayCount < 21) {
                            item {
                                OutlinedButton(
                                    onClick = onAddDay,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .heightIn(min = 54.dp)
                                        .testTag("add_day_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Add day", modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Day")
                                }
                            }
                        }
                    }
                }

                // Saved Dining Spots & Attractions Organizer Tray
                item {
                    SavedSpotsOrganizerTray(
                        savedPlaces = savedPlaces,
                        scheduledPlaceIds = scheduledPlaceIds,
                        selectedDayIndex = selectedDayIndex,
                        distanceUnit = prefs.distanceUnit,
                        onQuickAddToDay = { place -> quickAddPlaceToDay(place) },
                        onCustomizeAndAdd = { place -> preselectedPlace = place },
                        onAutoFillDay = { autoFillCurrentDay() },
                        onOpenPlace = onOpenPlace
                    )
                }

                // Day Summary Badges & Category Filters
                item {
                    DayOverviewBar(
                        dayItems = dayItems,
                        selectedFilter = dayFilter,
                        onSelectFilter = { dayFilter = it }
                    )
                }

                // Overlap warning with one-tap auto-fix
                item {
                    AnimatedVisibility(visible = overlapsCount > 0) {
                        Surface(
                            color = warningContainerColor(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = warningContentColor(), modifier = Modifier.size(18.dp))
                                Text(
                                    text = "$overlapsCount overlap${if (overlapsCount == 1) "" else "s"} on Day $selectedDayIndex.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = warningContentColor(),
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        computeOverlapFixes(dayItems).forEach { (id, delta) ->
                                            onShiftTime(id, delta)
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("fix_overlaps_button")
                                ) {
                                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = warningContentColor(), modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Fix", color = warningContentColor())
                                }
                            }
                        }
                    }
                }

                // Timeline for Selected Day grouped by Morning / Afternoon / Evening
                if (dayItems.isEmpty()) {
                    val hasUnscheduledSaved = savedPlaces.any { it.id !in scheduledPlaceIds }
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    "Day $selectedDayIndex is wide open",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Drop in saved dining spots & attractions above, or build a custom schedule with offline reminders.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (hasUnscheduledSaved) {
                                        Button(
                                            onClick = { autoFillCurrentDay() },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("build_day_from_saved_button")
                                        ) {
                                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Fill from Saved")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { showScheduleSheet = true },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Add Stop")
                                    }
                                }
                            }
                        }
                    }
                } else if (filteredDayItems.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No ${dayFilter.label.lowercase()} stops on Day $selectedDayIndex yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    groupedDayItems.forEach { (period, periodItems) ->
                        item(key = "period_${selectedDayIndex}_${period.name}") {
                            DayPeriodHeader(period = period, itemCount = periodItems.size)
                        }
                        items(periodItems, key = { it.id }) { item ->
                            TimelineStopCard(
                                item = item,
                                dayCount = activeTrip.dayCount,
                                onToggleCompleted = { onToggleCompleted(item.id, item.isCompleted) },
                                onEdit = { editingItem = item },
                                onShiftEarlier = { onShiftTime(item.id, -30) },
                                onShiftLater = { onShiftTime(item.id, 30) },
                                onMoveToDay = { day -> onMoveToDay(item.id, day) },
                                onLogSpend = {
                                    prefillExpenseTitle = item.title
                                    prefillExpenseCategory = when (item.category) {
                                        "FOOD" -> "Food & Dining"
                                        "TOURIST" -> "Sightseeing"
                                        else -> "Misc"
                                    }
                                    editingExpense = null
                                    showExpenseSheet = true
                                },
                                onDelete = { onDeleteItem(item.id) },
                                onOpenLinkedPlace = { pid -> onOpenPlace(pid) }
                            )
                        }
                    }
                }

                // Inline Offline Daily Expense Logger synced to the selected day
                item(key = "day_expense_logger_$selectedDayIndex") {
                    DayExpenseLoggerCard(
                        selectedDayIndex = selectedDayIndex,
                        allTripExpenses = tripExpenses,
                        currencies = currencyRates,
                        homeCurrencyCode = prefs.homeCurrencyCode,
                        dailySpendingLimit = prefs.dailySpendingLimit,
                        onSetDailyLimit = onSetDailyLimit,
                        onQuickAddCategory = { category ->
                            prefillExpenseTitle = ""
                            prefillExpenseCategory = category
                            editingExpense = null
                            showExpenseSheet = true
                        },
                        onEditExpense = { exp ->
                            prefillExpenseTitle = ""
                            prefillExpenseCategory = null
                            editingExpense = exp
                            showExpenseSheet = false
                        },
                        onOpenFullExpenses = onOpenExpenses
                    )
                }

                // Visual Expense Breakdown Chart (Dining · Activities · Transport)
                item(key = "expense_breakdown_chart") {
                    ExpenseBreakdownChartCard(
                        selectedDayIndex = selectedDayIndex,
                        dayCount = activeTrip.dayCount,
                        allTripExpenses = tripExpenses,
                        currencies = currencyRates,
                        homeCurrencyCode = prefs.homeCurrencyCode,
                        dailySpendingLimit = prefs.dailySpendingLimit,
                        onJumpToDay = onSelectDay
                    )
                }
            }

            // Trip Toolkit & Weather section
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Trip Toolkit & Weather",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmartPackingEntryCard(
                        tripTitle = activeTrip?.title,
                        packedCount = packingPackedCount,
                        totalCount = packingTotalCount,
                        onClick = onOpenPackingList
                    )
                    TripExpensesEntryCard(
                        totalLabel = expenseTotalLabel,
                        expenseCount = expenseCount,
                        onClick = onOpenExpenses
                    )
                    TravelNotesEntryCard(
                        notesCount = notesCount,
                        pinnedCount = pinnedNotesCount,
                        onClick = onOpenNotes
                    )
                    TripStoriesEntryCard(
                        storiesCount = tourStoriesCount,
                        onClick = onOpenStories
                    )
                }
            }
            item {
                WeatherForecastWidget(
                    areaLabel = activeTrip?.areaLabel?.ifBlank { prefs.centerLabel } ?: prefs.centerLabel,
                    forecastDays = weatherDays,
                    distanceUnit = prefs.distanceUnit,
                    isOffline = isOffline,
                    isRefreshing = isRefreshingWeather,
                    onRefresh = onRefreshWeather
                )
            }
        }

        if (activeTrip != null) {
            ExtendedFloatingActionButton(
                onClick = { showScheduleSheet = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add Stop") },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(18.dp)
                    .testTag("itinerary_add_stop_fab")
            )
        }
    }
}

@Composable
private fun SmartPackingEntryCard(
    tripTitle: String?,
    packedCount: Int,
    totalCount: Int,
    onClick: () -> Unit
) {
    val allPacked = totalCount > 0 && packedCount == totalCount
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (allPacked) positiveContentColor().copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("open_packing_list_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (allPacked) positiveContainerColor()
                        else MaterialTheme.colorScheme.secondaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Luggage,
                    contentDescription = "Smart packing list",
                    tint = if (allPacked) positiveContentColor() else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Smart Packing List",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        totalCount == 0 -> "Templates & trip-aware offline checklist"
                        allPacked -> "All $totalCount ${if (totalCount == 1) "item" else "items"} packed for ${tripTitle ?: "your trip"}"
                        else -> "$packedCount/$totalCount packed · Offline ready"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (totalCount > 0) {
                Surface(
                    color = if (allPacked) positiveContainerColor() else MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "$packedCount/$totalCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (allPacked) positiveContentColor() else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open packing list",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TripExpensesEntryCard(
    totalLabel: String,
    expenseCount: Int,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("open_expenses_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalanceWallet,
                    contentDescription = "Trip expenses",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Trip Expenses",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (expenseCount == 0) {
                        "Category breakdown & offline currency rates"
                    } else {
                        "$expenseCount logged · Offline currency converter"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (expenseCount > 0 && totalLabel.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = totalLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open expenses",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TravelNotesEntryCard(
    notesCount: Int,
    pinnedCount: Int,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("open_notes_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.StickyNote2,
                    contentDescription = "Quick notes and tips",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Quick Notes & Tips",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        notesCount == 0 -> "Customs, emergency # & reservation codes"
                        pinnedCount > 0 -> "$notesCount saved offline · $pinnedCount pinned"
                        else -> "$notesCount saved offline"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (notesCount > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "$notesCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open quick notes",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TripStoriesEntryCard(
    storiesCount: Int,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("open_trip_stories_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MovieCreation,
                    contentDescription = "Trip stories and studio",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Trip Stories & Studio",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (storiesCount == 0) {
                        "Record a live tour to render collages & MP4 reels"
                    } else {
                        "$storiesCount recorded ${if (storiesCount == 1) "tour" else "tours"} · On-device PNG & MP4"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (storiesCount > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "$storiesCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open trip stories",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TimelineStopCard(
    item: ItineraryItemEntity,
    dayCount: Int,
    onToggleCompleted: () -> Unit,
    onEdit: () -> Unit,
    onShiftEarlier: () -> Unit,
    onShiftLater: () -> Unit,
    onMoveToDay: (Int) -> Unit,
    onLogSpend: () -> Unit,
    onDelete: () -> Unit,
    onOpenLinkedPlace: (String) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isFood = item.category == "FOOD"
    val isCustom = item.category == "CUSTOM"
    val accent = when {
        isFood -> MaterialTheme.colorScheme.secondary
        isCustom -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val accentBg = when {
        isFood -> MaterialTheme.colorScheme.secondaryContainer
        isCustom -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (!item.placeId.isNullOrBlank()) onOpenLinkedPlace(item.placeId) else onEdit()
            }
            .testTag("itinerary_item_${item.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.isCompleted) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Time & category column
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(66.dp)
            ) {
                Text(
                    text = Formatters.formatMinuteOfDay(item.startMinuteOfDay),
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accentBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            isFood -> Icons.Rounded.Restaurant
                            isCustom -> Icons.AutoMirrored.Rounded.EventNote
                            else -> Icons.Rounded.Place
                        },
                        contentDescription = item.category,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = Formatters.formatDuration(item.startMinuteOfDay, item.endMinuteOfDay),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Content column
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (item.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${Formatters.formatMinuteOfDay(item.startMinuteOfDay)} – ${Formatters.formatMinuteOfDay(item.endMinuteOfDay)}${if (item.subType.isNotBlank()) " · ${item.subType}" else ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (item.notes.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.reminderEnabled) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(11.dp))
                                Text(
                                    Formatters.reminderLabel(item.reminderMinutesBefore),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                    if (!item.placeId.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                "Cached spot",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                // Inline quick-organize bar (-30m / +30m / Move Day / Log $)
                var moveMenuExpanded by remember { mutableStateOf(false) }
                Spacer(Modifier.height(6.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        Surface(
                            onClick = onShiftEarlier,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text("−30m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    item {
                        Surface(
                            onClick = onShiftLater,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text("+30m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (dayCount > 1) {
                        item {
                            Box {
                                Surface(
                                    onClick = { moveMenuExpanded = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.SwapHoriz,
                                            contentDescription = "Move stop to another day",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text("Move", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                DropdownMenu(
                                    expanded = moveMenuExpanded,
                                    onDismissRequest = { moveMenuExpanded = false }
                                ) {
                                    (1..dayCount).filter { it != item.dayIndex }.forEach { targetDay ->
                                        DropdownMenuItem(
                                            text = { Text("Move to Day $targetDay") },
                                            onClick = {
                                                moveMenuExpanded = false
                                                onMoveToDay(targetDay)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Surface(
                            onClick = onLogSpend,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("log_spend_stop_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.AccountBalanceWallet,
                                    contentDescription = "Log spending for ${item.title}",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text("Log $", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
            }

            // Right actions
            Column(horizontalAlignment = Alignment.End) {
                IconButton(onClick = onToggleCompleted) {
                    Icon(
                        imageVector = if (item.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (item.isCompleted) "Mark incomplete" else "Mark visited",
                        tint = if (item.isCompleted) positiveContentColor() else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More actions")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit time & reminder") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Shift -30 min earlier") },
                            onClick = {
                                menuExpanded = false
                                onShiftEarlier()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Shift +30 min later") },
                            onClick = {
                                menuExpanded = false
                                onShiftLater()
                            }
                        )
                        (1..dayCount).filter { it != item.dayIndex }.forEach { targetDay ->
                            DropdownMenuItem(
                                text = { Text("Move to Day $targetDay") },
                                onClick = {
                                    menuExpanded = false
                                    onMoveToDay(targetDay)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Remove stop", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}
