package com.findit.app.data.sync

import com.findit.app.data.local.dao.NotificationDao
import com.findit.app.data.local.dao.RecoveryRequestDao
import com.findit.app.data.local.dao.ReportDao
import com.findit.app.data.local.dao.ReportMatchDao
import com.findit.app.data.local.entity.NotificationEntity
import com.findit.app.data.local.entity.RecoveryRequestEntity
import com.findit.app.data.local.entity.ReportEntity
import com.findit.app.data.remote.CloudImageStorageService
import com.findit.app.data.remote.CloudMatchPreferenceDataSource
import com.findit.app.data.remote.CloudNotificationDataSource
import com.findit.app.data.remote.CloudNotificationDto
import com.findit.app.data.remote.CloudRecoveryRequestDataSource
import com.findit.app.data.remote.CloudRecoveryRequestDto
import com.findit.app.data.remote.CloudReportDataSource
import com.findit.app.data.remote.CloudReportDto
import com.findit.app.data.remote.CloudUserDataSource
import com.findit.app.domain.model.AuthState
import com.findit.app.domain.model.CloudSyncStatus
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.model.SyncState
import com.findit.app.domain.repository.MatchRepository
import com.findit.app.domain.repository.SyncCoordinator
import com.findit.app.domain.repository.UserPreferencesRepository
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates offline-first bidirectional synchronization between local Room tables and
 * Cloud Firestore / Firebase Storage while preventing duplicate records and sync loops.
 */
