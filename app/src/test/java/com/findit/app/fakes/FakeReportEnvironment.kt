package com.findit.app.fakes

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
import com.findit.app.domain.model.ThemeMode
import com.findit.app.domain.model.UserPreferences
import com.findit.app.domain.repository.ReportImageStorage
import com.findit.app.domain.repository.SessionRecord
import com.findit.app.domain.repository.SessionStorage
import com.findit.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeReportDao : ReportDao {
    private var nextId = 1L
    private val items = MutableStateFlow<List<ReportEntity>>(emptyList())

    fun snapshot(): List<ReportEntity> = items.value.toList()

    fun restore(snapshot: List<ReportEntity>) {
        items.value = snapshot.toList()
    }

    override fun observeAll(): Flow<List<ReportEntity>> {
        return items.map { list ->
            list.filter { !it.isDeletedLocally }.sortedByDescending { it.reportedAtEpochMillis }
        }
    }

    override suspend fun getAll(): List<ReportEntity> {
        return items.value.filter { !it.isDeletedLocally }.sortedByDescending { it.reportedAtEpochMillis }
    }

    override fun observeByOwner(ownerId: String): Flow<List<ReportEntity>> {
        return items.map { list ->
            list.filter { it.ownerId == ownerId && !it.isDeletedLocally }
                .sortedByDescending { it.reportedAtEpochMillis }
        }
    }

    override fun observeById(reportId: Long): Flow<ReportEntity?> {
        return items.map { list -> list.firstOrNull { it.id == reportId && !it.isDeletedLocally } }
    }

    override suspend fun getById(reportId: Long): ReportEntity? {
        return items.value.firstOrNull { it.id == reportId && !it.isDeletedLocally }
    }

    override suspend fun getAllIncludingDeleted(): List<ReportEntity> {
        return items.value
    }

    override suspend fun getByIdIncludingDeleted(reportId: Long): ReportEntity? {
        return items.value.firstOrNull { it.id == reportId }
    }

    override suspend fun getByCloudId(cloudId: String): ReportEntity? {
        return items.value.firstOrNull { it.cloudId == cloudId }
    }

    override suspend fun getPendingSync(): List<ReportEntity> {
        return items.value.filter { it.syncState != "SYNCED" }
    }

    override suspend fun insert(entity: ReportEntity): Long {
        val assignedId = if (entity.id == 0L) nextId++ else entity.id
        val stored = entity.copy(id = assignedId)
        items.update { it + stored }
        return assignedId
    }

    override suspend fun update(entity: ReportEntity): Int {
        var updatedCount = 0
        items.update { list ->
            list.map { existing ->
                if (existing.id == entity.id) {
                    updatedCount++
                    entity
                } else {
                    existing
                }
            }
        }
        return updatedCount
    }

    override suspend fun updateStatus(reportId: Long, status: String, updatedAtEpochMillis: Long): Int {
        var updatedCount = 0
        items.update { list ->
            list.map { existing ->
                if (existing.id == reportId) {
                    updatedCount++
                    existing.copy(
                        status = status,
                        updatedAtEpochMillis = updatedAtEpochMillis,
                        syncState = "PENDING_UPLOAD",
                    )
                } else {
                    existing
                }
            }
        }
        return updatedCount
    }

    override suspend fun updateStatusSynced(reportId: Long, status: String, updatedAtEpochMillis: Long): Int {
        var updatedCount = 0
        items.update { list ->
            list.map { existing ->
                if (existing.id == reportId) {
                    updatedCount++
                    existing.copy(
                        status = status,
                        updatedAtEpochMillis = updatedAtEpochMillis,
                        syncState = "SYNCED",
                    )
                } else {
                    existing
                }
            }
        }
        return updatedCount
    }

    override suspend fun markDeletedLocally(reportId: Long, updatedAtEpochMillis: Long): Int {
        var updatedCount = 0
        items.update { list ->
            list.map { existing ->
                if (existing.id == reportId) {
                    updatedCount++
                    existing.copy(
                        isDeletedLocally = true,
                        syncState = "PENDING_DELETE",
                        updatedAtEpochMillis = updatedAtEpochMillis,
                    )
                } else {
                    existing
                }
            }
        }
        return updatedCount
    }

    override suspend fun deleteById(reportId: Long): Int {
        val before = items.value.size
        items.update { list -> list.filterNot { it.id == reportId } }
        return before - items.value.size
    }

    override suspend fun reassignOwner(oldOwnerId: String, newOwnerId: String): Int {
        var updatedCount = 0
        items.update { list ->
            list.map { existing ->
                if (existing.ownerId == oldOwnerId) {
                    updatedCount++
                    existing.copy(ownerId = newOwnerId, syncState = "PENDING_UPLOAD")
                } else {
                    existing
                }
            }
        }
        return updatedCount
    }
}

