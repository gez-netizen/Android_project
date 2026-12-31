package com.findit.app.fakes

import com.findit.app.data.remote.CloudAuthDataSource
import com.findit.app.data.remote.CloudImageStorageService
import com.findit.app.data.remote.CloudMatchPreferenceDataSource
import com.findit.app.data.remote.CloudNotificationDataSource
import com.findit.app.data.remote.CloudNotificationDto
import com.findit.app.data.remote.CloudRecoveryRequestDataSource
import com.findit.app.data.remote.CloudRecoveryRequestDto
import com.findit.app.data.remote.CloudReportDataSource
import com.findit.app.data.remote.CloudReportDto
import com.findit.app.data.remote.CloudUserDataSource
import com.findit.app.data.remote.CloudUserProfile
import com.findit.app.data.sync.NetworkMonitor
import com.findit.app.data.sync.SyncScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeCloudAuthDataSource : CloudAuthDataSource {
    data class Account(
        val uid: String,
        val fullName: String,
        val email: String,
        val password: String,
    )

    private val accountsByEmail = mutableMapOf<String, Account>()
    private var nextUid = 1
    var activeAccount: Account? = null

    var simulatedAuthError: Throwable? = null
    var shouldFailSignOut: Boolean = false
    val passwordResetRequests = mutableListOf<String>()

    override val currentUid: String?
        get() = activeAccount?.uid

    override val currentEmail: String?
        get() = activeAccount?.email

    override val currentDisplayName: String?
        get() = activeAccount?.fullName

    fun seedAccount(
        uid: String,
        fullName: String,
        email: String,
        password: String,
        signedIn: Boolean = false,
    ) {
        val cleanEmail = email.trim().lowercase()
        val account = Account(uid = uid, fullName = fullName, email = cleanEmail, password = password)
        accountsByEmail[cleanEmail] = account
        if (signedIn) activeAccount = account
    }

    override suspend fun registerWithEmail(
        fullName: String,
        email: String,
        password: String,
    ): Result<CloudUserProfile> {
        simulatedAuthError?.let { return Result.failure(it) }
        val cleanEmail = email.trim().lowercase()
        if (accountsByEmail.containsKey(cleanEmail)) {
            return Result.failure(IllegalStateException("An account with this email already exists."))
        }
        val uid = "firebase_uid_${nextUid++}"
        val account = Account(uid = uid, fullName = fullName, email = cleanEmail, password = password)
        accountsByEmail[cleanEmail] = account
        activeAccount = account
        return Result.success(CloudUserProfile(uid = uid, fullName = fullName, email = cleanEmail))
    }

    override suspend fun signInWithEmail(email: String, password: String): Result<CloudUserProfile> {
        simulatedAuthError?.let { return Result.failure(it) }
        val cleanEmail = email.trim().lowercase()
        val account = accountsByEmail[cleanEmail]
            ?: return Result.failure(IllegalArgumentException("Incorrect email or password."))
        if (account.password != password) {
            return Result.failure(IllegalArgumentException("Incorrect email or password."))
        }
        activeAccount = account
        return Result.success(
            CloudUserProfile(
                uid = account.uid,
                fullName = account.fullName,
                email = account.email,
            ),
        )
    }

    override suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        simulatedAuthError?.let { return Result.failure(it) }
        passwordResetRequests += email.trim().lowercase()
        return Result.success(Unit)
    }

    override suspend fun updateDisplayName(fullName: String): Result<Unit> {
        simulatedAuthError?.let { return Result.failure(it) }
        val current = activeAccount ?: return Result.failure(IllegalStateException("Not signed in."))
        val updated = current.copy(fullName = fullName)
        accountsByEmail[updated.email] = updated
        activeAccount = updated
        return Result.success(Unit)
    }

    override suspend fun updatePassword(currentPassword: String, newPassword: String): Result<Unit> {
        simulatedAuthError?.let { return Result.failure(it) }
        val current = activeAccount ?: return Result.failure(IllegalStateException("Not signed in."))
        if (current.password != currentPassword) {
            return Result.failure(IllegalArgumentException("Current password is incorrect."))
        }
        val updated = current.copy(password = newPassword)
        accountsByEmail[updated.email] = updated
        activeAccount = updated
        return Result.success(Unit)
    }

    override suspend fun signOut() {
        if (shouldFailSignOut) {
            throw IllegalStateException("Simulated FirebaseAuth signOut failure")
        }
        activeAccount = null
    }
}

class FakeCloudUserDataSource : CloudUserDataSource {
    val profiles = mutableMapOf<String, CloudUserProfile>()
    val deviceTokens = mutableMapOf<Pair<String, String>, String>()

    override suspend fun upsertUserProfile(profile: CloudUserProfile): Result<Unit> {
        profiles[profile.uid] = profile
        return Result.success(Unit)
    }

    override suspend fun getUserProfile(uid: String): CloudUserProfile? = profiles[uid]

