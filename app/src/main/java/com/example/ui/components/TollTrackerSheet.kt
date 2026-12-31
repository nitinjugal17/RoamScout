package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.expense.ExpenseCatalog
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.TollCheckpointEntity
import com.example.data.local.TollCrossingEventEntity
import com.example.data.model.AppPreferences
import com.example.data.toll.TollTrackingEngine
import com.example.data.toll.VehicleClass
import com.example.ui.Formatters
import com.example.ui.theme.positiveContainerColor
import com.example.ui.theme.positiveContentColor
import com.example.ui.theme.warningContainerColor
import com.example.ui.theme.warningContentColor
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TollTrackerSheet(
    prefs: AppPreferences,
    checkpoints: List<TollCheckpointEntity>,
    crossings: List<TollCrossingEventEntity>,
    rateMap: Map<String, CurrencyRateEntity>,
    isScanning: Boolean,
    onScanTolls: () -> Unit,
    onSaveCheckpoint: (
        name: String,
        tollType: String,
        lat: Double,
        lon: Double,
        feeAmount: Double,
        currencyCode: String,
        vehicleClass: String,
        triggerRadiusMeters: Float,
        isAutoTrackEnabled: Boolean,
        notes: String,
        existingId: Long
    ) -> Unit,
    onToggleAutoTrack: (id: Long, current: Boolean) -> Unit,
    onDeleteCheckpoint: (Long) -> Unit,
    onLogCrossing: (TollCheckpointEntity) -> Unit,
    onUndoCrossing: (Long) -> Unit,
    onSetAutoAddEnabled: (Boolean) -> Unit,
    onSetVehicleClass: (String) -> Unit,
    onDismiss: () -> Unit,
    routeWaypoints: List<Pair<Double, Double>> = emptyList(),
    routeLabel: String = ""
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAddForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TollCheckpointEntity?>(null) }
    var activeTab by remember { mutableStateOf("CHECKPOINTS") }

    var nameInput by remember(prefs.centerLat, prefs.centerLon) { mutableStateOf("") }
    var feeInput by remember { mutableStateOf("5.00") }
    var tollType by remember { mutableStateOf("BOOTH") }
    var latInput by remember(prefs.centerLat) { mutableStateOf(String.format(Locale.US, "%.5f", prefs.centerLat)) }
    var lonInput by remember(prefs.centerLon) { mutableStateOf(String.format(Locale.US, "%.5f", prefs.centerLon)) }
    var currencyInput by remember(prefs.homeCurrencyCode) { mutableStateOf(prefs.homeCurrencyCode) }
    var pendingDeleteCheckpoint by remember { mutableStateOf<TollCheckpointEntity?>(null) }
    var pendingLogCheckpoint by remember { mutableStateOf<TollCheckpointEntity?>(null) }

    pendingDeleteCheckpoint?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteCheckpoint = null },
            title = { Text("Delete \"${target.name}\"?") },
            text = { Text("Removes this toll checkpoint from auto-tracking.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCheckpoint(target.id)
                        pendingDeleteCheckpoint = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteCheckpoint = null }) { Text("Cancel") } }
        )
    }

    pendingLogCheckpoint?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingLogCheckpoint = null },
            title = { Text("Log crossing now?") },
            text = {
                Text("Adds ${ExpenseCatalog.formatMoney(target.feeAmount, target.currencyCode, rateMap)} for \"${target.name}\" to Tolls & Fees.")
            },
            confirmButton = {
                Button(onClick = {
                    onLogCrossing(target)
                    pendingLogCheckpoint = null
                }) { Text("Log Crossing") }
            },
            dismissButton = { TextButton(onClick = { pendingLogCheckpoint = null }) { Text("Cancel") } }
        )
    }

    val activeCrossings = crossings.filter { it.status != "UNDONE" }
    val totalCrossedHome = activeCrossings.sumOf {
        ExpenseCatalog.convert(it.feeAmount, it.currencyCode, prefs.homeCurrencyCode, rateMap)
    }
    val routeEstimate = remember(checkpoints, routeWaypoints, prefs.homeCurrencyCode, rateMap) {
        if (routeWaypoints.isNotEmpty()) {
            TollTrackingEngine.estimateRouteTolls(
                checkpoints = checkpoints,
                waypoints = routeWaypoints,
                homeCurrencyCode = prefs.homeCurrencyCode,
                rates = rateMap,
                corridorRadiusKm = 1.5
            )
        } else null
    }
    val enabledCheckpoints = remember(checkpoints) { checkpoints.filter { it.isAutoTrackEnabled } }
    val enabledTotalHome = remember(enabledCheckpoints, prefs.homeCurrencyCode, rateMap) {
        enabledCheckpoints.sumOf {
            ExpenseCatalog.convert(it.feeAmount, it.currencyCode, prefs.homeCurrencyCode, rateMap)
        }
    }

    fun openEdit(cp: TollCheckpointEntity) {
        editing = cp
        nameInput = cp.name
        feeInput = String.format(Locale.US, "%.2f", cp.feeAmount)
        tollType = cp.tollType
        latInput = String.format(Locale.US, "%.5f", cp.lat)
        lonInput = String.format(Locale.US, "%.5f", cp.lon)
        currencyInput = cp.currencyCode
        showAddForm = true
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Toll, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Column {
                        Text("Route Toll Tracker", style = MaterialTheme.typography.headlineSmall)
                        val cpWord = if (checkpoints.size == 1) "checkpoint" else "checkpoints"
                        Text(
                            "${checkpoints.size} $cpWord · ${activeCrossings.size} crossed (${ExpenseCatalog.formatMoney(totalCrossedHome, prefs.homeCurrencyCode, rateMap)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = prefs.tollAutoAddEnabled,
                    onCheckedChange = onSetAutoAddEnabled,
                    modifier = Modifier
                        .semantics { contentDescription = "Auto-add tolls when crossed" }
                        .testTag("toll_autoadd_switch")
                )
            }

            // Vehicle class selector
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                VehicleClass.entries.forEach { vc ->
                    FilterChip(
                        selected = prefs.tollVehicleClass.equals(vc.name, ignoreCase = true),
                        onClick = { onSetVehicleClass(vc.name) },
                        label = { Text(vc.label) },
                        modifier = Modifier.heightIn(min = 38.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onScanTolls,
                    enabled = !isScanning,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("scan_tolls_button")
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (isScanning) "Scanning..." else "Scan Tolls Ahead")
                }
                OutlinedButton(
                    onClick = {
                        editing = null
                        nameInput = ""
                        feeInput = "5.00"
                        tollType = "CUSTOM"
                        latInput = String.format(Locale.US, "%.5f", prefs.centerLat)
                        lonInput = String.format(Locale.US, "%.5f", prefs.centerLon)
                        currencyInput = prefs.homeCurrencyCode
                        showAddForm = !showAddForm
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_custom_toll_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Custom")
                }
            }

            if (showAddForm) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(if (editing == null) "Add Custom Toll Checkpoint" else "Edit ${editing?.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text("Toll / Bridge / Ferry name") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("toll_name_input")
                        )
                        val currencyValid = currencyInput.trim().matches(Regex("^[A-Z]{2,5}$"))
                        val feeVal = feeInput.toDoubleOrNull() ?: -1.0
                        val latVal = latInput.toDoubleOrNull() ?: Double.NaN
                        val lonVal = lonInput.toDoubleOrNull() ?: Double.NaN
                        val latValid = latVal.isFinite() && latVal in -90.0..90.0
                        val lonValid = lonVal.isFinite() && lonVal in -180.0..180.0
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = feeInput,
                                onValueChange = { raw ->
                                    if (raw.isEmpty() || raw.matches(Regex("^\\d*\\.?\\d{0,2}$"))) feeInput = raw
                                },
                                label = { Text("Fee ($currencyInput)") },
                                isError = feeInput.isNotEmpty() && feeVal < 0.0,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("toll_fee_input")
                            )
                            OutlinedTextField(
                                value = currencyInput,
                                onValueChange = { if (it.length <= 5) currencyInput = it.uppercase(Locale.US) },
                                label = { Text("Code") },
                                isError = currencyInput.isNotEmpty() && !currencyValid,
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(0.6f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = latInput,
                                onValueChange = { raw ->
                                    if (raw.isEmpty() || raw == "-" || raw.matches(Regex("^-?\\d*\\.?\\d*$"))) latInput = raw
                                },
                                label = { Text("Lat") },
                                isError = latInput.isNotEmpty() && !latValid,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = lonInput,
                                onValueChange = { raw ->
                                    if (raw.isEmpty() || raw == "-" || raw.matches(Regex("^-?\\d*\\.?\\d*$"))) lonInput = raw
                                },
                                label = { Text("Lon") },
                                isError = lonInput.isNotEmpty() && !lonValid,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (!currencyValid || !latValid || !lonValid) {
                            Text(
                                text = when {
                                    !currencyValid -> "Enter a 2–5 letter currency code (e.g., USD, INR, JPY)."
                                    !latValid -> "Latitude must be between -90 and 90."
                                    else -> "Longitude must be between -180 and 180."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("BOOTH", "GANTRY", "BRIDGE", "TUNNEL", "FERRY", "CUSTOM").forEach { t ->
                                FilterChip(
                                    selected = tollType == t,
                                    onClick = { tollType = t },
                                    label = { Text(t.lowercase().replaceFirstChar { it.uppercase() }) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { showAddForm = false; editing = null }) { Text("Cancel") }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    onSaveCheckpoint(
                                        nameInput.trim(),
                                        tollType,
                                        latVal,
                                        lonVal,
                                        feeVal,
                                        currencyInput.trim().uppercase(Locale.US),
                                        prefs.tollVehicleClass,
                                        prefs.tollTriggerRadiusMeters.toFloat(),
                                        true,
                                        "Custom tariff",
                                        editing?.id ?: 0L
                                    )
                                    showAddForm = false
                                    editing = null
                                },
                                enabled = nameInput.isNotBlank() && feeVal >= 0.0 && currencyValid && latValid && lonValid,
                                modifier = Modifier.testTag("toll_save_button")
                            ) { Text("Save Toll") }
                        }
                    }
                }
            }

            // Route Toll Estimator summary card
            if (checkpoints.isNotEmpty()) {
                val showCorridor = routeEstimate != null && routeEstimate.checkpointsAlongRoute.isNotEmpty()
                val estTotal = if (showCorridor) routeEstimate.totalInHomeCurrency else enabledTotalHome
                val estVerified = if (showCorridor) routeEstimate.verifiedCount else enabledCheckpoints.count { !it.isEstimated }
                val estEstimated = if (showCorridor) routeEstimate.estimatedCount else enabledCheckpoints.count { it.isEstimated }
                val estCount = if (showCorridor) routeEstimate.checkpointsAlongRoute.size else enabledCheckpoints.size
                val estTitle = if (showCorridor) {
                    "Route Estimate${if (routeLabel.isNotBlank()) " · $routeLabel" else ""}"
                } else {
                    "Tracked Tolls Estimate"
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("toll_route_estimate_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(estTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                "$estCount enabled ($estVerified exact · $estEstimated est.) · ${if (showCorridor) "within 1.5 km of route" else "all active checkpoints"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Text(
                            ExpenseCatalog.formatMoney(estTotal, prefs.homeCurrencyCode, rateMap),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = activeTab == "CHECKPOINTS",
                    onClick = { activeTab = "CHECKPOINTS" },
                    label = { Text("Checkpoints (${checkpoints.size})") },
                    modifier = Modifier.heightIn(min = 42.dp)
                )
                FilterChip(
                    selected = activeTab == "CROSSINGS",
                    onClick = { activeTab = "CROSSINGS" },
                    label = { Text("Crossings Log (${crossings.size})") },
                    modifier = Modifier.heightIn(min = 42.dp)
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeTab == "CHECKPOINTS") {
                    if (checkpoints.isEmpty()) {
                        item {
                            Text(
                                "No toll checkpoints yet. Tap 'Scan Tolls Ahead' to discover booths, gantries, bridges & ferries via OpenStreetMap, or add a custom toll.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    } else {
                        items(checkpoints, key = { it.id }) { cp ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("toll_cp_${cp.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(cp.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Surface(
                                                color = if (cp.isEstimated) warningContainerColor() else positiveContainerColor(),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    if (cp.isEstimated) "Est." else "Exact",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (cp.isEstimated) warningContentColor() else positiveContentColor(),
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            "${cp.tollType} · ${ExpenseCatalog.formatMoney(cp.feeAmount, cp.currencyCode, rateMap)} · ${cp.triggerRadiusMeters.toInt()}m radius",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = cp.isAutoTrackEnabled,
                                        onCheckedChange = { onToggleAutoTrack(cp.id, cp.isAutoTrackEnabled) },
                                        modifier = Modifier.semantics {
                                            contentDescription = "Auto-track ${cp.name}"
                                        }
                                    )
                                    IconButton(onClick = { pendingLogCheckpoint = cp }, modifier = Modifier.testTag("toll_log_now_${cp.id}")) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Log crossing now", modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = { openEdit(cp) }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit toll", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { pendingDeleteCheckpoint = cp }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete toll", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (crossings.isEmpty()) {
                        item {
                            Text(
                                "No crossings recorded yet. Active GPS Tour Mode automatically detects crossings and logs them to Tolls & Fees.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    } else {
                        items(crossings, key = { it.id }) { ev ->
                            val isUndone = ev.status == "UNDONE"
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isUndone) MaterialTheme.colorScheme.surfaceContainerLow
                                    else MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ev.tollName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${Formatters.relativeTime(ev.crossedAt)} · ${ExpenseCatalog.formatMoney(ev.feeAmount, ev.currencyCode, rateMap)} · ${ev.status}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!isUndone) {
                                        TextButton(onClick = { onUndoCrossing(ev.id) }) {
                                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Undo")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