class FakeRecoveryRequestDao : RecoveryRequestDao {
    private var nextId = 1L
    private val items = MutableStateFlow<List<RecoveryRequestEntity>>(emptyList())

    fun snapshot(): List<RecoveryRequestEntity> = items.value.toList()

    fun restore(snapshot: List<RecoveryRequestEntity>) {
        items.value = snapshot.toList()
    }

    override fun observeByRequester(userId: String): Flow<List<RecoveryRequestEntity>> {
        return items.map { list ->
            list.filter { it.requesterId == userId }
                .sortedByDescending { it.updatedAtEpochMillis }
        }
    }

    override fun observeByReporter(userId: String): Flow<List<RecoveryRequestEntity>> {
        return items.map { list ->
            list.filter { it.reporterId == userId }
                .sortedByDescending { it.updatedAtEpochMillis }
        }
    }

    override fun observeByItemId(itemId: Long): Flow<List<RecoveryRequestEntity>> {
        return items.map { list ->
            list.filter { it.itemId == itemId }
                .sortedByDescending { it.createdAtEpochMillis }
        }
    }

    override fun observeById(requestId: Long): Flow<RecoveryRequestEntity?> {
        return items.map { list -> list.firstOrNull { it.id == requestId } }
    }

    override suspend fun getById(requestId: Long): RecoveryRequestEntity? {
        return items.value.firstOrNull { it.id == requestId }
    }

    override suspend fun getByCloudId(cloudId: String): RecoveryRequestEntity? {
        return items.value.firstOrNull { it.cloudId == cloudId }
    }

    override suspend fun getPendingSync(): List<RecoveryRequestEntity> {
        return items.value.filter { it.syncState != "SYNCED" }
    }

    override suspend fun reassignRequester(oldUserId: String, newUserId: String): Int {
        var count = 0
        items.update { list ->
            list.map { existing ->
                if (existing.requesterId == oldUserId) {
                    count++
                    existing.copy(requesterId = newUserId, syncState = "PENDING_UPLOAD")
                } else {
                    existing
                }
            }
        }
        return count
    }

    override suspend fun reassignReporter(oldUserId: String, newUserId: String): Int {
        var count = 0
        items.update { list ->
            list.map { existing ->
                if (existing.reporterId == oldUserId) {
                    count++
                    existing.copy(reporterId = newUserId, syncState = "PENDING_UPLOAD")
                } else {
                    existing
                }
            }
        }
        return count
    }

    override suspend fun getActiveRequestForItemAndUser(
        itemId: Long,
        requesterId: String,
    ): RecoveryRequestEntity? {
        return items.value.firstOrNull {
            it.itemId == itemId &&
                it.requesterId == requesterId &&
                (it.status == "PENDING" || it.status == "APPROVED")
        }
    }

    override suspend fun getPendingRequestsForItem(itemId: Long): List<RecoveryRequestEntity> {
        return items.value.filter { it.itemId == itemId && it.status == "PENDING" }
    }

    override suspend fun getActiveRequestsForItem(itemId: Long): List<RecoveryRequestEntity> {
        return items.value.filter { it.itemId == itemId && (it.status == "PENDING" || it.status == "APPROVED") }
    }

    override suspend fun insert(entity: RecoveryRequestEntity): Long {
        val assignedId = if (entity.id == 0L) nextId++ else entity.id
        val stored = entity.copy(id = assignedId)
        items.update { it + stored }
        return assignedId
    }

    override suspend fun update(entity: RecoveryRequestEntity): Int {
        var updatedCount = 0
        items.update { list ->
            list.map { existing ->
                if (existing.id == entity.id) {
                    updatedCount++
                    entity
                } else {
                    existing
                }
            }
        }
        return updatedCount
    }

