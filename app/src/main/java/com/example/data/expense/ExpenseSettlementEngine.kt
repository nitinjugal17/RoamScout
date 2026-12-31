package com.example.data.expense

import com.example.data.local.CurrencyRateEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.TripMemberEntity
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class ExpenseSplitMode(val label: String) {
    EQUAL("Equal Split"),
    CUSTOM("Custom Amounts"),
    PAYER_ONLY("Payer Only")
}

enum class BulkTagAction(val label: String) {
    KEEP("Keep Existing"),
    ADD("Add Tags"),
    REPLACE("Replace All"),
    CLEAR("Clear Tags")
}

data class BulkExpensePatch(
    val newCategory: String? = null,
    val newDayIndex: Int? = null,
    val newCurrencyCode: String? = null,
    val convertAmountsOnCurrencyChange: Boolean = true,
    val newPaidByMemberId: Long? = null,
    val updatePayer: Boolean = false,
    val newSplitMode: ExpenseSplitMode? = null,
    val newSplitMemberIds: List<Long>? = null,
    val tagAction: BulkTagAction = BulkTagAction.KEEP,
    val tagsRaw: String = ""
)

data class MemberBalance(
    val member: TripMemberEntity,
    val totalPaidHome: Double,
    val totalOwedHome: Double,
    val netBalanceHome: Double, // positive = owed money (creditor), negative = owes money (debtor)
    val paidCount: Int,
    val categoryTotalsHome: Map<String, Double>
)

data class SettlementTransfer(
    val fromMember: TripMemberEntity,
    val toMember: TripMemberEntity,
    val amountHome: Double
)

data class DaySpendSummary(
    val dayIndex: Int,
    val totalHome: Double,
    val count: Int
)

data class GroupExpenseReport(
    val homeCurrency: String,
    val totalSpendHome: Double,
    val autoTollSpendHome: Double,
    val autoTollCount: Int,
    val expenseCount: Int,
    val avgPerDayHome: Double,
    val dayCount: Int,
    val categoryBreakdown: List<CategorySpendSummary>,
    val dayBreakdown: List<DaySpendSummary>,
    val memberBalances: List<MemberBalance>,
    val transfers: List<SettlementTransfer>,
    val unassignedSpendHome: Double
)

/**
 * Pure, deterministic expense splitting, minor-unit rounding reconciliation,
 * minimal settlement transfer solver, and bulk-edit patch applier.
 */
object ExpenseSettlementEngine {

    private val zeroDecimalCurrencies = setOf("JPY", "KRW", "VND", "IDR", "CLP")

    fun minorUnitFactor(currencyCode: String): Double =
        if (currencyCode.trim().uppercase(Locale.US) in zeroDecimalCurrencies) 1.0 else 100.0

    fun roundMinor(amount: Double, currencyCode: String): Double {
        if (!amount.isFinite()) return 0.0
        val factor = minorUnitFactor(currencyCode)
        return (amount * factor).roundToLong() / factor
    }

    fun parseMemberIds(raw: String): List<Long> =
        raw.split(",")
            .mapNotNull { it.trim().toLongOrNull() }
            .distinct()

    fun encodeMemberIds(ids: List<Long>): String =
        ids.distinct().sorted().joinToString(",")

