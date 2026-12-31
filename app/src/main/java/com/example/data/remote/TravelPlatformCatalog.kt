package com.example.data.remote

import java.net.URI
import java.net.URLEncoder
import java.util.Locale

data class TravelPlatformLink(
    val id: String,
    val label: String,
    val shortBadge: String,
    val url: String,
    val hostDomain: String,
    val botProtectedLikely: Boolean = true
)

/**
 * Generates direct listing/search links for major travel, hotel booking (OTA),
 * attraction ticketing, and dining review platforms for any place discovered via
 * Google Maps, OpenStreetMap, or Wikipedia.
 *
 * Automated background HTTP scraping respects anti-bot/CAPTCHA gates on these
 * protected hosts; users can open any platform directly in the interactive
 * Obscura Sandbox Browser (or external browser) and tap "Extract & Save" on the
 * page they load.
 */
object TravelPlatformCatalog {

    private val botProtectedHosts = setOf(
        "makemytrip.com",
        "agoda.com",
        "booking.com",
        "goibibo.com",
        "expedia.com",
        "hotels.com",
        "trivago.com",
        "airbnb.com",
        "tripadvisor.com",
        "klook.com",
        "viator.com",
        "getyourguide.com",
        "easemytrip.com",
        "cleartrip.com",
        "yatra.com",
        "ixigo.com",
        "hostelworld.com",
        "zomato.com",
        "swiggy.com",
        "yelp.com",
        "opentable.com",
        "resy.com",
        "eazydiner.com",
        "justdial.com",
        "reddit.com",
        "duckduckgo.com"
    )

    fun isLikelyBotProtectedHost(url: String): Boolean {
        val host = runCatching { URI(url.trim()).host?.lowercase(Locale.US).orEmpty() }.getOrDefault("")
        if (host.isBlank()) return false
        return botProtectedHosts.any { host == it || host.endsWith(".$it") }
    }

    fun linksForPlace(
        placeName: String,
        cityLabel: String,
        category: String,
        subType: String = "",
        lat: Double? = null,
        lon: Double? = null
    ): List<TravelPlatformLink> {
        val cleanCity = cityLabel.substringBefore(",").trim()
        val fullQuery = listOf(placeName.trim(), cleanCity)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val encFull = URLEncoder.encode(fullQuery, "UTF-8")
        val encName = URLEncoder.encode(placeName.trim(), "UTF-8")
        val slug = fullQuery
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "search" }

        val mapsQuery = if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
            String.format(Locale.US, "%.5f,%.5f", lat, lon)
        } else {
            encFull
        }

        val isStay = category.equals("STAY", ignoreCase = true) ||
            listOf("hotel", "hostel", "resort", "guest house", "guesthouse", "motel", "lodging", "apartment", "inn")
                .any { subType.lowercase(Locale.ROOT).contains(it) || placeName.lowercase(Locale.ROOT).contains(it) }

        return when {
            isStay -> listOf(
                TravelPlatformLink("booking", "Booking.com", "Stays", "https://www.booking.com/searchresults.html?ss=$encFull", "booking.com"),
                TravelPlatformLink("agoda", "Agoda", "Stays", "https://www.agoda.com/search?text=$encFull", "agoda.com"),
                TravelPlatformLink("makemytrip", "MakeMyTrip", "Deals", "https://www.makemytrip.com/hotels/hotel-listing/?searchText=$encFull", "makemytrip.com"),
                TravelPlatformLink("goibibo", "Goibibo", "Deals", "https://www.goibibo.com/hotels/find-hotels-in-$slug/", "goibibo.com"),
                TravelPlatformLink("expedia", "Expedia", "Stays", "https://www.expedia.com/Hotel-Search?destination=$encFull", "expedia.com"),
                TravelPlatformLink("hotels", "Hotels.com", "Stays", "https://www.hotels.com/Hotel-Search?destination=$encFull", "hotels.com"),
                TravelPlatformLink("trivago", "Trivago", "Compare", "https://www.trivago.com/en-US/srl?search=$encFull", "trivago.com"),
                TravelPlatformLink("airbnb", "Airbnb", "Homes", "https://www.airbnb.com/s/$slug/homes", "airbnb.com"),
                TravelPlatformLink("tripadvisor", "TripAdvisor", "Reviews", "https://www.tripadvisor.com/Search?q=$encFull", "tripadvisor.com"),
                TravelPlatformLink("google_hotels", "Google Hotels", "Rates", "https://www.google.com/travel/hotels?q=$encFull", "google.com")
            )
            category.equals("FOOD", ignoreCase = true) -> listOf(
                TravelPlatformLink("google_reviews", "Google Reviews", "Reviews", "https://www.google.com/maps/search/?api=1&query=$encFull", "google.com", botProtectedLikely = false),
                TravelPlatformLink("zomato", "Zomato", "Menus", "https://www.zomato.com/search?q=$encFull", "zomato.com"),
                TravelPlatformLink("swiggy", "Swiggy Dineout", "Deals", "https://www.swiggy.com/search?query=$encFull", "swiggy.com"),
                TravelPlatformLink("tripadvisor", "TripAdvisor", "Reviews", "https://www.tripadvisor.com/Search?q=$encFull", "tripadvisor.com"),
                TravelPlatformLink("eazydiner", "EazyDiner", "Book", "https://www.eazydiner.com/search?q=$encFull", "eazydiner.com"),
                TravelPlatformLink("justdial", "Justdial", "Info", "https://www.justdial.com/search?q=$encFull", "justdial.com"),
                TravelPlatformLink("yelp", "Yelp", "Reviews", "https://www.yelp.com/search?find_desc=$encName&find_loc=${URLEncoder.encode(cleanCity, "UTF-8")}", "yelp.com"),
                TravelPlatformLink("opentable", "OpenTable", "Book", "https://www.opentable.com/s?term=$encFull", "opentable.com"),
                TravelPlatformLink("reddit", "Reddit", "Tips", "https://www.reddit.com/search/?q=$encFull", "reddit.com")
            )
            else -> listOf(
                TravelPlatformLink("tripadvisor", "TripAdvisor", "Reviews", "https://www.tripadvisor.com/Search?q=$encFull", "tripadvisor.com"),
                TravelPlatformLink("klook", "Klook", "Tickets", "https://www.klook.com/en-US/search/result/?query=$encFull", "klook.com"),
                TravelPlatformLink("viator", "Viator", "Tours", "https://www.viator.com/searchResults/all?text=$encFull", "viator.com"),
                TravelPlatformLink("getyourguide", "GetYourGuide", "Tours", "https://www.getyourguide.com/s/?q=$encFull", "getyourguide.com"),
                TravelPlatformLink("makemytrip", "MakeMyTrip", "Packages", "https://www.makemytrip.com/tripideas/search?q=$encFull", "makemytrip.com"),
                TravelPlatformLink("agoda", "Agoda Activities", "Deals", "https://www.agoda.com/search?text=$encFull", "agoda.com"),
                TravelPlatformLink("booking", "Booking.com", "Stays Nearby", "https://www.booking.com/searchresults.html?ss=$encFull", "booking.com"),
                TravelPlatformLink("google_maps", "Google Reviews", "Maps", "https://www.google.com/maps/search/?api=1&query=$mapsQuery", "google.com", botProtectedLikely = false)
            )
        }
    }
}
