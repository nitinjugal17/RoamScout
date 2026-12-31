package com.example.data.packing

import com.example.data.local.ItineraryItemEntity
import com.example.data.local.PackingItemEntity
import com.example.data.local.TripEntity

data class PackingTemplateItem(
    val category: String,
    val name: String,
    val baseQty: Int = 1,
    val scalesWithDays: Boolean = false,
    val isEssential: Boolean = false,
    val notes: String = ""
)

data class PackingTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val items: List<PackingTemplateItem>
)

data class SmartSuggestion(
    val category: String,
    val name: String,
    val quantity: Int = 1,
    val reason: String,
    val isEssential: Boolean = false
)

object PackingCatalog {

    val categories = listOf(
        "Documents",
        "Clothing",
        "Toiletries",
        "Tech & Gear",
        "Health & Meds",
        "Daypack & Dining",
        "Misc"
    )

    val templates: List<PackingTemplate> = listOf(
        PackingTemplate(
            id = "city_break",
            title = "City Break",
            subtitle = "Sightseeing, cafés & walking days",
            items = listOf(
                PackingTemplateItem("Documents", "Government ID / Passport", isEssential = true),
                PackingTemplateItem("Documents", "Hotel & transit confirmations (offline PDF)", isEssential = true),
                PackingTemplateItem("Documents", "Payment cards + small local cash", isEssential = true),
                PackingTemplateItem("Clothing", "Breathable tops / shirts", baseQty = 1, scalesWithDays = true, isEssential = true),
                PackingTemplateItem("Clothing", "Underwear", baseQty = 1, scalesWithDays = true, isEssential = true),
                PackingTemplateItem("Clothing", "Walking socks", baseQty = 1, scalesWithDays = true),
                PackingTemplateItem("Clothing", "Comfortable walking shoes", isEssential = true),
                PackingTemplateItem("Clothing", "Light jacket / evening layer"),
                PackingTemplateItem("Toiletries", "Toothbrush & toothpaste", isEssential = true),
                PackingTemplateItem("Toiletries", "Deodorant"),
                PackingTemplateItem("Toiletries", "Travel sunscreen (SPF 50)"),
                PackingTemplateItem("Tech & Gear", "Phone charger & USB cable", isEssential = true),
                PackingTemplateItem("Tech & Gear", "Portable power bank (10,000mAh+)", isEssential = true),
                PackingTemplateItem("Tech & Gear", "Wireless earbuds"),
                PackingTemplateItem("Health & Meds", "Daily prescriptions & pain reliever", isEssential = true),
                PackingTemplateItem("Health & Meds", "Blister plasters"),
                PackingTemplateItem("Daypack & Dining", "Foldable daypack / tote", isEssential = true),
                PackingTemplateItem("Daypack & Dining", "Refillable water bottle"),
                PackingTemplateItem("Daypack & Dining", "Compact umbrella / poncho")
            )
        ),
        PackingTemplate(
            id = "beach_coastal",
            title = "Beach & Coastal",
            subtitle = "Sun, sea breezes & boardwalk dining",
            items = listOf(
                PackingTemplateItem("Documents", "ID / Passport & travel insurance", isEssential = true),
                PackingTemplateItem("Clothing", "Swimwear", baseQty = 2, isEssential = true),
                PackingTemplateItem("Clothing", "Breezy shirts / cover-ups", baseQty = 1, scalesWithDays = true),
                PackingTemplateItem("Clothing", "Underwear & sandals", baseQty = 1, scalesWithDays = true, isEssential = true),
                PackingTemplateItem("Clothing", "Sun hat & polarized sunglasses", isEssential = true),
                PackingTemplateItem("Toiletries", "Reef-safe sunscreen", isEssential = true),
                PackingTemplateItem("Toiletries", "Aloe vera after-sun gel"),
                PackingTemplateItem("Toiletries", "Lip balm with SPF"),
                PackingTemplateItem("Tech & Gear", "Waterproof phone pouch", isEssential = true),
                PackingTemplateItem("Tech & Gear", "Power bank & charger"),
                PackingTemplateItem("Health & Meds", "Electrolyte packets"),
                PackingTemplateItem("Daypack & Dining", "Quick-dry microfiber towel"),
                PackingTemplateItem("Daypack & Dining", "Insulated water bottle", isEssential = true),
                PackingTemplateItem("Misc", "Zip-lock bags for wet clothes")
            )
        ),
        PackingTemplate(
            id = "mountain_trek",
            title = "Mountain & Outdoors",
            subtitle = "Trails, viewpoints & chilly evenings",
            items = listOf(
                PackingTemplateItem("Documents", "ID, park permits & emergency contact card", isEssential = true),
                PackingTemplateItem("Clothing", "Moisture-wicking base layers", baseQty = 1, scalesWithDays = true, isEssential = true),
                PackingTemplateItem("Clothing", "Merino hiking socks", baseQty = 1, scalesWithDays = true, isEssential = true),
                PackingTemplateItem("Clothing", "Sturdy hiking boots", isEssential = true),
                PackingTemplateItem("Clothing", "Insulated fleece & rain shell", isEssential = true),
                PackingTemplateItem("Tech & Gear", "Headlamp + spare batteries", isEssential = true),
                PackingTemplateItem("Tech & Gear", "Power bank (offline GPS backup)", isEssential = true),
                PackingTemplateItem("Health & Meds", "Compact first-aid kit & bandages", isEssential = true),
                PackingTemplateItem("Health & Meds", "Insect repellent"),
                PackingTemplateItem("Health & Meds", "Blister tape & sunscreen"),
                PackingTemplateItem("Daypack & Dining", "Hydration pack / 1L bottle", isEssential = true),
                PackingTemplateItem("Daypack & Dining", "Trail snacks / energy bars"),
                PackingTemplateItem("Misc", "Safety whistle & dry sack")
            )
        ),
        PackingTemplate(
            id = "international",
            title = "International Flight",
            subtitle = "Long-haul comfort & border essentials",
            items = listOf(
                PackingTemplateItem("Documents", "Passport (6+ months validity)", isEssential = true),
                PackingTemplateItem("Documents", "Visa / eTA printouts", isEssential = true),
                PackingTemplateItem("Documents", "Travel insurance & vaccination record", isEssential = true),
                PackingTemplateItem("Documents", "Offline itinerary & embassy info"),
                PackingTemplateItem("Clothing", "Flight compression socks"),
                PackingTemplateItem("Clothing", "Day outfits", baseQty = 1, scalesWithDays = true, isEssential = true),
                PackingTemplateItem("Clothing", "Underwear", baseQty = 1, scalesWithDays = true, isEssential = true),
                PackingTemplateItem("Toiletries", "Liquids bag (<100 ml containers)", isEssential = true),
                PackingTemplateItem("Toiletries", "Toothbrush, moisturizer & sanitizer"),
                PackingTemplateItem("Tech & Gear", "Universal travel power adapter", isEssential = true),
                PackingTemplateItem("Tech & Gear", "Noise-canceling headphones"),
                PackingTemplateItem("Tech & Gear", "Phone charger & power bank (carry-on)", isEssential = true),
                PackingTemplateItem("Health & Meds", "Prescriptions in original bottles", isEssential = true),
                PackingTemplateItem("Health & Meds", "Motion sickness & jet-lag aids"),
                PackingTemplateItem("Daypack & Dining", "Neck pillow & eye mask"),
                PackingTemplateItem("Misc", "Pen for customs forms"),
                PackingTemplateItem("Misc", "Luggage tracker & padlock")
            )
        ),
        PackingTemplate(
            id = "foodie_explorer",
            title = "Foodie & Café Hop",
            subtitle = "Markets, reservations & dietary prep",
            items = listOf(
                PackingTemplateItem("Documents", "Restaurant reservation confirmations", isEssential = true),
                PackingTemplateItem("Documents", "Dietary preference / allergy card", isEssential = true),
                PackingTemplateItem("Clothing", "Smart-casual dinner outfit"),
                PackingTemplateItem("Clothing", "Comfortable walking shoes", isEssential = true),
                PackingTemplateItem("Health & Meds", "Antacid / digestive tablets", isEssential = true),
                PackingTemplateItem("Health & Meds", "Hand sanitizer & wet wipes", isEssential = true),
                PackingTemplateItem("Daypack & Dining", "Small cash for street food stalls", isEssential = true),
                PackingTemplateItem("Daypack & Dining", "Reusable shopping tote for markets"),
                PackingTemplateItem("Daypack & Dining", "Stainless straw / pocket utensils"),
                PackingTemplateItem("Tech & Gear", "Portable charger for menu scouting")
            )
        )
    )

