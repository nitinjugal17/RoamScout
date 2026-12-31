package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.ItineraryItemEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.TripEntity
import com.example.ui.Formatters
import java.util.Locale

private val REMINDER_PRESETS = listOf(0, 10, 15, 30, 60, 120)
private val DURATION_PRESETS = listOf(30 to "30m", 60 to "1h", 90 to "1.5h", 120 to "2h")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleStopBottomSheet(
    trips: List<TripEntity>,
    initialTrip: TripEntity?,
    initialDayIndex: Int,
    places: List<PlaceEntity>,
    preselectedPlace: PlaceEntity? = null,
    editingItem: ItineraryItemEntity? = null,
    onSave: (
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
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTripId by remember { mutableStateOf(editingItem?.tripId ?: initialTrip?.id ?: trips.firstOrNull()?.id) }
    val selectedTrip = trips.firstOrNull { it.id == selectedTripId } ?: initialTrip
    val maxDay = (selectedTrip?.dayCount ?: 3).coerceAtLeast(1)

    var dayIndex by remember { mutableIntStateOf((editingItem?.dayIndex ?: initialDayIndex).coerceIn(1, maxDay)) }
    var useCustomMode by remember {
        mutableStateOf(
            when {
                preselectedPlace != null -> false
                editingItem != null -> editingItem.placeId.isNullOrBlank()
                else -> places.isEmpty()
            }
        )
    }

    var selectedPlace by remember {
        mutableStateOf(
            preselectedPlace ?: editingItem?.placeId?.let { id -> places.firstOrNull { it.id == id } }
        )
    }
    var customTitle by remember { mutableStateOf(editingItem?.title ?: preselectedPlace?.name ?: "") }
    var customCategory by remember { mutableStateOf(editingItem?.category ?: preselectedPlace?.category ?: "TOURIST") }
    var placeSearch by remember { mutableStateOf("") }
    var placeFilter by remember { mutableStateOf("ALL") }

    var startMin by remember { mutableIntStateOf(editingItem?.startMinuteOfDay ?: 600) } // 10:00 AM
    var endMin by remember { mutableIntStateOf(editingItem?.endMinuteOfDay ?: 690) } // 11:30 AM
    var notes by remember { mutableStateOf(editingItem?.notes ?: "") }
    var reminderEnabled by remember { mutableStateOf(editingItem?.reminderEnabled ?: true) }
    var reminderBefore by remember { mutableIntStateOf(editingItem?.reminderMinutesBefore ?: 15) }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var notifHintShown by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            notifHintShown = true
        }
    }

    if (showStartPicker) {
        val state = rememberTimePickerState(initialHour = startMin / 60, initialMinute = startMin % 60)
        AlertDialog(
            onDismissRequest = { showStartPicker = false },
            title = { Text("Start Time") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    TimePicker(state = state)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val dur = (endMin - startMin).coerceAtLeast(30)
                    startMin = (state.hour * 60 + state.minute).coerceIn(0, 1410)
                    endMin = (startMin + dur).coerceAtMost(1439)
                    showStartPicker = false
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { showStartPicker = false }) { Text("Cancel") } }
        )
    }

    if (showEndPicker) {
        val state = rememberTimePickerState(initialHour = endMin / 60, initialMinute = endMin % 60)
        AlertDialog(
            onDismissRequest = { showEndPicker = false },
            title = { Text("End Time") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    TimePicker(state = state)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val picked = state.hour * 60 + state.minute
                    endMin = picked.coerceAtLeast(startMin + 15).coerceAtMost(1439)
                    showEndPicker = false
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { showEndPicker = false }) { Text("Cancel") } }
        )
    }

    val filteredPlaces = remember(places, placeSearch, placeFilter) {
        val q = placeSearch.trim().lowercase(Locale.US)
        places.filter { p ->
            val catOk = when (placeFilter) {
                "TOURIST" -> p.category == "TOURIST"
                "FOOD" -> p.category == "FOOD"
                "SAVED" -> p.isSaved
                else -> true
            }
            val qOk = q.isEmpty() || p.name.lowercase(Locale.US).contains(q) || p.cuisine.lowercase(Locale.US).contains(q)
            catOk && qOk
        }.take(20)
    }

    val effectiveTitle = if (useCustomMode) customTitle.trim() else (selectedPlace?.name ?: customTitle.trim())
    val canSave = effectiveTitle.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (editingItem == null) "Schedule Itinerary Stop" else "Edit Scheduled Stop",
                style = MaterialTheme.typography.headlineSmall
            )

            // Trip Picker if multiple trips exist
            if (trips.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(trips, key = { it.id }) { t ->
                        FilterChip(
                            selected = selectedTripId == t.id,
                            onClick = {
                                selectedTripId = t.id
                                dayIndex = dayIndex.coerceIn(1, t.dayCount)
                            },
                            label = { Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            // Day Selector
            Text("Day", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items((1..maxDay).toList()) { d ->
                    val label = if (selectedTrip != null) {
                        "Day $d · ${Formatters.formatEpochDay(selectedTrip.startDateEpochDay + d - 1, "MMM d")}"
                    } else "Day $d"
                    FilterChip(
                        selected = dayIndex == d,
                        onClick = { dayIndex = d },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            // Source mode switch (unless locked to a preselected place from detail screen)
            if (preselectedPlace == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !useCustomMode,
                        onClick = { useCustomMode = false },
                        label = { Text("Discovered Spot") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = useCustomMode,
                        onClick = { useCustomMode = true },
                        label = { Text("Custom Stop") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            if (preselectedPlace != null) {
                Surface(
                    color = if (preselectedPlace.category == "FOOD") MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (preselectedPlace.category == "FOOD") Icons.Rounded.Restaurant else Icons.Rounded.Place,
                            contentDescription = null,
                            tint = if (preselectedPlace.category == "FOOD") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preselectedPlace.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${preselectedPlace.subType}${if (preselectedPlace.cuisine.isNotBlank()) " · ${preselectedPlace.cuisine}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (!useCustomMode) {
                OutlinedTextField(
                    value = placeSearch,
                    onValueChange = { placeSearch = it },
                    label = { Text("Search cached tourist spots & restaurants") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ALL" to "All", "TOURIST" to "Sights", "FOOD" to "Food", "SAVED" to "Saved").forEach { (key, label) ->
                        FilterChip(
                            selected = placeFilter == key,
                            onClick = { placeFilter = key },
                            label = { Text(label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                if (filteredPlaces.isEmpty()) {
                    Text(
                        "No cached spots match. Switch to 'Custom Stop' or discover places in Explore first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                        items(filteredPlaces, key = { it.id }) { p ->
                            val isSel = selectedPlace?.id == p.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedPlace = p
                                        customTitle = p.name
                                        customCategory = p.category
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (p.category == "FOOD") Icons.Rounded.Restaurant else Icons.Rounded.Place,
                                    contentDescription = null,
                                    tint = if (p.category == "FOOD") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${p.subType}${if (p.cuisine.isNotBlank()) " · ${p.cuisine}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                if (isSel) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    label = { Text("Stop title (e.g., Sunset Ferry, Dinner)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_stop_title_input")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("TOURIST" to "Sight", "FOOD" to "Restaurant", "CUSTOM" to "Activity").forEach { (cat, lbl) ->
                        FilterChip(
                            selected = customCategory == cat,
                            onClick = { customCategory = cat },
                            label = { Text(lbl) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            // Custom Time Slot Pickers
            Text("Time Slot", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showStartPicker = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("schedule_start_time_button")
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(Formatters.formatMinuteOfDay(startMin))
                }
                OutlinedButton(
                    onClick = { showEndPicker = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("schedule_end_time_button")
                ) {
                    Text("End: ${Formatters.formatMinuteOfDay(endMin)}")
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DURATION_PRESETS.forEach { (mins, label) ->
                    FilterChip(
                        selected = (endMin - startMin) == mins,
                        onClick = { endMin = (startMin + mins).coerceAtMost(1439) },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            // Notes
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (reservation, must-try dish, tickets)") },
                shape = RoundedCornerShape(12.dp),
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_notes_input")
            )

            // Reminder Switch & Lead Time
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Column {
                                Text("Local Reminder", style = MaterialTheme.typography.titleSmall)
                                Text("Works completely offline", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Switch(
                            checked = reminderEnabled,
                            onCheckedChange = { enable ->
                                reminderEnabled = enable
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (!granted) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("schedule_reminder_switch")
                        )
                    }

                    AnimatedVisibility(visible = reminderEnabled) {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                REMINDER_PRESETS.forEach { mins ->
                                    FilterChip(
                                        selected = reminderBefore == mins,
                                        onClick = { reminderBefore = mins },
                                        label = { Text(Formatters.reminderLabel(mins)) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            if (notifHintShown) {
                                Text(
                                    "Notification permission was denied — reminders are saved and can fire once enabled in system Settings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val finalPlace = if (useCustomMode) null else selectedPlace
                    onSave(
                        editingItem?.id ?: 0L,
                        selectedTripId,
                        dayIndex,
                        finalPlace?.id ?: preselectedPlace?.id,
                        effectiveTitle,
                        finalPlace?.category ?: preselectedPlace?.category ?: customCategory,
                        finalPlace?.subType ?: preselectedPlace?.subType ?: if (customCategory == "FOOD") "Restaurant" else "Stop",
                        startMin,
                        endMin,
                        notes,
                        reminderEnabled,
                        reminderBefore
                    )
                    onDismiss()
                },
                enabled = canSave,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("schedule_save_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.EventNote, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (editingItem == null) "Save to Day $dayIndex" else "Update Stop")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateOrEditTripDialog(
    initialTrip: TripEntity? = null,
    defaultAreaLabel: String,
    maxScheduledDay: Int = 1,
    onSave: (title: String, areaLabel: String, startDateEpochDay: Long, dayCount: Int, notes: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(initialTrip?.title ?: "$defaultAreaLabel Trip") }
    var areaLabel by remember { mutableStateOf(initialTrip?.areaLabel ?: defaultAreaLabel) }
    var startEpochDay by remember { mutableLongStateOf(initialTrip?.startDateEpochDay ?: Formatters.todayEpochDay()) }
    var dayCount by remember { mutableIntStateOf(initialTrip?.dayCount ?: 3) }
    var notes by remember { mutableStateOf(initialTrip?.notes ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = startEpochDay * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                Button(onClick = {
                    dateState.selectedDateMillis?.let { millis ->
                        startEpochDay = millis / 86_400_000L
                    }
                    showDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) {
            DatePicker(state = dateState)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialTrip == null) "New Multi-Day Trip" else "Edit Trip") },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Trip name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("trip_title_input")
                )
                OutlinedTextField(
                    value = areaLabel,
                    onValueChange = { areaLabel = it },
                    label = { Text("City / Area") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Starts ${Formatters.formatEpochDay(startEpochDay, "EEE, MMM d, yyyy")}")
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Duration", style = MaterialTheme.typography.titleSmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { if (dayCount > 1) dayCount-- }) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Fewer days")
                            }
                            Text("$dayCount day${if (dayCount == 1) "" else "s"}", style = MaterialTheme.typography.titleSmall)
                            IconButton(onClick = { if (dayCount < 21) dayCount++ }) {
                                Icon(Icons.Rounded.Add, contentDescription = "More days")
                            }
                        }
                    }
                }
                if (initialTrip != null && dayCount < maxScheduledDay) {
                    Text(
                        text = "Stops on Day ${dayCount + 1}–$maxScheduledDay will automatically move to Day $dayCount.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Trip notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(title, areaLabel, startEpochDay, dayCount, notes)
                    onDismiss()
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("trip_save_button")
            ) { Text(if (initialTrip == null) "Create Trip" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