    override suspend fun deleteSyncedForAccount(userId: String, protectedUserIds: List<String>): Int {
        val protectedSet = protectedUserIds.toSet()
        val before = items.value.size
        items.update { list ->
            list.filterNot {
                it.syncState == "SYNCED" &&
                    (it.requesterId == userId || it.reporterId == userId) &&
                    it.requesterId !in protectedSet &&
                    it.reporterId !in protectedSet
            }
        }
        return before - items.value.size
    }

    override suspend fun getReferencedReportIds(): List<Long> {
        return items.value.map { it.itemId }.distinct()
    }
}

class FakeNotificationDao : NotificationDao {
    private var nextId = 1L
    private val items = MutableStateFlow<List<NotificationEntity>>(emptyList())

    fun snapshot(): List<NotificationEntity> = items.value.toList()

    fun restore(snapshot: List<NotificationEntity>) {
        items.value = snapshot.toList()
    }

    override fun observeByRecipient(recipientId: String): Flow<List<NotificationEntity>> {
        return items.map { list ->
            list.filter { it.recipientId == recipientId }
                .sortedByDescending { it.createdAtEpochMillis }
        }
    }

    override suspend fun getById(notificationId: Long): NotificationEntity? {
        return items.value.firstOrNull { it.id == notificationId }
    }

    override suspend fun getByCloudId(cloudId: String): NotificationEntity? {
        return items.value.firstOrNull { it.cloudId == cloudId }
    }

    override suspend fun getPendingSync(): List<NotificationEntity> {
        return items.value.filter { it.syncState != "SYNCED" }
    }

    override suspend fun reassignRecipient(oldUserId: String, newUserId: String): Int {
        var count = 0
        items.update { list ->
            list.map { existing ->
                if (existing.recipientId == oldUserId) {
                    count++
                    existing.copy(recipientId = newUserId, syncState = "PENDING_UPLOAD")
                } else {
                    existing
                }
            }
        }
        return count
    }

    override suspend fun insert(entity: NotificationEntity): Long {
        if (entity.eventKey != null && items.value.any {
                it.recipientId == entity.recipientId && it.eventKey == entity.eventKey
            }
        ) {
            return -1L
        }
        val assignedId = if (entity.id == 0L) nextId++ else entity.id
        val stored = entity.copy(id = assignedId)
        items.update { it + stored }
        return assignedId
    }

    override suspend fun markAsRead(notificationId: Long): Int {
        var count = 0
        items.update { list ->
            list.map { existing ->
                if (existing.id == notificationId) {
                    count++
                    existing.copy(isUnread = false, syncState = "PENDING_UPLOAD")
                } else {
                    existing
                }
            }
        }
        return count
    }

    override suspend fun markAsReadForRecipient(notificationId: Long, recipientId: String): Int {
        var count = 0
        items.update { list ->
            list.map { existing ->
                if (existing.id == notificationId && existing.recipientId == recipientId) {
                    count++
                    existing.copy(isUnread = false, syncState = "PENDING_UPLOAD")
                } else {
                    existing
                }
            }
        }
        return count
    }

    override suspend fun markAllAsRead(recipientId: String): Int {
        var count = 0
        items.update { list ->
            list.map { existing ->
                if (existing.recipientId == recipientId && existing.isUnread) {
                    count++
                    existing.copy(isUnread = false, syncState = "PENDING_UPLOAD")
                } else {
                    existing
                }
            }
        }
        return count
    }

    override suspend fun markSynced(notificationId: Long, cloudId: String): Int {
        var count = 0
        items.update { list ->
            list.map { existing ->
                if (existing.id == notificationId) {
                    count++
                    existing.copy(cloudId = cloudId, syncState = "SYNCED")
                } else {
                    existing
                }
            }
        }
        return count
    }

    override suspend fun clearForRecipient(recipientId: String): Int {
        val before = items.value.size
        items.update { list -> list.filterNot { it.recipientId == recipientId } }
        return before - items.value.size
    }

    override suspend fun deleteSyncedForRecipient(recipientId: String): Int {
        val before = items.value.size
        items.update { list ->
            list.filterNot { it.recipientId == recipientId && it.syncState == "SYNCED" }
        }
        return before - items.value.size
    }

