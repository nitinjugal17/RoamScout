package com.example

import com.example.data.expense.ExpenseCatalog
import com.example.data.expense.ExpenseEmailComposer
import com.example.data.local.ExpenseEntity
import com.example.data.local.TollCheckpointEntity
import com.example.data.local.TripEntity
import com.example.data.local.TripMemberEntity
import com.example.data.reminder.ItineraryReminderScheduler
import com.example.data.remote.GoogleMapsIntentHelper
import com.example.data.remote.ObscuraRunner
import com.example.data.toll.TollTrackingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RoamScoutSecurityAndReliabilityTest {

    @Test
    fun googleMapsRedirectAllowlist_blocksSsrfAndOpenRedirects() {
        assertTrue(GoogleMapsIntentHelper.isAllowedMapsRedirectUrl("https://maps.app.goo.gl/abc123"))
        assertTrue(GoogleMapsIntentHelper.isAllowedMapsRedirectUrl("https://goo.gl/maps/xyz789"))
        assertTrue(GoogleMapsIntentHelper.isAllowedMapsRedirectUrl("https://www.google.com/maps/place/Tokyo/@35.6,139.7"))
        assertTrue(GoogleMapsIntentHelper.isAllowedMapsRedirectUrl("https://maps.google.co.jp/?q=35.65,139.70"))

        // Must reject SSRF bypasses, non-HTTPS schemes, and non-Maps Google paths
        assertFalse(GoogleMapsIntentHelper.isAllowedMapsRedirectUrl("https://evil.example/?x=goo.gl"))
        assertFalse(GoogleMapsIntentHelper.isAllowedMapsRedirectUrl("https://evil.example/google.com/maps"))
        assertFalse(GoogleMapsIntentHelper.isAllowedMapsRedirectUrl("http://maps.app.goo.gl/abc123"))
        assertFalse(GoogleMapsIntentHelper.isAllowedMapsRedirectUrl("https://goo.gl/evil"))
        assertFalse(GoogleMapsIntentHelper.isAllowedMapsRedirectUrl("https://www.google.com/search?q=maps"))
        assertFalse(GoogleMapsIntentHelper.isAllowedMapsRedirectUrl("https://maps.google.com.evil.example/"))
        assertFalse(GoogleMapsIntentHelper.isAllowedMapsRedirectUrl("javascript:alert(1)"))
    }

    @Test
    fun remoteEndpointValidation_enforcesHttpsOrLoopbackHttp() {
        assertNull(ObscuraRunner.validateRemoteEndpoint("https://obscura.example.com:8443"))
        assertNull(ObscuraRunner.validateRemoteEndpoint("wss://cdp.example.com/session"))
        assertNull(ObscuraRunner.validateRemoteEndpoint("http://127.0.0.1:11434"))
        assertNull(ObscuraRunner.validateRemoteEndpoint("http://localhost:3000"))
        assertNull(ObscuraRunner.validateRemoteEndpoint("http://10.0.2.2:11434"))
        assertNull(ObscuraRunner.validateRemoteEndpoint("ws://127.0.0.1:9222"))

        assertNotNull(ObscuraRunner.validateRemoteEndpoint("http://192.168.1.50:3000"))
        assertNotNull(ObscuraRunner.validateRemoteEndpoint("ws://example.com:9222"))
        assertNotNull(ObscuraRunner.validateRemoteEndpoint("ftp://127.0.0.1:21"))
        assertNotNull(ObscuraRunner.validateRemoteEndpoint("   "))
    }

    @Test
    fun obscuraCharsetSniff_respectsHeaderAndMetaFallback() {
        val sampleHtml = """<html><head><meta charset="Shift_JIS"></head><body>Ramen</body></html>""".toByteArray(Charsets.ISO_8859_1)
        assertEquals("EUC-JP", ObscuraRunner.sniffCharsetName("text/html; charset=EUC-JP", sampleHtml))
        assertEquals("Shift_JIS", ObscuraRunner.sniffCharsetName("text/html", sampleHtml))
        assertEquals("UTF-8", ObscuraRunner.sniffCharsetName(null, "<html>no charset</html>".toByteArray()))
        assertEquals("UTF-8", ObscuraRunner.sniffCharsetName("text/html; charset=NOT_A_REAL_CHARSET", "<html></html>".toByteArray()))
    }

    @Test
    fun reminderTriggerMillis_computesLocalDayAndLeadOffset() {
        val prevTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val epochDay = 20_500L
            val trigger = ItineraryReminderScheduler.computeTriggerMillis(
                startDateEpochDay = epochDay,
                dayIndex = 3,
                startMinuteOfDay = 10 * 60 + 30, // 10:30 AM
                minutesBefore = 45 // 09:45 AM
            )
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = trigger }
            assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
            assertEquals(45, cal.get(Calendar.MINUTE))
            val expectedBase = (epochDay + 2L) * 86_400_000L
            assertEquals(expectedBase + (9 * 60 + 45) * 60_000L, trigger)
        } finally {
            TimeZone.setDefault(prevTz)
        }
    }

    @Test
    fun expenseEmailComposer_escapesHtmlAndIgnoresInvalidEmails() {
        val trip = TripEntity(id = 1L, title = "Kyoto <Trip>", areaLabel = "Kyoto", startDateEpochDay = 20_000L, dayCount = 2)
        val alice = TripMemberEntity(id = 10L, tripId = 1L, name = "Alice", email = "alice@example.com", role = "Organizer", colorHex = "#0B5D56", defaultShareWeight = 1.0, isSelf = true)
        val bad = TripMemberEntity(id = 11L, tripId = 1L, name = "Bob", email = "not-an-email", role = "Traveler", colorHex = "#1565C0", defaultShareWeight = 1.0, isSelf = false)
        val exp = ExpenseEntity(
            id = 1L,
            tripId = 1L,
            title = "<script>alert('x')</script> Ramen",
            category = "Food",
            amount = 1500.0,
            currencyCode = "JPY",
            dayIndex = 1,
            notes = "",
            paidByMemberId = 10L
        )
        val rates = ExpenseCatalog.rateMap(ExpenseCatalog.defaultCurrencies)
        val draft = ExpenseEmailComposer.composeDraft(
            trip = trip,
            expenses = listOf(exp),
            members = listOf(alice, bad),
            homeCurrency = "JPY",
            rates = rates,
            customRecipients = listOf("good@company.org", "bad@")
        )
        assertFalse(draft.htmlBody.contains("<script>"))
        assertTrue(draft.htmlBody.contains("&lt;script&gt;"))
        assertEquals(listOf("good@company.org"), draft.recipients)
    }

    @Test
    fun routeTollEstimate_filtersCorridorAndDisabledCheckpoints() {
        val rates = ExpenseCatalog.rateMap(ExpenseCatalog.defaultCurrencies)
        val nearVerified = TollCheckpointEntity(
            id = 1L, tripId = 1L, osmId = "n1", name = "Bridge North", tollType = "BRIDGE",
            lat = 35.6500, lon = 139.7000, triggerRadiusMeters = 180f, feeAmount = 500.0,
            currencyCode = "JPY", vehicleClass = "CAR", isEstimated = false, isAutoTrackEnabled = true
        )
        val nearDisabled = nearVerified.copy(id = 2L, osmId = "n2", name = "Disabled Booth", isAutoTrackEnabled = false)
        val nearEstimated = nearVerified.copy(id = 3L, osmId = "n3", name = "South Gantry", lat = 35.6530, lon = 139.7020, feeAmount = 300.0, isEstimated = true)
        val farAway = nearVerified.copy(id = 4L, osmId = "n4", name = "Far Highway", lat = 36.1000, lon = 140.2000, feeAmount = 900.0)

        val est = TollTrackingEngine.estimateRouteTolls(
            checkpoints = listOf(nearVerified, nearDisabled, nearEstimated, farAway),
            waypoints = listOf(35.6505 to 139.7005),
            homeCurrencyCode = "JPY",
            rates = rates,
            corridorRadiusKm = 1.0
        )
        assertEquals(2, est.checkpointsAlongRoute.size)
        assertEquals(1, est.verifiedCount)
        assertEquals(1, est.estimatedCount)
        assertEquals(800.0, est.totalInHomeCurrency, 0.01)
    }

    @Test
    fun junkMenuFilter_blocksEcommerceCartAndQuantityNoise() {
        assertTrue(com.example.data.remote.MenuAndReviewEnricher.isJunkMenuLine("0 Online store stock: 1 2 3 4 5 6 7 8 9 10 Add to cart"))
        assertTrue(com.example.data.remote.MenuAndReviewEnricher.isJunkMenuLine("Whole Beans / 250g Add to Cart"))
        assertTrue(com.example.data.remote.MenuAndReviewEnricher.isJunkMenuLine("Quantity 1 2 3 4 5"))
        assertFalse(com.example.data.remote.MenuAndReviewEnricher.isJunkMenuLine("Tonkotsu Ramen"))
        assertFalse(com.example.data.remote.MenuAndReviewEnricher.isJunkMenuLine("Matcha Latte"))
    }

    @Test
    fun travelPlatformCatalog_buildsOtaLinksAndFlagsBotProtectedHosts() {
        val stayLinks = com.example.data.remote.TravelPlatformCatalog.linksForPlace(
            placeName = "Taj Palace Hotel",
            cityLabel = "Mumbai, India",
            category = "STAY",
            subType = "Hotel",
            lat = 18.9217,
            lon = 72.8332
        )
        val ids = stayLinks.map { it.id }
        assertTrue(ids.containsAll(listOf("booking", "agoda", "makemytrip", "goibibo", "expedia", "tripadvisor")))
        assertTrue(com.example.data.remote.TravelPlatformCatalog.isLikelyBotProtectedHost("https://www.makemytrip.com/hotels/"))
        assertTrue(com.example.data.remote.TravelPlatformCatalog.isLikelyBotProtectedHost("https://www.agoda.com/search"))
        assertTrue(com.example.data.remote.TravelPlatformCatalog.isLikelyBotProtectedHost("https://www.booking.com/hotel/"))
        assertFalse(com.example.data.remote.TravelPlatformCatalog.isLikelyBotProtectedHost("https://en.wikipedia.org/wiki/Tokyo"))

        assertEquals("MakeMyTrip" to "OTA", com.example.data.remote.MenuAndReviewEnricher.detectSourceLabel("https://www.makemytrip.com/hotels/x"))
        assertEquals("Agoda" to "OTA", com.example.data.remote.MenuAndReviewEnricher.detectSourceLabel("https://www.agoda.com/en-in/x"))
        assertEquals("Booking.com" to "OTA", com.example.data.remote.MenuAndReviewEnricher.detectSourceLabel("https://www.booking.com/hotel/jp/x.html"))
        assertEquals("Goibibo" to "OTA", com.example.data.remote.MenuAndReviewEnricher.detectSourceLabel("https://www.goibibo.com/hotels/x"))
    }

    @Test
    fun obscuraAntiBotDetection_flagsChallengesAndAllowsNormalPages() {
        assertTrue(com.example.data.remote.MenuAndReviewEnricher.detectAntiBotChallenge("<html>anomaly-modal captcha</html>", 202))
        assertTrue(com.example.data.remote.MenuAndReviewEnricher.detectAntiBotChallenge("<html><head><title>Captcha</title></head></html>", 200))
        assertTrue(com.example.data.remote.MenuAndReviewEnricher.detectAntiBotChallenge("<html>Checking your browser before accessing</html>", 200))
        assertTrue(com.example.data.remote.MenuAndReviewEnricher.detectAntiBotChallenge("Access Denied", 403))
        assertFalse(com.example.data.remote.MenuAndReviewEnricher.detectAntiBotChallenge("<html><body><h1>Great Ramen Menu</h1><p>Tonkotsu Ramen $14</p></body></html>", 200))
    }

    @Test
    fun metaDescriptionAndDiningPlatforms_extractAndMapCorrectly() {
        val html = """<html><head><meta name="description" content="A luxury 5-star business hotel in Electronics City, Bengaluru with dining and spa."></head></html>"""
        assertEquals(
            "A luxury 5-star business hotel in Electronics City, Bengaluru with dining and spa.",
            com.example.data.remote.MenuAndReviewEnricher.extractMetaDescription(html)
        )
        val foodLinks = com.example.data.remote.TravelPlatformCatalog.linksForPlace(
            placeName = "Sri Vishnu Grand",
            cityLabel = "Bengaluru, India",
            category = "FOOD",
            subType = "Restaurant"
        )
        val foodIds = foodLinks.map { it.id }
        assertTrue(foodIds.containsAll(listOf("google_reviews", "zomato", "swiggy", "eazydiner", "justdial")))
        assertEquals("Swiggy Dineout" to "WEB", com.example.data.remote.MenuAndReviewEnricher.detectSourceLabel("https://www.swiggy.com/search?query=x"))
        assertEquals("EazyDiner" to "WEB", com.example.data.remote.MenuAndReviewEnricher.detectSourceLabel("https://www.eazydiner.com/search?q=x"))
        assertEquals("Justdial" to "WEB", com.example.data.remote.MenuAndReviewEnricher.detectSourceLabel("https://www.justdial.com/search?q=x"))
        assertEquals("https://theoterra.com/", ObscuraRunner.rootOriginOf("https://theoterra.com/theoterra-bengaluru"))
        assertEquals("https://example.com:8443/", ObscuraRunner.rootOriginOf("https://example.com:8443/old/menu?v=1"))
        assertNull(ObscuraRunner.rootOriginOf("https://theoterra.com/"))
        assertNull(ObscuraRunner.rootOriginOf("https://theoterra.com"))
    }

    @Test
    fun networkMonitorEvaluation_handlesBlockedAndValidatedStatesAccurately() {
        val onlineWifi = com.example.data.remote.NetworkMonitor.evaluateConnectivity(
            hasInternet = true, isValidated = true, isNotMetered = true,
            isWifi = true, isCellular = false, isEthernet = false, isVpn = false, isBlocked = false
        )
        assertTrue(onlineWifi.isConnected)
        assertFalse(onlineWifi.isMetered)
        assertEquals("Wi-Fi", onlineWifi.transportType)

        val blockedWifi = com.example.data.remote.NetworkMonitor.evaluateConnectivity(
            hasInternet = true, isValidated = true, isNotMetered = true,
            isWifi = true, isCellular = false, isEthernet = false, isVpn = false, isBlocked = true
        )
        assertFalse(blockedWifi.isConnected)
        assertEquals("None", blockedWifi.transportType)

        val unvalidatedPortal = com.example.data.remote.NetworkMonitor.evaluateConnectivity(
            hasInternet = true, isValidated = false, isNotMetered = true,
            isWifi = true, isCellular = false, isEthernet = false, isVpn = false, isBlocked = false
        )
        assertFalse(unvalidatedPortal.isConnected)
        assertEquals("None", unvalidatedPortal.transportType)

        val meteredCell = com.example.data.remote.NetworkMonitor.evaluateConnectivity(
            hasInternet = true, isValidated = true, isNotMetered = false,
            isWifi = false, isCellular = true, isEthernet = false, isVpn = false, isBlocked = false
        )
        assertTrue(meteredCell.isConnected)
        assertTrue(meteredCell.isMetered)
        assertEquals("Cellular", meteredCell.transportType)
    }

    @Test
    fun extractStarRating_ignoresHotelClassAndParsesGuestRatings() {
        assertNull(com.example.data.remote.MenuAndReviewEnricher.extractStarRating("A luxury 5 star hotel in Electronic City Phase 1."))
        assertNull(com.example.data.remote.MenuAndReviewEnricher.extractStarRating("Book rooms in a 4-star resort near the beach."))
        assertNull(com.example.data.remote.MenuAndReviewEnricher.extractStarRating("5-star property with pool and spa"))
        assertEquals(4.6f, com.example.data.remote.MenuAndReviewEnricher.extractStarRating("Guests rated this 4.6/5 for cleanliness") ?: 0f, 0.01f)
        assertEquals(4.5f, com.example.data.remote.MenuAndReviewEnricher.extractStarRating("Awesome ramen, 4.5 stars!") ?: 0f, 0.01f)
        assertEquals(4.8f, com.example.data.remote.MenuAndReviewEnricher.extractStarRating("Rated 4.8 out of 5 by visitors") ?: 0f, 0.01f)
    }

    @Test
    fun liveRadarGeometry_computesBearingsAndProjectsNormalizedCoordinates() {
        val north = com.example.ui.components.LiveRadarGeometry.computeBearingDeg(12.85, 77.66, 12.86, 77.66)
        val east = com.example.ui.components.LiveRadarGeometry.computeBearingDeg(12.85, 77.66, 12.85, 77.67)
        val south = com.example.ui.components.LiveRadarGeometry.computeBearingDeg(12.85, 77.66, 12.84, 77.66)
        assertEquals(0.0, north, 1.0)
        assertEquals(90.0, east, 1.0)
        assertEquals(180.0, south, 1.0)

        val (nxN, nyN) = com.example.ui.components.LiveRadarGeometry.projectToNormalizedRadar(12.85, 77.66, 12.86, 77.66, 3.0, headingDeg = null)
        assertTrue("North pin should have near-zero X: $nxN", kotlin.math.abs(nxN) < 0.05f)
        assertTrue("North pin should have negative Y: $nyN", nyN < -0.2f)

        // When facing East (90°), a North pin rotates to the left (-X)
        val (nxRel, nyRel) = com.example.ui.components.LiveRadarGeometry.projectToNormalizedRadar(12.85, 77.66, 12.86, 77.66, 3.0, headingDeg = 90f)
        assertTrue("North pin facing East should shift left: $nxRel", nxRel < -0.2f)
        assertTrue("North pin facing East should have near-zero Y: $nyRel", kotlin.math.abs(nyRel) < 0.05f)
    }

    @Test
    fun tourModeEngine_computeLiveNearbyItems_mergesAndSortsByDistance() {
        val food = com.example.data.local.PlaceEntity(
            id = "f1", name = "Spice Cafe", category = "FOOD", subType = "Cafe",
            lat = 12.855, lon = 77.660, distanceKm = 99.0, cuisine = "Indian",
            dietaryTags = "", address = "", openingHours = "", website = "",
            wikipediaTitle = "", phone = "", ratingSignal = 4.2f, reviewCount = 2,
            menuCount = 5, shortDescription = "", isSaved = false, areaKey = "k"
        )
        val sight = food.copy(id = "t1", name = "City Park", category = "TOURIST", subType = "Park", lat = 12.852, lon = 77.660)
        val washroomOff = food.copy(id = "w1", name = "Public WC", category = "WASHROOM", subType = "Toilet", lat = 12.851, lon = 77.660)
        val fuelOn = food.copy(id = "p1", name = "Shell EV", category = "FUEL", subType = "EV Charger", lat = 12.860, lon = 77.660)
        val farPlace = food.copy(id = "far", name = "Far Spot", category = "FOOD", lat = 13.5, lon = 78.2)

        val live = com.example.data.tour.TourModeEngine.computeLiveNearbyItems(
            places = listOf(food, sight, washroomOff, fuelOn, farPlace),
            originLat = 12.850,
            originLon = 77.660,
            speedKmh = 30f,
            enabledPitCategories = setOf("FUEL"),
            maxRadiusKm = 5.0
        )
        assertEquals(listOf("t1", "f1", "p1"), live.map { it.place.id })
        assertTrue(live.first().distanceKm < live.last().distanceKm)
        assertTrue(live.all { it.etaMinutes >= 1 })
    }

    @Test
    fun tollTrackingEngine_parsesComplexOsmFeesAndPreventsWrongClassCharge() {
        val rates = ExpenseCatalog.rateMap(ExpenseCatalog.defaultCurrencies)
        // Thousands + decimal formatting (USD preserves decimals; JPY rounds to whole yen)
        val parsedThousands = TollTrackingEngine.parseOsmTollFee(
            tags = mapOf("charge" to "1,000.50 USD"),
            fallbackCurrency = "USD",
            vehicleClass = com.example.data.toll.VehicleClass.CAR,
            rates = rates
        )
        assertFalse(parsedThousands.isEstimated)
        assertEquals(1000.50, parsedThousands.amount, 0.01)
        assertEquals("USD", parsedThousands.currencyCode)

        val parsedJpyThousands = TollTrackingEngine.parseOsmTollFee(
            tags = mapOf("charge" to "1,200 JPY"),
            fallbackCurrency = "JPY",
            vehicleClass = com.example.data.toll.VehicleClass.CAR,
            rates = rates
        )
        assertFalse(parsedJpyThousands.isEstimated)
        assertEquals(1200.0, parsedJpyThousands.amount, 0.01)
        assertEquals("JPY", parsedJpyThousands.currencyCode)

        // EU comma decimal formatting
        val parsedEu = TollTrackingEngine.parseOsmTollFee(
            tags = mapOf("charge" to "4,50 EUR"),
            fallbackCurrency = "EUR",
            vehicleClass = com.example.data.toll.VehicleClass.CAR,
            rates = rates
        )
        assertFalse(parsedEu.isEstimated)
        assertEquals(4.50, parsedEu.amount, 0.01)
        assertEquals("EUR", parsedEu.currencyCode)

        // Class-specific fees with NO car entry must NOT charge motorcycle or truck fare as exact CAR fare
        val parsedMismatch = TollTrackingEngine.parseOsmTollFee(
            tags = mapOf("charge" to "motorcycle:2.50 USD; truck:10.00 USD"),
            fallbackCurrency = "USD",
            vehicleClass = com.example.data.toll.VehicleClass.CAR,
            fallbackUsdAmount = 4.00,
            rates = rates
        )
        assertTrue("Mismatching class should fall back to estimate: $parsedMismatch", parsedMismatch.isEstimated)
        assertEquals(4.00, parsedMismatch.amount, 0.01)
    }

    @Test
    fun tollTrackingEngine_clearCrossingRestoresPreviousTimestamp() {
        val engine = TollTrackingEngine(defaultTriggerRadiusMeters = 180f, cooldownMinutes = 30)
        val cp = TollCheckpointEntity(
            id = 42L, tripId = 1L, osmId = "t42", name = "Plaza A", tollType = "BOOTH",
            lat = 12.85, lon = 77.66, triggerRadiusMeters = 180f, feeAmount = 100.0,
            currencyCode = "INR", vehicleClass = "CAR", isEstimated = false, isAutoTrackEnabled = true
        )
        val t0 = 1_000_000_000L
        val first = engine.evaluateLocation(12.85, 77.66, 10f, t0, listOf(cp))
        assertEquals(1, first.count { it.isCrossing })

        // Immediate retry blocked by hysteresis + cooldown
        val second = engine.evaluateLocation(12.85, 77.66, 10f, t0 + 10_000L, listOf(cp))
        assertTrue(second.none { it.isCrossing })

        // Clear crossing back to a prior timestamp older than cooldown -> allows crossing again
        engine.clearCrossing(cp.id, previousCrossedAtMs = t0 - 60 * 60_000L)
        val third = engine.evaluateLocation(12.85, 77.66, 10f, t0 + 15_000L, listOf(cp))
        assertEquals(1, third.count { it.isCrossing })
    }

    @Test
    fun expenseSettlementEngine_customSplitWithZeroWeightDoesNotFlipToEqual() {
        // Test pure-JVM distribution (JSON parsing for splitSharesJson is covered on-device in RoamScoutMultiDeviceTest)
        val dist = com.example.data.expense.ExpenseSettlementEngine.distributeProportionally(
            totalHome = 100.0,
            currencyCode = "USD",
            weights = listOf(1L to 100.0, 2L to 0.0)
        )
        assertEquals(100.0, dist[1L] ?: -1.0, 0.01)
        assertEquals(0.0, dist[2L] ?: -1.0, 0.01)
    }

    @Test
    fun obscuraRunner_isBlockedPrivateOrLoopbackHost() {
        assertTrue(ObscuraRunner.isBlockedPrivateOrLoopbackHost("127.0.0.1"))
        assertTrue(ObscuraRunner.isBlockedPrivateOrLoopbackHost("localhost"))
        assertTrue(ObscuraRunner.isBlockedPrivateOrLoopbackHost("foo.localhost"))
        assertTrue(ObscuraRunner.isBlockedPrivateOrLoopbackHost("10.0.2.2"))
        assertTrue(ObscuraRunner.isBlockedPrivateOrLoopbackHost("192.168.1.5"))
        assertTrue(ObscuraRunner.isBlockedPrivateOrLoopbackHost("169.254.169.254"))
        assertTrue(ObscuraRunner.isBlockedPrivateOrLoopbackHost("172.16.0.1"))
        assertTrue(ObscuraRunner.isBlockedPrivateOrLoopbackHost("::1"))
        assertTrue(ObscuraRunner.isBlockedPrivateOrLoopbackHost(""))
        assertFalse(ObscuraRunner.isBlockedPrivateOrLoopbackHost("theoterra.com"))
        assertFalse(ObscuraRunner.isBlockedPrivateOrLoopbackHost("en.wikipedia.org"))
    }

    @Test
    fun overpassClient_isGenericPlaceNounBlocksDictionaryMatches() {
        assertTrue(com.example.data.remote.OverpassNominatimClient.isGenericPlaceNoun("Canteen"))
        assertTrue(com.example.data.remote.OverpassNominatimClient.isGenericPlaceNoun("Food Truck"))
        assertTrue(com.example.data.remote.OverpassNominatimClient.isGenericPlaceNoun("bakery"))
        assertTrue(com.example.data.remote.OverpassNominatimClient.isGenericPlaceNoun("Hotel"))
        assertTrue(com.example.data.remote.OverpassNominatimClient.isGenericPlaceNoun("ab"))
        assertFalse(com.example.data.remote.OverpassNominatimClient.isGenericPlaceNoun("Sri Vishnu Grand"))
        assertFalse(com.example.data.remote.OverpassNominatimClient.isGenericPlaceNoun("The Oterra"))
    }

    @Test
    fun masterSuggestionsEngine_ranksWeatherDietSavedAndTollAppropriately() {
        val rates = ExpenseCatalog.rateMap(ExpenseCatalog.defaultCurrencies)
        val museum = com.example.data.local.PlaceEntity(
            id = "m1", name = "City Art Museum", category = "TOURIST", subType = "Museum",
            lat = 12.852, lon = 77.661, distanceKm = 0.2, cuisine = "", dietaryTags = "",
            address = "", openingHours = "", website = "", wikipediaTitle = "", phone = "",
            ratingSignal = 4.6f, reviewCount = 5, menuCount = 0, shortDescription = "Indoor art",
            isSaved = false, areaKey = "k"
        )
        val vegCafe = museum.copy(
            id = "f1", name = "Green Leaf Kitchen", category = "FOOD", subType = "Restaurant",
            cuisine = "South Indian", dietaryTags = "Vegetarian", menuCount = 8, reviewCount = 4
        )
        val unratedPark = museum.copy(
            id = "p1", name = "Open Park", category = "TOURIST", subType = "Park",
            ratingSignal = 3.6f, reviewCount = 0, googleRatingCount = 0
        )
        val plannedStay = museum.copy(
            id = "s1", name = "The Oterra", category = "STAY", subType = "Hotel",
            isSaved = true, lat = 12.856, lon = 77.664
        )
        val toll = TollCheckpointEntity(
            id = 7L, tripId = 1L, osmId = "t7", name = "BETL Plaza", tollType = "BOOTH",
            lat = 12.855, lon = 77.660, triggerRadiusMeters = 180f, feeAmount = 1.50,
            currencyCode = "USD", vehicleClass = "CAR", isEstimated = false, isAutoTrackEnabled = true
        )
        val rainyWeather = com.example.data.local.WeatherForecastEntity(
            areaKey = "k", locationLabel = "Anekal", dateIso = "2027-01-01",
            weatherCode = 61, conditionLabel = "Rain", tempMaxC = 25.0, tempMinC = 19.0,
            precipProbPercent = 80, windMaxKmh = 18.0, planningTip = "Carry an umbrella",
            isOutdoorIdeal = false, fetchedAt = 1000L
        )
        val picks = com.example.data.tour.MasterSuggestionsEngine.buildSuggestions(
            places = listOf(museum, vegCafe, unratedPark, plannedStay),
            tolls = listOf(toll),
            originLat = 12.850,
            originLon = 77.660,
            speedKmh = 35f,
            hourOfDay = 13,
            prefs = com.example.data.model.AppPreferences(activeFoodSpecs = setOf("Vegetarian")),
            weatherToday = rainyWeather,
            scheduledPlaceIds = setOf("s1"),
            rates = rates
        )
        val kinds = picks.map { it.kind }
        assertTrue("Expected SAVED_NEXT in $kinds", com.example.data.tour.SuggestionKind.SAVED_NEXT in kinds)
        assertTrue("Expected TOLL_AHEAD in $kinds", com.example.data.tour.SuggestionKind.TOLL_AHEAD in kinds)
        assertTrue("Expected MEAL_MATCH in $kinds", com.example.data.tour.SuggestionKind.MEAL_MATCH in kinds)
        assertTrue("Expected WEATHER_PICK in $kinds", com.example.data.tour.SuggestionKind.WEATHER_PICK in kinds)
        val parkPick = picks.firstOrNull { it.id == "p1" }
        assertTrue("Unrated park must not display synthetic star rating", parkPick == null || !parkPick.reason.contains("★"))
    }

    @Test
    fun liveRadarGeometry_compassLabelAndCalloutLayoutAvoidsOverlaps() {
        assertEquals("N", com.example.ui.components.LiveRadarGeometry.compassLabel(0.0))
        assertEquals("NE", com.example.ui.components.LiveRadarGeometry.compassLabel(45.0))
        assertEquals("E", com.example.ui.components.LiveRadarGeometry.compassLabel(90.0))
        assertEquals("SW", com.example.ui.components.LiveRadarGeometry.compassLabel(225.0))
        assertEquals("N", com.example.ui.components.LiveRadarGeometry.compassLabel(359.0))

        val items = listOf(
            com.example.ui.components.RadarPlotItem("a", "Place A", "FOOD", "Cafe", 12.855, 77.661, 0.6, isSuggested = true),
            com.example.ui.components.RadarPlotItem("b", "Place B", "TOURIST", "Park", 12.855, 77.661, 0.6),
            com.example.ui.components.RadarPlotItem("c", "Toll C", "TOLL", "BOOTH", 12.845, 77.658, 0.7, isToll = true),
            com.example.ui.components.RadarPlotItem("c_dup", "Toll C", "TOLL", "BOOTH", 12.846, 77.659, 0.72, isToll = true)
        )
        val boxes = com.example.ui.components.LiveRadarGeometry.layoutPinCallouts(
            items = items,
            originLat = 12.850,
            originLon = 77.660,
            maxRadiusKm = 3.0,
            headingDeg = null,
            widthPx = 900f,
            heightPx = 700f,
            selectedId = "b",
            topInsetPx = 40f,
            bottomInsetPx = 60f,
            sidePadPx = 12f,
            calloutWidthPx = 180f,
            calloutHeightPx = 48f,
            pinGapPx = 16f,
            maxLabels = 8
        )
        assertTrue("Selected pin 'b' must always receive a callout", boxes.any { it.item.id == "b" })
        assertEquals("Duplicate label 'Toll C' should only get one callout", 1, boxes.count { it.item.label == "Toll C" })
        for (i in boxes.indices) {
            for (j in i + 1 until boxes.size) {
                val a = boxes[i]
                val b = boxes[j]
                val overlap = a.left < b.left + b.width && a.left + a.width > b.left &&
                    a.top < b.top + b.height && a.top + a.height > b.top
                assertFalse("Callouts ${a.item.id} and ${b.item.id} must not overlap", overlap)
            }
        }
    }
}
