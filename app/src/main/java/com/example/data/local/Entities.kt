package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "places")
data class PlaceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String, // TOURIST or FOOD
    val subType: String,
    val lat: Double,
    val lon: Double,
    val distanceKm: Double,
    val cuisine: String,
    val dietaryTags: String, // comma-separated
    val address: String,
    val openingHours: String,
    val website: String,
    val wikipediaTitle: String,
    val phone: String,
    val ratingSignal: Float,
    val reviewCount: Int,
    val menuCount: Int,
    val shortDescription: String,
    val isSaved: Boolean = false,
    val areaKey: String = "",
    val lastSyncedAt: Long = System.currentTimeMillis(),
    val imageUrl: String = "",
    val menuUrl: String = "",
    val googleRatingCount: Int = 0,
    val googleMapsUri: String = "",
    val priceLevel: String = ""
)

@Entity(
    tableName = "menu_items",
    foreignKeys = [
        ForeignKey(
            entity = PlaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["placeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("placeId")]
)
data class MenuItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val placeId: String,
    val name: String,
    val section: String,
    val priceText: String,
    val dietaryTags: String,
    val sourceUrl: String,
    val extractedAt: Long = System.currentTimeMillis(),
    val description: String = "",
    val sourceLabel: String = "Official Menu",
    val imageUrl: String = ""
)

@Entity(
    tableName = "review_snippets",
    foreignKeys = [
        ForeignKey(
            entity = PlaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["placeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("placeId")]
)
data class ReviewSnippetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val placeId: String,
    val sourceName: String,
    val sourceUrl: String,
    val text: String,
    val rating: Float?,
    val sentiment: Float, // -1f..1f
    val fetchedAt: Long = System.currentTimeMillis(),
    val authorName: String = "",
    val relativeTime: String = "",
    val sourceType: String = "WEB" // GOOGLE, TRIPADVISOR, YELP, REDDIT, WIKIPEDIA, WIKIVOYAGE, OFFICIAL, WEB
)

@Entity(tableName = "summaries")
data class SummaryEntity(
    @PrimaryKey val scopeKey: String, // "area:<areaKey>" or "place:<placeId>"
    val title: String,
    val overview: String,
    val topPicks: String, // newline separated
    val pros: String, // newline separated
    val cons: String, // newline separated
    val mustTry: String, // newline separated
    val foodSpecMatch: String,
    val engineUsed: String, // MEDIAPIPE_LLM or EXTRACTIVE_LOCAL
    val sourceCount: Int,
    val generatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_areas")
data class CachedAreaEntity(
    @PrimaryKey val areaKey: String,
    val label: String,
    val centerLat: Double,
    val centerLon: Double,
    val radiusKm: Double,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val minZoom: Int,
    val maxZoom: Int,
    val tileCount: Int,
    val estimatedSizeMb: Float,
    val placeCount: Int,
    val status: String, // READY, DOWNLOADING, PARTIAL, ERROR
    val lastRefreshedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "scout_logs")
data class ScoutLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val stage: String,
    val status: String,
    val target: String,
    val message: String,
    val latencyMs: Long = 0L,
    val bytesParsed: Int = 0
)

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val areaLabel: String,
    val startDateEpochDay: Long,
    val dayCount: Int = 3,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "itinerary_items",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId"), Index("placeId")]
)
data class ItineraryItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val dayIndex: Int, // 1-based day within trip
    val placeId: String? = null,
    val title: String,
    val category: String, // TOURIST, FOOD, or CUSTOM
    val subType: String = "",
    val startMinuteOfDay: Int = 540, // 09:00 default
    val endMinuteOfDay: Int = 630, // 10:30 default
    val notes: String = "",
    val reminderEnabled: Boolean = false,
    val reminderMinutesBefore: Int = 15,
    val reminderTriggerAtMillis: Long = 0L,
    val sortOrder: Int = 0,
    val isCompleted: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "packing_items",
    indices = [Index("tripId")]
)
data class PackingItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long = 0L, // 0L = general checklist, or linked TripEntity.id
    val category: String, // Documents, Clothing, Toiletries, Tech & Gear, Health & Meds, Daypack & Dining, Misc
    val name: String,
    val quantity: Int = 1,
    val isPacked: Boolean = false,
    val isEssential: Boolean = false,
    val notes: String = "",
    val templateTag: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "expenses",
    indices = [Index("tripId"), Index("paidByMemberId"), Index("tollCheckpointId")]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long = 0L, // 0L = general offline expense log, or linked TripEntity.id
    val title: String,
    val category: String, // Food & Dining, Sightseeing, Transport, Tolls & Fees, Lodging, Shopping, Misc
    val amount: Double,
    val currencyCode: String, // ISO 3-letter code e.g. USD, EUR, JPY
    val dayIndex: Int = 1,
    val notes: String = "",
    val spentAt: Long = System.currentTimeMillis(),
    val paidByMemberId: Long? = null,
    val splitMode: String = "EQUAL", // EQUAL, CUSTOM, PAYER_ONLY
    val splitMemberIds: String = "", // comma-separated member IDs; blank = all members
    val splitSharesJson: String = "", // JSON map {memberId: amount} for CUSTOM splits
    val tollCheckpointId: Long? = null,
    val isAutoGenerated: Boolean = false,
    val tags: String = "" // comma-separated tags
)

@Entity(
    tableName = "trip_members",
    indices = [Index("tripId")]
)
data class TripMemberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long = 0L,
    val name: String,
    val email: String = "",
    val role: String = "Traveler", // Organizer, Driver, Traveler
    val colorHex: String = "#0B5D56",
    val defaultShareWeight: Double = 1.0,
    val isSelf: Boolean = false,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "toll_checkpoints",
    indices = [Index("tripId"), Index("osmId")]
)
data class TollCheckpointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long = 0L,
    val osmId: String = "",
    val name: String,
    val tollType: String = "BOOTH", // BOOTH, GANTRY, BRIDGE, TUNNEL, FERRY, CUSTOM
    val lat: Double,
    val lon: Double,
    val triggerRadiusMeters: Float = 180f,
    val feeAmount: Double,
    val currencyCode: String = "USD",
    val vehicleClass: String = "CAR", // CAR, SUV_VAN, MOTORCYCLE, TRUCK_RV, EV_PASS
    val isEstimated: Boolean = true,
    val isAutoTrackEnabled: Boolean = true,
    val notes: String = "",
    val areaKey: String = "",
    val lastCrossedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "toll_crossing_events",
    indices = [Index("tripId"), Index("tourSessionId"), Index("tollCheckpointId"), Index("linkedExpenseId")]
)
data class TollCrossingEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long = 0L,
    val tourSessionId: Long? = null,
    val tollCheckpointId: Long? = null,
    val tollName: String,
    val tollType: String = "BOOTH",
    val crossedAt: Long = System.currentTimeMillis(),
    val lat: Double,
    val lon: Double,
    val feeAmount: Double,
    val currencyCode: String = "USD",
    val vehicleClass: String = "CAR",
    val isEstimated: Boolean = true,
    val linkedExpenseId: Long? = null,
    val wasAutoAdded: Boolean = true,
    val status: String = "AUTO_ADDED" // AUTO_ADDED, MANUAL, SKIPPED, UNDONE
)

