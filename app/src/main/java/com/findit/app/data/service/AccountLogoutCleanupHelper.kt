package com.findit.app.data.service

import com.findit.app.data.local.dao.NotificationDao
import com.findit.app.data.local.dao.RecoveryRequestDao
import com.findit.app.data.local.dao.ReportDao
import com.findit.app.data.local.dao.ReportMatchDao
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.SyncState
import com.findit.app.domain.repository.ReportImageStorage
import com.findit.app.domain.repository.UserRepository

/**
 * Performs transaction-safe, account-scoped local Room and cloud-image cache cleanup on logout
 * without touching Guest Demo data, local-only accounts, or unsynced pending work.
 */
class AccountLogoutCleanupHelper(
    private val userRepository: UserRepository,
    private val reportDao: ReportDao,
    private val recoveryRequestDao: RecoveryRequestDao,
    private val notificationDao: NotificationDao,
    private val reportMatchDao: ReportMatchDao,
    private val reportImageStorage: ReportImageStorage? = null,
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() },
) {
    suspend fun cleanupAccountData(uid: String) {
        if (uid.isBlank() || isDemoUserId(uid)) return

        runInTransaction {
            val localOnlyUserIds = userRepository.getLocalOnlyUserIds()
            if (uid in localOnlyUserIds) {
                return@runInTransaction
            }

            val protectedUserIds = (DemoPersona.entries.map { it.userId } + localOnlyUserIds).distinct()

            // Remove synced account-scoped notifications, recovery requests, and matches first
            // so foreign-key reference checks below accurately see remaining preserved links.
            notificationDao.deleteSyncedForRecipient(uid)
            recoveryRequestDao.deleteSyncedForAccount(uid, protectedUserIds)
            reportMatchDao.deleteForAccount(uid, protectedUserIds)

            val referencedReportIds = buildSet {
                addAll(recoveryRequestDao.getReferencedReportIds())
                addAll(notificationDao.getReferencedReportIds())
                addAll(reportMatchDao.getReferencedLostReportIds())
                addAll(reportMatchDao.getReferencedFoundReportIds())
            }

            val allReports = reportDao.getAllIncludingDeleted()
            for (report in allReports) {
                val canDeleteReport = report.ownerId == uid &&
                    report.ownerId !in protectedUserIds &&
                    report.syncState == SyncState.SYNCED.name &&
                    !report.isDeletedLocally &&
                    report.id !in referencedReportIds
                if (canDeleteReport) {
                    reportDao.deleteById(report.id)
                }
            }

            userRepository.deleteCloudUserMirror(uid)
        }

        // Clean orphaned cloud image caches only after the database transaction succeeds.
        val remainingReferencedImages = reportDao.getAllIncludingDeleted()
            .mapNotNull { it.imageUri?.takeIf { path -> path.isNotBlank() } }
            .toSet()
        reportImageStorage?.deleteOrphanedCloudImages(remainingReferencedImages)
    }

    private fun isDemoUserId(userId: String): Boolean {
        return DemoPersona.entries.any { it.userId == userId }
    }
}
