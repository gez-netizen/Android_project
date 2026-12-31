package com.findit.app.domain.model

/**
 * Per-record synchronization state tracked locally in Room.
 */
enum class SyncState {
    PENDING_UPLOAD,
    PENDING_DELETE,
    SYNCED,
    ;

    companion object {
        fun fromStorageName(raw: String?): SyncState {
            return entries.firstOrNull { it.name == raw } ?: PENDING_UPLOAD
        }
    }
}

/**
 * User-visible cloud synchronization status surfaced across top-level screens.
 */
sealed interface CloudSyncStatus {
    data object LocalOnly : CloudSyncStatus

    data object Offline : CloudSyncStatus

    data object Syncing : CloudSyncStatus

    data class Synced(val lastSyncedAtEpochMillis: Long) : CloudSyncStatus

    data class SyncFailed(
        val message: String,
        val lastSyncedAtEpochMillis: Long? = null,
        val diagnosticCode: String? = null,
    ) : CloudSyncStatus
}