@Entity(tableName = "currency_rates")
data class CurrencyRateEntity(
    @PrimaryKey val code: String, // ISO 3-letter code e.g. USD, EUR, JPY
    val name: String,
    val symbol: String,
    val unitsPerUsd: Double, // How many units of this currency equal 1.0 USD
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "travel_notes",
    indices = [Index("tripId")]
)
data class TravelNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long = 0L, // 0L = general offline notes, or linked TripEntity.id
    val category: String, // Reservation Code, Emergency, Local Customs, Transport & Maps, Phrases, Tips & Notes
    val title: String,
    val content: String,
    val referenceCode: String = "", // PNR, booking ID, or emergency phone number
    val isPinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "weather_forecasts",
    primaryKeys = ["areaKey", "dateIso"]
)
data class WeatherForecastEntity(
    val areaKey: String,
    val locationLabel: String,
    val dateIso: String, // YYYY-MM-DD
    val weatherCode: Int,
    val conditionLabel: String,
    val tempMaxC: Double,
    val tempMinC: Double,
    val precipProbPercent: Int,
    val windMaxKmh: Double,
    val planningTip: String,
    val isOutdoorIdeal: Boolean,
    val fetchedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tour_sessions")
data class TourSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val startAreaLabel: String,
    val endAreaLabel: String = "",
    val startedAt: Long = System.currentTimeMillis(),
    val endedAt: Long = 0L,
    val totalDistanceKm: Double = 0.0,
    val durationMinutes: Int = 0,
    val stopCount: Int = 0,
    val status: String = "RECORDING", // RECORDING, COMPLETED
    val storyScript: String = "",
    val storyEngine: String = "",
    val collagePath: String = "",
    val videoPath: String = ""
)

@Entity(
    tableName = "tour_points",
    foreignKeys = [
        ForeignKey(
            entity = TourSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class TourPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val lat: Double,
    val lon: Double,
    val speedMps: Float = 0f,
    val recordedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tour_moments",
    foreignKeys = [
        ForeignKey(
            entity = TourSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class TourMomentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val placeId: String? = null,
    val placeName: String,
    val category: String, // TOURIST, FOOD, WASHROOM, FUEL, REST_AREA, SHOPPING, MEDICAL, PARKING
    val subType: String = "",
    val lat: Double,
    val lon: Double,
    val note: String = "",
    val photoUri: String = "",
    val visitedAt: Long = System.currentTimeMillis()
)


