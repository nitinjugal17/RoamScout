package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.expense.ExpenseCatalog
import com.example.data.expense.ExpenseEmailComposer
import com.example.data.expense.GroupExpenseReport
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.TripMemberEntity
import com.example.ui.theme.positiveContainerColor
import com.example.ui.theme.positiveContentColor
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TripMembersSheet(
    members: List<TripMemberEntity>,
    report: GroupExpenseReport,
    rateMap: Map<String, CurrencyRateEntity>,
    onSaveMember: (
        name: String,
        email: String,
        role: String,
        colorHex: String,
        defaultShareWeight: Double,
        isSelf: Boolean,
        notes: String,
        existingId: Long
    ) -> Unit,
    onDeleteMember: (Long) -> Unit,
    onEmailMemberStatement: (TripMemberEntity) -> Unit,
    onEmailAllMembers: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showForm by remember { mutableStateOf(members.isEmpty()) }
    var editing by remember { mutableStateOf<TripMemberEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<TripMemberEntity?>(null) }

    var nameInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    var roleInput by remember { mutableStateOf("Traveler") }
    var colorHex by remember { mutableStateOf(ExpenseCatalog.memberPaletteHex.first()) }
    var weightInput by remember { mutableStateOf("1.0") }
    var isSelf by remember { mutableStateOf(false) }

    fun resetForm(forNew: Boolean) {
        editing = null
        nameInput = ""
        emailInput = ""
        roleInput = if (members.isEmpty()) "Organizer" else "Traveler"
        colorHex = ExpenseCatalog.memberPaletteHex[members.size % ExpenseCatalog.memberPaletteHex.size]
        weightInput = "1.0"
        isSelf = members.isEmpty()
        showForm = forNew
    }

    fun startEdit(member: TripMemberEntity) {
        editing = member
        nameInput = member.name
        emailInput = member.email
        roleInput = member.role
        colorHex = member.colorHex
        weightInput = String.format(Locale.US, "%.2f", member.defaultShareWeight).trimEnd('0').trimEnd('.')
        isSelf = member.isSelf
        showForm = true
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove ${target.name}?") },
            text = { Text("Expenses paid by or split with ${target.name} will be updated automatically.") },
            confirmButton = {
                Button(onClick = {
                    onDeleteMember(target.id)
                    pendingDelete = null
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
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
                    Icon(Icons.Rounded.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Trip Members (${members.size})", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Track payers, split shares & email statements",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (members.isNotEmpty()) {
                    IconButton(
                        onClick = onEmailAllMembers,
                        modifier = Modifier.testTag("members_email_all_button")
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = "Email breakdown to all members")
                    }
                }
            }

            if (showForm) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            if (editing == null) "Add Member" else "Edit ${editing?.name}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text("Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("member_name_input")
                        )
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = { Text("Email (optional, for statements)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            isError = emailInput.isNotBlank() && !ExpenseEmailComposer.isValidEmail(emailInput),
                            supportingText = {
                                if (emailInput.isNotBlank() && !ExpenseEmailComposer.isValidEmail(emailInput)) {
                                    Text("Enter a valid email address")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("member_email_input")
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("Organizer", "Driver", "Traveler").forEach { role ->
                                FilterChip(
                                    selected = roleInput == role,
                                    onClick = { roleInput = role },
                                    label = { Text(role) },
                                    modifier = Modifier.heightIn(min = 40.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val parsedWeight = weightInput.toDoubleOrNull()
                            val weightValid = parsedWeight != null && parsedWeight.isFinite() && parsedWeight > 0.0
                            OutlinedTextField(
                                value = weightInput,
                                onValueChange = { raw ->
                                    if (raw.isEmpty() || raw.matches(Regex("^\\d*\\.?\\d{0,2}$"))) weightInput = raw
                                },
                                label = { Text("Share weight") },
                                isError = weightInput.isNotEmpty() && !weightValid,
                                supportingText = if (weightInput.isNotEmpty() && !weightValid) {
                                    { Text("Must be > 0") }
                                } else null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { isSelf = !isSelf }
                            ) {
                                Checkbox(checked = isSelf, onCheckedChange = { isSelf = it })
                                Text("This is me", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ExpenseCatalog.memberPaletteHex.forEach { hex ->
                                val parsedColor = parseHexColor(hex)
                                val selected = colorHex.equals(hex, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .semantics { contentDescription = "Avatar color $hex${if (selected) " selected" else ""}" }
                                        .clickable { colorHex = hex },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(parsedColor)
                                            .border(
                                                width = if (selected) 2.5.dp else 0.dp,
                                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val weightVal = weightInput.toDoubleOrNull()
                        val weightOk = weightVal != null && weightVal.isFinite() && weightVal > 0.0
                        val emailOk = emailInput.isBlank() || ExpenseEmailComposer.isValidEmail(emailInput)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            if (members.isNotEmpty()) {
                                TextButton(onClick = { showForm = false; editing = null }) { Text("Cancel") }
                                Spacer(Modifier.width(8.dp))
                            }
                            Button(
                                onClick = {
                                    onSaveMember(
                                        nameInput.trim(),
                                        emailInput.trim(),
                                        roleInput,
                                        colorHex,
                                        weightVal ?: 1.0,
                                        isSelf,
                                        "",
                                        editing?.id ?: 0L
                                    )
                                    resetForm(forNew = false)
                                },
                                enabled = nameInput.isNotBlank() && emailOk && weightOk,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("member_save_button")
                            ) {
                                Text(if (editing == null) "Add Member" else "Update")
                            }
                        }
                    }
                }
            } else {
                OutlinedButton(
                    onClick = { resetForm(forNew = true) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("add_member_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Trip Member")
                }
            }

            if (report.transfers.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = positiveContainerColor(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = positiveContentColor(), modifier = Modifier.size(16.dp))
                            Text(
                                "Simplified Settlement (${report.transfers.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = positiveContentColor()
                            )
                        }
                        report.transfers.forEach { t ->
                            Text(
                                "${t.fromMember.name} → ${t.toMember.name}: ${ExpenseCatalog.formatMoney(t.amountHome, report.homeCurrency, rateMap)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = positiveContentColor()
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(members, key = { it.id }) { member ->
                    val bal = report.memberBalances.firstOrNull { it.member.id == member.id }
                    val avatarColor = parseHexColor(member.colorHex)
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("member_card_${member.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(avatarColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    member.name.take(1).uppercase(Locale.ROOT),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(member.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (member.isSelf) {
                                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(6.dp)) {
                                            Text("You", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                        }
                                    }
                                }
                                Text(
                                    buildString {
                                        append(member.role)
                                        if (member.defaultShareWeight != 1.0) append(" · ${member.defaultShareWeight}x")
                                        if (member.email.isNotBlank()) append(" · ${member.email}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (bal != null && report.expenseCount > 0) {
                                    val netFmt = ExpenseCatalog.formatMoney(kotlin.math.abs(bal.netBalanceHome), report.homeCurrency, rateMap)
                                    val netText = when {
                                        bal.netBalanceHome > 0.005 -> "Gets back $netFmt"
                                        bal.netBalanceHome < -0.005 -> "Owes $netFmt"
                                        else -> "Settled"
                                    }
                                    Text(
                                        "Paid ${ExpenseCatalog.formatMoney(bal.totalPaidHome, report.homeCurrency, rateMap)} · $netText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (bal.netBalanceHome >= -0.005) positiveContentColor() else MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onEmailMemberStatement(member) }) {
                                    Icon(Icons.Rounded.Email, contentDescription = "Email ${member.name}'s statement", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { startEdit(member) }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit ${member.name}", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { pendingDelete = member }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove ${member.name}", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFF0B5D56)): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
