package com.findit.app.data.remote

import kotlinx.coroutines.flow.Flow

data class CloudUserProfile(
    val uid: String,
    val fullName: String,
    val email: String,
    val matchAlertsEnabled: Boolean = true,
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = 0L,
)

data class CloudReportDto(
    val cloudId: String,
    val title: String,
    val description: String,
    val category: String,
    val kind: String,
    val status: String,
    val location: String,
    val eventDateEpochMillis: Long,
    val identifyingCharacteristics: String?,
    val cloudImagePath: String?,
    val reward: String?,
    val ownerId: String,
    val reportedAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val isDeleted: Boolean = false,
)

data class CloudRecoveryRequestDto(
    val cloudId: String,
    val itemCloudId: String,
    val requesterId: String,
    val reporterId: String,
    val message: String,
    val privateVerificationDetails: String,
    val additionalNote: String?,
    val status: String,
    val reporterConfirmedRecovery: Boolean,
    val requesterAcknowledgedRecovery: Boolean,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)

data class CloudNotificationDto(
    val cloudId: String,
    val recipientId: String,
    val relatedReportCloudId: String?,
    val relatedRequestCloudId: String?,
    val relatedMatchPairKey: String?,
    val destination: String?,
    val eventKey: String?,
    val type: String,
    val title: String,
    val message: String,
    val isUnread: Boolean,
    val createdAtEpochMillis: Long,
)

interface CloudAuthDataSource {
    val currentUid: String?
    val currentEmail: String?
    val currentDisplayName: String?

    suspend fun registerWithEmail(fullName: String, email: String, password: String): Result<CloudUserProfile>

    suspend fun signInWithEmail(email: String, password: String): Result<CloudUserProfile>

    suspend fun sendPasswordResetEmail(email: String): Result<Unit>

    suspend fun updateDisplayName(fullName: String): Result<Unit>

    suspend fun updatePassword(currentPassword: String, newPassword: String): Result<Unit>

    suspend fun signOut()
}

interface CloudUserDataSource {
    suspend fun upsertUserProfile(profile: CloudUserProfile): Result<Unit>

    suspend fun getUserProfile(uid: String): CloudUserProfile?

    suspend fun updateMatchAlerts(uid: String, enabled: Boolean, updatedAtEpochMillis: Long): Result<Unit>

    suspend fun registerDeviceToken(uid: String, deviceId: String, token: String, updatedAtEpochMillis: Long): Result<Unit>

    suspend fun unregisterDeviceToken(uid: String, deviceId: String): Result<Unit>
}

interface CloudReportDataSource {
    fun observeRecentReports(limit: Int = DEFAULT_PAGE_LIMIT): Flow<List<CloudReportDto>>

    suspend fun fetchRecentReports(limit: Int = DEFAULT_PAGE_LIMIT): Result<List<CloudReportDto>>

    suspend fun upsertReport(report: CloudReportDto): Result<Unit>

    suspend fun softDeleteReport(cloudId: String, ownerId: String, deletedAtEpochMillis: Long): Result<Unit>

    companion object {
        const val DEFAULT_PAGE_LIMIT = 150
    }
}

interface CloudRecoveryRequestDataSource {
    fun observeRequestsForUser(uid: String): Flow<List<CloudRecoveryRequestDto>>

    suspend fun fetchRequestsForUser(uid: String): Result<List<CloudRecoveryRequestDto>>

    suspend fun upsertRequest(request: CloudRecoveryRequestDto): Result<Unit>
}

interface CloudNotificationDataSource {
    fun observeNotificationsForUser(uid: String): Flow<List<CloudNotificationDto>>

    suspend fun fetchNotificationsForUser(uid: String): Result<List<CloudNotificationDto>>

    suspend fun upsertNotification(notification: CloudNotificationDto): Result<Unit>

    suspend fun markAsRead(recipientId: String, cloudId: String): Result<Unit>

    suspend fun markAllAsRead(recipientId: String): Result<Unit>

    suspend fun clearAll(recipientId: String): Result<Unit>
}

interface CloudMatchPreferenceDataSource {
    fun observeDismissedPairs(uid: String): Flow<Set<String>>

    suspend fun setDismissedPair(uid: String, pairKey: String, updatedAtEpochMillis: Long): Result<Unit>
}

interface CloudImageStorageService {
    suspend fun uploadReportImage(ownerId: String, reportCloudId: String, localFilePath: String): Result<String>

    suspend fun ensureLocalCachedImage(cloudImagePath: String, forceRefresh: Boolean = false): Result<String>

    suspend fun deleteReportImage(cloudImagePath: String): Result<Unit>
}