    fun instantiateTemplate(template: PackingTemplate, tripId: Long, dayCount: Int): List<PackingItemEntity> {
        val safeDays = dayCount.coerceIn(1, 14)
        return template.items.map { item ->
            val qty = if (item.scalesWithDays) (item.baseQty * safeDays).coerceIn(1, 14) else item.baseQty
            PackingItemEntity(
                tripId = tripId,
                category = item.category,
                name = item.name,
                quantity = qty,
                isPacked = false,
                isEssential = item.isEssential,
                notes = item.notes,
                templateTag = template.id
            )
        }
    }

    fun generateSmartSuggestions(
        trip: TripEntity?,
        itineraryItems: List<ItineraryItemEntity>,
        existingItems: List<PackingItemEntity>,
        hasOfflineMapCached: Boolean
    ): List<SmartSuggestion> {
        val existingNames = existingItems.map { it.name.lowercase(java.util.Locale.ROOT) }
        val suggestions = mutableListOf<SmartSuggestion>()

        fun addIfMissing(category: String, name: String, qty: Int = 1, reason: String, essential: Boolean = false) {
            val targetTokens = name.lowercase(java.util.Locale.ROOT)
                .split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.length >= 4 }
                .toSet()
            val alreadyPresent = existingNames.any { existing ->
                val exLower = existing.trim()
                if (exLower == name.lowercase(java.util.Locale.ROOT)) return@any true
                if (targetTokens.size < 2) exLower.contains(name.lowercase(java.util.Locale.ROOT))
                else {
                    val existingTokens = exLower.split(Regex("[^\\p{L}\\p{N}]+")).toSet()
                    targetTokens.count { it in existingTokens } >= minOf(2, targetTokens.size)
                }
            }
            if (!alreadyPresent) {
                suggestions.add(SmartSuggestion(category, name, qty, reason, essential))
            }
        }

