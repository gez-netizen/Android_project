package com.findit.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.findit.app.data.local.dao.NotificationDao
import com.findit.app.data.local.dao.RecoveryRequestDao
import com.findit.app.data.local.dao.ReportDao
import com.findit.app.data.local.dao.ReportMatchDao
import com.findit.app.data.local.dao.UserDao
import com.findit.app.data.local.entity.NotificationEntity
import com.findit.app.data.local.entity.RecoveryRequestEntity
import com.findit.app.data.local.entity.ReportEntity
import com.findit.app.data.local.entity.ReportMatchEntity
import com.findit.app.data.local.entity.UserEntity
import com.findit.app.domain.model.GUEST_DEMO_USER_ID

@Database(
    entities = [
        ReportEntity::class,
        RecoveryRequestEntity::class,
        NotificationEntity::class,
        UserEntity::class,
        ReportMatchEntity::class,
    ],
    version = 6,
    exportSchema = true,
)
abstract class FindItDatabase : RoomDatabase() {
    abstract fun reportDao(): ReportDao

    abstract fun recoveryRequestDao(): RecoveryRequestDao

    abstract fun notificationDao(): NotificationDao

    abstract fun userDao(): UserDao

    abstract fun reportMatchDao(): ReportMatchDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reports ADD COLUMN category TEXT NOT NULL DEFAULT 'OTHER'")
                db.execSQL("ALTER TABLE reports ADD COLUMN eventDateEpochMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE reports ADD COLUMN identifyingCharacteristics TEXT")
                db.execSQL("ALTER TABLE reports ADD COLUMN imageUri TEXT")
                db.execSQL("ALTER TABLE reports ADD COLUMN reward TEXT")
                db.execSQL("ALTER TABLE reports ADD COLUMN ownerId TEXT NOT NULL DEFAULT '$GUEST_DEMO_USER_ID'")
                db.execSQL("ALTER TABLE reports ADD COLUMN updatedAtEpochMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE reports SET eventDateEpochMillis = reportedAtEpochMillis WHERE eventDateEpochMillis = 0")
                db.execSQL("UPDATE reports SET updatedAtEpochMillis = reportedAtEpochMillis WHERE updatedAtEpochMillis = 0")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recovery_requests` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `itemId` INTEGER NOT NULL,
                        `requesterId` TEXT NOT NULL,
                        `reporterId` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `privateVerificationDetails` TEXT NOT NULL,
                        `additionalNote` TEXT,
                        `status` TEXT NOT NULL,
                        `reporterConfirmedRecovery` INTEGER NOT NULL DEFAULT 0,
                        `requesterAcknowledgedRecovery` INTEGER NOT NULL DEFAULT 0,
                        `createdAtEpochMillis` INTEGER NOT NULL,
                        `updatedAtEpochMillis` INTEGER NOT NULL,
                        FOREIGN KEY(`itemId`) REFERENCES `reports`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recovery_requests_itemId` ON `recovery_requests` (`itemId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recovery_requests_requesterId` ON `recovery_requests` (`requesterId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recovery_requests_reporterId` ON `recovery_requests` (`reporterId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recovery_requests_itemId_requesterId` ON `recovery_requests` (`itemId`, `requesterId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notifications` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `recipientId` TEXT NOT NULL,
                        `relatedReportId` INTEGER,
                        `relatedRequestId` INTEGER,
                        `type` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `isUnread` INTEGER NOT NULL DEFAULT 1,
                        `createdAtEpochMillis` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_recipientId` ON `notifications` (`recipientId`)")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `users` (
                        `id` TEXT NOT NULL,
                        `fullName` TEXT NOT NULL,
                        `email` TEXT NOT NULL,
                        `passwordHash` TEXT NOT NULL,
                        `createdAtEpochMillis` INTEGER NOT NULL,
                        `updatedAtEpochMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_users_email` ON `users` (`email`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reports_ownerId` ON `reports` (`ownerId`)")
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notifications ADD COLUMN relatedMatchId INTEGER")
                db.execSQL("ALTER TABLE notifications ADD COLUMN destination TEXT")
                db.execSQL("ALTER TABLE notifications ADD COLUMN eventKey TEXT")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_notifications_recipientId_eventKey` " +
                        "ON `notifications` (`recipientId`, `eventKey`)",
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `report_matches` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `lostReportId` INTEGER NOT NULL,
                        `foundReportId` INTEGER NOT NULL,
                        `lostOwnerId` TEXT NOT NULL,
                        `foundOwnerId` TEXT NOT NULL,
                        `score` INTEGER NOT NULL,
                        `matchLevel` TEXT NOT NULL,
                        `reasonsText` TEXT NOT NULL,
                        `dismissedByLostOwner` INTEGER NOT NULL DEFAULT 0,
                        `dismissedByFoundOwner` INTEGER NOT NULL DEFAULT 0,
                        `notifiedLostOwner` INTEGER NOT NULL DEFAULT 0,
                        `notifiedFoundOwner` INTEGER NOT NULL DEFAULT 0,
                        `createdAtEpochMillis` INTEGER NOT NULL,
                        `updatedAtEpochMillis` INTEGER NOT NULL,
                        FOREIGN KEY(`lostReportId`) REFERENCES `reports`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`foundReportId`) REFERENCES `reports`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_report_matches_lostReportId_foundReportId` " +
                        "ON `report_matches` (`lostReportId`, `foundReportId`)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_matches_lostReportId` ON `report_matches` (`lostReportId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_matches_foundReportId` ON `report_matches` (`foundReportId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_matches_lostOwnerId` ON `report_matches` (`lostOwnerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_report_matches_foundOwnerId` ON `report_matches` (`foundOwnerId`)")
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reports ADD COLUMN cloudId TEXT")
                db.execSQL("ALTER TABLE reports ADD COLUMN cloudImagePath TEXT")
                db.execSQL("ALTER TABLE reports ADD COLUMN syncState TEXT NOT NULL DEFAULT 'PENDING_UPLOAD'")
                db.execSQL("ALTER TABLE reports ADD COLUMN isDeletedLocally INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_reports_cloudId` ON `reports` (`cloudId`)")

                db.execSQL("ALTER TABLE recovery_requests ADD COLUMN cloudId TEXT")
                db.execSQL("ALTER TABLE recovery_requests ADD COLUMN itemCloudId TEXT")
                db.execSQL("ALTER TABLE recovery_requests ADD COLUMN syncState TEXT NOT NULL DEFAULT 'PENDING_UPLOAD'")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_recovery_requests_cloudId` " +
                        "ON `recovery_requests` (`cloudId`)",
                )

                db.execSQL("ALTER TABLE notifications ADD COLUMN cloudId TEXT")
                db.execSQL("ALTER TABLE notifications ADD COLUMN syncState TEXT NOT NULL DEFAULT 'PENDING_UPLOAD'")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_notifications_cloudId` " +
                        "ON `notifications` (`cloudId`)",
                )
            }
        }

        @Volatile
        private var instance: FindItDatabase? = null

        fun getInstance(context: Context): FindItDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FindItDatabase::class.java,
                    "findit.db",
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                    )
                    .build()
                    .also { instance = it }
            }
        }
    }
}
