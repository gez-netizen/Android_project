package com.findit.app.fakes

import com.findit.app.data.local.dao.NotificationDao
import com.findit.app.data.local.dao.RecoveryRequestDao
import com.findit.app.data.local.dao.ReportDao
import com.findit.app.data.local.entity.NotificationEntity
import com.findit.app.data.local.entity.RecoveryRequestEntity
import com.findit.app.data.local.entity.ReportEntity
import com.findit.app.domain.model.ThemeMode
import com.findit.app.domain.model.UserPreferences
import com.findit.app.domain.repository.ReportImageStorage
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

    override fun observeAll(): Flow<List<ReportEntity>> {
        return items.map { list -> list.sortedByDescending { it.reportedAtEpochMillis } }
    }

    override fun observeByOwner(ownerId: String): Flow<List<ReportEntity>> {
        return items.map { list ->
            list.filter { it.ownerId == ownerId }
                .sortedByDescending { it.reportedAtEpochMillis }
        }
    }

    override fun observeById(reportId: Long): Flow<ReportEntity?> {
        return items.map { list -> list.firstOrNull { it.id == reportId } }
    }

    override suspend fun getById(reportId: Long): ReportEntity? {
        return items.value.firstOrNull { it.id == reportId }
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
                    existing.copy(status = status, updatedAtEpochMillis = updatedAtEpochMillis)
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
}

class FakeRecoveryRequestDao : RecoveryRequestDao {
    private var nextId = 1L
    private val items = MutableStateFlow<List<RecoveryRequestEntity>>(emptyList())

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
}

class FakeNotificationDao : NotificationDao {
    private var nextId = 1L
    private val items = MutableStateFlow<List<NotificationEntity>>(emptyList())

    override fun observeByRecipient(recipientId: String): Flow<List<NotificationEntity>> {
        return items.map { list ->
            list.filter { it.recipientId == recipientId }
                .sortedByDescending { it.createdAtEpochMillis }
        }
    }

    override suspend fun insert(entity: NotificationEntity): Long {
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
                    existing.copy(isUnread = false)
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
                    existing.copy(isUnread = false)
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
}

class FakeReportImageStorage : ReportImageStorage {
    var shouldFailPersist: Boolean = false
    val deletedPaths = mutableListOf<String>()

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
        }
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

    override fun completeOnboarding() {
        _preferences.update { it.copy(hasCompletedOnboarding = true) }
    }

    override fun setGuestSignedIn(signedIn: Boolean) {
        _preferences.update { it.copy(isGuestSignedIn = signedIn) }
    }

    override fun setActiveUserId(userId: String) {
        _preferences.update { it.copy(activeUserId = userId) }
    }

    override fun setThemeMode(themeMode: ThemeMode) {
        _preferences.update { it.copy(themeMode = themeMode) }
    }

    override fun setPushAlertsEnabled(enabled: Boolean) {
        _preferences.update { it.copy(pushAlertsEnabled = enabled) }
    }
}
