package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaceDao {
    @Query("SELECT * FROM places ORDER BY distanceKm ASC")
    fun observeAllPlaces(): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM places WHERE category = :category ORDER BY distanceKm ASC")
    fun observeByCategory(category: String): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM places WHERE isSaved = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeSavedPlaces(): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM places WHERE id = :id")
    fun observePlaceById(id: String): Flow<PlaceEntity?>

    @Query("SELECT * FROM places WHERE id = :id")
    suspend fun getPlaceById(id: String): PlaceEntity?

    @Query("SELECT * FROM places")
    suspend fun getAllPlacesSnapshot(): List<PlaceEntity>

    @Query("SELECT * FROM places WHERE isSaved = 1")
    suspend fun getSavedPlacesSnapshot(): List<PlaceEntity>

    // @Upsert uses INSERT ... ON CONFLICT DO UPDATE so FK CASCADE never wipes cached menus/reviews
    @Upsert
    suspend fun upsertPlaces(places: List<PlaceEntity>)

    @Upsert
    suspend fun upsertPlace(place: PlaceEntity)

    @Query("UPDATE places SET isSaved = :saved WHERE id = :id")
    suspend fun setSaved(id: String, saved: Boolean)

    @Query("UPDATE places SET menuCount = :menuCount, reviewCount = :reviewCount, ratingSignal = :rating, shortDescription = :description, lastSyncedAt = :timestamp WHERE id = :id")
    suspend fun updatePlaceStats(
        id: String,
        menuCount: Int,
        reviewCount: Int,
        rating: Float,
        description: String,
        timestamp: Long = System.currentTimeMillis()
    )

    @Query("UPDATE places SET imageUrl = :imageUrl WHERE id = :id AND (imageUrl = '' OR :overwrite = 1)")
    suspend fun updatePlaceImage(id: String, imageUrl: String, overwrite: Boolean = false)

    @Query("UPDATE places SET website = :website WHERE id = :id")
    suspend fun updatePlaceWebsite(id: String, website: String)

    @Query(
        """
        UPDATE places SET
            imageUrl = CASE WHEN :imageUrl != '' THEN :imageUrl ELSE imageUrl END,
            menuUrl = CASE WHEN :menuUrl != '' THEN :menuUrl ELSE menuUrl END,
            googleRatingCount = CASE WHEN :googleRatingCount > 0 THEN :googleRatingCount ELSE googleRatingCount END,
            googleMapsUri = CASE WHEN :googleMapsUri != '' THEN :googleMapsUri ELSE googleMapsUri END,
            priceLevel = CASE WHEN :priceLevel != '' THEN :priceLevel ELSE priceLevel END,
            website = CASE WHEN website = '' AND :website != '' THEN :website ELSE website END,
            openingHours = CASE WHEN openingHours = '' AND :openingHours != '' THEN :openingHours ELSE openingHours END,
            phone = CASE WHEN phone = '' AND :phone != '' THEN :phone ELSE phone END,
            address = CASE WHEN address = '' AND :address != '' THEN :address ELSE address END
        WHERE id = :id
        """
    )
    suspend fun updatePlaceEnrichment(
        id: String,
        imageUrl: String = "",
        menuUrl: String = "",
        googleRatingCount: Int = 0,
        googleMapsUri: String = "",
        priceLevel: String = "",
        website: String = "",
        openingHours: String = "",
        phone: String = "",
        address: String = ""
    )

    @Query("DELETE FROM places WHERE isSaved = 0 AND areaKey = :areaKey")
    suspend fun clearUnsavedForArea(areaKey: String)

    @Query("DELETE FROM places WHERE isSaved = 0 AND category IN ('WASHROOM', 'FUEL', 'REST_AREA', 'SHOPPING', 'MEDICAL', 'PARKING')")
    suspend fun clearUnsavedPitStops()

    @Query("DELETE FROM places WHERE isSaved = 0")
    suspend fun clearAllUnsaved()

    @Query("SELECT COUNT(*) FROM places")
    fun observeTotalCount(): Flow<Int>
}

