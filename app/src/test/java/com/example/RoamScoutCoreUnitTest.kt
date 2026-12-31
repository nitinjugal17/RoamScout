package com.example

import com.example.data.expense.ExpenseCatalog
import com.example.data.local.CurrencyRateEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.ItineraryItemEntity
import com.example.data.local.PackingItemEntity
import com.example.data.local.PlaceEntity
import com.example.data.local.ReviewSnippetEntity
import com.example.data.local.TripEntity
import com.example.data.model.AppLanguageCatalog
import com.example.data.model.DistanceUnit
import com.example.data.model.FoodSpecsCatalog
import com.example.data.notes.TravelNoteCatalog
import com.example.data.packing.PackingCatalog
import com.example.data.remote.GoogleMapsIntentHelper
import com.example.data.remote.MenuAndReviewEnricher
import com.example.data.remote.WeatherClient
import com.example.ui.Formatters
import com.example.ui.components.DayPeriod
import com.example.ui.components.computeOverlapFixes
import com.example.ui.components.dayPeriodForMinute
import com.example.ui.components.selectStarterSpotsForDay
import com.example.ui.components.suggestTimeSlotForPlace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoamScoutCoreUnitTest {

    // --- Formatters ---
    @Test
    fun formatters_handleEdgeCasesAndUnits() {
        assertEquals("0 m", Formatters.distance(Double.NaN, DistanceUnit.KM))
        assertEquals("0 m", Formatters.distance(Double.POSITIVE_INFINITY, DistanceUnit.KM))
        assertEquals("0 m", Formatters.distance(-2.5, DistanceUnit.KM))
        assertEquals("500 m", Formatters.distance(0.5, DistanceUnit.KM))
        assertEquals("3.2 km", Formatters.distance(3.2, DistanceUnit.KM))
        assertEquals("1.0 mi", Formatters.distance(1.60934, DistanceUnit.MI))
        assertEquals("0 B", Formatters.bytes(-10L))
        assertEquals("2.0 KB", Formatters.bytes(2048L))
        assertEquals("12:00 AM", Formatters.formatMinuteOfDay(-5))
        assertEquals("11:59 PM", Formatters.formatMinuteOfDay(2000))
        assertEquals("1h 30m", Formatters.formatDuration(600, 690))
        assertEquals("1h before", Formatters.reminderLabel(60))
    }

    // --- ExpenseCatalog ---
    @Test
    fun expenseCatalog_formatsNegativesAndGuardsNonFinite() {
        val rates = ExpenseCatalog.rateMap(emptyList())
        assertEquals("-$5.00", ExpenseCatalog.formatMoney(-5.0, "USD", rates))
        assertEquals("$0.00", ExpenseCatalog.formatMoney(Double.NaN, "USD", rates))
        assertEquals("¥1,540", ExpenseCatalog.formatMoney(1540.0, "JPY", rates))
        assertEquals("CHF 12.50", ExpenseCatalog.formatMoney(12.5, "CHF", rates))
        assertEquals(0.0, ExpenseCatalog.convert(Double.NaN, "USD", "EUR", rates), 0.001)
        assertTrue(ExpenseCatalog.isKnownCurrency("EUR", rates))
        assertFalse(ExpenseCatalog.isKnownCurrency("ZZZ", rates))
    }

    @Test
    fun expenseCatalog_breakdownPreservesCustomCategoriesAndSumsToOne() {
        val rates = ExpenseCatalog.rateMap(emptyList())
        val items = listOf(
            ExpenseEntity(id = 1, title = "Dinner", category = "Food & Dining", amount = 50.0, currencyCode = "USD"),
            ExpenseEntity(id = 2, title = "SIM card", category = "Connectivity", amount = 50.0, currencyCode = "USD")
        )
        val breakdown = ExpenseCatalog.computeCategoryBreakdown(items, "USD", rates)
        assertEquals(2, breakdown.size)
        val pctSum = breakdown.sumOf { it.percentage.toDouble() }
        assertEquals(1.0, pctSum, 0.001)
    }

    // --- Unicode Collation & MenuAndReviewEnricher ---
    @Test
    fun normalizePlaceName_preservesNonLatinAndStripsLatinAccents() {
        assertEquals("cafe brulee", MenuAndReviewEnricher.normalizePlaceName("The Café Brûlée!"))
        val jp = MenuAndReviewEnricher.normalizePlaceName("東京ラーメン")
        assertTrue("Expected Japanese characters preserved, got: '$jp'", jp.isNotBlank() && jp.contains("東京"))
        val hi = MenuAndReviewEnricher.normalizePlaceName("ताज महल")
        assertTrue("Expected Devanagari preserved, got: '$hi'", hi.isNotBlank())
        assertTrue(MenuAndReviewEnricher.isRelevantToPlace("Best 東京ラーメン in Shibuya!", "東京ラーメン"))
    }

    @Test
    fun deduplicateReviews_keepsDistinctNonLatinReviews() {
        val r1 = ReviewSnippetEntity(placeId = "p1", sourceName = "Web", sourceUrl = "", text = "とても美味しいラーメンでスープが濃厚でした", rating = 5f, sentiment = 0.8f, sourceType = "WEB")
        val r2 = ReviewSnippetEntity(placeId = "p1", sourceName = "Web", sourceUrl = "", text = "行列が長いですが接客は丁寧でおすすめです", rating = 4f, sentiment = 0.5f, sourceType = "WEB")
        val r3 = ReviewSnippetEntity(placeId = "p1", sourceName = "Web", sourceUrl = "", text = "とても美味しいラーメンでスープが濃厚でした", rating = 5f, sentiment = 0.8f, sourceType = "WEB")
        val deduped = MenuAndReviewEnricher.deduplicateReviews(listOf(r1, r2, r3))
        assertEquals(2, deduped.size)
    }

    @Test
    fun decodeHtmlEntities_and_sentimentHandleBenignFoodWords() {
        assertEquals("Joe’s Café — \"Best\" & <Fresh>", MenuAndReviewEnricher.decodeHtmlEntities("Joe&rsquo;s Caf&#233; &mdash; &quot;Best&quot; &amp; &lt;Fresh&gt;"))
        assertTrue("Cold brew should not score negative", MenuAndReviewEnricher.estimateSentiment("Their cold brew is refreshing.") >= 0f)
        assertTrue("Not bad should score positive", MenuAndReviewEnricher.estimateSentiment("Honestly not bad at all!") > 0f)
    }

    @Test
    fun parseDuckDuckGoLite_pairsRowsSafelyWhenSnippetMissing() {
        val html = """
            <tr><td><a class="result-link" href="https://example.com/nosnippet">No Snippet Result</a></td></tr>
            <tr><td><a class="result-link" href="https://www.yelp.com/biz/bistro-luna">Bistro Luna Yelp</a></td></tr>
            <tr><td class="result-snippet">Amazing fresh pasta and warm hospitality at Bistro Luna every single night.</td></tr>
        """.trimIndent()
        val results = MenuAndReviewEnricher.parseDuckDuckGoLite(html, "Bistro Luna")
        assertEquals(1, results.size)
        assertEquals("Yelp", results[0].sourceName)
        assertEquals("YELP", results[0].sourceType)
        assertTrue(results[0].text.contains("fresh pasta"))
    }

    @Test
    fun mineDishesFromReviews_preservesMentionCountsAcrossReviews() {
        val revs = listOf(
            ReviewSnippetEntity(placeId = "p1", sourceName = "Google", sourceUrl = "", text = "The ramen here is unforgettable.", rating = 5f, sentiment = 0.8f, sourceType = "GOOGLE"),
            ReviewSnippetEntity(placeId = "p1", sourceName = "Reddit", sourceUrl = "", text = "Order the tonkotsu ramen and gyoza.", rating = null, sentiment = 0.5f, sourceType = "REDDIT")
        )
        val mined = MenuAndReviewEnricher.mineDishesFromReviews(revs, "FOOD", emptySet())
        val names = mined.map { it.name }
        assertTrue("Expected Ramen kept from review 1", names.contains("Ramen"))
        assertTrue("Expected Tonkotsu Ramen kept from review 2", names.contains("Tonkotsu Ramen"))
        assertTrue("Expected Gyoza kept from review 2", names.contains("Gyoza"))
    }

    // --- Word-boundary Allergen Matching ---
    @Test
    fun matchesAvoidTag_usesWordBoundaries() {
        assertFalse(FoodSpecsCatalog.matchesAvoidTag("Crispy roasted eggplant with garlic", "No Eggs"))
        assertFalse(FoodSpecsCatalog.matchesAvoidTag("Veggie bowl with avocado", "No Eggs"))
        assertTrue(FoodSpecsCatalog.matchesAvoidTag("Soft boiled egg ramen", "No Eggs"))
        assertFalse(FoodSpecsCatalog.matchesAvoidTag("Glazed vanilla donut and coconut milk", "No Nuts"))
        assertTrue(FoodSpecsCatalog.matchesAvoidTag("Pad Thai with crushed peanut", "No Nuts"))
    }

    // --- GoogleMapsIntentHelper ---
    @Test
    fun parseTextForLocation_handlesNullIslandGeoAndFormats() {
        val geoZero = GoogleMapsIntentHelper.parseTextForLocation("geo:0,0?q=37.7749,-122.4194(Blue+Bottle+Coffee)")
        assertNotNull(geoZero)
        assertEquals(37.7749, geoZero!!.lat!!, 0.0001)
        assertEquals(-122.4194, geoZero.lon!!, 0.0001)
        assertEquals("Blue Bottle Coffee", geoZero.queryLabel)

        val bang = GoogleMapsIntentHelper.parseTextForLocation("https://www.google.com/maps/place/Senso-ji/@35.7,139.7,15z/data=!3d35.7148!4d139.7967")
        assertNotNull(bang)
        assertEquals(35.7148, bang!!.lat!!, 0.0001)
        assertEquals("Senso-ji", bang.queryLabel)

        assertNull(GoogleMapsIntentHelper.parseTextForLocation("geo:999.0,999.0"))
    }

    // --- AppLanguageCatalog & WeatherClient & TravelNoteCatalog ---
    @Test
    fun languageWeatherAndNotesHelpers_behaveCorrectly() {
        val resolved = AppLanguageCatalog.resolveCode("system")
        assertTrue("Expected ISO code, got $resolved", resolved.isNotBlank() && resolved != "system")
        assertEquals("ja", AppLanguageCatalog.resolveCode("ja_JP"))
        assertEquals("en", AppLanguageCatalog.resolveCode("en-US"))

        assertEquals("--°", WeatherClient.formatTemp(Double.NaN, false))
        assertEquals("68°", WeatherClient.formatTemp(20.0, true))
        assertEquals("Clear Sky", WeatherClient.describeWmoCode(0))
        assertTrue(WeatherClient.isOutdoorIdeal(0, 10, 12.0, 22.0))
        assertFalse(WeatherClient.isOutdoorIdeal(95, 80, 45.0, 22.0))

        assertTrue(TravelNoteCatalog.isDialablePhone("+1 (415) 555-0199"))
        assertTrue(TravelNoteCatalog.isDialablePhone("112"))
        assertFalse(TravelNoteCatalog.isDialablePhone("ABC-123-PNR"))
    }

    // --- Packing & Itinerary Organizers ---
    @Test
    fun packingAndItineraryOrganizers_workCleanly() {
        val existing = listOf(PackingItemEntity(tripId = 1, category = "Tech & Gear", name = "Spare charging cable"))
        val sugs = PackingCatalog.generateSmartSuggestions(
            trip = TripEntity(id = 1, title = "Trip", areaLabel = "SF", startDateEpochDay = 100L, dayCount = 4),
            itineraryItems = emptyList(),
            existingItems = existing,
            hasOfflineMapCached = false
        )
        assertFalse(sugs.any { it.name == "Spare charging cable" })

        val items = listOf(
            ItineraryItemEntity(id = 1, tripId = 1, dayIndex = 1, title = "A", category = "TOURIST", startMinuteOfDay = 600, endMinuteOfDay = 720),
            ItineraryItemEntity(id = 2, tripId = 1, dayIndex = 1, title = "B", category = "FOOD", startMinuteOfDay = 690, endMinuteOfDay = 750)
        )
        val fixes = computeOverlapFixes(items)
        assertEquals(listOf(2L to 45), fixes)
        assertEquals(DayPeriod.MORNING, dayPeriodForMinute(600))
        assertEquals(DayPeriod.AFTERNOON, dayPeriodForMinute(800))
        assertEquals(DayPeriod.EVENING, dayPeriodForMinute(1100))

        val (start, end) = suggestTimeSlotForPlace(items, "FOOD")
        assertTrue(end > start)

        val places = listOf(
            PlaceEntity("p1", "Museum", "TOURIST", "Museum", 0.0, 0.0, 1.0, "", "", "", "", "", "", "", 4.8f, 0, 0, "", isSaved = true),
            PlaceEntity("p2", "Ramen", "FOOD", "Restaurant", 0.0, 0.0, 1.0, "", "", "", "", "", "", "", 4.7f, 0, 0, "", isSaved = true),
            PlaceEntity("p3", "Park", "TOURIST", "Park", 0.0, 0.0, 1.0, "", "", "", "", "", "", "", 4.5f, 0, 0, "", isSaved = true)
        )
        assertEquals(3, selectStarterSpotsForDay(places).size)
    }
}
