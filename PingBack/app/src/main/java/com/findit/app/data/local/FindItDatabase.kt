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
import com.findit.app.data.local.entity.NotificationEntity
import com.findit.app.data.local.entity.RecoveryRequestEntity
import com.findit.app.data.local.entity.ReportEntity
import com.findit.app.domain.model.GUEST_DEMO_USER_ID

@Database(
    entities = [
        ReportEntity::class,
        RecoveryRequestEntity::class,
        NotificationEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class FindItDatabase : RoomDatabase() {
    abstract fun reportDao(): ReportDao

    abstract fun recoveryRequestDao(): RecoveryRequestDao

    abstract fun notificationDao(): NotificationDao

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

        @Volatile
        private var instance: FindItDatabase? = null

        fun getInstance(context: Context): FindItDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FindItDatabase::class.java,
                    "findit.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