@Dao
interface MenuDao {
    @Query("SELECT * FROM menu_items WHERE placeId = :placeId ORDER BY section COLLATE NOCASE ASC, name COLLATE NOCASE ASC")
    fun observeMenuForPlace(placeId: String): Flow<List<MenuItemEntity>>

    @Query("SELECT * FROM menu_items WHERE placeId = :placeId")
    suspend fun getMenuSnapshot(placeId: String): List<MenuItemEntity>

    @Query("SELECT * FROM menu_items")
    suspend fun getAllMenusSnapshot(): List<MenuItemEntity>

    @Query("DELETE FROM menu_items WHERE placeId = :placeId")
    suspend fun clearForPlace(placeId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<MenuItemEntity>)

    @Query("SELECT COUNT(*) FROM menu_items")
    fun observeTotalMenuCount(): Flow<Int>
}

@Dao
interface ReviewDao {
    @Query("SELECT * FROM review_snippets WHERE placeId = :placeId ORDER BY CASE sourceType WHEN 'GOOGLE' THEN 0 WHEN 'TRIPADVISOR' THEN 1 WHEN 'YELP' THEN 2 WHEN 'OFFICIAL' THEN 3 WHEN 'REDDIT' THEN 4 WHEN 'WIKIVOYAGE' THEN 5 WHEN 'WIKIPEDIA' THEN 6 ELSE 7 END, fetchedAt DESC")
    fun observeReviewsForPlace(placeId: String): Flow<List<ReviewSnippetEntity>>

    @Query("SELECT * FROM review_snippets WHERE placeId = :placeId")
    suspend fun getReviewsSnapshot(placeId: String): List<ReviewSnippetEntity>

    @Query("SELECT * FROM review_snippets")
    suspend fun getAllReviewsSnapshot(): List<ReviewSnippetEntity>

    @Query("DELETE FROM review_snippets WHERE placeId = :placeId AND sourceUrl = :sourceUrl")
    suspend fun clearForSource(placeId: String, sourceUrl: String)

    @Query("DELETE FROM review_snippets WHERE placeId = :placeId AND sourceType = :sourceType")
    suspend fun clearForSourceType(placeId: String, sourceType: String)

    @Query("DELETE FROM review_snippets WHERE placeId = :placeId")
    suspend fun clearForPlace(placeId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ReviewSnippetEntity>)

    @Query("SELECT COUNT(*) FROM review_snippets")
    fun observeTotalReviewCount(): Flow<Int>
}

@Dao
interface SummaryDao {
    @Query("SELECT * FROM summaries WHERE scopeKey = :scopeKey")
    fun observeSummary(scopeKey: String): Flow<SummaryEntity?>

    @Query("SELECT * FROM summaries WHERE scopeKey = :scopeKey")
    suspend fun getSummary(scopeKey: String): SummaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSummary(summary: SummaryEntity)

    @Query("SELECT * FROM summaries ORDER BY generatedAt DESC")
    fun observeAllSummaries(): Flow<List<SummaryEntity>>

    @Query("DELETE FROM summaries")
    suspend fun clearAll()
}

@Dao
interface CachedAreaDao {
    @Query("SELECT * FROM cached_areas ORDER BY lastRefreshedAt DESC")
    fun observeAll(): Flow<List<CachedAreaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(area: CachedAreaEntity)

    @Query("DELETE FROM cached_areas WHERE areaKey = :areaKey")
    suspend fun deleteByKey(areaKey: String)

    @Query("DELETE FROM cached_areas")
    suspend fun clearAll()
}

@Dao
interface ScoutLogDao {
    @Query("SELECT * FROM scout_logs ORDER BY timestamp DESC LIMIT 180")
    fun observeRecentLogs(): Flow<List<ScoutLogEntity>>

