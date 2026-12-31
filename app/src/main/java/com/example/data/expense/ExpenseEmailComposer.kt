package com.example.data.expense

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.TripEntity
import com.example.data.local.TripMemberEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExpenseEmailDraft(
    val recipients: List<String>,
    val subject: String,
    val plainTextBody: String,
    val htmlBody: String,
    val csvBody: String,
    val scopeLabel: String
)

/**
 * Composes rich plain-text, XSS-safe HTML breakdown reports, and formula-safe CSV ledgers
 * for emailing trip expenses, subset reimbursement packs, or individualized member statements.
 */
object ExpenseEmailComposer {

    private val emailRegex = Regex("""^[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}$""")

    fun isValidEmail(email: String): Boolean =
        email.trim().let { it.isNotBlank() && it.length <= 254 && emailRegex.matches(it) }

    fun escapeHtml(input: String): String = buildString(input.length) {
        input.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    /**
     * RFC-4180 CSV field escaping with formula-injection protection (OWASP).
     */
    fun escapeCsvField(raw: String): String {
        val guarded = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$raw"
        } else {
            raw
        }
        val needsQuote = guarded.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuote) "\"${guarded.replace("\"", "\"\"")}\"" else guarded
    }

    fun composeDraft(
        trip: TripEntity?,
        expenses: List<ExpenseEntity>,
        members: List<TripMemberEntity>,
        homeCurrency: String,
        rates: Map<String, CurrencyRateEntity>,
        customIntro: String = "",
        focusMember: TripMemberEntity? = null,
        selectedSubsetOnly: Boolean = false,
        customRecipients: List<String> = emptyList()
    ): ExpenseEmailDraft {
        val tripTitle = trip?.title?.takeIf { it.isNotBlank() } ?: "General Trip"
        val report = ExpenseSettlementEngine.buildReport(
            expenses = expenses,
            members = members,
            homeCurrency = homeCurrency,
            rates = rates,
            tripDayCount = trip?.dayCount ?: 1
        )
        val memberMap = members.associateBy { it.id }
        val dateStr = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date())

        val scopeLabel = when {
            focusMember != null -> "Statement for ${focusMember.name}"
            selectedSubsetOnly -> "Selected ${expenses.size} expense(s)"
            else -> "Full Trip Breakdown"
        }
        val subject = when {
            focusMember != null -> "[$tripTitle] Expense Statement for ${focusMember.name} ($dateStr)"
            selectedSubsetOnly -> "[$tripTitle] Expense Breakdown — ${expenses.size} Selected Items"
            else -> "[$tripTitle] Trip Expense Breakdown & Settlement ($dateStr)"
        }
        val recipients = buildList {
            if (focusMember != null && isValidEmail(focusMember.email)) {
                add(focusMember.email.trim())
            } else if (customRecipients.isEmpty()) {
                members.mapNotNull { it.email.trim().takeIf(::isValidEmail) }.forEach(::add)
            }
            customRecipients.mapNotNull { it.trim().takeIf(::isValidEmail) }.forEach(::add)
        }.distinct()

        val focusBalance = focusMember?.let { fm -> report.memberBalances.firstOrNull { it.member.id == fm.id } }
        val focusTransfers = focusMember?.let { fm ->
            report.transfers.filter { it.fromMember.id == fm.id || it.toMember.id == fm.id }
        }.orEmpty()

        val plain = buildPlainText(
            tripTitle = tripTitle,
            scopeLabel = scopeLabel,
            dateStr = dateStr,
            intro = customIntro.trim(),
            report = report,
            expenses = expenses,
            memberMap = memberMap,
            rates = rates,
            focusBalance = focusBalance,
            focusTransfers = focusTransfers
        )
        val html = buildHtml(
            tripTitle = tripTitle,
            scopeLabel = scopeLabel,
            dateStr = dateStr,
            intro = customIntro.trim(),
            report = report,
            expenses = expenses,
            memberMap = memberMap,
            rates = rates,
            focusBalance = focusBalance,
            focusTransfers = focusTransfers
        )
        val csv = buildCsv(expenses, homeCurrency, memberMap, rates)

        return ExpenseEmailDraft(
            recipients = recipients,
            subject = subject,
            plainTextBody = plain,
            htmlBody = html,
            csvBody = csv,
            scopeLabel = scopeLabel
        )
    }

    private fun buildPlainText(
        tripTitle: String,
        scopeLabel: String,
        dateStr: String,
        intro: String,
        report: GroupExpenseReport,
        expenses: List<ExpenseEntity>,
        memberMap: Map<Long, TripMemberEntity>,
        rates: Map<String, CurrencyRateEntity>,
        focusBalance: MemberBalance?,
        focusTransfers: List<SettlementTransfer>
    ): String = buildString {
        val home = report.homeCurrency
        fun fmt(v: Double, code: String = home) = ExpenseCatalog.formatMoney(v, code, rates)

        appendLine("ROAM SCOUT — $tripTitle")
        appendLine("$scopeLabel · Generated $dateStr")
        appendLine("Base currency: $home (offline conversion rates)")
        appendLine("=".repeat(48))
        if (intro.isNotBlank()) {
            appendLine()
            appendLine(intro)
        }
        appendLine()

        if (focusBalance != null) {
            appendLine("YOUR SUMMARY (${focusBalance.member.name})")
            appendLine("  Paid:        ${fmt(focusBalance.totalPaidHome)} (${focusBalance.paidCount} expense(s))")
            appendLine("  Your Share:  ${fmt(focusBalance.totalOwedHome)}")
            val netLabel = when {
                focusBalance.netBalanceHome > 0.005 -> "You are owed ${fmt(focusBalance.netBalanceHome)}"
                focusBalance.netBalanceHome < -0.005 -> "You owe ${fmt(-focusBalance.netBalanceHome)}"
                else -> "All settled!"
            }
            appendLine("  Net Status:  $netLabel")
            if (focusTransfers.isNotEmpty()) {
                appendLine()
                appendLine("SETTLEMENT ACTIONS")
                focusTransfers.forEach { t ->
                    appendLine("  • ${t.fromMember.name} → ${t.toMember.name}: ${fmt(t.amountHome)}")
                }
            }
            appendLine()
        }

        val entryWord = if (report.expenseCount == 1) "entry" else "entries"
        val dayWord = if (report.dayCount == 1) "day" else "days"
        appendLine("TRIP TOTALS")
        appendLine("  Total Spend:     ${fmt(report.totalSpendHome)} (${report.expenseCount} $entryWord)")
        appendLine("  Average / Day:   ${fmt(report.avgPerDayHome)} (${report.dayCount} $dayWord)")
        if (report.autoTollCount > 0) {
            val tollWord = if (report.autoTollCount == 1) "item" else "items"
            appendLine("  Tolls & Fees:    ${fmt(report.autoTollSpendHome)} (${report.autoTollCount} toll/crossing $tollWord)")
        }

        if (report.categoryBreakdown.isNotEmpty()) {
            appendLine()
            appendLine("CATEGORY BREAKDOWN")
            report.categoryBreakdown.forEach { row ->
                val pct = (row.percentage * 100f).toInt()
                appendLine("  • ${row.category}: ${fmt(row.totalInHome)} ($pct%, ${row.count})")
            }
        }

        if (report.memberBalances.isNotEmpty() && focusBalance == null) {
            appendLine()
            appendLine("MEMBER BALANCES")
            report.memberBalances.forEach { b ->
                val netStr = when {
                    b.netBalanceHome > 0.005 -> "+${fmt(b.netBalanceHome)} (gets back)"
                    b.netBalanceHome < -0.005 -> "-${fmt(-b.netBalanceHome)} (owes)"
                    else -> "settled"
                }
                appendLine("  • ${b.member.name}: paid ${fmt(b.totalPaidHome)} | share ${fmt(b.totalOwedHome)} | $netStr")
            }
        }

        if (report.transfers.isNotEmpty() && focusBalance == null) {
            appendLine()
            appendLine("SIMPLIFIED SETTLEMENT PLAN")
            report.transfers.forEach { t ->
                appendLine("  • ${t.fromMember.name} pays ${t.toMember.name}: ${fmt(t.amountHome)}")
            }
        }

        if (expenses.isNotEmpty()) {
            appendLine()
            appendLine("ITEMIZED LEDGER")
            expenses.sortedWith(compareBy<ExpenseEntity> { it.dayIndex }.thenBy { it.spentAt }).forEach { e ->
                val orig = fmt(e.amount, e.currencyCode)
                val conv = if (e.currencyCode.equals(home, true)) "" else " (~${fmt(ExpenseCatalog.convert(e.amount, e.currencyCode, home, rates))})"
                val payer = e.paidByMemberId?.let { memberMap[it]?.name } ?: "Unassigned"
                val autoTag = if (e.isAutoGenerated) " [AUTO-TOLL]" else ""
                val tagSuffix = if (e.tags.isNotBlank()) " #${e.tags.replace(",", " #")}" else ""
                appendLine("  [D${e.dayIndex}] ${e.title}$autoTag — ${e.category} — $orig$conv — Paid by: $payer$tagSuffix")
            }
        }
    }

    private fun buildHtml(
        tripTitle: String,
        scopeLabel: String,
        dateStr: String,
        intro: String,
        report: GroupExpenseReport,
        expenses: List<ExpenseEntity>,
        memberMap: Map<Long, TripMemberEntity>,
        rates: Map<String, CurrencyRateEntity>,
        focusBalance: MemberBalance?,
        focusTransfers: List<SettlementTransfer>
    ): String = buildString {
        val home = report.homeCurrency
        fun fmt(v: Double, code: String = home) = escapeHtml(ExpenseCatalog.formatMoney(v, code, rates))

        append("""<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">""")
        append("<title>${escapeHtml(tripTitle)} — Expense Breakdown</title>")
        append(
            """
            <style>
              body{font-family:-apple-system,Segoe UI,Roboto,Helvetica,Arial,sans-serif;background:#F6F7F4;color:#11201F;margin:0;padding:24px;}
              .wrap{max-width:760px;margin:0 auto;background:#FFFFFF;border-radius:16px;overflow:hidden;border:1px solid #D5DFDC;}
              .hdr{background:#0B5D56;color:#FFFFFF;padding:24px 28px;}
              .hdr h1{margin:0 0 4px;font-size:22px;}
              .hdr p{margin:0;opacity:.88;font-size:13px;}
              .body{padding:24px 28px;}
              .kpis{display:flex;gap:12px;flex-wrap:wrap;margin-bottom:20px;}
              .kpi{flex:1;min-width:140px;background:#F1F4F1;border-radius:12px;padding:12px 14px;}
              .kpi .lbl{font-size:11px;color:#425451;text-transform:uppercase;letter-spacing:.04em;}
              .kpi .val{font-size:18px;font-weight:700;margin-top:4px;}
              h2{font-size:14px;color:#0B5D56;text-transform:uppercase;letter-spacing:.05em;margin:22px 0 8px;}
              table{width:100%;border-collapse:collapse;font-size:13px;}
              th,td{padding:8px 10px;border-bottom:1px solid #E6ECE8;text-align:left;}
              th{background:#F1F4F1;color:#425451;font-weight:600;font-size:12px;}
              .num{text-align:right;white-space:nowrap;}
              .pos{color:#167B53;font-weight:600;}.neg{color:#BA1A1A;font-weight:600;}
              .pill{display:inline-block;padding:2px 8px;border-radius:999px;font-size:11px;background:#FCE9DB;color:#8A3D00;margin-left:4px;}
              .intro{background:#EBF4F2;border-left:4px solid #0B5D56;padding:12px 14px;border-radius:8px;margin-bottom:18px;font-size:14px;}
              .ftr{padding:14px 28px;background:#F1F4F1;color:#425451;font-size:11px;}
            </style></head><body><div class="wrap">
            """.trimIndent()
        )
        append("<div class=\"hdr\"><h1>${escapeHtml(tripTitle)}</h1><p>${escapeHtml(scopeLabel)} · Generated ${escapeHtml(dateStr)} · Base: ${escapeHtml(home)}</p></div>")
        append("<div class=\"body\">")
        if (intro.isNotBlank()) {
            append("<div class=\"intro\">${escapeHtml(intro).replace("\n", "<br>")}</div>")
        }
        append("<div class=\"kpis\">")
        append("<div class=\"kpi\"><div class=\"lbl\">Total Spend</div><div class=\"val\">${fmt(report.totalSpendHome)}</div></div>")
        append("<div class=\"kpi\"><div class=\"lbl\">Avg / Day</div><div class=\"val\">${fmt(report.avgPerDayHome)}</div></div>")
        append("<div class=\"kpi\"><div class=\"lbl\">Entries</div><div class=\"val\">${report.expenseCount}</div></div>")
        if (report.autoTollCount > 0) {
            append("<div class=\"kpi\"><div class=\"lbl\">Tolls &amp; Fees</div><div class=\"val\">${fmt(report.autoTollSpendHome)}</div></div>")
        }
        append("</div>")

        if (focusBalance != null) {
            val netCls = if (focusBalance.netBalanceHome >= 0.0) "pos" else "neg"
            val netTxt = when {
                focusBalance.netBalanceHome > 0.005 -> "Owed ${fmt(focusBalance.netBalanceHome)}"
                focusBalance.netBalanceHome < -0.005 -> "Owes ${fmt(-focusBalance.netBalanceHome)}"
                else -> "All settled"
            }
            append("<h2>Personal Summary — ${escapeHtml(focusBalance.member.name)}</h2>")
            append("<table><tr><th>Paid</th><th>Your Share</th><th>Net Balance</th></tr>")
            append("<tr><td>${fmt(focusBalance.totalPaidHome)}</td><td>${fmt(focusBalance.totalOwedHome)}</td><td class=\"$netCls\">$netTxt</td></tr></table>")
            if (focusTransfers.isNotEmpty()) {
                append("<h2>Your Settlement Actions</h2><ul>")
                focusTransfers.forEach { t ->
                    append("<li><strong>${escapeHtml(t.fromMember.name)}</strong> → <strong>${escapeHtml(t.toMember.name)}</strong>: ${fmt(t.amountHome)}</li>")
                }
                append("</ul>")
            }
        }

        if (report.categoryBreakdown.isNotEmpty()) {
            append("<h2>Category Breakdown</h2><table><tr><th>Category</th><th class=\"num\">Count</th><th class=\"num\">Share</th><th class=\"num\">Amount</th></tr>")
            report.categoryBreakdown.forEach { r ->
                append("<tr><td>${escapeHtml(r.category)}</td><td class=\"num\">${r.count}</td><td class=\"num\">${(r.percentage * 100f).toInt()}%</td><td class=\"num\">${fmt(r.totalInHome)}</td></tr>")
            }
            append("</table>")
        }

        if (report.memberBalances.isNotEmpty() && focusBalance == null) {
            append("<h2>Member Balances</h2><table><tr><th>Member</th><th class=\"num\">Paid</th><th class=\"num\">Share</th><th class=\"num\">Net</th></tr>")
            report.memberBalances.forEach { b ->
                val cls = when {
                    b.netBalanceHome > 0.005 -> "pos"
                    b.netBalanceHome < -0.005 -> "neg"
                    else -> ""
                }
                val netStr = when {
                    b.netBalanceHome > 0.005 -> "+${fmt(b.netBalanceHome)}"
                    b.netBalanceHome < -0.005 -> "-${fmt(-b.netBalanceHome)}"
                    else -> fmt(0.0)
                }
                append("<tr><td>${escapeHtml(b.member.name)}</td><td class=\"num\">${fmt(b.totalPaidHome)}</td><td class=\"num\">${fmt(b.totalOwedHome)}</td><td class=\"num $cls\">$netStr</td></tr>")
            }
            append("</table>")
        }

        if (report.transfers.isNotEmpty() && focusBalance == null) {
            append("<h2>Settlement Plan</h2><ul>")
            report.transfers.forEach { t ->
                append("<li><strong>${escapeHtml(t.fromMember.name)}</strong> pays <strong>${escapeHtml(t.toMember.name)}</strong>: ${fmt(t.amountHome)}</li>")
            }
            append("</ul>")
        }

        if (expenses.isNotEmpty()) {
            append("<h2>Itemized Ledger</h2><table><tr><th>Day</th><th>Description</th><th>Category</th><th>Paid By</th><th class=\"num\">Amount</th></tr>")
            expenses.sortedWith(compareBy<ExpenseEntity> { it.dayIndex }.thenBy { it.spentAt }).forEach { e ->
                val payer = e.paidByMemberId?.let { memberMap[it]?.name } ?: "Unassigned"
                val autoBadge = if (e.isAutoGenerated) "<span class=\"pill\">AUTO</span>" else ""
                val convHtml = if (!e.currencyCode.equals(home, true)) {
                    "<br><small>≈ ${fmt(ExpenseCatalog.convert(e.amount, e.currencyCode, home, rates))}</small>"
                } else ""
                append("<tr><td>D${e.dayIndex}</td><td>${escapeHtml(e.title)}$autoBadge</td><td>${escapeHtml(e.category)}</td><td>${escapeHtml(payer)}</td><td class=\"num\">${fmt(e.amount, e.currencyCode)}$convHtml</td></tr>")
            }
            append("</table>")
        }

        append("</div><div class=\"ftr\">Generated offline by Roam Scout · Exchange rates reflect locally stored values.</div></div></body></html>")
    }

    private fun buildCsv(
        expenses: List<ExpenseEntity>,
        homeCurrency: String,
        memberMap: Map<Long, TripMemberEntity>,
        rates: Map<String, CurrencyRateEntity>
    ): String = buildString {
        appendLine("Day,Date,Title,Category,Amount,Currency,ConvertedHome,HomeCurrency,PaidBy,SplitMode,AutoGenerated,Tags,Notes")
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        expenses.sortedWith(compareBy<ExpenseEntity> { it.dayIndex }.thenBy { it.spentAt }).forEach { e ->
            val conv = ExpenseCatalog.convert(e.amount, e.currencyCode, homeCurrency, rates)
            val payer = e.paidByMemberId?.let { memberMap[it]?.name } ?: "Unassigned"
            val fields = listOf(
                e.dayIndex.toString(),
                df.format(Date(e.spentAt)),
                e.title,
                e.category,
                String.format(Locale.US, "%.2f", e.amount),
                e.currencyCode,
                String.format(Locale.US, "%.2f", conv),
                homeCurrency,
                payer,
                e.splitMode,
                e.isAutoGenerated.toString(),
                e.tags,
                e.notes
            )
            appendLine(fields.joinToString(",", transform = ::escapeCsvField))
        }
    }

    fun writeExportFiles(
        context: Context,
        draft: ExpenseEmailDraft,
        attachHtml: Boolean,
        attachCsv: Boolean
    ): List<Uri> {
        val dir = File(context.cacheDir, "expense_exports").apply { mkdirs() }
        // Clean stale exports older than 24h to keep cache tidy
        val cutoff = System.currentTimeMillis() - 86_400_000L
        dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }

        val stamp = System.currentTimeMillis()
        val uris = mutableListOf<Uri>()
        if (attachHtml) {
            val htmlFile = File(dir, "roam_expenses_$stamp.html")
            htmlFile.writeText(draft.htmlBody, Charsets.UTF_8)
            uris.add(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", htmlFile))
        }
        if (attachCsv) {
            val csvFile = File(dir, "roam_expenses_$stamp.csv")
            // Prepend UTF-8 BOM so Excel/Numbers display currency symbols and non-Latin text cleanly
            csvFile.writeText("\uFEFF" + draft.csvBody, Charsets.UTF_8)
            uris.add(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", csvFile))
        }
        return uris
    }

    fun launchEmailIntent(
        context: Context,
        draft: ExpenseEmailDraft,
        attachHtml: Boolean,
        attachCsv: Boolean
    ): Boolean {
        return runCatching {
            val attachments = if (attachHtml || attachCsv) {
                writeExportFiles(context, draft, attachHtml, attachCsv)
            } else emptyList()

            val intent = if (attachments.isEmpty()) {
                Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:")
                    if (draft.recipients.isNotEmpty()) {
                        putExtra(Intent.EXTRA_EMAIL, draft.recipients.toTypedArray())
                    }
                    putExtra(Intent.EXTRA_SUBJECT, draft.subject)
                    putExtra(Intent.EXTRA_TEXT, draft.plainTextBody)
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "message/rfc822"
                    if (draft.recipients.isNotEmpty()) {
                        putExtra(Intent.EXTRA_EMAIL, draft.recipients.toTypedArray())
                    }
                    putExtra(Intent.EXTRA_SUBJECT, draft.subject)
                    putExtra(Intent.EXTRA_TEXT, draft.plainTextBody)
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(attachments))
                    val clip = android.content.ClipData.newUri(
                        context.contentResolver,
                        "Expense report attachments",
                        attachments.first()
                    )
                    attachments.drop(1).forEach { clip.addItem(android.content.ClipData.Item(it)) }
                    clipData = clip
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            val chooser = Intent.createChooser(intent, "Send Expense Report").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