    override suspend fun updateMatchAlerts(
        uid: String,
        enabled: Boolean,
        updatedAtEpochMillis: Long,
    ): Result<Unit> {
        val current = profiles[uid] ?: CloudUserProfile(uid = uid, fullName = "", email = "")
        profiles[uid] = current.copy(
            matchAlertsEnabled = enabled,
            updatedAtEpochMillis = updatedAtEpochMillis,
        )
        return Result.success(Unit)
    }

    override suspend fun registerDeviceToken(
        uid: String,
        deviceId: String,
        token: String,
        updatedAtEpochMillis: Long,
    ): Result<Unit> {
        deviceTokens[uid to deviceId] = token
        return Result.success(Unit)
    }

    override suspend fun unregisterDeviceToken(uid: String, deviceId: String): Result<Unit> {
        deviceTokens.remove(uid to deviceId)
        return Result.success(Unit)
    }
}

class FakeCloudReportDataSource(
    var currentUidProvider: () -> String? = { null },
) : CloudReportDataSource {
    val reports = MutableStateFlow<Map<String, CloudReportDto>>(emptyMap())
    var enforceSecurityRules: Boolean = true
    var simulatedError: Throwable? = null

    override fun observeRecentReports(limit: Int): Flow<List<CloudReportDto>> {
        return reports.map { map ->
            map.values.sortedByDescending { it.reportedAtEpochMillis }.take(limit)
        }
    }

    override suspend fun fetchRecentReports(limit: Int): Result<List<CloudReportDto>> {
        simulatedError?.let { return Result.failure(it) }
        return Result.success(reports.value.values.sortedByDescending { it.reportedAtEpochMillis }.take(limit))
    }

    override suspend fun upsertReport(report: CloudReportDto): Result<Unit> {
        simulatedError?.let { return Result.failure(it) }
        if (enforceSecurityRules) {
            val actorUid = currentUidProvider()
            if (actorUid.isNullOrBlank() || actorUid != report.ownerId) {
                return Result.failure(SecurityException("PERMISSION_DENIED: Cannot write report for another owner."))
            }
            val existing = reports.value[report.cloudId]
            if (existing != null && existing.ownerId != actorUid) {
                return Result.failure(SecurityException("PERMISSION_DENIED: Cannot modify another owner's report."))
            }
        }
        reports.update { it + (report.cloudId to report) }
        return Result.success(Unit)
    }

    override suspend fun softDeleteReport(
        cloudId: String,
        ownerId: String,
        deletedAtEpochMillis: Long,
    ): Result<Unit> {
        simulatedError?.let { return Result.failure(it) }
        if (enforceSecurityRules) {
            val actorUid = currentUidProvider()
            if (actorUid.isNullOrBlank() || actorUid != ownerId) {
                return Result.failure(SecurityException("PERMISSION_DENIED: Cannot delete report owned by another user."))
            }
        }
        val existing = reports.value[cloudId]
        val updated = (existing ?: CloudReportDto(
            cloudId = cloudId,
            title = "",
            description = "",
            category = "OTHER",
            kind = "LOST",
            status = "OPEN",
            location = "",
            eventDateEpochMillis = deletedAtEpochMillis,
            identifyingCharacteristics = null,
            cloudImagePath = null,
            reward = null,
            ownerId = ownerId,
            reportedAtEpochMillis = deletedAtEpochMillis,
            updatedAtEpochMillis = deletedAtEpochMillis,
            isDeleted = true,
        )).copy(
            isDeleted = true,
            updatedAtEpochMillis = deletedAtEpochMillis,
        )
        reports.update { it + (cloudId to updated) }
        return Result.success(Unit)
    }
}

class FakeCloudRecoveryRequestDataSource(
    var currentUidProvider: () -> String? = { null },
) : CloudRecoveryRequestDataSource {
    val requests = MutableStateFlow<Map<String, CloudRecoveryRequestDto>>(emptyMap())
    var enforceSecurityRules: Boolean = true
    var simulatedError: Throwable? = null

    override fun observeRequestsForUser(uid: String): Flow<List<CloudRecoveryRequestDto>> {
        return requests.map { map ->
            map.values.filter { it.requesterId == uid || it.reporterId == uid }
        }
    }

    override suspend fun fetchRequestsForUser(uid: String): Result<List<CloudRecoveryRequestDto>> {
        simulatedError?.let { return Result.failure(it) }
        return Result.success(
            requests.value.values.filter { it.requesterId == uid || it.reporterId == uid },
        )
    }

    override suspend fun upsertRequest(request: CloudRecoveryRequestDto): Result<Unit> {
        simulatedError?.let { return Result.failure(it) }
        if (enforceSecurityRules) {
            val actorUid = currentUidProvider()
            if (actorUid.isNullOrBlank()) {
                return Result.failure(SecurityException("PERMISSION_DENIED: Authentication required."))
            }
            val existing = requests.value[request.cloudId]
            if (existing == null) {
                if (request.requesterId != actorUid ||
                    request.requesterId == request.reporterId ||
                    request.status != "PENDING"
                ) {
                    return Result.failure(SecurityException("PERMISSION_DENIED: Invalid recovery request creation."))
                }
            } else {
                if (actorUid != existing.requesterId && actorUid != existing.reporterId) {
                    return Result.failure(SecurityException("PERMISSION_DENIED: Only participants can update request."))
                }
                if ((request.status == "APPROVED" || request.status == "REJECTED") &&
                    existing.status == "PENDING" &&
                    actorUid != existing.reporterId
                ) {
                    return Result.failure(SecurityException("PERMISSION_DENIED: Only item reporter can approve or reject."))
                }
            }
        }
        requests.update { it + (request.cloudId to request) }
        return Result.success(Unit)
    }
}