class CloudSyncManager(
    private val isCloudEnabled: () -> Boolean,
    private val currentAuthProvider: () -> AuthState,
    private val reportDao: ReportDao,
    private val recoveryRequestDao: RecoveryRequestDao,
    private val notificationDao: NotificationDao,
    private val reportMatchDao: ReportMatchDao,
    private val matchRepository: MatchRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val cloudReportDataSource: CloudReportDataSource?,
    private val cloudRecoveryRequestDataSource: CloudRecoveryRequestDataSource?,
    private val cloudNotificationDataSource: CloudNotificationDataSource?,
    private val cloudUserDataSource: CloudUserDataSource?,
    private val cloudMatchPreferenceDataSource: CloudMatchPreferenceDataSource?,
    private val cloudImageStorageService: CloudImageStorageService?,
    private val networkMonitor: NetworkMonitor,
    private val syncScheduler: SyncScheduler,
    private val isCloudStorageEnabled: () -> Boolean = { cloudImageStorageService != null },
    private val deviceIdProvider: () -> String = { "android_default_device" },
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : SyncCoordinator {
    private val syncMutex = Mutex()
    private val pendingClearNotificationsBefore = ConcurrentHashMap<String, Long>()
    private val _syncStatus = MutableStateFlow<CloudSyncStatus>(CloudSyncStatus.LocalOnly)
    override val syncStatus: StateFlow<CloudSyncStatus> = _syncStatus.asStateFlow()

    private var activeListenerUserId: String? = null
    private var realtimeJob: Job? = null
    @Volatile
    private var cachedFcmToken: String? = null

    fun startRealtimeSyncIfEligible(authState: AuthState) {
        if (!isCloudEnabled() || authState !is AuthState.Authenticated || authState.isGuest) {
            stopRealtimeSync()
            _syncStatus.value = CloudSyncStatus.LocalOnly
            return
        }

        val uid = authState.user.id
        if (activeListenerUserId == uid && realtimeJob?.isActive == true) {
            return
        }

        stopRealtimeSync()
        activeListenerUserId = uid
        cachedFcmToken?.let { token ->
            scope.launch {
                cloudUserDataSource?.registerDeviceToken(uid, deviceIdProvider(), token, nowProvider())
            }
        }

        realtimeJob = scope.launch {
            launch { syncNow() }

            cloudReportDataSource?.let { reportSource ->
                launch {
                    reportSource.observeRecentReports()
                        .catch { err ->
                            updateErrorStatus(err)
                        }
                        .collect { remoteReports ->
                            val changed = mergeRemoteReports(remoteReports)
                            if (changed) {
                                // Pass null so remote cloud updates notify the local Lost item owner instead of suppressing their own uid.
                                matchRepository.recomputeAllActiveMatches(actorUserId = null)
                            }
                            markSyncedNow()
                        }
                }
            }

            cloudRecoveryRequestDataSource?.let { reqSource ->
                launch {
                    reqSource.observeRequestsForUser(uid)
                        .catch { err ->
                            updateErrorStatus(err)
                        }
                        .collect { remoteRequests ->
                            val ownedReportResolved = mergeRemoteRequests(remoteRequests, uid)
                            if (ownedReportResolved) {
                                requestBackgroundSync()
                            } else {
                                markSyncedNow()
                            }
                        }
                }
            }

            cloudNotificationDataSource?.let { notifSource ->
                launch {
                    notifSource.observeNotificationsForUser(uid)
                        .catch { err ->
                            updateErrorStatus(err)
                        }
                        .collect { remoteNotifications ->
                            mergeRemoteNotifications(uid, remoteNotifications)
                            markSyncedNow()
                        }
                }
            }

            cloudMatchPreferenceDataSource?.let { prefSource ->
                launch {
                    prefSource.observeDismissedPairs(uid)
                        .catch { /* keep local dismissals if offline */ }
                        .collect { pairKeys ->
                            applyRemoteDismissals(uid, pairKeys)
                        }
                }
            }
        }
    }

    fun stopRealtimeSync() {
        realtimeJob?.cancel()
        realtimeJob = null
        activeListenerUserId = null
    }

    fun requestBackgroundSync() {
        val auth = currentAuthProvider()
        if (!isCloudEnabled() || auth !is AuthState.Authenticated || auth.isGuest) {
            _syncStatus.value = CloudSyncStatus.LocalOnly
            return
        }
        if (!networkMonitor.isOnline()) {
            _syncStatus.value = CloudSyncStatus.Offline
            syncScheduler.enqueueOneTimeSync()
            return
        }
        scope.launch {
            val result = syncNow()
            if (result.isFailure) {
                syncScheduler.enqueueOneTimeSync()
            }
        }
    }

    suspend fun onNewFcmToken(token: String) {
        cachedFcmToken = token
        val auth = currentAuthProvider()
        if (isCloudEnabled() && auth is AuthState.Authenticated && !auth.isGuest) {
            cloudUserDataSource?.registerDeviceToken(
                uid = auth.user.id,
                deviceId = deviceIdProvider(),
                token = token,
                updatedAtEpochMillis = nowProvider(),
            )
        }
    }

    suspend fun unregisterCurrentDeviceToken(uid: String) {
        if (isCloudEnabled() && uid.isNotBlank()) {
            cloudUserDataSource?.unregisterDeviceToken(uid, deviceIdProvider())
        }
    }

    suspend fun syncMatchAlertsPreference(uid: String, enabled: Boolean) {
        if (!isCloudEnabled() || uid.isBlank()) return
        if (!networkMonitor.isOnline()) {
            syncScheduler.enqueueOneTimeSync()
            return
        }
        cloudUserDataSource?.updateMatchAlerts(uid, enabled, nowProvider())
    }

    suspend fun syncDismissedMatch(uid: String, pairKey: String) {
        if (!isCloudEnabled() || uid.isBlank()) return
        if (!networkMonitor.isOnline()) {
            syncScheduler.enqueueOneTimeSync()
            return
        }
        cloudMatchPreferenceDataSource?.setDismissedPair(uid, pairKey, nowProvider())
    }

    override fun requestSync() {
        requestBackgroundSync()
    }

    override suspend fun onMatchDismissed(userId: String, pairKey: String) {
        syncDismissedMatch(userId, pairKey)
    }

    override suspend fun onMatchAlertsChanged(userId: String, enabled: Boolean) {
        syncMatchAlertsPreference(userId, enabled)
    }

    override suspend fun onNotificationsCleared(userId: String) {
        if (!isCloudEnabled() || userId.isBlank() || isDemoUserId(userId)) return
        val clearedAt = nowProvider()
        pendingClearNotificationsBefore[userId] = clearedAt
        if (!networkMonitor.isOnline()) {
            syncScheduler.enqueueOneTimeSync()
            return
        }
        val result = cloudNotificationDataSource?.clearAll(userId)
        if (result == null || result.isSuccess) {
            pendingClearNotificationsBefore.remove(userId, clearedAt)
        } else {
            syncScheduler.enqueueOneTimeSync()
        }
    }

    override suspend fun syncNow(): Result<Unit> {
        val auth = currentAuthProvider()
        if (!isCloudEnabled() || auth !is AuthState.Authenticated || auth.isGuest) {
            _syncStatus.value = CloudSyncStatus.LocalOnly
            return Result.success(Unit)
        }
        if (!networkMonitor.isOnline()) {
            _syncStatus.value = CloudSyncStatus.Offline
            syncScheduler.enqueueOneTimeSync()
            return Result.failure(IllegalStateException("Device is offline."))
        }

        val uid = auth.user.id
        return syncMutex.withLock {
            _syncStatus.value = CloudSyncStatus.Syncing
            runCatching {
                val pendingClearAt = pendingClearNotificationsBefore[uid]
                if (pendingClearAt != null) {
                    cloudNotificationDataSource?.clearAll(uid)?.getOrThrow()
                    pendingClearNotificationsBefore.remove(uid, pendingClearAt)
                }
                pushPendingReports(uid)
                pushPendingRecoveryRequests(uid)
                pushPendingNotifications(uid)
                pushPendingMatchDismissals(uid)
                pullCloudData(uid)
                markSyncedNow()
            }.onFailure { error ->
                updateErrorStatus(error)
                syncScheduler.enqueueOneTimeSync()
            }
        }
    }

    private suspend fun pushPendingReports(uid: String) {
        val reportSource = cloudReportDataSource ?: return
        val pending = reportDao.getPendingSync().filter { it.ownerId == uid }
        val activeStorage = if (isCloudStorageEnabled()) cloudImageStorageService else null
        for (entity in pending) {
            val cloudId = entity.cloudId ?: UUID.randomUUID().toString()
            if (entity.isDeletedLocally || entity.syncState == SyncState.PENDING_DELETE.name) {
                reportSource.softDeleteReport(cloudId, uid, nowProvider()).getOrThrow()
                if (!entity.cloudImagePath.isNullOrBlank()) {
                    runCatching { activeStorage?.deleteReportImage(entity.cloudImagePath) }
                }
                reportDao.deleteById(entity.id)
                continue
            }

            var resolvedCloudImagePath = entity.cloudImagePath
            var imagePendingUpload = false
            val localImage = entity.imageUri
            if (localImage.isNullOrBlank() && !resolvedCloudImagePath.isNullOrBlank()) {
                runCatching {
                    activeStorage?.deleteReportImage(resolvedCloudImagePath)
                }
                resolvedCloudImagePath = null
            } else if (!localImage.isNullOrBlank() && resolvedCloudImagePath.isNullOrBlank() && activeStorage != null) {
                val uploadResult = activeStorage.uploadReportImage(uid, cloudId, localImage)
                if (uploadResult.isSuccess) {
                    resolvedCloudImagePath = uploadResult.getOrNull()
                } else {
                    // Keep metadata syncing to Firestore; preserve local image as local-only/pending retry.
                    imagePendingUpload = true
                }
            }

            val dto = CloudReportDto(
                cloudId = cloudId,
                title = entity.title,
                description = entity.description,
                category = entity.category,
                kind = entity.kind,
                status = entity.status,
                location = entity.location,
                eventDateEpochMillis = entity.eventDateEpochMillis,
                identifyingCharacteristics = entity.identifyingCharacteristics,
                cloudImagePath = resolvedCloudImagePath,
                reward = entity.reward,
                ownerId = entity.ownerId,
                reportedAtEpochMillis = entity.reportedAtEpochMillis,
                updatedAtEpochMillis = entity.updatedAtEpochMillis,
                isDeleted = false,
            )
            reportSource.upsertReport(dto).getOrThrow()
            reportDao.update(
                entity.copy(
                    cloudId = cloudId,
                    imageUri = entity.imageUri,
                    cloudImagePath = resolvedCloudImagePath,
                    syncState = if (imagePendingUpload) {
                        SyncState.PENDING_UPLOAD.name
                    } else {
                        SyncState.SYNCED.name
                    },
                ),
            )
        }
    }

    private suspend fun pushPendingRecoveryRequests(uid: String) {
        val reqSource = cloudRecoveryRequestDataSource ?: return
        val pending = recoveryRequestDao.getPendingSync()
            .filter { it.requesterId == uid || it.reporterId == uid }
        for (entity in pending) {
            val parentReport = reportDao.getByIdIncludingDeleted(entity.itemId) ?: continue
            val itemCloudId = entity.itemCloudId ?: parentReport.cloudId ?: continue
            val cloudId = entity.cloudId ?: UUID.randomUUID().toString()

            val dto = CloudRecoveryRequestDto(
                cloudId = cloudId,
                itemCloudId = itemCloudId,
                requesterId = entity.requesterId,
                reporterId = entity.reporterId,
                message = entity.message,
                privateVerificationDetails = entity.privateVerificationDetails,
                additionalNote = entity.additionalNote,
                status = entity.status,
                reporterConfirmedRecovery = entity.reporterConfirmedRecovery,
                requesterAcknowledgedRecovery = entity.requesterAcknowledgedRecovery,
                createdAtEpochMillis = entity.createdAtEpochMillis,
                updatedAtEpochMillis = entity.updatedAtEpochMillis,
            )
            reqSource.upsertRequest(dto).getOrThrow()
            recoveryRequestDao.update(
                entity.copy(
                    cloudId = cloudId,
                    itemCloudId = itemCloudId,
                    syncState = SyncState.SYNCED.name,
                ),
            )
        }
    }

    private suspend fun pushPendingNotifications(uid: String) {
        val notifSource = cloudNotificationDataSource ?: return
        val pending = notificationDao.getPendingSync()
        for (entity in pending) {
            if (entity.recipientId.isBlank() || isDemoUserId(entity.recipientId)) continue
            val relatedReport = entity.relatedReportId?.let { reportDao.getByIdIncludingDeleted(it) }
            val relatedRequest = entity.relatedRequestId?.let { recoveryRequestDao.getById(it) }
            val involvesCurrentUser = entity.recipientId == uid ||
                relatedReport?.ownerId == uid ||
                relatedRequest?.requesterId == uid ||
                relatedRequest?.reporterId == uid
            if (!involvesCurrentUser) continue

            val cloudId = entity.cloudId ?: entity.eventKey ?: UUID.randomUUID().toString()
            val relatedReportCloudId = relatedReport?.cloudId
            val relatedRequestCloudId = relatedRequest?.cloudId
            val dto = CloudNotificationDto(
                cloudId = cloudId,
                recipientId = entity.recipientId,
                relatedReportCloudId = relatedReportCloudId,
                relatedRequestCloudId = relatedRequestCloudId,
                relatedMatchPairKey = entity.eventKey?.takeIf { it.startsWith("match:") }
                    ?: entity.relatedMatchId?.toString(),
                destination = entity.destination,
                eventKey = entity.eventKey,
                type = entity.type,
                title = entity.title,
                message = entity.message,
                isUnread = entity.isUnread,
                createdAtEpochMillis = entity.createdAtEpochMillis,
            )
            val result = notifSource.upsertNotification(dto)
            if (result.isSuccess) {
                notificationDao.markSynced(entity.id, cloudId)
            }
        }
    }

    private suspend fun pushPendingMatchDismissals(uid: String) {
        val prefSource = cloudMatchPreferenceDataSource ?: return
        val allMatches = reportMatchDao.getAll()
        for (match in allMatches) {
            val dismissedByMe = (match.lostOwnerId == uid && match.dismissedByLostOwner) ||
                (match.foundOwnerId == uid && match.dismissedByFoundOwner)
            if (!dismissedByMe) continue
            val lostCloud = reportDao.getByIdIncludingDeleted(match.lostReportId)?.cloudId
            val foundCloud = reportDao.getByIdIncludingDeleted(match.foundReportId)?.cloudId
            val pairKey = if (!lostCloud.isNullOrBlank() && !foundCloud.isNullOrBlank()) {
                "${lostCloud}_$foundCloud"
            } else {
                "${match.lostReportId}:${match.foundReportId}"
            }
            prefSource.setDismissedPair(uid, pairKey, match.updatedAtEpochMillis).getOrThrow()
        }
    }

    private suspend fun pullCloudData(uid: String) {
        var reportsChanged = false
        cloudReportDataSource?.fetchRecentReports()?.getOrNull()?.let { remoteReports ->
            reportsChanged = mergeRemoteReports(remoteReports)
        }
        var ownedReportResolved = false
        cloudRecoveryRequestDataSource?.fetchRequestsForUser(uid)?.getOrNull()?.let { remoteRequests ->
            ownedReportResolved = mergeRemoteRequests(remoteRequests, uid)
        }
        if (ownedReportResolved) {
            pushPendingReports(uid)
            pushPendingRecoveryRequests(uid)
        }
        cloudNotificationDataSource?.fetchNotificationsForUser(uid)?.getOrNull()?.let { remoteNotifs ->
            mergeRemoteNotifications(uid, remoteNotifs)
        }
        if (reportsChanged) {
            matchRepository.recomputeAllActiveMatches(actorUserId = null)
        }
    }

    internal suspend fun mergeRemoteReports(remoteReports: List<CloudReportDto>): Boolean {
        var changed = false
        for (remote in remoteReports) {
            val local = reportDao.getByCloudId(remote.cloudId)
            when (SyncConflictResolver.resolveReportConflict(local, remote)) {
                ReportMergeDecision.DeleteLocal -> {
                    if (local != null) {
                        reportDao.deleteById(local.id)
                        changed = true
                    }
                }
                ReportMergeDecision.KeepLocal -> Unit
                ReportMergeDecision.InsertRemote -> {
                    val activeStorage = if (isCloudStorageEnabled()) cloudImageStorageService else null
                    val cachedLocalImage = remote.cloudImagePath?.let { path ->
                        activeStorage?.ensureLocalCachedImage(path)?.getOrNull()
                    }
                    reportDao.insert(
                        ReportEntity(
                            title = remote.title,
                            description = remote.description,
                            category = remote.category,
                            kind = remote.kind,
                            status = remote.status,
                            location = remote.location,
                            eventDateEpochMillis = remote.eventDateEpochMillis,
                            identifyingCharacteristics = remote.identifyingCharacteristics,
                            imageUri = cachedLocalImage,
                            reward = remote.reward,
                            ownerId = remote.ownerId,
                            reportedAtEpochMillis = remote.reportedAtEpochMillis,
                            updatedAtEpochMillis = remote.updatedAtEpochMillis,
                            cloudId = remote.cloudId,
                            cloudImagePath = remote.cloudImagePath,
                            syncState = SyncState.SYNCED.name,
                            isDeletedLocally = false,
                        ),
                    )
                    changed = true
                }
                ReportMergeDecision.ApplyRemote -> {
                    val existing = local!!
                    val imageUpdated = !remote.cloudImagePath.isNullOrBlank() &&
                        remote.updatedAtEpochMillis > existing.updatedAtEpochMillis
                    val shouldRefreshImage = !remote.cloudImagePath.isNullOrBlank() &&
                        (existing.cloudImagePath != remote.cloudImagePath || existing.imageUri.isNullOrBlank() || imageUpdated)
                    val activeStorage = if (isCloudStorageEnabled()) cloudImageStorageService else null
                    val localImagePath = when {
                        remote.cloudImagePath.isNullOrBlank() -> {
                            if (existing.cloudImagePath.isNullOrBlank() && !existing.imageUri.isNullOrBlank()) {
                                existing.imageUri
                            } else {
                                null
                            }
                        }
                        shouldRefreshImage -> activeStorage
                            ?.ensureLocalCachedImage(remote.cloudImagePath, forceRefresh = imageUpdated)
                            ?.getOrNull() ?: existing.imageUri
                        else -> existing.imageUri
                    }
                    val updated = existing.copy(
                        title = remote.title,
                        description = remote.description,
                        category = remote.category,
                        kind = remote.kind,
                        status = remote.status,
                        location = remote.location,
                        eventDateEpochMillis = remote.eventDateEpochMillis,
                        identifyingCharacteristics = remote.identifyingCharacteristics,
                        imageUri = localImagePath,
                        reward = remote.reward,
                        reportedAtEpochMillis = remote.reportedAtEpochMillis,
                        updatedAtEpochMillis = remote.updatedAtEpochMillis,
                        cloudImagePath = remote.cloudImagePath,
                        syncState = SyncState.SYNCED.name,
                        isDeletedLocally = false,
                    )
                    if (updated != existing) {
                        reportDao.update(updated)
                        changed = true
                    }
                }
            }
        }
        return changed
    }

    internal suspend fun mergeRemoteRequests(
        remoteRequests: List<CloudRecoveryRequestDto>,
        currentUid: String = (currentAuthProvider() as? AuthState.Authenticated)?.user?.id.orEmpty(),
    ): Boolean {
        var ownedReportResolved = false
        for (remote in remoteRequests) {
            val parentReport = reportDao.getByCloudId(remote.itemCloudId) ?: continue
            val local = recoveryRequestDao.getByCloudId(remote.cloudId)
            val decision = SyncConflictResolver.resolveRecoveryRequestConflict(local, remote)
            when (decision.action) {
                RecoveryRequestMergeDecision.Action.KEEP_LOCAL -> Unit
                RecoveryRequestMergeDecision.Action.INSERT_REMOTE -> {
                    recoveryRequestDao.insert(
                        RecoveryRequestEntity(
                            itemId = parentReport.id,
                            requesterId = remote.requesterId,
                            reporterId = remote.reporterId,
                            message = remote.message,
                            privateVerificationDetails = remote.privateVerificationDetails,
                            additionalNote = remote.additionalNote,
                            status = decision.mergedStatus,
                            reporterConfirmedRecovery = decision.mergedReporterConfirmed,
                            requesterAcknowledgedRecovery = decision.mergedRequesterAcknowledged,
                            createdAtEpochMillis = remote.createdAtEpochMillis,
                            updatedAtEpochMillis = remote.updatedAtEpochMillis,
                            cloudId = remote.cloudId,
                            itemCloudId = remote.itemCloudId,
                            syncState = SyncState.SYNCED.name,
                        ),
                    )
                }
                RecoveryRequestMergeDecision.Action.APPLY_REMOTE -> {
                    val existing = local!!
                    recoveryRequestDao.update(
                        existing.copy(
                            message = remote.message,
                            privateVerificationDetails = remote.privateVerificationDetails,
                            additionalNote = remote.additionalNote,
                            status = decision.mergedStatus,
                            reporterConfirmedRecovery = decision.mergedReporterConfirmed,
                            requesterAcknowledgedRecovery = decision.mergedRequesterAcknowledged,
                            updatedAtEpochMillis = maxOf(existing.updatedAtEpochMillis, remote.updatedAtEpochMillis),
                            syncState = SyncState.SYNCED.name,
                        ),
                    )
                }
            }

            if (decision.mergedStatus == RecoveryRequestStatus.COMPLETED.name &&
                parentReport.status != ReportStatus.RESOLVED.name
            ) {
                val resolvedAt = maxOf(nowProvider(), remote.updatedAtEpochMillis)
                if (parentReport.ownerId == currentUid && currentUid.isNotBlank()) {
                    reportDao.updateStatus(parentReport.id, ReportStatus.RESOLVED.name, resolvedAt)
                    ownedReportResolved = true
                } else {
                    reportDao.updateStatusSynced(parentReport.id, ReportStatus.RESOLVED.name, resolvedAt)
                }
                reportMatchDao.deleteByReportId(parentReport.id)
                recoveryRequestDao.getPendingRequestsForItem(parentReport.id)
                    .filter { it.cloudId != remote.cloudId }
                    .forEach { pending ->
                        recoveryRequestDao.update(
                            pending.copy(
                                status = RecoveryRequestStatus.REJECTED.name,
                                updatedAtEpochMillis = resolvedAt,
                                syncState = if (pending.reporterId == currentUid) {
                                    SyncState.PENDING_UPLOAD.name
                                } else {
                                    SyncState.SYNCED.name
                                },
                            ),
                        )
                    }
            }
        }
        return ownedReportResolved
    }

    private suspend fun mergeRemoteNotifications(
        uid: String,
        remoteNotifications: List<CloudNotificationDto>,
    ) {
        val clearedBefore = pendingClearNotificationsBefore[uid] ?: -1L
        for (remote in remoteNotifications) {
            if (remote.recipientId != uid) continue
            if (remote.createdAtEpochMillis <= clearedBefore) continue
            if (remote.type == "POTENTIAL_MATCH" && !userPreferencesRepository.isMatchAlertsEnabledForUser(uid)) {
                continue
            }
            val existing = notificationDao.getByCloudId(remote.cloudId)
            if (existing != null) {
                if (!remote.isUnread && existing.isUnread) {
                    notificationDao.markAsRead(existing.id)
                }
                continue
            }

            val relatedReportId = remote.relatedReportCloudId?.let { reportDao.getByCloudId(it)?.id }
            val relatedRequestId = remote.relatedRequestCloudId?.let { recoveryRequestDao.getByCloudId(it)?.id }

            notificationDao.insert(
                NotificationEntity(
                    recipientId = uid,
                    relatedReportId = relatedReportId,
                    relatedRequestId = relatedRequestId,
                    relatedMatchId = null,
                    destination = remote.destination,
                    eventKey = remote.eventKey,
                    type = remote.type,
                    title = remote.title,
                    message = remote.message,
                    isUnread = remote.isUnread,
                    createdAtEpochMillis = remote.createdAtEpochMillis,
                    cloudId = remote.cloudId,
                    syncState = SyncState.SYNCED.name,
                ),
            )
        }
    }

    private suspend fun applyRemoteDismissals(uid: String, pairKeys: Set<String>) {
        if (pairKeys.isEmpty()) return
        val now = nowProvider()
        val allMatches = reportMatchDao.getAll()
        for (match in allMatches) {
            val lostCloud = reportDao.getByIdIncludingDeleted(match.lostReportId)?.cloudId
            val foundCloud = reportDao.getByIdIncludingDeleted(match.foundReportId)?.cloudId
            val localKey = "${match.lostReportId}:${match.foundReportId}"
            val cloudKey = if (lostCloud != null && foundCloud != null) "${lostCloud}_${foundCloud}" else ""
            if (localKey in pairKeys || (cloudKey.isNotEmpty() && cloudKey in pairKeys)) {
                if (match.lostOwnerId == uid && !match.dismissedByLostOwner) {
                    reportMatchDao.dismissForLostOwner(match.id, uid, now)
                } else if (match.foundOwnerId == uid && !match.dismissedByFoundOwner) {
                    reportMatchDao.dismissForFoundOwner(match.id, uid, now)
                }
            }
        }
    }

    private fun isDemoUserId(userId: String): Boolean {
        return DemoPersona.entries.any { it.userId == userId }
    }

    private fun markSyncedNow() {
        _syncStatus.value = CloudSyncStatus.Synced(nowProvider())
    }

    private fun updateErrorStatus(error: Throwable) {
        val lastSynced = (_syncStatus.value as? CloudSyncStatus.Synced)?.lastSyncedAtEpochMillis
            ?: (_syncStatus.value as? CloudSyncStatus.SyncFailed)?.lastSyncedAtEpochMillis
        val sanitized = sanitizeSyncError(error)
        _syncStatus.value = CloudSyncStatus.SyncFailed(
            message = sanitized.userMessage,
            lastSyncedAtEpochMillis = lastSynced,
            diagnosticCode = sanitized.diagnosticCode,
        )
    }

    internal data class SanitizedSyncError(
        val userMessage: String,
        val diagnosticCode: String,
    )

    internal companion object {
        fun sanitizeFirestoreCodeName(codeName: String): SanitizedSyncError = when (codeName) {
            "PERMISSION_DENIED" -> SanitizedSyncError(
                userMessage = "You do not have permission to sync some items.",
                diagnosticCode = "FIRESTORE_PERMISSION_DENIED",
            )
            "UNAUTHENTICATED" -> SanitizedSyncError(
                userMessage = "Please sign in again to continue syncing.",
                diagnosticCode = "FIRESTORE_UNAUTHENTICATED",
            )
            "UNAVAILABLE",
            "DEADLINE_EXCEEDED" -> SanitizedSyncError(
                userMessage = "Cloud service is temporarily unreachable. Changes remain saved locally.",
                diagnosticCode = "FIRESTORE_$codeName",
            )
            "RESOURCE_EXHAUSTED" -> SanitizedSyncError(
                userMessage = "Sync limit reached temporarily. Please try again later.",
                diagnosticCode = "FIRESTORE_RESOURCE_EXHAUSTED",
            )
            else -> SanitizedSyncError(
                userMessage = "Sync could not complete right now. Please try again.",
                diagnosticCode = "FIRESTORE_$codeName",
            )
        }

        fun sanitizeSyncError(error: Throwable): SanitizedSyncError {
            return when (error) {
                is FirebaseFirestoreException -> sanitizeFirestoreCodeName(error.code.name)
                is FirebaseNetworkException,
                is UnknownHostException,
                is SocketTimeoutException,
                is IOException -> SanitizedSyncError(
                    userMessage = "Network error while syncing. Changes remain saved locally.",
                    diagnosticCode = "NETWORK_IO_ERROR",
                )
                is SecurityException -> SanitizedSyncError(
                    userMessage = "Access denied while syncing data.",
                    diagnosticCode = "SECURITY_ERROR",
                )
                else -> SanitizedSyncError(
                    userMessage = "Sync could not complete right now. Please try again.",
                    diagnosticCode = "SYNC_${error::class.java.simpleName.ifBlank { "UNKNOWN" }}",
                )
            }
        }
    }
}