    fun parseCustomShares(json: String): Map<Long, Double> {
        if (json.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            val map = mutableMapOf<Long, Double>()
            obj.keys().forEach { key ->
                val memberId = key.toLongOrNull() ?: return@forEach
                val value = obj.optDouble(key, Double.NaN)
                if (value.isFinite() && value >= 0.0) {
                    map[memberId] = value
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun encodeCustomShares(shares: Map<Long, Double>): String {
        val obj = JSONObject()
        shares.toSortedMap().forEach { (id, amount) ->
            if (amount.isFinite() && amount >= 0.0) {
                obj.put(id.toString(), amount)
            }
        }
        return obj.toString()
    }

    /**
     * Splits [totalHome] across [participants] using integer minor units so shares
     * ALWAYS sum strictly to roundMinor(totalHome) with zero floating-point drift.
     */
    fun distributeProportionally(
        totalHome: Double,
        currencyCode: String,
        weights: List<Pair<Long, Double>>
    ): Map<Long, Double> {
        if (weights.isEmpty() || !totalHome.isFinite()) return emptyMap()
        val factor = minorUnitFactor(currencyCode)
        val clampedTotal = totalHome.coerceIn(-1e12, 1e12)
        val totalMinor = (clampedTotal * factor).roundToLong()
        if (totalMinor == 0L) return weights.associate { it.first to 0.0 }

        // Treat non-negative finite weights as valid (e.g. {Alice: 100, Bob: 0} gives Alice 100% rather than flipping to 50/50!)
        val nonNegativeWeights = weights.map { it.first to it.second.takeIf { w -> w.isFinite() && w >= 0.0 } }
        val allValid = nonNegativeWeights.all { it.second != null }
        val validSum = nonNegativeWeights.sumOf { it.second ?: 0.0 }
        val resolved = if (allValid && validSum > 0.0) {
            nonNegativeWeights.map { it.first to (it.second ?: 0.0) }
        } else {
            weights.map { it.first to 1.0 }
        }
        val weightSum = resolved.sumOf { it.second }.takeIf { it > 0.0 } ?: resolved.size.toDouble()

        val rawAlloc = resolved.map { (id, w) ->
            val exact = totalMinor * (w / weightSum)
            val floored = kotlin.math.floor(exact).toLong()
            Triple(id, floored, exact - floored)
        }
        var remainder = totalMinor - rawAlloc.sumOf { it.second }
        val result = rawAlloc.associate { it.first to it.second }.toMutableMap()

        // Largest remainder method for fair, deterministic rounding distribution
        val byRemainder = rawAlloc.sortedWith(
            compareByDescending<Triple<Long, Long, Double>> { it.third }.thenBy { it.first }
        )
        var idx = 0
        while (remainder > 0L && byRemainder.isNotEmpty()) {
            val targetId = byRemainder[idx % byRemainder.size].first
            result[targetId] = (result[targetId] ?: 0L) + 1L
            remainder--
            idx++
        }
        return result.mapValues { it.value / factor }
    }

    /**
     * Resolves exact per-member owed amounts in [homeCurrency] for a single [expense].
     */
    fun computeSharesForExpense(
        expense: ExpenseEntity,
        members: List<TripMemberEntity>,
        homeCurrency: String,
        rates: Map<String, CurrencyRateEntity>
    ): Map<Long, Double> {
        if (members.isEmpty()) return emptyMap()
        val memberMap = members.associateBy { it.id }
        val totalHome = roundMinor(
            ExpenseCatalog.convert(expense.amount, expense.currencyCode, homeCurrency, rates).coerceAtLeast(0.0),
            homeCurrency
        )
        val mode = runCatching { ExpenseSplitMode.valueOf(expense.splitMode) }
            .getOrDefault(ExpenseSplitMode.EQUAL)

        return when (mode) {
            ExpenseSplitMode.PAYER_ONLY -> {
                val payerId = expense.paidByMemberId?.takeIf { it in memberMap }
                    ?: members.firstOrNull { it.isSelf }?.id
                    ?: members.first().id
                mapOf(payerId to totalHome)
            }
            ExpenseSplitMode.CUSTOM -> {
                val custom = parseCustomShares(expense.splitSharesJson)
                    .filterKeys { it in memberMap }
                if (custom.isEmpty() || custom.values.sum() <= 0.0) {
                    distributeProportionally(
                        totalHome,
                        homeCurrency,
                        members.map { it.id to it.defaultShareWeight }
                    )
                } else {
                    distributeProportionally(totalHome, homeCurrency, custom.toList())
                }
            }
            ExpenseSplitMode.EQUAL -> {
                val selectedIds = parseMemberIds(expense.splitMemberIds).filter { it in memberMap }
                val participants = if (selectedIds.isNotEmpty()) {
                    selectedIds.mapNotNull { memberMap[it] }
                } else {
                    members
                }
                distributeProportionally(
                    totalHome,
                    homeCurrency,
                    participants.map { it.id to it.defaultShareWeight }
                )
            }
        }
    }

    fun buildReport(
        expenses: List<ExpenseEntity>,
        members: List<TripMemberEntity>,
        homeCurrency: String,
        rates: Map<String, CurrencyRateEntity>,
        tripDayCount: Int = 1
    ): GroupExpenseReport {
        val totalHome = expenses.sumOf {
            ExpenseCatalog.convert(it.amount, it.currencyCode, homeCurrency, rates)
        }
        val autoTolls = expenses.filter { it.isAutoGenerated || it.category == "Tolls & Fees" }
        val autoTollHome = autoTolls.sumOf {
            ExpenseCatalog.convert(it.amount, it.currencyCode, homeCurrency, rates)
        }
        val dayCount = maxOf(
            tripDayCount,
            expenses.maxOfOrNull { it.dayIndex } ?: 1,
            1
        )
        val dayBreakdown = expenses
            .groupBy { it.dayIndex.coerceAtLeast(1) }
            .map { (day, list) ->
                DaySpendSummary(
                    dayIndex = day,
                    totalHome = list.sumOf { ExpenseCatalog.convert(it.amount, it.currencyCode, homeCurrency, rates) },
                    count = list.size
                )
            }
            .sortedBy { it.dayIndex }

        val paidById = members.associate { it.id to 0.0 }.toMutableMap()
        val owedById = members.associate { it.id to 0.0 }.toMutableMap()
        val paidCountById = members.associate { it.id to 0 }.toMutableMap()
        val catTotalsById = members.associate { it.id to mutableMapOf<String, Double>() }.toMutableMap()
        var unassignedHome = 0.0
        val memberIdSet = members.map { it.id }.toSet()

        expenses.forEach { e ->
            val converted = ExpenseCatalog.convert(e.amount, e.currencyCode, homeCurrency, rates)
                .takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
            val payerId = e.paidByMemberId?.takeIf { it in memberIdSet }
                ?: members.firstOrNull { it.isSelf }?.id
            if (payerId != null) {
                paidById[payerId] = (paidById[payerId] ?: 0.0) + converted
                paidCountById[payerId] = (paidCountById[payerId] ?: 0) + 1
            } else {
                unassignedHome += converted
            }

            if (members.isNotEmpty()) {
                val shares = computeSharesForExpense(e, members, homeCurrency, rates)
                shares.forEach { (mId, shareAmt) ->
                    owedById[mId] = (owedById[mId] ?: 0.0) + shareAmt
                    val catMap = catTotalsById[mId] ?: mutableMapOf()
                    catMap[e.category] = (catMap[e.category] ?: 0.0) + shareAmt
                    catTotalsById[mId] = catMap
                }
            }
        }

        val balances = members.map { m ->
            val paid = roundMinor(paidById[m.id] ?: 0.0, homeCurrency)
            val owed = roundMinor(owedById[m.id] ?: 0.0, homeCurrency)
            MemberBalance(
                member = m,
                totalPaidHome = paid,
                totalOwedHome = owed,
                netBalanceHome = roundMinor(paid - owed, homeCurrency),
                paidCount = paidCountById[m.id] ?: 0,
                categoryTotalsHome = (catTotalsById[m.id] ?: emptyMap()).toMap()
            )
        }

        val transfers = solveMinimalTransfers(balances, homeCurrency)

        return GroupExpenseReport(
            homeCurrency = homeCurrency,
            totalSpendHome = roundMinor(totalHome, homeCurrency),
            autoTollSpendHome = roundMinor(autoTollHome, homeCurrency),
            autoTollCount = autoTolls.size,
            expenseCount = expenses.size,
            avgPerDayHome = if (expenses.isEmpty()) 0.0 else totalHome / dayCount.toDouble(),
            dayCount = dayCount,
            categoryBreakdown = ExpenseCatalog.computeCategoryBreakdown(expenses, homeCurrency, rates),
            dayBreakdown = dayBreakdown,
            memberBalances = balances,
            transfers = transfers,
            unassignedSpendHome = roundMinor(unassignedHome, homeCurrency)
        )
    }

    /**
     * Greedy max-creditor <-> max-debtor solver producing at most N-1 settlement payments.
     */
    fun solveMinimalTransfers(
        balances: List<MemberBalance>,
        currencyCode: String
    ): List<SettlementTransfer> {
        if (balances.size < 2) return emptyList()
        val factor = minorUnitFactor(currencyCode)
        val creditors = mutableListOf<Pair<TripMemberEntity, Long>>()
        val debtors = mutableListOf<Pair<TripMemberEntity, Long>>()

        balances.forEach { b ->
            val minor = (b.netBalanceHome * factor).roundToLong()
            when {
                minor > 0L -> creditors.add(b.member to minor)
                minor < 0L -> debtors.add(b.member to -minor)
            }
        }

        val transfers = mutableListOf<SettlementTransfer>()
        while (creditors.isNotEmpty() && debtors.isNotEmpty()) {
            creditors.sortWith(compareByDescending<Pair<TripMemberEntity, Long>> { it.second }.thenBy { it.first.id })
            debtors.sortWith(compareByDescending<Pair<TripMemberEntity, Long>> { it.second }.thenBy { it.first.id })

            val (creditor, creditAmt) = creditors.removeAt(0)
            val (debtor, debtAmt) = debtors.removeAt(0)
            val settled = minOf(creditAmt, debtAmt)
            if (settled > 0L) {
                transfers.add(
                    SettlementTransfer(
                        fromMember = debtor,
                        toMember = creditor,
                        amountHome = settled / factor
                    )
                )
            }
            if (creditAmt > settled) creditors.add(creditor to (creditAmt - settled))
            if (debtAmt > settled) debtors.add(debtor to (debtAmt - settled))
        }
        return transfers
    }

    /**
     * Applies a bulk edit patch atomically to a list of expenses without mutating unrelated fields.
     */
    fun applyBulkPatch(
        targets: List<ExpenseEntity>,
        patch: BulkExpensePatch,
        maxDays: Int,
        rates: Map<String, CurrencyRateEntity>
    ): List<ExpenseEntity> {
        val safeMaxDays = maxDays.coerceAtLeast(1)
        return targets.map { orig ->
            var next = orig
            patch.newCategory?.takeIf { it.isNotBlank() }?.let {
                next = next.copy(category = it.trim())
            }
            patch.newDayIndex?.let { d ->
                next = next.copy(dayIndex = d.coerceIn(1, safeMaxDays))
            }
            patch.newCurrencyCode?.trim()?.uppercase(Locale.US)?.takeIf { it.length in 2..5 }?.let { newCode ->
                if (!newCode.equals(next.currencyCode, ignoreCase = true)) {
                    val newAmount = if (patch.convertAmountsOnCurrencyChange) {
                        roundMinor(ExpenseCatalog.convert(next.amount, next.currencyCode, newCode, rates), newCode)
                    } else {
                        next.amount
                    }
                    next = next.copy(amount = newAmount, currencyCode = newCode)
                }
            }
            if (patch.updatePayer) {
                next = next.copy(paidByMemberId = patch.newPaidByMemberId)
            }
            patch.newSplitMode?.let { mode ->
                next = next.copy(
                    splitMode = mode.name,
                    splitMemberIds = when {
                        mode == ExpenseSplitMode.PAYER_ONLY -> ""
                        patch.newSplitMemberIds != null -> encodeMemberIds(patch.newSplitMemberIds)
                        else -> next.splitMemberIds
                    },
                    splitSharesJson = if (mode != ExpenseSplitMode.CUSTOM) "" else next.splitSharesJson
                )
            }
            when (patch.tagAction) {
                BulkTagAction.KEEP -> Unit
                BulkTagAction.ADD -> next = next.copy(tags = ExpenseCatalog.mergeTags(next.tags, patch.tagsRaw))
                BulkTagAction.REPLACE -> next = next.copy(tags = ExpenseCatalog.normalizeTags(patch.tagsRaw).joinToString(","))
                BulkTagAction.CLEAR -> next = next.copy(tags = "")
            }
            next
        }
    }
}