class FakeCloudNotificationDataSource(
    var currentUidProvider: () -> String? = { null },
) : CloudNotificationDataSource {
    val notifications = MutableStateFlow<Map<String, CloudNotificationDto>>(emptyMap())
    var enforceSecurityRules: Boolean = true

    override fun observeNotificationsForUser(uid: String): Flow<List<CloudNotificationDto>> {
        return notifications.map { map ->
            map.values.filter { it.recipientId == uid }
        }
    }

    override suspend fun fetchNotificationsForUser(uid: String): Result<List<CloudNotificationDto>> {
        if (enforceSecurityRules && currentUidProvider() != uid) {
            return Result.failure(SecurityException("PERMISSION_DENIED: Cannot read another user's notifications."))
        }
        return Result.success(notifications.value.values.filter { it.recipientId == uid })
    }

    override suspend fun upsertNotification(notification: CloudNotificationDto): Result<Unit> {
        notifications.update { it + (notification.cloudId to notification) }
        return Result.success(Unit)
    }

    override suspend fun markAsRead(recipientId: String, cloudId: String): Result<Unit> {
        if (enforceSecurityRules && currentUidProvider() != recipientId) {
            return Result.failure(SecurityException("PERMISSION_DENIED"))
        }
        val existing = notifications.value[cloudId] ?: return Result.success(Unit)
        notifications.update { it + (cloudId to existing.copy(isUnread = false)) }
        return Result.success(Unit)
    }

    override suspend fun markAllAsRead(recipientId: String): Result<Unit> {
        if (enforceSecurityRules && currentUidProvider() != recipientId) {
            return Result.failure(SecurityException("PERMISSION_DENIED"))
        }
        notifications.update { map ->
            map.mapValues { (_, dto) ->
                if (dto.recipientId == recipientId) dto.copy(isUnread = false) else dto
            }
        }
        return Result.success(Unit)
    }

    override suspend fun clearAll(recipientId: String): Result<Unit> {
        if (enforceSecurityRules && currentUidProvider() != recipientId) {
            return Result.failure(SecurityException("PERMISSION_DENIED"))
        }
        notifications.update { map ->
            map.filterValues { it.recipientId != recipientId }
        }
        return Result.success(Unit)
    }
}

class FakeCloudMatchPreferenceDataSource : CloudMatchPreferenceDataSource {
    private val dismissed = MutableStateFlow<Map<String, Set<String>>>(emptyMap())

    override fun observeDismissedPairs(uid: String): Flow<Set<String>> {
        return dismissed.map { it[uid].orEmpty() }
    }

    override suspend fun setDismissedPair(
        uid: String,
        pairKey: String,
        updatedAtEpochMillis: Long,
    ): Result<Unit> {
        dismissed.update { map ->
            map + (uid to (map[uid].orEmpty() + pairKey))
        }
        return Result.success(Unit)
    }
}

class FakeCloudImageStorageService : CloudImageStorageService {
    var shouldFailUpload: Boolean = false
    var shouldFailDownload: Boolean = false
    val uploadedImages = mutableMapOf<String, String>()
    val deletedPaths = mutableListOf<String>()

    override suspend fun uploadReportImage(
        ownerId: String,
        reportCloudId: String,
        localFilePath: String,
    ): Result<String> {
        if (shouldFailUpload) {
            return Result.failure(IllegalStateException("Simulated Storage upload failure"))
        }
        val cloudPath = "report_images/$ownerId/$reportCloudId.jpg"
        uploadedImages[cloudPath] = localFilePath
        return Result.success(cloudPath)
    }

    override suspend fun ensureLocalCachedImage(cloudImagePath: String, forceRefresh: Boolean): Result<String> {
        if (shouldFailDownload) {
            return Result.failure(IllegalStateException("Simulated Storage download failure"))
        }
        return Result.success("/cache/report_images/${cloudImagePath.replace('/', '_')}")
    }

    override suspend fun deleteReportImage(cloudImagePath: String): Result<Unit> {
        deletedPaths += cloudImagePath
        uploadedImages.remove(cloudImagePath)
        return Result.success(Unit)
    }
}

class FakeNetworkMonitor(initialOnline: Boolean = true) : NetworkMonitor {
    private var online = initialOnline

    override fun isOnline(): Boolean = online

    fun setOnline(isOnline: Boolean) {
        online = isOnline
    }
}

class FakeSyncScheduler : SyncScheduler {
    var oneTimeEnqueuedCount = 0

    override fun enqueueOneTimeSync() {
        oneTimeEnqueuedCount++
    }
}
