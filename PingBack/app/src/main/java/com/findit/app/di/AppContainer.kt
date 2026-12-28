package com.findit.app.di

import android.content.Context
import androidx.room.withTransaction
import com.findit.app.data.local.FindItDatabase
import com.findit.app.data.local.preferences.SharedPrefsUserPreferencesRepository
import com.findit.app.data.local.storage.LocalReportImageStorage
import com.findit.app.data.repository.NotificationRepositoryImpl
import com.findit.app.data.repository.RecoveryRequestRepositoryImpl
import com.findit.app.data.repository.ReportRepositoryImpl
import com.findit.app.domain.repository.NotificationRepository
import com.findit.app.domain.repository.RecoveryRequestRepository
import com.findit.app.domain.repository.ReportImageStorage
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.domain.repository.UserPreferencesRepository

/**
 * Creates the objects the app needs to run.
 * Screens talk to repositories, not to Room or SharedPreferences directly.
 */
class AppContainer(context: Context) {
    private val database = FindItDatabase.getInstance(context)

    val reportRepository: ReportRepository = ReportRepositoryImpl(
        reportDao = database.reportDao(),
    )

    val recoveryRequestRepository: RecoveryRequestRepository = RecoveryRequestRepositoryImpl(
        recoveryRequestDao = database.recoveryRequestDao(),
        reportDao = database.reportDao(),
        notificationDao = database.notificationDao(),
        runInTransaction = { block -> database.withTransaction { block() } },
    )

    val notificationRepository: NotificationRepository = NotificationRepositoryImpl(
        notificationDao = database.notificationDao(),
    )

    val userPreferencesRepository: UserPreferencesRepository =
        SharedPrefsUserPreferencesRepository(context)

    val reportImageStorage: ReportImageStorage =
        LocalReportImageStorage(context)
}