    override suspend fun getReferencedReportIds(): List<Long> {
        return items.value.mapNotNull { it.relatedReportId }.distinct()
    }
}

class FakeReportImageStorage : ReportImageStorage {
    var shouldFailPersist: Boolean = false
    val deletedPaths = mutableListOf<String>()
    val cloudCacheFiles = mutableSetOf<String>()

    override suspend fun persistImage(sourceUriString: String): Result<String> {
        return if (shouldFailPersist) {
            Result.failure(IllegalStateException("Simulated image read failure"))
        } else {
            Result.success("/local/report_images/${sourceUriString.hashCode()}.jpg")
        }
    }

    override suspend fun deleteImage(storedPath: String?) {
        if (!storedPath.isNullOrBlank()) {
            deletedPaths += storedPath
            cloudCacheFiles.remove(storedPath)
        }
    }

    override suspend fun deleteOrphanedCloudImages(referencedPaths: Set<String>) {
        val toRemove = cloudCacheFiles.filter { it !in referencedPaths }
        deletedPaths += toRemove
        cloudCacheFiles.removeAll(toRemove.toSet())
    }
}

class FakeUserPreferencesRepository(
    initial: UserPreferences = UserPreferences(
        hasCompletedOnboarding = true,
        isGuestSignedIn = true,
    ),
) : UserPreferencesRepository {
    private val _preferences = MutableStateFlow(initial)
    override val preferences: StateFlow<UserPreferences> = _preferences.asStateFlow()
    private val perUserAlerts = mutableMapOf<String, Boolean>()

    override fun completeOnboarding() {
        _preferences.update { it.copy(hasCompletedOnboarding = true) }
    }

    override fun setGuestSignedIn(signedIn: Boolean) {
        _preferences.update { it.copy(isGuestSignedIn = signedIn) }
    }

    override fun setActiveUserId(userId: String) {
        val alerts = if (userId.isNotBlank() && perUserAlerts.containsKey(userId)) {
            perUserAlerts.getValue(userId)
        } else {
            _preferences.value.pushAlertsEnabled
        }
        _preferences.update { it.copy(activeUserId = userId, pushAlertsEnabled = alerts) }
    }

    override fun setThemeMode(themeMode: ThemeMode) {
        _preferences.update { it.copy(themeMode = themeMode) }
    }

    override fun setPushAlertsEnabled(enabled: Boolean) {
        val active = _preferences.value.activeUserId
        if (active.isNotBlank()) {
            perUserAlerts[active] = enabled
        }
        _preferences.update { it.copy(pushAlertsEnabled = enabled) }
    }

    fun setMatchAlertsEnabledForUser(userId: String, enabled: Boolean) {
        perUserAlerts[userId] = enabled
        if (_preferences.value.activeUserId == userId) {
            _preferences.update { it.copy(pushAlertsEnabled = enabled) }
        }
    }

    override fun isMatchAlertsEnabledForUser(userId: String): Boolean {
        return perUserAlerts[userId] ?: _preferences.value.pushAlertsEnabled
    }
}

class FakeReportMatchDao : ReportMatchDao {
    private var nextId = 1L
    private val items = MutableStateFlow<List<ReportMatchEntity>>(emptyList())
    var shouldThrowOnDelete: Boolean = false

    fun snapshot(): List<ReportMatchEntity> = items.value.toList()

    fun restore(snapshot: List<ReportMatchEntity>) {
        items.value = snapshot.toList()
    }

    override fun observeForUser(userId: String): Flow<List<ReportMatchEntity>> {
        return items.map { list ->
            list.filter {
                (it.lostOwnerId == userId && !it.dismissedByLostOwner) ||
                    (it.foundOwnerId == userId && !it.dismissedByFoundOwner)
            }.sortedWith(
                compareByDescending<ReportMatchEntity> { it.score }
                    .thenByDescending { it.updatedAtEpochMillis },
            )
        }
    }

    override suspend fun getById(matchId: Long): ReportMatchEntity? {
        return items.value.firstOrNull { it.id == matchId }
    }