    @Query("SELECT * FROM scout_logs WHERE target = :target ORDER BY timestamp DESC LIMIT 12")
    fun observeRecentLogsForTarget(target: String): Flow<List<ScoutLogEntity>>

    @Insert
    suspend fun insert(log: ScoutLogEntity)

    @Query("DELETE FROM scout_logs WHERE id NOT IN (SELECT id FROM scout_logs ORDER BY timestamp DESC LIMIT 500)")
    suspend fun pruneOldLogs()

    @Query("DELETE FROM scout_logs")
    suspend fun clearAll()
}

@Dao
interface TripDao {
    @Query("SELECT * FROM trips ORDER BY startDateEpochDay ASC, createdAt DESC")
    fun observeAllTrips(): Flow<List<TripEntity>>

    @Query("SELECT * FROM trips WHERE id = :tripId")
    suspend fun getTripById(tripId: Long): TripEntity?

    @Query("SELECT * FROM trips ORDER BY createdAt DESC")
    suspend fun getAllTripsSnapshot(): List<TripEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrip(trip: TripEntity): Long

    @Query("UPDATE trips SET title = :title, areaLabel = :areaLabel, startDateEpochDay = :startDateEpochDay, dayCount = :dayCount, notes = :notes WHERE id = :tripId")
    suspend fun updateTrip(
        tripId: Long,
        title: String,
        areaLabel: String,
        startDateEpochDay: Long,
        dayCount: Int,
        notes: String
    )

    @Query("UPDATE trips SET dayCount = :dayCount WHERE id = :tripId")
    suspend fun updateDayCount(tripId: Long, dayCount: Int)

    @Query("DELETE FROM trips WHERE id = :tripId")
    suspend fun deleteTrip(tripId: Long)
}

@Dao
interface ItineraryDao {
    @Query("SELECT * FROM itinerary_items WHERE tripId = :tripId ORDER BY dayIndex ASC, startMinuteOfDay ASC, sortOrder ASC")
    fun observeItemsForTrip(tripId: Long): Flow<List<ItineraryItemEntity>>

    @Query("SELECT * FROM itinerary_items WHERE placeId = :placeId ORDER BY dayIndex ASC, startMinuteOfDay ASC")
    fun observeItemsForPlace(placeId: String): Flow<List<ItineraryItemEntity>>

    @Query("SELECT DISTINCT placeId FROM itinerary_items WHERE placeId IS NOT NULL")
    fun observeScheduledPlaceIds(): Flow<List<String>>

    @Query("SELECT * FROM itinerary_items WHERE tripId = :tripId AND dayIndex = :dayIndex ORDER BY startMinuteOfDay ASC, sortOrder ASC")
    suspend fun getItemsForDaySnapshot(tripId: Long, dayIndex: Int): List<ItineraryItemEntity>

    @Query("SELECT * FROM itinerary_items WHERE tripId = :tripId ORDER BY dayIndex ASC, startMinuteOfDay ASC, sortOrder ASC")
    suspend fun getItemsForTripSnapshot(tripId: Long): List<ItineraryItemEntity>

    @Query("SELECT * FROM itinerary_items WHERE id = :id")
    suspend fun getItemById(id: Long): ItineraryItemEntity?

    @Query("SELECT * FROM itinerary_items ORDER BY tripId ASC, dayIndex ASC, startMinuteOfDay ASC, sortOrder ASC")
    suspend fun getAllItemsSnapshot(): List<ItineraryItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: ItineraryItemEntity): Long

    @Query("UPDATE itinerary_items SET isCompleted = :completed, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE itinerary_items SET dayIndex = :dayIndex, updatedAt = :updatedAt WHERE id = :id")
    suspend fun moveToDay(id: Long, dayIndex: Int, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM itinerary_items WHERE id = :id")
    suspend fun deleteItem(id: Long)
}