        val foodStops = itineraryItems.count { it.category == "FOOD" }
        val touristStops = itineraryItems.count { it.category == "TOURIST" }
        val dayCount = trip?.dayCount ?: 3

        if (foodStops > 0) {
            addIfMissing("Documents", "Saved restaurant reservations & dietary card", 1, "$foodStops food stop(s) scheduled", true)
            addIfMissing("Health & Meds", "Wet wipes & digestive tablets", 1, "Handy for street food & dining stops")
        }
        if (touristStops >= 2) {
            addIfMissing("Tech & Gear", "Portable power bank (10,000mAh+)", 1, "$touristStops tourist stops on your trip", true)
            addIfMissing("Clothing", "Comfortable walking shoes", 1, "Full sightseeing days ahead", true)
        }
        if (dayCount >= 4) {
            addIfMissing("Misc", "Packable laundry bag & detergent sheets", 1, "Multi-day trip ($dayCount days)")
        }
        if (!hasOfflineMapCached) {
            addIfMissing("Documents", "Save area details in Map tab", 1, "No offline area cached yet", true)
        }
        addIfMissing("Tech & Gear", "Spare charging cable", 1, "Backup for travel days")
        addIfMissing("Daypack & Dining", "Refillable water bottle", 1, "Stay hydrated exploring", true)

        return suggestions.take(5)
    }
}
