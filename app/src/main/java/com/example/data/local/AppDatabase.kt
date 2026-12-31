package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlaceEntity::class,
        MenuItemEntity::class,
        ReviewSnippetEntity::class,
        SummaryEntity::class,
        CachedAreaEntity::class,
        ScoutLogEntity::class,
        TripEntity::class,
        ItineraryItemEntity::class,
        PackingItemEntity::class,
        ExpenseEntity::class,
        CurrencyRateEntity::class,
        TravelNoteEntity::class,
        WeatherForecastEntity::class,
        TourSessionEntity::class,
        TourPointEntity::class,
        TourMomentEntity::class,
        TripMemberEntity::class,
        TollCheckpointEntity::class,
        TollCrossingEventEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun placeDao(): PlaceDao
    abstract fun menuDao(): MenuDao
    abstract fun reviewDao(): ReviewDao
    abstract fun summaryDao(): SummaryDao
    abstract fun cachedAreaDao(): CachedAreaDao
    abstract fun scoutLogDao(): ScoutLogDao
    abstract fun tripDao(): TripDao
    abstract fun itineraryDao(): ItineraryDao
    abstract fun packingDao(): PackingDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun currencyRateDao(): CurrencyRateDao
    abstract fun travelNoteDao(): TravelNoteDao
    abstract fun weatherForecastDao(): WeatherForecastDao
    abstract fun tourDao(): TourDao
    abstract fun tripMemberDao(): TripMemberDao
    abstract fun tollDao(): TollDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trips` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `areaLabel` TEXT NOT NULL,
                        `startDateEpochDay` INTEGER NOT NULL,
                        `dayCount` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `itinerary_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `tripId` INTEGER NOT NULL,
                        `dayIndex` INTEGER NOT NULL,
                        `placeId` TEXT,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `subType` TEXT NOT NULL,
                        `startMinuteOfDay` INTEGER NOT NULL,
                        `endMinuteOfDay` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `reminderEnabled` INTEGER NOT NULL,
                        `reminderMinutesBefore` INTEGER NOT NULL,
                        `reminderTriggerAtMillis` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`tripId`) REFERENCES `trips`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_itinerary_items_tripId` ON `itinerary_items` (`tripId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_itinerary_items_placeId` ON `itinerary_items` (`placeId`)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `packing_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `tripId` INTEGER NOT NULL,
                        `category` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `quantity` INTEGER NOT NULL,
                        `isPacked` INTEGER NOT NULL,
                        `isEssential` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `templateTag` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_packing_items_tripId` ON `packing_items` (`tripId`)")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `expenses` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `tripId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `currencyCode` TEXT NOT NULL,
                        `dayIndex` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `spentAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_tripId` ON `expenses` (`tripId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `currency_rates` (
                        `code` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `symbol` TEXT NOT NULL,
                        `unitsPerUsd` REAL NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`code`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `travel_notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `tripId` INTEGER NOT NULL,
                        `category` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `referenceCode` TEXT NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_travel_notes_tripId` ON `travel_notes` (`tripId`)")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `weather_forecasts` (
                        `areaKey` TEXT NOT NULL,
                        `locationLabel` TEXT NOT NULL,
                        `dateIso` TEXT NOT NULL,
                        `weatherCode` INTEGER NOT NULL,
                        `conditionLabel` TEXT NOT NULL,
                        `tempMaxC` REAL NOT NULL,
                        `tempMinC` REAL NOT NULL,
                        `precipProbPercent` INTEGER NOT NULL,
                        `windMaxKmh` REAL NOT NULL,
                        `planningTip` TEXT NOT NULL,
                        `isOutdoorIdeal` INTEGER NOT NULL,
                        `fetchedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`areaKey`, `dateIso`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tour_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `startAreaLabel` TEXT NOT NULL,
                        `endAreaLabel` TEXT NOT NULL,
                        `startedAt` INTEGER NOT NULL,
                        `endedAt` INTEGER NOT NULL,
                        `totalDistanceKm` REAL NOT NULL,
                        `durationMinutes` INTEGER NOT NULL,
                        `stopCount` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `storyScript` TEXT NOT NULL,
                        `storyEngine` TEXT NOT NULL,
                        `collagePath` TEXT NOT NULL,
                        `videoPath` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tour_points` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sessionId` INTEGER NOT NULL,
                        `lat` REAL NOT NULL,
                        `lon` REAL NOT NULL,
                        `speedMps` REAL NOT NULL,
                        `recordedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`sessionId`) REFERENCES `tour_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tour_points_sessionId` ON `tour_points` (`sessionId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tour_moments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sessionId` INTEGER NOT NULL,
                        `placeId` TEXT,
                        `placeName` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `subType` TEXT NOT NULL,
                        `lat` REAL NOT NULL,
                        `lon` REAL NOT NULL,
                        `note` TEXT NOT NULL,
                        `photoUri` TEXT NOT NULL,
                        `visitedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`sessionId`) REFERENCES `tour_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tour_moments_sessionId` ON `tour_moments` (`sessionId`)")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `places` ADD COLUMN `imageUrl` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `places` ADD COLUMN `menuUrl` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `places` ADD COLUMN `googleRatingCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `places` ADD COLUMN `googleMapsUri` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `places` ADD COLUMN `priceLevel` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `menu_items` ADD COLUMN `description` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `menu_items` ADD COLUMN `sourceLabel` TEXT NOT NULL DEFAULT 'Official Menu'")
                db.execSQL("ALTER TABLE `menu_items` ADD COLUMN `imageUrl` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `review_snippets` ADD COLUMN `authorName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `review_snippets` ADD COLUMN `relativeTime` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `review_snippets` ADD COLUMN `sourceType` TEXT NOT NULL DEFAULT 'WEB'")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `paidByMemberId` INTEGER")
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `splitMode` TEXT NOT NULL DEFAULT 'EQUAL'")
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `splitMemberIds` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `splitSharesJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `tollCheckpointId` INTEGER")
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `isAutoGenerated` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `expenses` ADD COLUMN `tags` TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_paidByMemberId` ON `expenses` (`paidByMemberId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_tollCheckpointId` ON `expenses` (`tollCheckpointId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trip_members` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `tripId` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        `email` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `colorHex` TEXT NOT NULL,
                        `defaultShareWeight` REAL NOT NULL,
                        `isSelf` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trip_members_tripId` ON `trip_members` (`tripId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `toll_checkpoints` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `tripId` INTEGER NOT NULL,
                        `osmId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `tollType` TEXT NOT NULL,
                        `lat` REAL NOT NULL,
                        `lon` REAL NOT NULL,
                        `triggerRadiusMeters` REAL NOT NULL,
                        `feeAmount` REAL NOT NULL,
                        `currencyCode` TEXT NOT NULL,
                        `vehicleClass` TEXT NOT NULL,
                        `isEstimated` INTEGER NOT NULL,
                        `isAutoTrackEnabled` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `areaKey` TEXT NOT NULL,
                        `lastCrossedAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_toll_checkpoints_tripId` ON `toll_checkpoints` (`tripId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_toll_checkpoints_osmId` ON `toll_checkpoints` (`osmId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `toll_crossing_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `tripId` INTEGER NOT NULL,
                        `tourSessionId` INTEGER,
                        `tollCheckpointId` INTEGER,
                        `tollName` TEXT NOT NULL,
                        `tollType` TEXT NOT NULL,
                        `crossedAt` INTEGER NOT NULL,
                        `lat` REAL NOT NULL,
                        `lon` REAL NOT NULL,
                        `feeAmount` REAL NOT NULL,
                        `currencyCode` TEXT NOT NULL,
                        `vehicleClass` TEXT NOT NULL,
                        `isEstimated` INTEGER NOT NULL,
                        `linkedExpenseId` INTEGER,
                        `wasAutoAdded` INTEGER NOT NULL,
                        `status` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_toll_crossing_events_tripId` ON `toll_crossing_events` (`tripId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_toll_crossing_events_tourSessionId` ON `toll_crossing_events` (`tourSessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_toll_crossing_events_tollCheckpointId` ON `toll_crossing_events` (`tollCheckpointId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_toll_crossing_events_linkedExpenseId` ON `toll_crossing_events` (`linkedExpenseId`)")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9
        )

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "roam_scout.db"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
