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
        "Lodging",
        "Shopping",
        "Misc"
    )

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

    /**
     * Converts [amount] from [fromCode] to [toCode] using locally stored USD-anchored rates.
     */
    fun convert(
        amount: Double,
        fromCode: String,
        toCode: String,
        rates: Map<String, CurrencyRateEntity>
    ): Double {
        val from = fromCode.uppercase(Locale.US)
        val to = toCode.uppercase(Locale.US)
        if (from == to) return amount
        val fromRate = rates[from]?.unitsPerUsd?.takeIf { it > 0.0 } ?: return amount
        val toRate = rates[to]?.unitsPerUsd?.takeIf { it > 0.0 } ?: return amount
        return (amount / fromRate) * toRate
    }

    fun formatMoney(
        amount: Double,
        currencyCode: String,
        rates: Map<String, CurrencyRateEntity>
    ): String {
        val code = currencyCode.uppercase(Locale.US)
        val symbol = rates[code]?.symbol ?: code
        val pattern = if (code in zeroDecimalCurrencies) "%,.0f" else "%,.2f"
        val formattedNumber = String.format(Locale.US, pattern, amount)
        val needsSpace = symbol.length > 2
        return if (needsSpace) "$symbol $formattedNumber" else "$symbol$formattedNumber"
    }

    fun formatRatePreview(rate: Double): String {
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
            val converted = convert(expense.amount, expense.currencyCode, homeCurrency, rates)
            totalsByCat[expense.category] = (totalsByCat[expense.category] ?: 0.0) + converted
            countsByCat[expense.category] = (countsByCat[expense.category] ?: 0) + 1
            grandTotal += converted
        }
        return categories
            .mapNotNull { cat ->
                val total = totalsByCat[cat] ?: return@mapNotNull null
                val pct = if (grandTotal > 0.0) (total / grandTotal).toFloat() else 0f
                CategorySpendSummary(
                    category = cat,
                    totalInHome = total,
                    percentage = pct,
                    count = countsByCat[cat] ?: 0
                )
            }
            .sortedByDescending { it.totalInHome }
    }
}