@Dao
interface PackingDao {
    @Query("SELECT * FROM packing_items WHERE tripId = :tripId ORDER BY category COLLATE NOCASE ASC, isEssential DESC, isPacked ASC, name COLLATE NOCASE ASC")
    fun observeForTrip(tripId: Long): Flow<List<PackingItemEntity>>

    @Query("SELECT * FROM packing_items WHERE tripId = :tripId")
    suspend fun getForTripSnapshot(tripId: Long): List<PackingItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PackingItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<PackingItemEntity>)

    @Query("UPDATE packing_items SET isPacked = :packed, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setPacked(id: Long, packed: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE packing_items SET quantity = :quantity, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setQuantity(id: Long, quantity: Int, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE packing_items SET isEssential = :essential, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setEssential(id: Long, essential: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE packing_items SET isPacked = 0, updatedAt = :updatedAt WHERE tripId = :tripId")
    suspend fun resetPackedForTrip(tripId: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM packing_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM packing_items WHERE tripId = :tripId AND category = :category")
    suspend fun clearCategoryForTrip(tripId: Long, category: String)

    @Query("DELETE FROM packing_items WHERE tripId = :tripId")
    suspend fun clearForTrip(tripId: Long)
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE tripId = :tripId ORDER BY spentAt DESC, id DESC")
    fun observeForTrip(tripId: Long): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE tripId = :tripId ORDER BY dayIndex ASC, spentAt DESC")
    suspend fun getForTripSnapshot(tripId: Long): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun getById(id: Long): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(expense: ExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(expenses: List<ExpenseEntity>)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM expenses WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM expenses WHERE tripId = :tripId")
    suspend fun clearForTrip(tripId: Long)
}

@Dao
interface TripMemberDao {
    @Query("SELECT * FROM trip_members WHERE tripId = :tripId ORDER BY isSelf DESC, name COLLATE NOCASE ASC")
    fun observeForTrip(tripId: Long): Flow<List<TripMemberEntity>>

    @Query("SELECT * FROM trip_members WHERE tripId = :tripId ORDER BY isSelf DESC, name COLLATE NOCASE ASC")
    suspend fun getForTripSnapshot(tripId: Long): List<TripMemberEntity>

    @Query("SELECT * FROM trip_members WHERE id = :id")
    suspend fun getById(id: Long): TripMemberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(member: TripMemberEntity): Long

    @Query("UPDATE trip_members SET isSelf = 0 WHERE tripId = :tripId AND id != :keepId")
    suspend fun clearOtherSelfFlags(tripId: Long, keepId: Long)

    @Query("DELETE FROM trip_members WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM trip_members WHERE tripId = :tripId")
    suspend fun clearForTrip(tripId: Long)
}

@Dao
interface TollDao {
    @Query("SELECT * FROM toll_checkpoints WHERE tripId = :tripId OR tripId = 0 ORDER BY isAutoTrackEnabled DESC, name COLLATE NOCASE ASC")
    fun observeCheckpointsForTrip(tripId: Long): Flow<List<TollCheckpointEntity>>

    @Query("SELECT * FROM toll_checkpoints ORDER BY isAutoTrackEnabled DESC, name COLLATE NOCASE ASC")
    fun observeAllCheckpoints(): Flow<List<TollCheckpointEntity>>

    @Query("SELECT * FROM toll_checkpoints WHERE tripId = :tripId OR tripId = 0 ORDER BY name COLLATE NOCASE ASC")
    suspend fun getCheckpointsForTripOrGlobal(tripId: Long): List<TollCheckpointEntity>

    @Query("SELECT * FROM toll_checkpoints WHERE id = :id")
    suspend fun getCheckpointById(id: Long): TollCheckpointEntity?

    @Query("SELECT * FROM toll_checkpoints WHERE osmId = :osmId AND tripId = :tripId LIMIT 1")
    suspend fun getCheckpointByOsmId(osmId: String, tripId: Long): TollCheckpointEntity?

    @Upsert
    suspend fun upsertCheckpoint(checkpoint: TollCheckpointEntity): Long

    @Upsert
    suspend fun upsertCheckpoints(checkpoints: List<TollCheckpointEntity>)

    @Query("UPDATE toll_checkpoints SET isAutoTrackEnabled = :enabled WHERE id = :id")
    suspend fun setCheckpointAutoTrack(id: Long, enabled: Boolean)

    @Query("UPDATE toll_checkpoints SET lastCrossedAt = :timestamp WHERE id = :id")
    suspend fun updateCheckpointLastCrossed(id: Long, timestamp: Long)

    @Query("UPDATE toll_checkpoints SET feeAmount = :feeAmount, currencyCode = :currencyCode, vehicleClass = :vehicleClass, isEstimated = 0 WHERE id = :id")
    suspend fun updateCheckpointTariff(id: Long, feeAmount: Double, currencyCode: String, vehicleClass: String)

    @Query("DELETE FROM toll_checkpoints WHERE id = :id")
    suspend fun deleteCheckpoint(id: Long)

    @Query("DELETE FROM toll_checkpoints WHERE tripId = :tripId")
    suspend fun clearCheckpointsForTrip(tripId: Long)

    @Query("SELECT * FROM toll_crossing_events WHERE tripId = :tripId ORDER BY crossedAt DESC, id DESC")
    fun observeCrossingsForTrip(tripId: Long): Flow<List<TollCrossingEventEntity>>

    @Query("SELECT * FROM toll_crossing_events WHERE tripId = :tripId ORDER BY crossedAt DESC, id DESC")
    suspend fun getCrossingsForTripSnapshot(tripId: Long): List<TollCrossingEventEntity>

    @Query("SELECT * FROM toll_crossing_events WHERE id = :id")
    suspend fun getCrossingById(id: Long): TollCrossingEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCrossing(event: TollCrossingEventEntity): Long

    @Query("UPDATE toll_crossing_events SET status = :status, linkedExpenseId = :linkedExpenseId WHERE id = :id")
    suspend fun updateCrossingStatus(id: Long, status: String, linkedExpenseId: Long?)

    @Query("UPDATE toll_crossing_events SET feeAmount = :feeAmount, currencyCode = :currencyCode, isEstimated = 0 WHERE id = :id")
    suspend fun updateCrossingFee(id: Long, feeAmount: Double, currencyCode: String)

    @Query("DELETE FROM toll_crossing_events WHERE id = :id")
    suspend fun deleteCrossing(id: Long)

    @Query("DELETE FROM toll_crossing_events WHERE tripId = :tripId")
    suspend fun clearCrossingsForTrip(tripId: Long)
}

@Dao
interface CurrencyRateDao {
    @Query("SELECT * FROM currency_rates ORDER BY code COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<CurrencyRateEntity>>

    @Query("SELECT * FROM currency_rates ORDER BY code COLLATE NOCASE ASC")
    suspend fun getAllSnapshot(): List<CurrencyRateEntity>

    @Query("SELECT COUNT(*) FROM currency_rates")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rate: CurrencyRateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rates: List<CurrencyRateEntity>)

    @Query("DELETE FROM currency_rates WHERE code = :code")
    suspend fun deleteByCode(code: String)
}

@Dao
interface TravelNoteDao {
    @Query("SELECT * FROM travel_notes WHERE tripId = :tripId ORDER BY isPinned DESC, updatedAt DESC, id DESC")
    fun observeForTrip(tripId: Long): Flow<List<TravelNoteEntity>>

    @Query("SELECT * FROM travel_notes WHERE tripId = :tripId ORDER BY isPinned DESC, category ASC, updatedAt DESC")
    suspend fun getForTripSnapshot(tripId: Long): List<TravelNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: TravelNoteEntity): Long

    @Query("UPDATE travel_notes SET isPinned = :pinned, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM travel_notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM travel_notes WHERE tripId = :tripId")
    suspend fun clearForTrip(tripId: Long)
}

