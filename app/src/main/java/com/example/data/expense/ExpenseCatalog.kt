package com.example.data.expense

import com.example.data.local.CurrencyRateEntity
import com.example.data.local.ExpenseEntity
import java.util.Locale

data class CategorySpendSummary(
    val category: String,
    val totalInHome: Double,
    val percentage: Float,
    val count: Int
)

object ExpenseCatalog {

    val categories: List<String> = listOf(
        "Food & Dining",
        "Sightseeing",
        "Transport",
        "Tolls & Fees",
        "Lodging",
        "Shopping",
        "Misc"
    )

    val memberPaletteHex: List<String> = listOf(
        "#0B5D56",
        "#E06D2F",
        "#1E3F4B",
        "#6A1B9A",
        "#2E7D32",
        "#C62828",
        "#0277BD",
        "#EF6C00"
    )

    fun normalizeTags(raw: String): List<String> =
        raw.split(",", ";")
            .map { it.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), "-") }
            .filter { it.isNotBlank() }
            .distinct()

    fun mergeTags(existing: String, addRaw: String): String =
        (normalizeTags(existing) + normalizeTags(addRaw)).distinct().joinToString(",")

    private val zeroDecimalCurrencies = setOf("JPY", "KRW", "VND", "IDR", "CLP")

    val defaultCurrencies: List<CurrencyRateEntity> = listOf(
        CurrencyRateEntity(code = "USD", name = "US Dollar", symbol = "$", unitsPerUsd = 1.0),
        CurrencyRateEntity(code = "EUR", name = "Euro", symbol = "€", unitsPerUsd = 0.92),
        CurrencyRateEntity(code = "GBP", name = "British Pound", symbol = "£", unitsPerUsd = 0.79),
        CurrencyRateEntity(code = "JPY", name = "Japanese Yen", symbol = "¥", unitsPerUsd = 154.0),
        CurrencyRateEntity(code = "INR", name = "Indian Rupee", symbol = "₹", unitsPerUsd = 84.5),
        CurrencyRateEntity(code = "AUD", name = "Australian Dollar", symbol = "A$", unitsPerUsd = 1.54),
        CurrencyRateEntity(code = "CAD", name = "Canadian Dollar", symbol = "C$", unitsPerUsd = 1.40),
        CurrencyRateEntity(code = "CHF", name = "Swiss Franc", symbol = "CHF", unitsPerUsd = 0.88),
        CurrencyRateEntity(code = "SGD", name = "Singapore Dollar", symbol = "S$", unitsPerUsd = 1.34),
        CurrencyRateEntity(code = "THB", name = "Thai Baht", symbol = "฿", unitsPerUsd = 34.8),
        CurrencyRateEntity(code = "KRW", name = "South Korean Won", symbol = "₩", unitsPerUsd = 1390.0),
        CurrencyRateEntity(code = "MXN", name = "Mexican Peso", symbol = "MX$", unitsPerUsd = 20.2)
    )

    fun rateMap(rates: List<CurrencyRateEntity>): Map<String, CurrencyRateEntity> {
        val base = defaultCurrencies.associateBy { it.code }.toMutableMap()
        rates.forEach { base[it.code.uppercase(Locale.US)] = it }
        return base
    }

    fun isKnownCurrency(code: String, rates: Map<String, CurrencyRateEntity>): Boolean {
        val normalized = code.trim().uppercase(Locale.US)
        return (rates[normalized]?.unitsPerUsd ?: 0.0).let { it.isFinite() && it > 0.0 }
    }

    /**
     * Converts [amount] from [fromCode] to [toCode] using locally stored USD-anchored rates.
     */
    fun convert(
        amount: Double,
        fromCode: String,
        toCode: String,
        rates: Map<String, CurrencyRateEntity>
    ): Double {
        if (!amount.isFinite()) return 0.0
        val from = fromCode.trim().uppercase(Locale.US)
        val to = toCode.trim().uppercase(Locale.US)
        if (from == to) return amount
        val fromRate = rates[from]?.unitsPerUsd?.takeIf { it.isFinite() && it > 0.0 } ?: return amount
        val toRate = rates[to]?.unitsPerUsd?.takeIf { it.isFinite() && it > 0.0 } ?: return amount
        val converted = (amount / fromRate) * toRate
        return if (converted.isFinite()) converted else 0.0
    }

    fun formatMoney(
        amount: Double,
        currencyCode: String,
        rates: Map<String, CurrencyRateEntity>
    ): String {
        val safeAmount = if (amount.isFinite()) amount else 0.0
        val isNegative = safeAmount < -0.0001
        val absAmount = kotlin.math.abs(safeAmount)
        val code = currencyCode.trim().uppercase(Locale.US)
        val symbol = rates[code]?.symbol ?: code
        val pattern = if (code in zeroDecimalCurrencies) "%,.0f" else "%,.2f"
        val formattedNumber = String.format(Locale.US, pattern, absAmount)
        val needsSpace = symbol.length > 2
        val core = if (needsSpace) "$symbol $formattedNumber" else "$symbol$formattedNumber"
        return if (isNegative) "-$core" else core
    }

    fun formatRatePreview(rate: Double): String {
        if (!rate.isFinite() || rate <= 0.0) return "0"
        return when {
            rate >= 100.0 -> String.format(Locale.US, "%.1f", rate)
            rate >= 10.0 -> String.format(Locale.US, "%.2f", rate)
            else -> String.format(Locale.US, "%.4f", rate).trimEnd('0').trimEnd('.')
        }
    }

    fun computeCategoryBreakdown(
        expenses: List<ExpenseEntity>,
        homeCurrency: String,
        rates: Map<String, CurrencyRateEntity>
    ): List<CategorySpendSummary> {
        if (expenses.isEmpty()) return emptyList()
        val totalsByCat = mutableMapOf<String, Double>()
        val countsByCat = mutableMapOf<String, Int>()
        var grandTotal = 0.0
        expenses.forEach { expense ->
            val catKey = expense.category.trim().ifBlank { "Misc" }
            val converted = convert(expense.amount, expense.currencyCode, homeCurrency, rates).coerceAtLeast(0.0)
            totalsByCat[catKey] = (totalsByCat[catKey] ?: 0.0) + converted
            countsByCat[catKey] = (countsByCat[catKey] ?: 0) + 1
            grandTotal += converted
        }
        val orderedKeys = (categories + totalsByCat.keys.filter { it !in categories }.sortedBy { it.lowercase(Locale.ROOT) }).distinct()
        return orderedKeys
            .mapNotNull { cat ->
                val total = totalsByCat[cat] ?: return@mapNotNull null
                val pct = if (grandTotal > 0.0) (total / grandTotal).toFloat().coerceIn(0f, 1f) else 0f
                CategorySpendSummary(
                    category = cat,
                    totalInHome = total,
                    percentage = pct,
                    count = countsByCat[cat] ?: 0
                )
            }
            .sortedWith(compareByDescending<CategorySpendSummary> { it.totalInHome }.thenBy { it.category.lowercase(Locale.ROOT) })
    }
}
