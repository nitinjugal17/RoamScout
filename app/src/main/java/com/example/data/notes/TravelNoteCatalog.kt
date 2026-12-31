package com.example.data.notes

data class NoteTemplate(
    val id: String,
    val label: String,
    val category: String,
    val defaultTitle: String,
    val defaultCode: String,
    val defaultContent: String,
    val pinnedByDefault: Boolean = false
)

object TravelNoteCatalog {

    const val CAT_RESERVATION = "Reservation Code"
    const val CAT_EMERGENCY = "Emergency"
    const val CAT_CUSTOMS = "Local Customs"
    const val CAT_TRANSPORT = "Transport"
    const val CAT_PHRASES = "Phrases"
    const val CAT_TIPS = "Tips & Notes"

    val categories: List<String> = listOf(
        CAT_RESERVATION,
        CAT_EMERGENCY,
        CAT_CUSTOMS,
        CAT_TRANSPORT,
        CAT_PHRASES,
        CAT_TIPS
    )

    val templates: List<NoteTemplate> = listOf(
        NoteTemplate(
            id = "emergency_contacts",
            label = "Emergency #",
            category = CAT_EMERGENCY,
            defaultTitle = "Local Emergency Numbers",
            defaultCode = "112",
            defaultContent = "Police / Fire / Ambulance: \nNearest Hospital: \nEmbassy / Consulate: \nTravel Insurance Hotline: ",
            pinnedByDefault = true
        ),
        NoteTemplate(
            id = "hotel_booking",
            label = "Hotel Code",
            category = CAT_RESERVATION,
            defaultTitle = "Hotel Check-in",
            defaultCode = "",
            defaultContent = "Address: \nCheck-in / Check-out: \nFront Desk Phone: \nDoor / Wi-Fi Code: ",
            pinnedByDefault = true
        ),
        NoteTemplate(
            id = "flight_pnr",
            label = "Flight / Train",
            category = CAT_RESERVATION,
            defaultTitle = "Flight / Rail Booking",
            defaultCode = "",
            defaultContent = "Carrier & Number: \nDeparture / Terminal: \nSeat(s): \nBaggage Limit: ",
            pinnedByDefault = false
        ),
        NoteTemplate(
            id = "local_customs",
            label = "Customs & Tipping",
            category = CAT_CUSTOMS,
            defaultTitle = "Local Etiquette & Tipping",
            defaultCode = "",
            defaultContent = "Tipping norm: \nDress code (temples/dining): \nGreetings & table manners: \nQuiet hours / cash rules: ",
            pinnedByDefault = false
        ),
        NoteTemplate(
            id = "useful_phrases",
            label = "Phrases",
            category = CAT_PHRASES,
            defaultTitle = "Essential Local Phrases",
            defaultCode = "",
            defaultContent = "Hello: \nThank you: \nExcuse me / Sorry: \nHow much is this?: \nCheck / Bill please: \nWhere is the restroom?: ",
            pinnedByDefault = false
        ),
        NoteTemplate(
            id = "transit_tip",
            label = "Transit Info",
            category = CAT_TRANSPORT,
            defaultTitle = "Airport & Transit Notes",
            defaultCode = "",
            defaultContent = "Metro card / pass name: \nLast train time: \nOfficial taxi app: \nAirport shuttle stop: ",
            pinnedByDefault = false
        )
    )

    fun isDialablePhone(value: String): Boolean {
        val cleaned = value.trim()
        if (cleaned.isEmpty()) return false
        return cleaned.matches(Regex("^\\+?[0-9][0-9\\s\\-()]{2,20}$"))
    }
}