@Dao
interface WeatherForecastDao {
    @Query("SELECT * FROM weather_forecasts WHERE areaKey = :areaKey ORDER BY dateIso ASC")
    fun observeForArea(areaKey: String): Flow<List<WeatherForecastEntity>>

    @Query("SELECT * FROM weather_forecasts WHERE areaKey = :areaKey ORDER BY dateIso ASC")
    suspend fun getForAreaSnapshot(areaKey: String): List<WeatherForecastEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<WeatherForecastEntity>)

    @Query("DELETE FROM weather_forecasts WHERE areaKey = :areaKey")
    suspend fun deleteForArea(areaKey: String)
}

@Dao
interface TourDao {
    @Query("SELECT * FROM tour_sessions ORDER BY startedAt DESC")
    fun observeAllSessions(): Flow<List<TourSessionEntity>>

    @Query("SELECT * FROM tour_sessions WHERE id = :sessionId")
    fun observeSession(sessionId: Long): Flow<TourSessionEntity?>

    @Query("SELECT * FROM tour_sessions WHERE id = :sessionId")
    suspend fun getSessionById(sessionId: Long): TourSessionEntity?

    @Query("SELECT * FROM tour_sessions WHERE status = 'RECORDING' ORDER BY startedAt DESC LIMIT 1")
    suspend fun getActiveRecordingSession(): TourSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: TourSessionEntity): Long

    @Query("UPDATE tour_sessions SET totalDistanceKm = :distKm, durationMinutes = :durMin, stopCount = :stops, endAreaLabel = :endLabel WHERE id = :sessionId")
    suspend fun updateSessionProgress(sessionId: Long, distKm: Double, durMin: Int, stops: Int, endLabel: String)

    @Query("UPDATE tour_sessions SET status = 'COMPLETED', endedAt = :endedAt, totalDistanceKm = :distKm, durationMinutes = :durMin, stopCount = :stops, endAreaLabel = :endLabel WHERE id = :sessionId")
    suspend fun finishSession(sessionId: Long, endedAt: Long, distKm: Double, durMin: Int, stops: Int, endLabel: String)

    @Query("UPDATE tour_sessions SET storyScript = :script, storyEngine = :engine WHERE id = :sessionId")
    suspend fun updateStoryScript(sessionId: Long, script: String, engine: String)

    @Query("UPDATE tour_sessions SET collagePath = :path WHERE id = :sessionId")
    suspend fun updateCollagePath(sessionId: Long, path: String)

    @Query("UPDATE tour_sessions SET videoPath = :path WHERE id = :sessionId")
    suspend fun updateVideoPath(sessionId: Long, path: String)

    @Query("DELETE FROM tour_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoint(point: TourPointEntity)

    @Query("SELECT * FROM tour_points WHERE sessionId = :sessionId ORDER BY recordedAt ASC")
    fun observePointsForSession(sessionId: Long): Flow<List<TourPointEntity>>

    @Query("SELECT * FROM tour_points WHERE sessionId = :sessionId ORDER BY recordedAt ASC")
    suspend fun getPointsForSessionSnapshot(sessionId: Long): List<TourPointEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMoment(moment: TourMomentEntity): Long

    @Query("SELECT * FROM tour_moments WHERE sessionId = :sessionId ORDER BY visitedAt ASC")
    fun observeMomentsForSession(sessionId: Long): Flow<List<TourMomentEntity>>

    @Query("SELECT * FROM tour_moments WHERE sessionId = :sessionId ORDER BY visitedAt ASC")
    suspend fun getMomentsForSessionSnapshot(sessionId: Long): List<TourMomentEntity>

    @Query("DELETE FROM tour_moments WHERE id = :id")
    suspend fun deleteMoment(id: Long)
}


