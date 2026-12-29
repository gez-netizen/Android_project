package com.findit.app.domain.repository

import com.findit.app.domain.model.CloudSyncStatus
import kotlinx.coroutines.flow.StateFlow

/**
 * Domain-level abstraction for cloud synchronization state and triggers,
 * keeping presentation decoupled from WorkManager and Firebase SDKs.
 */
interface SyncCoordinator {
    val syncStatus: StateFlow<CloudSyncStatus>

    fun requestSync()

    suspend fun syncNow(): Result<Unit>

    suspend fun onMatchDismissed(userId: String, pairKey: String)

    suspend fun onMatchAlertsChanged(userId: String, enabled: Boolean)

    suspend fun onNotificationsCleared(userId: String) {}
}