    override suspend fun getByPair(lostReportId: Long, foundReportId: Long): ReportMatchEntity? {
        return items.value.firstOrNull {
            it.lostReportId == lostReportId && it.foundReportId == foundReportId
        }
    }

    override suspend fun getAll(): List<ReportMatchEntity> = items.value

    override suspend fun insert(entity: ReportMatchEntity): Long {
        if (items.value.any {
                it.lostReportId == entity.lostReportId && it.foundReportId == entity.foundReportId
            }
        ) {
            return -1L
        }
        val assignedId = if (entity.id == 0L) nextId++ else entity.id
        val stored = entity.copy(id = assignedId)
        items.update { it + stored }
        return assignedId
    }

    override suspend fun update(entity: ReportMatchEntity): Int {
        var count = 0
        items.update { list ->
            list.map { existing ->
                if (existing.id == entity.id) {
                    count++
                    entity
                } else {
                    existing
                }
            }
        }
        return count
    }

    override suspend fun dismissForLostOwner(matchId: Long, userId: String, updatedAtEpochMillis: Long): Int {
        var count = 0
        items.update { list ->
            list.map { existing ->
                if (existing.id == matchId && existing.lostOwnerId == userId) {
                    count++
                    existing.copy(dismissedByLostOwner = true, updatedAtEpochMillis = updatedAtEpochMillis)
                } else {
                    existing
                }
            }
        }
        return count
    }

    override suspend fun dismissForFoundOwner(matchId: Long, userId: String, updatedAtEpochMillis: Long): Int {
        var count = 0
        items.update { list ->
            list.map { existing ->
                if (existing.id == matchId && existing.foundOwnerId == userId) {
                    count++
                    existing.copy(dismissedByFoundOwner = true, updatedAtEpochMillis = updatedAtEpochMillis)
                } else {
                    existing
                }
            }
        }
        return count
    }

    override suspend fun deleteByReportId(reportId: Long): Int {
        val before = items.value.size
        items.update { list ->
            list.filterNot { it.lostReportId == reportId || it.foundReportId == reportId }
        }
        return before - items.value.size
    }

    override suspend fun deletePair(lostReportId: Long, foundReportId: Long): Int {
        val before = items.value.size
        items.update { list ->
            list.filterNot { it.lostReportId == lostReportId && it.foundReportId == foundReportId }
        }
        return before - items.value.size
    }

    override suspend fun reassignLostOwner(oldUserId: String, newUserId: String): Int {
        var count = 0
        items.update { list ->
            list.map { existing ->
                if (existing.lostOwnerId == oldUserId) {
                    count++
                    existing.copy(lostOwnerId = newUserId)
                } else {
                    existing
                }
            }
        }
        return count
    }

    override suspend fun reassignFoundOwner(oldUserId: String, newUserId: String): Int {
        var count = 0
        items.update { list ->
            list.map { existing ->
                if (existing.foundOwnerId == oldUserId) {
                    count++
                    existing.copy(foundOwnerId = newUserId)
                } else {
                    existing
                }
            }
        }
        return count
    }

    override suspend fun deleteForAccount(userId: String, protectedUserIds: List<String>): Int {
        if (shouldThrowOnDelete) {
            throw IllegalStateException("Simulated DB failure during match cleanup")
        }
        val protectedSet = protectedUserIds.toSet()
        val before = items.value.size
        items.update { list ->
            list.filterNot {
                (it.lostOwnerId == userId || it.foundOwnerId == userId) &&
                    it.lostOwnerId !in protectedSet &&
                    it.foundOwnerId !in protectedSet
            }
        }
        return before - items.value.size
    }

    override suspend fun getReferencedLostReportIds(): List<Long> {
        return items.value.map { it.lostReportId }.distinct()
    }

    override suspend fun getReferencedFoundReportIds(): List<Long> {
        return items.value.map { it.foundReportId }.distinct()
    }
}

class FakeUserDao : UserDao {
    private val users = MutableStateFlow<List<UserEntity>>(emptyList())
    var shouldThrowOnWrite: Boolean = false
    var shouldThrowOnRead: Boolean = false

    override fun observeById(userId: String): Flow<UserEntity?> {
        return users.map { list -> list.firstOrNull { it.id == userId } }
    }

