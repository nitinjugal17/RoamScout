package com.example

import com.example.data.expense.BulkExpensePatch
import com.example.data.expense.BulkTagAction
import com.example.data.expense.ExpenseCatalog
import com.example.data.expense.ExpenseEmailComposer
import com.example.data.expense.ExpenseSettlementEngine
import com.example.data.expense.ExpenseSplitMode
import com.example.data.local.ExpenseEntity
import com.example.data.local.TollCheckpointEntity
import com.example.data.local.TripEntity
import com.example.data.local.TripMemberEntity
import com.example.data.toll.TollTrackingEngine
import com.example.data.toll.VehicleClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RoamScoutEnhancedUnitTest {

    private val rates = ExpenseCatalog.rateMap(ExpenseCatalog.defaultCurrencies)

    // --- Toll Tracking Engine Tests ---

    @Test
    fun parseOsmTollFee_handlesCurrenciesClassesAndFree() {
        val usd = TollTrackingEngine.parseOsmTollFee(
            tags = mapOf("charge" to "5.50 USD"),
            fallbackCurrency = "USD",
            vehicleClass = VehicleClass.CAR
        )
        assertFalse(usd.isEstimated)
        assertEquals("USD", usd.currencyCode)
        assertEquals(5.50, usd.amount, 0.001)

        val inr = TollTrackingEngine.parseOsmTollFee(
            tags = mapOf("charge" to "₹120"),
            fallbackCurrency = "USD",
            vehicleClass = VehicleClass.CAR
        )
        assertFalse(inr.isEstimated)
        assertEquals("INR", inr.currencyCode)
        assertEquals(120.0, inr.amount, 0.001)

        val jpy = TollTrackingEngine.parseOsmTollFee(
            tags = mapOf("toll:fee" to "¥500"),
            fallbackCurrency = "USD",
            vehicleClass = VehicleClass.SUV_VAN
        )
        assertFalse(jpy.isEstimated)
        assertEquals("JPY", jpy.currencyCode)
        assertEquals(675.0, jpy.amount, 0.001)

        val multiClass = TollTrackingEngine.parseOsmTollFee(
            tags = mapOf("charge" to "motorcar: 6.00 EUR; motorcycle: 2.50 EUR"),
            fallbackCurrency = "USD",
            vehicleClass = VehicleClass.MOTORCYCLE
        )
        assertFalse(multiClass.isEstimated)
        assertEquals("EUR", multiClass.currencyCode)
        assertEquals(2.50, multiClass.amount, 0.001)

        val free = TollTrackingEngine.parseOsmTollFee(
            tags = mapOf("charge" to "free"),
            fallbackCurrency = "USD",
            vehicleClass = VehicleClass.CAR
        )
        assertFalse(free.isEstimated)
        assertEquals(0.0, free.amount, 0.001)

        val estimated = TollTrackingEngine.parseOsmTollFee(
            tags = mapOf("barrier" to "toll_booth"),
            fallbackCurrency = "EUR",
            vehicleClass = VehicleClass.CAR,
            fallbackUsdAmount = 4.0,
            rates = rates,
            lat = 48.85,
            lon = 2.35,
            tollType = "BRIDGE"
        )
        assertTrue(estimated.isEstimated)
        assertEquals("EUR", estimated.currencyCode)
        assertTrue(estimated.amount > 0.0)
    }

    @Test
    fun tollHysteresis_preventsDoubleChargeAndHonorsCooldown() {
        val engine = TollTrackingEngine(defaultTriggerRadiusMeters = 180f, cooldownMinutes = 15)
        val cp = TollCheckpointEntity(
            id = 10L,
            name = "Bay Bridge Toll",
            tollType = "BRIDGE",
            lat = 37.8240,
            lon = -122.3130,
            triggerRadiusMeters = 180f,
            feeAmount = 7.00,
            currencyCode = "USD",
            isEstimated = false,
            isAutoTrackEnabled = true
        )
        val t0 = 1_700_000_000_000L

        // Approach at ~1 km away
        val approach = engine.evaluateLocation(37.8330, -122.3130, 10f, t0, listOf(cp))
        assertEquals(1, approach.size)
        assertTrue(approach.first().isApproaching)
        assertFalse(approach.first().isCrossing)

        // Coarse cell fix inside radius must NOT cross
        val coarse = engine.evaluateLocation(37.8240, -122.3130, 250f, t0 + 5_000L, listOf(cp))
        assertTrue(coarse.isEmpty())

        // Precise GPS fix inside plaza triggers crossing once
        val cross1 = engine.evaluateLocation(37.8240, -122.3130, 8f, t0 + 10_000L, listOf(cp))
        assertEquals(1, cross1.size)
        assertTrue(cross1.first().isCrossing)

        // Stuck in toll traffic 30s later (same zone) -> NO duplicate
        val jitter = engine.evaluateLocation(37.8241, -122.3131, 8f, t0 + 40_000L, listOf(cp))
        assertTrue(jitter.isEmpty())

        // Exit & re-enter before cooldown (5 min later) -> STILL blocked by cooldown
        engine.evaluateLocation(37.8400, -122.3130, 8f, t0 + 120_000L, listOf(cp))
        val tooSoon = engine.evaluateLocation(37.8240, -122.3130, 8f, t0 + 300_000L, listOf(cp))
        assertTrue(tooSoon.isEmpty())

        // Exit & re-enter after cooldown (20 min later) -> triggers again!
        engine.evaluateLocation(37.8400, -122.3130, 8f, t0 + 900_000L, listOf(cp))
        val cross2 = engine.evaluateLocation(37.8240, -122.3130, 8f, t0 + 1_220_000L, listOf(cp))
        assertEquals(1, cross2.size)
        assertTrue(cross2.first().isCrossing)
    }

    @Test
    fun estimateRouteTolls_sumsOnlyCorridorCheckpoints() {
        val near = TollCheckpointEntity(id = 1, name = "Near Toll", lat = 35.650, lon = 139.700, feeAmount = 500.0, currencyCode = "JPY", isEstimated = false)
        val far = TollCheckpointEntity(id = 2, name = "Far Toll", lat = 35.900, lon = 139.900, feeAmount = 900.0, currencyCode = "JPY", isEstimated = true)
        val disabled = TollCheckpointEntity(id = 3, name = "Off Toll", lat = 35.651, lon = 139.701, feeAmount = 300.0, currencyCode = "JPY", isAutoTrackEnabled = false)
        val est = TollTrackingEngine.estimateRouteTolls(
            checkpoints = listOf(near, far, disabled),
            waypoints = listOf(35.650 to 139.700, 35.660 to 139.710),
            homeCurrencyCode = "USD",
            rates = rates
        )
        assertEquals(1, est.checkpointsAlongRoute.size)
        assertEquals(1, est.verifiedCount)
        assertEquals(0, est.estimatedCount)
        assertEquals(500.0 / 154.0, est.totalInHomeCurrency, 0.01)
    }

    @Test
    fun tollEvaluate_rejectsInvalidCoordinates() {
        val engine = TollTrackingEngine()
        val cp = TollCheckpointEntity(id = 1, name = "Bridge", lat = 37.8, lon = -122.3, feeAmount = 5.0)
        assertTrue(engine.evaluateLocation(Double.NaN, -122.3, 5f, 1000L, listOf(cp)).isEmpty())
        assertTrue(engine.evaluateLocation(99.0, -122.3, 5f, 1000L, listOf(cp)).isEmpty())
    }

    // --- Expense Settlement & Split Engine Tests ---

    @Test
    fun distributeProportionally_reconcilesMinorUnitRoundingDrift() {
        val sharesUsd = ExpenseSettlementEngine.distributeProportionally(
            totalHome = 100.0,
            currencyCode = "USD",
            weights = listOf(1L to 1.0, 2L to 1.0, 3L to 1.0)
        )
        assertEquals(100.0, sharesUsd.values.sum(), 0.0001)
        assertEquals(33.34, sharesUsd[1L] ?: 0.0, 0.0001)
        assertEquals(33.33, sharesUsd[2L] ?: 0.0, 0.0001)
        assertEquals(33.33, sharesUsd[3L] ?: 0.0, 0.0001)

        val sharesJpy = ExpenseSettlementEngine.distributeProportionally(
            totalHome = 1000.0,
            currencyCode = "JPY",
            weights = listOf(1L to 1.0, 2L to 1.0, 3L to 1.0)
        )
        assertEquals(1000.0, sharesJpy.values.sum(), 0.0001)
        assertEquals(334.0, sharesJpy[1L] ?: 0.0, 0.0001)
    }

    @Test
    fun buildReportAndTransfers_balancesConserveZero() {
        val alice = TripMemberEntity(id = 1, name = "Alice", email = "alice@example.com", isSelf = true)
        val bob = TripMemberEntity(id = 2, name = "Bob", email = "bob@example.com")
        val cara = TripMemberEntity(id = 3, name = "Cara", email = "cara@example.com")
        val expenses = listOf(
            ExpenseEntity(id = 1, title = "Hotel", category = "Lodging", amount = 300.0, currencyCode = "USD", dayIndex = 1, paidByMemberId = 1, splitMode = "EQUAL"),
            ExpenseEntity(id = 2, title = "Dinner", category = "Food & Dining", amount = 90.0, currencyCode = "USD", dayIndex = 1, paidByMemberId = 2, splitMode = "EQUAL"),
            ExpenseEntity(id = 3, title = "Toll: Bridge", category = "Tolls & Fees", amount = 30.0, currencyCode = "USD", dayIndex = 2, paidByMemberId = 1, splitMode = "EQUAL", isAutoGenerated = true),
            ExpenseEntity(id = 4, title = "Bob Coffee", category = "Food & Dining", amount = 10.0, currencyCode = "USD", dayIndex = 2, paidByMemberId = 2, splitMode = "PAYER_ONLY")
        )
        val report = ExpenseSettlementEngine.buildReport(expenses, listOf(alice, bob, cara), "USD", rates, tripDayCount = 2)
        assertEquals(430.0, report.totalSpendHome, 0.001)
        assertEquals(30.0, report.autoTollSpendHome, 0.001)
        assertEquals(1, report.autoTollCount)

        // Conservation: sum of net balances is 0
        val netSum = report.memberBalances.sumOf { it.netBalanceHome }
        assertTrue("Expected zero sum, got $netSum", abs(netSum) < 0.01)

        // Alice paid 330, owes 140 -> +190
        // Bob paid 100, owes 140 + 10 = 150 -> -50
        // Cara paid 0, owes 140 -> -140
        assertEquals(2, report.transfers.size)
        val transferSum = report.transfers.sumOf { it.amountHome }
        assertEquals(190.0, transferSum, 0.001)
        // Category breakdown sums strictly to 1.0
        assertEquals(1.0f, report.categoryBreakdown.sumOf { it.percentage.toDouble() }.toFloat(), 0.002f)
    }

    @Test
    fun applyBulkPatch_updatesSelectedFieldsAndTagsCleanly() {
        val items = listOf(
            ExpenseEntity(id = 1, title = "Coffee", category = "Food & Dining", amount = 10.0, currencyCode = "USD", dayIndex = 1, tags = "morning"),
            ExpenseEntity(id = 2, title = "Highway Fee", category = "Misc", amount = 20.0, currencyCode = "USD", dayIndex = 2, tags = "")
        )
        val patch = BulkExpensePatch(
            newCategory = "Tolls & Fees",
            newDayIndex = 99, // clamped to maxDays = 5
            newCurrencyCode = "EUR",
            convertAmountsOnCurrencyChange = true,
            updatePayer = true,
            newPaidByMemberId = 2L,
            newSplitMode = ExpenseSplitMode.EQUAL,
            newSplitMemberIds = listOf(1L, 2L),
            tagAction = BulkTagAction.ADD,
            tagsRaw = "business, Highway"
        )
        val updated = ExpenseSettlementEngine.applyBulkPatch(items, patch, maxDays = 5, rates = rates)
        assertEquals("Tolls & Fees", updated[0].category)
        assertEquals(5, updated[0].dayIndex)
        assertEquals("EUR", updated[0].currencyCode)
        assertEquals(9.20, updated[0].amount, 0.01)
        assertEquals(2L, updated[0].paidByMemberId)
        assertEquals("1,2", updated[0].splitMemberIds)
        assertEquals("morning,business,highway", updated[0].tags)

        val relabelOnly = ExpenseSettlementEngine.applyBulkPatch(
            items,
            BulkExpensePatch(newCurrencyCode = "EUR", convertAmountsOnCurrencyChange = false, tagAction = BulkTagAction.CLEAR),
            maxDays = 5,
            rates = rates
        )
        assertEquals(10.0, relabelOnly[0].amount, 0.001)
        assertEquals("EUR", relabelOnly[0].currencyCode)
        assertEquals("", relabelOnly[0].tags)
    }

    // --- Expense Email Composer Tests ---

    @Test
    fun emailComposer_escapesHtmlPreventsCsvFormulaInjectionAndSupportsUnicode() {
        assertEquals("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;", ExpenseEmailComposer.escapeHtml("<script>alert('x')</script>"))
        assertEquals("'=SUM(A1:A2)", ExpenseEmailComposer.escapeCsvField("=SUM(A1:A2)"))
        assertEquals("'+cmd", ExpenseEmailComposer.escapeCsvField("+cmd").replace("\"", ""))
        assertEquals("\"hello, \"\"world\"\"\"", ExpenseEmailComposer.escapeCsvField("hello, \"world\""))

        assertTrue(ExpenseEmailComposer.isValidEmail("traveler+trip@example.com"))
        assertFalse(ExpenseEmailComposer.isValidEmail("not-an-email"))

        val trip = TripEntity(id = 1, title = "東京 <Road Trip>", areaLabel = "Tokyo", startDateEpochDay = 20000L, dayCount = 3)
        val alice = TripMemberEntity(id = 1, tripId = 1, name = "Alice & Co", email = "alice@example.com", isSelf = true)
        val bob = TripMemberEntity(id = 2, tripId = 1, name = "田中", email = "tanaka@example.jp")
        val expenses = listOf(
            ExpenseEntity(id = 1, tripId = 1, title = "=EVIL() Toll", category = "Tolls & Fees", amount = 1500.0, currencyCode = "JPY", dayIndex = 1, paidByMemberId = 1, isAutoGenerated = true)
        )

        val groupDraft = ExpenseEmailComposer.composeDraft(trip, expenses, listOf(alice, bob), "USD", rates)
        assertEquals(listOf("alice@example.com", "tanaka@example.jp"), groupDraft.recipients)
        assertTrue(groupDraft.htmlBody.contains("&lt;Road Trip&gt;"))
        assertFalse(groupDraft.htmlBody.contains("<Road Trip>"))
        assertTrue(groupDraft.htmlBody.contains("Alice &amp; Co"))
        assertTrue(groupDraft.htmlBody.contains("田中"))
        assertTrue(groupDraft.csvBody.contains("'=EVIL() Toll"))
        assertTrue(groupDraft.plainTextBody.contains("[AUTO-TOLL]"))

        val individual = ExpenseEmailComposer.composeDraft(trip, expenses, listOf(alice, bob), "USD", rates, focusMember = bob)
        assertEquals(listOf("tanaka@example.jp"), individual.recipients)
        assertTrue(individual.plainTextBody.contains("YOUR SUMMARY (田中)"))
        assertTrue(individual.subject.contains("田中"))
    }
}
