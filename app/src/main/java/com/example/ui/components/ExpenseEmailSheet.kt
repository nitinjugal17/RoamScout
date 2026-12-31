package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.expense.ExpenseEmailComposer
import com.example.data.expense.ExpenseEmailDraft
import com.example.data.local.TripMemberEntity

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseEmailSheet(
    members: List<TripMemberEntity>,
    initialFocusMemberId: Long? = null,
    subsetIds: List<Long>? = null,
    onBuildDraft: suspend (
        customIntro: String,
        focusMemberId: Long?,
        subsetIds: List<Long>?,
        customRecipients: List<String>
    ) -> ExpenseEmailDraft,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var focusMemberId by remember { mutableStateOf(initialFocusMemberId) }
    var extraEmailsText by remember { mutableStateOf("") }
    var introMessage by remember { mutableStateOf("Hi everyone — here is our Roam Scout expense breakdown and simplified settlement plan.") }
    var attachHtml by remember { mutableStateOf(true) }
    var attachCsv by remember { mutableStateOf(true) }
    var draft by remember { mutableStateOf<ExpenseEmailDraft?>(null) }
    var isBuilding by remember { mutableStateOf(true) }

    val parsedTokens = remember(extraEmailsText) {
        extraEmailsText.split(",", ";", " ")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
    val extraEmails = remember(parsedTokens) {
        parsedTokens.filter { ExpenseEmailComposer.isValidEmail(it) }
    }
    val invalidExtraEmails = remember(parsedTokens) {
        parsedTokens.filterNot { ExpenseEmailComposer.isValidEmail(it) }
    }

    LaunchedEffect(focusMemberId, introMessage, extraEmails, subsetIds) {
        isBuilding = true
        draft = onBuildDraft(introMessage, focusMemberId, subsetIds, extraEmails)
        isBuilding = false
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
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("Draft Expense Email", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        when {
                            !subsetIds.isNullOrEmpty() -> "Selected subset (${subsetIds.size} expense(s))"
                            focusMemberId != null -> "Individual member statement"
                            else -> "Full group breakdown & settlement"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (members.isNotEmpty()) {
                Text("Report Scope", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = focusMemberId == null,
                        onClick = { focusMemberId = null },
                        label = { Text("All Members") },
                        modifier = Modifier.heightIn(min = 40.dp)
                    )
                    members.forEach { m ->
                        FilterChip(
                            selected = focusMemberId == m.id,
                            onClick = { focusMemberId = m.id },
                            label = { Text(m.name) },
                            modifier = Modifier.heightIn(min = 40.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = extraEmailsText,
                onValueChange = { extraEmailsText = it },
                label = { Text("Additional recipient emails (comma-separated)") },
                placeholder = { Text("accounting@company.com, friend@mail.com") },
                isError = invalidExtraEmails.isNotEmpty(),
                supportingText = if (invalidExtraEmails.isNotEmpty()) {
                    { Text("Ignored invalid email(s): ${invalidExtraEmails.joinToString(", ")}") }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("email_extra_recipients_input")
            )

            OutlinedTextField(
                value = introMessage,
                onValueChange = { introMessage = it },
                label = { Text("Cover note") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("email_intro_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = attachHtml, onCheckedChange = { attachHtml = it })
                    Text("Attach HTML report", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = attachCsv, onCheckedChange = { attachCsv = it })
                    Text("Attach CSV ledger", style = MaterialTheme.typography.bodySmall)
                }
            }

            val currentDraft = draft
            if (isBuilding || currentDraft == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Composing breakdown...", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "To: ${if (currentDraft.recipients.isEmpty()) "(choose in mail app)" else currentDraft.recipients.joinToString(", ")}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Subject: ${currentDraft.subject}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            currentDraft.plainTextBody,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                                .testTag("email_draft_preview")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            if (cm != null) {
                                cm.setPrimaryClip(ClipData.newPlainText(currentDraft.subject, currentDraft.plainTextBody))
                                Toast.makeText(context, "Copied expense report to clipboard", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Clipboard unavailable on this device", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("email_copy_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                    Button(
                        onClick = {
                            val opened = ExpenseEmailComposer.launchEmailIntent(
                                context = context,
                                draft = currentDraft,
                                attachHtml = attachHtml,
                                attachCsv = attachCsv
                            )
                            if (!opened) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                if (cm != null) {
                                    cm.setPrimaryClip(ClipData.newPlainText(currentDraft.subject, currentDraft.plainTextBody))
                                    Toast.makeText(context, "No email app found — summary copied to clipboard", Toast.LENGTH_LONG).show()
                                } else {
                                    Toast.makeText(context, "No email app found on this device", Toast.LENGTH_LONG).show()
                                }
                            } else {
                                onDismiss()
                            }
                        },
                        enabled = invalidExtraEmails.isEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.6f)
                            .heightIn(min = 48.dp)
                            .testTag("email_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Mail Draft")
                    }
                }
            }
        }
    }
}