    override suspend fun getById(userId: String): UserEntity? {
        if (shouldThrowOnRead) throw IllegalStateException("Simulated DB read error")
        return users.value.firstOrNull { it.id == userId }
    }

    override suspend fun getByEmail(normalizedEmail: String): UserEntity? {
        if (shouldThrowOnRead) throw IllegalStateException("Simulated DB read error")
        return users.value.firstOrNull { it.email == normalizedEmail }
    }

    override suspend fun insert(entity: UserEntity): Long {
        if (shouldThrowOnWrite) throw IllegalStateException("Simulated DB write error")
        if (users.value.any { it.email == entity.email }) {
            throw IllegalStateException("Duplicate email constraint")
        }
        users.update { it + entity }
        return 1L
    }

    override suspend fun updateProfile(
        userId: String,
        fullName: String,
        email: String,
        updatedAtEpochMillis: Long,
    ): Int {
        if (shouldThrowOnWrite) throw IllegalStateException("Simulated DB write error")
        var updated = 0
        users.update { list ->
            list.map { existing ->
                if (existing.id == userId) {
                    updated++
                    existing.copy(
                        fullName = fullName,
                        email = email,
                        updatedAtEpochMillis = updatedAtEpochMillis,
                    )
                } else {
                    existing
                }
            }
        }
        return updated
    }

    override suspend fun updatePasswordHash(
        userId: String,
        passwordHash: String,
        updatedAtEpochMillis: Long,
    ): Int {
        if (shouldThrowOnWrite) throw IllegalStateException("Simulated DB write error")
        var updated = 0
        users.update { list ->
            list.map { existing ->
                if (existing.id == userId) {
                    updated++
                    existing.copy(
                        passwordHash = passwordHash,
                        updatedAtEpochMillis = updatedAtEpochMillis,
                    )
                } else {
                    existing
                }
            }
        }
        return updated
    }

    override suspend fun deleteById(userId: String): Int {
        val before = users.value.size
        users.update { list -> list.filterNot { it.id == userId } }
        return before - users.value.size
    }

    override suspend fun getLocalOnlyUserIds(): List<String> {
        return users.value.filter { it.passwordHash.isNotEmpty() }.map { it.id }
    }

    override suspend fun deleteCloudUserMirror(userId: String): Int {
        val before = users.value.size
        users.update { list -> list.filterNot { it.id == userId && it.passwordHash.isEmpty() } }
        return before - users.value.size
    }

    override suspend fun updateEmailDirect(userId: String, email: String, updatedAtEpochMillis: Long): Int {
        var updated = 0
        users.update { list ->
            list.map { existing ->
                if (existing.id == userId) {
                    updated++
                    existing.copy(email = email, updatedAtEpochMillis = updatedAtEpochMillis)
                } else {
                    existing
                }
            }
        }
        return updated
    }

    fun storedEntityForEmail(email: String): UserEntity? =
        users.value.firstOrNull { it.email == email.trim().lowercase() }

    fun snapshot(): List<UserEntity> = users.value.toList()

    fun restore(snapshot: List<UserEntity>) {
        users.value = snapshot.toList()
    }
}

class FakeSessionStorage(
    var currentSession: SessionRecord? = null,
) : SessionStorage {
    var shouldThrowOnRead: Boolean = false
    private val pendingCleanupUserIds = linkedSetOf<String>()
    private var pendingCloudSignOut = false

    override fun readSession(): SessionRecord? {
        if (shouldThrowOnRead) throw IllegalStateException("Simulated session storage failure")
        return currentSession
    }

    override fun saveSession(record: SessionRecord) {
        currentSession = record
    }

    override fun clearSession() {
        currentSession = null
    }

    override fun getPendingCleanupUserIds(): Set<String> = pendingCleanupUserIds.toSet()

    override fun addPendingCleanupUserId(userId: String) {
        if (userId.isNotBlank()) {
            pendingCleanupUserIds += userId
        }
    }

    override fun removePendingCleanupUserId(userId: String) {
        pendingCleanupUserIds.remove(userId)
    }

    override fun isPendingCloudSignOut(): Boolean = pendingCloudSignOut

    override fun setPendingCloudSignOut(pending: Boolean) {
        pendingCloudSignOut = pending
    }
}
