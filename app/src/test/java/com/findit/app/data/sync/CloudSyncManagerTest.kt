package com.findit.app.data.sync

import com.findit.app.data.local.entity.ReportEntity
import com.findit.app.data.remote.CloudNotificationDto
import com.findit.app.data.remote.CloudRecoveryRequestDto
import com.findit.app.data.remote.CloudReportDto
import com.findit.app.data.repository.MatchRepositoryImpl
import com.findit.app.data.repository.RecoveryRequestRepositoryImpl
import com.findit.app.data.repository.ReportRepositoryImpl
import com.findit.app.domain.model.AuthState
import com.findit.app.domain.model.CloudSyncStatus
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.model.SyncState
import com.findit.app.domain.model.User
import com.findit.app.domain.model.UserPreferences
import com.findit.app.fakes.FakeCloudImageStorageService
import com.findit.app.fakes.FakeCloudMatchPreferenceDataSource
import com.findit.app.fakes.FakeCloudNotificationDataSource
import com.findit.app.fakes.FakeCloudRecoveryRequestDataSource
import com.findit.app.fakes.FakeCloudReportDataSource
import com.findit.app.fakes.FakeCloudUserDataSource
import com.findit.app.fakes.FakeNetworkMonitor
import com.findit.app.fakes.FakeNotificationDao
import com.findit.app.fakes.FakeRecoveryRequestDao
import com.findit.app.fakes.FakeReportDao
import com.findit.app.fakes.FakeReportMatchDao
import com.findit.app.fakes.FakeSyncScheduler
import com.findit.app.fakes.FakeUserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CloudSyncManagerTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var syncScope: CoroutineScope

    private lateinit var reportDao: FakeReportDao
    private lateinit var recoveryDao: FakeRecoveryRequestDao
    private lateinit var notificationDao: FakeNotificationDao
    private lateinit var matchDao: FakeReportMatchDao
    private lateinit var prefsRepository: FakeUserPreferencesRepository

    private lateinit var reportRepository: ReportRepositoryImpl
    private lateinit var recoveryRepository: RecoveryRequestRepositoryImpl
    private lateinit var matchRepository: MatchRepositoryImpl

    private var activeUser = User(
        id = "uid_alice",
        fullName = "Alice Lost",
        email = "alice@campus.edu",
        isGuest = false,
        createdAtEpochMillis = 10_000L,
        updatedAtEpochMillis = 10_000L,
    )
    private lateinit var cloudReportSource: FakeCloudReportDataSource
    private lateinit var cloudRecoverySource: FakeCloudRecoveryRequestDataSource
    private lateinit var cloudNotificationSource: FakeCloudNotificationDataSource
    private lateinit var cloudUserSource: FakeCloudUserDataSource
    private lateinit var cloudMatchPrefSource: FakeCloudMatchPreferenceDataSource
    private lateinit var cloudImageService: FakeCloudImageStorageService
    private lateinit var networkMonitor: FakeNetworkMonitor
    private lateinit var syncScheduler: FakeSyncScheduler
    private lateinit var syncManager: CloudSyncManager

    private var clock = 100_000L

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        syncScope = CoroutineScope(SupervisorJob() + testDispatcher)

        reportDao = FakeReportDao()
        recoveryDao = FakeRecoveryRequestDao()
        notificationDao = FakeNotificationDao()
        matchDao = FakeReportMatchDao()
        prefsRepository = FakeUserPreferencesRepository(
            initial = UserPreferences(hasCompletedOnboarding = true, isGuestSignedIn = false, activeUserId = "uid_alice"),
        )

        reportRepository = ReportRepositoryImpl(
            reportDao = reportDao,
            recoveryRequestDao = recoveryDao,
            notificationDao = notificationDao,
            nowProvider = { clock++ },
        )
        recoveryRepository = RecoveryRequestRepositoryImpl(
            recoveryRequestDao = recoveryDao,
            reportDao = reportDao,
            notificationDao = notificationDao,
            reportMatchDao = matchDao,
            nowProvider = { clock++ },
        )
        matchRepository = MatchRepositoryImpl(
            reportMatchDao = matchDao,
            reportDao = reportDao,
            notificationDao = notificationDao,
            userPreferencesRepository = prefsRepository,
            computeDispatcher = testDispatcher,
            nowProvider = { clock++ },
        )

        cloudReportSource = FakeCloudReportDataSource { activeUser.id }
        cloudRecoverySource = FakeCloudRecoveryRequestDataSource { activeUser.id }
        cloudNotificationSource = FakeCloudNotificationDataSource { activeUser.id }
        cloudUserSource = FakeCloudUserDataSource()
        cloudMatchPrefSource = FakeCloudMatchPreferenceDataSource()
        cloudImageService = FakeCloudImageStorageService()
        networkMonitor = FakeNetworkMonitor(initialOnline = true)
        syncScheduler = FakeSyncScheduler()

        syncManager = CloudSyncManager(
            isCloudEnabled = { true },
            currentAuthProvider = { AuthState.Authenticated(activeUser, isGuest = false, 10_000L) },
            reportDao = reportDao,
            recoveryRequestDao = recoveryDao,
            notificationDao = notificationDao,
            reportMatchDao = matchDao,
            matchRepository = matchRepository,
            userPreferencesRepository = prefsRepository,
            cloudReportDataSource = cloudReportSource,
            cloudRecoveryRequestDataSource = cloudRecoverySource,
            cloudNotificationDataSource = cloudNotificationSource,
            cloudUserDataSource = cloudUserSource,
            cloudMatchPreferenceDataSource = cloudMatchPrefSource,
            cloudImageStorageService = cloudImageService,
            networkMonitor = networkMonitor,
            syncScheduler = syncScheduler,
            deviceIdProvider = { "device_1" },
            nowProvider = { clock++ },
            scope = syncScope,
        )
    }

    @After
    fun tearDown() {
        syncScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun cloudReportCreateUpdateDeleteAndOrphanImageCleanupSyncCleanly() = runTest(testDispatcher) {
        val localId = reportRepository.addReport(
            Report(
                title = "Blue Sony Headphones",
                description = "WH-1000XM5 in black case",
                category = ItemCategory.ELECTRONICS,
                kind = ReportKind.LOST,
                status = ReportStatus.OPEN,
                location = "Science Hall",
                eventDateEpochMillis = 90_000L,
                identifyingCharacteristics = "Small scratch on left earcup",
                imageUri = "/local/headphones.jpg",
                reward = "$25",
                ownerId = activeUser.id,
                reportedAtEpochMillis = 95_000L,
            ),
        )

        assertTrue(syncManager.syncNow().isSuccess)
        val syncedEntity = reportDao.getById(localId)!!
        assertEquals(SyncState.SYNCED.name, syncedEntity.syncState)
        assertNotNull(syncedEntity.cloudId)
        assertEquals("report_images/uid_alice/${syncedEntity.cloudId}.jpg", syncedEntity.cloudImagePath)
        assertEquals(1, cloudReportSource.reports.value.size)

        // Update report locally -> pushes update
        reportRepository.updateReportForOwner(
            Report(
                id = localId,
                title = "Blue Sony WH-1000XM5 Headphones",
                description = "WH-1000XM5 in black hard case",
                category = ItemCategory.ELECTRONICS,
                kind = ReportKind.LOST,
                status = ReportStatus.OPEN,
                location = "Science Hall 2F",
                eventDateEpochMillis = 90_000L,
                identifyingCharacteristics = "Small scratch on left earcup",
                imageUri = syncedEntity.imageUri,
                reward = "$25",
                ownerId = activeUser.id,
                reportedAtEpochMillis = syncedEntity.reportedAtEpochMillis,
            ),
            actorUserId = activeUser.id,
        ).getOrThrow()
        assertTrue(syncManager.syncNow().isSuccess)
        assertEquals(
            "Science Hall 2F",
            cloudReportSource.reports.value[syncedEntity.cloudId]?.location,
        )

        // Delete synced report -> marks PENDING_DELETE -> soft-deletes in cloud and deletes Storage image
        reportRepository.deleteReportForOwner(localId, actorUserId = activeUser.id).getOrThrow()
        assertNull(reportDao.getById(localId))
        assertTrue(syncManager.syncNow().isSuccess)

        val cloudDeleted = cloudReportSource.reports.value[syncedEntity.cloudId]
        assertTrue(cloudDeleted?.isDeleted == true)
        assertTrue(cloudImageService.deletedPaths.contains(syncedEntity.cloudImagePath))
        assertNull(reportDao.getByIdIncludingDeleted(localId))
    }

    @Test
    fun offlineModeQueuesChangesAndReadsFromRoomAndSyncsWithoutDuplicates() = runTest(testDispatcher) {
        networkMonitor.setOnline(false)
        val localId = reportRepository.addReport(
            Report(
                title = "Campus Backpack",
                description = "Dark grey Herschel backpack",
                category = ItemCategory.BAGS,
                kind = ReportKind.LOST,
                status = ReportStatus.OPEN,
                location = "Cafeteria",
                eventDateEpochMillis = 95_000L,
                identifyingCharacteristics = "Pin badge on pocket",
                imageUri = null,
                reward = null,
                ownerId = activeUser.id,
                reportedAtEpochMillis = 96_000L,
            ),
        )

        // Local UI immediately sees Room data offline
        val localReports = reportRepository.observeReports().first()
        assertEquals(1, localReports.size)

        syncManager.requestBackgroundSync()
        assertEquals(CloudSyncStatus.Offline, syncManager.syncStatus.value)
        assertEquals(1, syncScheduler.oneTimeEnqueuedCount)
        assertEquals(0, cloudReportSource.reports.value.size)

        // Reconnect and sync multiple times -> never duplicates reports
        networkMonitor.setOnline(true)
        assertTrue(syncManager.syncNow().isSuccess)
        assertTrue(syncManager.syncNow().isSuccess)
        assertTrue(syncManager.syncNow().isSuccess)

        assertEquals(1, cloudReportSource.reports.value.size)
        assertEquals(1, reportDao.getAll().size)
        assertEquals(SyncState.SYNCED.name, reportDao.getById(localId)?.syncState)
    }

    @Test
    fun imageUploadFailureStillSyncsMetadataPreservesLocalOnlyImageAndRetriesWithoutDuplicates() = runTest(testDispatcher) {
        cloudImageService.shouldFailUpload = true
        val localId = reportRepository.addReport(
            Report(
                title = "Car Keys",
                description = "Toyota key fob",
                category = ItemCategory.KEYS,
                kind = ReportKind.LOST,
                status = ReportStatus.OPEN,
                location = "North Lot",
                eventDateEpochMillis = 90_000L,
                identifyingCharacteristics = "Red lanyard",
                imageUri = "/local/keys.jpg",
                reward = null,
                ownerId = activeUser.id,
                reportedAtEpochMillis = 95_000L,
            ),
        )

        // 2 & 4: Report metadata syncs to Firestore while failed image remains local-only & pending retry
        val result = syncManager.syncNow()
        assertTrue(result.isSuccess)
        val afterFailure = reportDao.getById(localId)!!
        assertNotNull(afterFailure.cloudId)
        assertEquals("/local/keys.jpg", afterFailure.imageUri)
        assertNull(afterFailure.cloudImagePath)
        assertEquals(SyncState.PENDING_UPLOAD.name, afterFailure.syncState)
        assertTrue(reportRepository.getReportById(localId)!!.isImageLocalOnly)
        assertEquals(1, cloudReportSource.reports.value.size)
        assertNull(cloudReportSource.reports.value[afterFailure.cloudId]?.cloudImagePath)

        // 5: Repeated retry while failing still does not duplicate reports in Room or Firestore
        assertTrue(syncManager.syncNow().isSuccess)
        assertEquals(1, cloudReportSource.reports.value.size)
        assertEquals(1, reportDao.getAll().size)

        // 3 & 5: Recover image service -> retry uploads image and updates existing cloud report without duplicates
        cloudImageService.shouldFailUpload = false
        assertTrue(syncManager.syncNow().isSuccess)
        val afterRecovery = reportDao.getById(localId)!!
        assertEquals(SyncState.SYNCED.name, afterRecovery.syncState)
        assertEquals("report_images/uid_alice/${afterRecovery.cloudId}.jpg", afterRecovery.cloudImagePath)
        assertFalse(reportRepository.getReportById(localId)!!.isImageLocalOnly)
        assertEquals(1, cloudReportSource.reports.value.size)
        assertEquals(1, reportDao.getAll().size)
        assertEquals(
            "report_images/uid_alice/${afterRecovery.cloudId}.jpg",
            cloudReportSource.reports.value[afterRecovery.cloudId]?.cloudImagePath,
        )
    }

    @Test
    fun reportSyncSucceedsWithLocalOnlyImageWhenStorageIsDisabled() = runTest(testDispatcher) {
        val sparkSyncManager = CloudSyncManager(
            isCloudEnabled = { true },
            currentAuthProvider = { AuthState.Authenticated(activeUser, isGuest = false, 10_000L) },
            reportDao = reportDao,
            recoveryRequestDao = recoveryDao,
            notificationDao = notificationDao,
            reportMatchDao = matchDao,
            matchRepository = matchRepository,
            userPreferencesRepository = prefsRepository,
            cloudReportDataSource = cloudReportSource,
            cloudRecoveryRequestDataSource = cloudRecoverySource,
            cloudNotificationDataSource = cloudNotificationSource,
            cloudUserDataSource = cloudUserSource,
            cloudMatchPreferenceDataSource = cloudMatchPrefSource,
            cloudImageStorageService = null,
            isCloudStorageEnabled = { false },
            networkMonitor = networkMonitor,
            syncScheduler = syncScheduler,
            deviceIdProvider = { "device_1" },
            nowProvider = { clock++ },
            scope = syncScope,
        )

        val localId = reportRepository.addReport(
            Report(
                title = "Blue Water Bottle",
                description = "Insulated flask with campus stickers",
                category = ItemCategory.OTHER,
                kind = ReportKind.FOUND,
                status = ReportStatus.OPEN,
                location = "Gym Lobby",
                eventDateEpochMillis = 90_000L,
                identifyingCharacteristics = "Blue cap",
                imageUri = "/local/bottle.jpg",
                reward = null,
                ownerId = activeUser.id,
                reportedAtEpochMillis = 95_000L,
            ),
        )

        assertTrue(sparkSyncManager.syncNow().isSuccess)
        val synced = reportDao.getById(localId)!!
        assertEquals(SyncState.SYNCED.name, synced.syncState)
        assertNotNull(synced.cloudId)
        assertEquals("/local/bottle.jpg", synced.imageUri)
        assertNull(synced.cloudImagePath)
        assertTrue(reportRepository.getReportById(localId)!!.isImageLocalOnly)
        assertEquals(1, cloudReportSource.reports.value.size)
        assertNull(cloudReportSource.reports.value[synced.cloudId]?.cloudImagePath)
    }

    @Test
    fun remoteFoundReportPullRecomputesMatchesAndRespectsDismissalAndMatchAlerts() = runTest(testDispatcher) {
        reportRepository.addReport(
            Report(
                title = "Silver MacBook Pro",
                description = "14 inch silver laptop with sticker",
                category = ItemCategory.ELECTRONICS,
                kind = ReportKind.LOST,
                status = ReportStatus.OPEN,
                location = "Main Library",
                eventDateEpochMillis = 90_000L,
                identifyingCharacteristics = "NASA sticker on lid",
                imageUri = null,
                reward = null,
                ownerId = activeUser.id,
                reportedAtEpochMillis = 95_000L,
            ),
        )

        cloudReportSource.reports.value = cloudReportSource.reports.value + (
            "remote_found_mac" to CloudReportDto(
                cloudId = "remote_found_mac",
                title = "Found Silver MacBook Pro",
                description = "Found 14 inch silver laptop with NASA sticker",
                category = ItemCategory.ELECTRONICS.name,
                kind = ReportKind.FOUND.name,
                status = ReportStatus.OPEN.name,
                location = "Main Library",
                eventDateEpochMillis = 91_000L,
                identifyingCharacteristics = "NASA sticker on lid",
                cloudImagePath = "report_images/uid_bob/remote_found_mac.jpg",
                reward = null,
                ownerId = "uid_bob",
                reportedAtEpochMillis = 91_000L,
                updatedAtEpochMillis = 91_000L,
            )
            )

        assertTrue(syncManager.syncNow().isSuccess)
        val aliceMatches = matchDao.observeForUser(activeUser.id).first()
        assertEquals(1, aliceMatches.size)
        val match = aliceMatches.first()
        assertTrue(match.score >= 70)

        // Match notification was delivered to Alice and remote cached image path populated
        val aliceNotifs = notificationDao.observeByRecipient(activeUser.id).first()
        assertTrue(aliceNotifs.any { it.type == "POTENTIAL_MATCH" })
        val pulledFound = reportDao.getByCloudId("remote_found_mac")
        assertNotNull(pulledFound?.imageUri)

        // Disable Match Alerts -> incoming cloud POTENTIAL_MATCH notifications are filtered out
        prefsRepository.setMatchAlertsEnabledForUser(activeUser.id, false)
        syncManager.onMatchAlertsChanged(activeUser.id, false)
        assertEquals(false, cloudUserSource.getUserProfile(activeUser.id)?.matchAlertsEnabled)
        cloudNotificationSource.notifications.value = cloudNotificationSource.notifications.value + (
            "remote_match_notif_blocked" to CloudNotificationDto(
                cloudId = "remote_match_notif_blocked",
                recipientId = activeUser.id,
                relatedReportCloudId = "remote_found_mac",
                relatedRequestCloudId = null,
                relatedMatchPairKey = null,
                destination = "MATCH",
                eventKey = "cloud_match_2",
                type = "POTENTIAL_MATCH",
                title = "Another match",
                message = "Should be suppressed when alerts disabled",
                isUnread = true,
                createdAtEpochMillis = 99_000L,
            )
            )
        syncManager.syncNow()
        assertFalse(
            notificationDao.observeByRecipient(activeUser.id).first()
                .any { it.cloudId == "remote_match_notif_blocked" },
        )

        // Dismiss match and sync preference
        matchRepository.dismissMatch(match.id, activeUser.id)
        syncManager.onMatchDismissed(activeUser.id, "${match.lostReportId}:${match.foundReportId}")
        assertEquals(1, cloudMatchPrefSource.observeDismissedPairs(activeUser.id).first().size)
    }

    @Test
    fun recoveryRequestSyncsWorkflowAndEnforcesOwnershipAndRecipientIsolation() = runTest(testDispatcher) {
        // Bob owns found wallet in cloud
        val foundCloudId = "cloud_found_wallet"
        cloudReportSource.reports.value = cloudReportSource.reports.value + (
            foundCloudId to CloudReportDto(
                cloudId = foundCloudId,
                title = "Brown Leather Wallet",
                description = "Found outside Gym",
                category = ItemCategory.WALLET.name,
                kind = ReportKind.FOUND.name,
                status = ReportStatus.OPEN.name,
                location = "Campus Gym",
                eventDateEpochMillis = 90_000L,
                identifyingCharacteristics = "Student ID inside",
                cloudImagePath = null,
                reward = null,
                ownerId = "uid_bob",
                reportedAtEpochMillis = 90_000L,
                updatedAtEpochMillis = 90_000L,
            )
            )
        syncManager.syncNow()
        val foundLocal = reportDao.getByCloudId(foundCloudId)!!

        // Alice submits recovery request offline/online -> pushes to cloud
        val reqId = recoveryRepository.submitRequest(
            itemId = foundLocal.id,
            requesterId = activeUser.id,
            message = "That is my wallet",
            privateVerificationDetails = "Visa ending 8821 + library card",
            additionalNote = "Can meet at 3pm",
        ).getOrThrow()

        assertTrue(syncManager.syncNow().isSuccess)
        val reqEntity = recoveryDao.getById(reqId)!!
        assertEquals(SyncState.SYNCED.name, reqEntity.syncState)
        assertEquals(1, cloudRecoverySource.requests.value.size)

        // Security rule test: another user ("uid_mallory") CANNOT hijack report or read Alice's notifications
        val spoofedReportAttempt = cloudReportSource.upsertReport(
            CloudReportDto(
                cloudId = "cloud_found_wallet",
                title = "Hijacked",
                description = "Hijacked",
                category = ItemCategory.WALLET.name,
                kind = ReportKind.FOUND.name,
                status = ReportStatus.OPEN.name,
                location = "Gym",
                eventDateEpochMillis = 90_000L,
                identifyingCharacteristics = null,
                cloudImagePath = null,
                reward = null,
                ownerId = activeUser.id,
                reportedAtEpochMillis = 90_000L,
                updatedAtEpochMillis = 99_000L,
            ),
        )
        assertTrue(spoofedReportAttempt.isFailure)
        assertTrue(cloudNotificationSource.fetchNotificationsForUser("uid_bob").isFailure)

        // Bob approves request in cloud -> Alice pulls APPROVED -> Alice acknowledges -> syncs
        val cloudReq = cloudRecoverySource.requests.value[reqEntity.cloudId]!!
        cloudRecoverySource.requests.value = cloudRecoverySource.requests.value + (
            cloudReq.cloudId to cloudReq.copy(
                status = RecoveryRequestStatus.APPROVED.name,
                reporterConfirmedRecovery = true,
                updatedAtEpochMillis = 120_000L,
            )
            )
        syncManager.syncNow()

        val afterPull = recoveryDao.getById(reqId)!!
        assertEquals(RecoveryRequestStatus.APPROVED.name, afterPull.status)
        assertTrue(afterPull.reporterConfirmedRecovery)

        val finalStatus = recoveryRepository.acknowledgeRecoveryAsRequester(reqId, activeUser.id).getOrThrow()
        assertEquals(RecoveryRequestStatus.COMPLETED, finalStatus)
        syncManager.syncNow()
        assertEquals(
            RecoveryRequestStatus.COMPLETED.name,
            cloudRecoverySource.requests.value[reqEntity.cloudId]?.status,
        )
    }

    @Test
    fun securityValidationBlocksUnauthorizedRecoveryTransition() = runTest(testDispatcher) {
        val parentReportId = reportDao.insert(
            ReportEntity(
                title = "AirPods Pro",
                description = "White charging case",
                category = ItemCategory.ELECTRONICS.name,
                kind = ReportKind.FOUND.name,
                status = ReportStatus.OPEN.name,
                location = "Bus Stop",
                eventDateEpochMillis = 90_000L,
                identifyingCharacteristics = "Engraved M",
                imageUri = null,
                reward = null,
                ownerId = "uid_bob",
                reportedAtEpochMillis = 90_000L,
                updatedAtEpochMillis = 90_000L,
                cloudId = "cloud_airpods",
            ),
        )
        // Even if active user is Alice, she cannot forge an APPROVED request in cloud directly without being reporter
        val forgedApproval = cloudRecoverySource.upsertRequest(
            CloudRecoveryRequestDto(
                cloudId = "forged_req",
                itemCloudId = "cloud_airpods",
                requesterId = activeUser.id,
                reporterId = "uid_bob",
                message = "Mine",
                privateVerificationDetails = "Guess",
                additionalNote = null,
                status = RecoveryRequestStatus.APPROVED.name,
                reporterConfirmedRecovery = false,
                requesterAcknowledgedRecovery = false,
                createdAtEpochMillis = 95_000L,
                updatedAtEpochMillis = 95_000L,
            ),
        )
        assertTrue(forgedApproval.isFailure)
        // Local repository also blocks self-approval
        val reqId = recoveryRepository.submitRequest(
            itemId = parentReportId,
            requesterId = activeUser.id,
            message = "This AirPods Pro case belongs to me.",
            privateVerificationDetails = "Serial ABCD1234",
            additionalNote = null,
        ).getOrThrow()
        assertTrue(recoveryRepository.approveRequest(reqId, activeUser.id).isFailure)
    }

    @Test
    fun completedRecoveryFromRequesterResolvesOwnerReportAndClearNotificationsSyncs() = runTest(testDispatcher) {
        // Bob owns an open found report synced to cloud
        val foundId = reportRepository.addReport(
            Report(
                title = "Black Keychain",
                description = "Car key and dorm fob on black lanyard",
                category = ItemCategory.KEYS,
                kind = ReportKind.FOUND,
                status = ReportStatus.OPEN,
                location = "Engineering Quad",
                eventDateEpochMillis = 90_000L,
                identifyingCharacteristics = "Blue tag",
                imageUri = "/local/keys.jpg",
                ownerId = activeUser.id,
                reportedAtEpochMillis = 90_000L,
            ),
        )
        assertTrue(syncManager.syncNow().isSuccess)
        val foundEntity = reportDao.getById(foundId)!!

        // Remote requester submitted and both sides reached COMPLETED in cloud
        val reqCloudId = "cloud_req_completed"
        cloudRecoverySource.requests.value = cloudRecoverySource.requests.value + (
            reqCloudId to CloudRecoveryRequestDto(
                cloudId = reqCloudId,
                itemCloudId = foundEntity.cloudId!!,
                requesterId = "uid_requester",
                reporterId = activeUser.id,
                message = "My car keys on black lanyard",
                privateVerificationDetails = "Blue tag with initials",
                additionalNote = null,
                status = RecoveryRequestStatus.COMPLETED.name,
                reporterConfirmedRecovery = true,
                requesterAcknowledgedRecovery = true,
                createdAtEpochMillis = 95_000L,
                updatedAtEpochMillis = 105_000L,
            )
            )

        // Sync pulls COMPLETED request -> Bob's report automatically becomes RESOLVED locally and in cloud
        assertTrue(syncManager.syncNow().isSuccess)
        assertEquals(ReportStatus.RESOLVED, reportRepository.getReportById(foundId)?.status)
        assertEquals(
            ReportStatus.RESOLVED.name,
            cloudReportSource.reports.value[foundEntity.cloudId]?.status,
        )

        // Guest notifications must NEVER be pushed to cloud even if present locally
        notificationDao.insert(
            com.findit.app.data.local.entity.NotificationEntity(
                recipientId = com.findit.app.domain.model.GUEST_DEMO_USER_ID,
                relatedReportId = null,
                relatedRequestId = null,
                type = "NEW_RECOVERY_REQUEST",
                title = "Guest Only",
                message = "Should remain local",
                isUnread = true,
                createdAtEpochMillis = 106_000L,
                eventKey = "guest_only_key",
                cloudId = "guest_only_key",
            ),
        )
        // Alice has a cloud notification, then clears all while offline -> sync deletes it from cloud
        cloudNotificationSource.notifications.value = cloudNotificationSource.notifications.value + (
            "alice_cloud_notif" to CloudNotificationDto(
                cloudId = "alice_cloud_notif",
                recipientId = activeUser.id,
                relatedReportCloudId = foundEntity.cloudId,
                relatedRequestCloudId = null,
                relatedMatchPairKey = null,
                destination = "REPORT_DETAIL",
                eventKey = "alice_ev_1",
                type = "REPORT_STATUS_CHANGED",
                title = "Status update",
                message = "Resolved",
                isUnread = true,
                createdAtEpochMillis = 107_000L,
            )
            )
        assertTrue(syncManager.syncNow().isSuccess)
        assertFalse(cloudNotificationSource.notifications.value.values.any {
            it.recipientId == com.findit.app.domain.model.GUEST_DEMO_USER_ID
        })
        assertTrue(notificationDao.observeByRecipient(activeUser.id).first().any { it.cloudId == "alice_cloud_notif" })

        networkMonitor.setOnline(false)
        notificationDao.clearForRecipient(activeUser.id)
        syncManager.onNotificationsCleared(activeUser.id)

        networkMonitor.setOnline(true)
        assertTrue(syncManager.syncNow().isSuccess)
        assertTrue(cloudNotificationSource.notifications.value.values.none { it.recipientId == activeUser.id })
        assertTrue(notificationDao.observeByRecipient(activeUser.id).first().isEmpty())
    }

    @Test
    fun offlineMatchDismissalAndPhotoRemovalSyncCleanlyOnReconnect() = runTest(testDispatcher) {
        val lostId = reportRepository.addReport(
            Report(
                title = "Silver Watch",
                description = "Analog watch with metal strap",
                category = ItemCategory.ACCESSORIES,
                kind = ReportKind.LOST,
                status = ReportStatus.OPEN,
                location = "Library",
                eventDateEpochMillis = 90_000L,
                identifyingCharacteristics = "Engraved back",
                imageUri = "/local/watch.jpg",
                ownerId = activeUser.id,
                reportedAtEpochMillis = 91_000L,
            ),
        )
        assertTrue(syncManager.syncNow().isSuccess)
        val initialCloudPath = reportDao.getById(lostId)?.cloudImagePath
        assertNotNull(initialCloudPath)

        // Add remote matching Found report
        cloudReportSource.reports.value = cloudReportSource.reports.value + (
            "remote_found_watch" to CloudReportDto(
                cloudId = "remote_found_watch",
                title = "Found Silver Watch",
                description = "Analog watch with metal strap found in library",
                category = ItemCategory.ACCESSORIES.name,
                kind = ReportKind.FOUND.name,
                status = ReportStatus.OPEN.name,
                location = "Library",
                eventDateEpochMillis = 91_500L,
                identifyingCharacteristics = "Engraved back",
                cloudImagePath = null,
                reward = null,
                ownerId = "uid_bob",
                reportedAtEpochMillis = 91_500L,
                updatedAtEpochMillis = 91_500L,
            )
            )
        assertTrue(syncManager.syncNow().isSuccess)
        val match = matchDao.observeForUser(activeUser.id).first().first()

        // Go offline: remove photo and dismiss match
        networkMonitor.setOnline(false)
        val currentReport = reportRepository.getReportById(lostId)!!
        reportRepository.updateReportForOwner(currentReport.copy(imageUri = null, updatedAtEpochMillis = 99_000L), activeUser.id).getOrThrow()
        matchRepository.dismissMatch(match.id, activeUser.id).getOrThrow()

        // Reconnect and sync -> old image deleted from Storage and dismissal pushed to cloud
        networkMonitor.setOnline(true)
        assertTrue(syncManager.syncNow().isSuccess)
        assertTrue(cloudImageService.deletedPaths.contains(initialCloudPath))
        assertNull(cloudReportSource.reports.value[currentReport.cloudId]?.cloudImagePath)
        assertEquals(1, cloudMatchPrefSource.observeDismissedPairs(activeUser.id).first().size)
    }

    @Test
    fun dualQueryRecoveryListenerSyncsRequesterAndReporterWithoutDuplicatesOrUnrelatedLeak() = runTest(testDispatcher) {
        // Seed two cloud reports: one owned by Alice (incoming claim target), one owned by Bob (Alice claims it),
        // and one owned by Carol (unrelated claim target).
        val aliceReport = CloudReportDto(
            cloudId = "cloud_alice_report",
            title = "Alice Found Wallet",
            description = "Brown leather wallet found near library entrance",
            category = ItemCategory.WALLET.name,
            kind = ReportKind.FOUND.name,
            status = ReportStatus.OPEN.name,
            location = "Library",
            eventDateEpochMillis = 90_000L,
            identifyingCharacteristics = null,
            cloudImagePath = null,
            reward = null,
            ownerId = activeUser.id,
            reportedAtEpochMillis = 90_000L,
            updatedAtEpochMillis = 90_000L,
        )
        val bobReport = aliceReport.copy(cloudId = "cloud_bob_report", title = "Bob Lost Keys", kind = ReportKind.LOST.name, ownerId = "uid_bob")
        val carolReport = aliceReport.copy(cloudId = "cloud_carol_report", title = "Carol Found Bag", ownerId = "uid_carol")
        cloudReportSource.reports.value = mapOf(
            aliceReport.cloudId to aliceReport,
            bobReport.cloudId to bobReport,
            carolReport.cloudId to carolReport,
        )

        val requesterQueryDocs = kotlinx.coroutines.flow.MutableStateFlow<Map<String, CloudRecoveryRequestDto>>(emptyMap())
        val reporterQueryDocs = kotlinx.coroutines.flow.MutableStateFlow<Map<String, CloudRecoveryRequestDto>>(emptyMap())
        val dualSource = object : com.findit.app.data.remote.CloudRecoveryRequestDataSource {
            override fun observeRequestsForUser(uid: String) =
                com.findit.app.data.remote.firebase.combineRecoveryRequestStreams(
                    requesterStream = requesterQueryDocs.let { flow ->
                        kotlinx.coroutines.flow.flow {
                            flow.collect { map -> emit(map.filterValues { it.requesterId == uid }) }
                        }
                    },
                    reporterStream = reporterQueryDocs.let { flow ->
                        kotlinx.coroutines.flow.flow {
                            flow.collect { map -> emit(map.filterValues { it.reporterId == uid }) }
                        }
                    },
                )

            override suspend fun fetchRequestsForUser(uid: String) = Result.success(
                com.findit.app.data.remote.firebase.mergeRecoveryRequestMaps(
                    requesterQueryDocs.value.filterValues { it.requesterId == uid },
                    reporterQueryDocs.value.filterValues { it.reporterId == uid },
                ),
            )

            override suspend fun upsertRequest(request: CloudRecoveryRequestDto) = Result.success(Unit)
        }

        val dualSyncManager = CloudSyncManager(
            isCloudEnabled = { true },
            currentAuthProvider = { AuthState.Authenticated(activeUser, isGuest = false, 10_000L) },
            reportDao = reportDao,
            recoveryRequestDao = recoveryDao,
            notificationDao = notificationDao,
            reportMatchDao = matchDao,
            matchRepository = matchRepository,
            userPreferencesRepository = prefsRepository,
            cloudReportDataSource = cloudReportSource,
            cloudRecoveryRequestDataSource = dualSource,
            cloudNotificationDataSource = cloudNotificationSource,
            cloudUserDataSource = cloudUserSource,
            cloudMatchPreferenceDataSource = cloudMatchPrefSource,
            cloudImageStorageService = cloudImageService,
            networkMonitor = networkMonitor,
            syncScheduler = syncScheduler,
            deviceIdProvider = { "device_1" },
            nowProvider = { clock++ },
            scope = syncScope,
        )

        // First pull reports so parent reports exist in Room before request snapshots arrive
        assertTrue(dualSyncManager.syncNow().isSuccess)
        dualSyncManager.startRealtimeSyncIfEligible(AuthState.Authenticated(activeUser, isGuest = false, 10_000L))
        testScheduler.advanceUntilIdle()

        val outgoingReq = CloudRecoveryRequestDto(
            cloudId = "req_outgoing",
            itemCloudId = bobReport.cloudId,
            requesterId = activeUser.id,
            reporterId = "uid_bob",
            message = "These are my keys with a brass tag",
            privateVerificationDetails = "Keychain says Room 204",
            additionalNote = null,
            status = RecoveryRequestStatus.PENDING.name,
            reporterConfirmedRecovery = false,
            requesterAcknowledgedRecovery = false,
            createdAtEpochMillis = 91_000L,
            updatedAtEpochMillis = 91_000L,
        )
        val incomingReq = outgoingReq.copy(
            cloudId = "req_incoming",
            itemCloudId = aliceReport.cloudId,
            requesterId = "uid_dan",
            reporterId = activeUser.id,
            updatedAtEpochMillis = 92_000L,
        )
        val unrelatedReq = outgoingReq.copy(
            cloudId = "req_unrelated",
            itemCloudId = carolReport.cloudId,
            requesterId = "uid_bob",
            reporterId = "uid_carol",
            updatedAtEpochMillis = 93_000L,
        )

        // Emit across both query streams + an overlapping entry + an unrelated entry
        requesterQueryDocs.value = mapOf(
            outgoingReq.cloudId to outgoingReq,
            unrelatedReq.cloudId to unrelatedReq,
        )
        reporterQueryDocs.value = mapOf(
            incomingReq.cloudId to incomingReq,
            outgoingReq.cloudId to outgoingReq, // overlap shouldn't duplicate
            unrelatedReq.cloudId to unrelatedReq,
        )
        testScheduler.advanceUntilIdle()

        val outgoingDomain = recoveryRepository.observeSubmittedRequests(activeUser.id).first()
        val incomingDomain = recoveryRepository.observeIncomingRequests(activeUser.id).first()
        assertEquals(listOf("req_outgoing"), outgoingDomain.map { it.request.cloudId })
        assertEquals(listOf("req_incoming"), incomingDomain.map { it.request.cloudId })
        assertNull(recoveryDao.getByCloudId("req_unrelated"))

        // Update incoming request via reporter stream -> updates existing Room record cleanly
        reporterQueryDocs.value = mapOf(
            incomingReq.cloudId to incomingReq.copy(
                status = RecoveryRequestStatus.APPROVED.name,
                updatedAtEpochMillis = 94_000L,
            ),
        )
        testScheduler.advanceUntilIdle()
        val refreshedIncoming = recoveryRepository.observeIncomingRequests(activeUser.id).first()
        assertEquals(1, refreshedIncoming.size)
        assertEquals(RecoveryRequestStatus.APPROVED, refreshedIncoming.single().request.status)

        dualSyncManager.stopRealtimeSync()
    }

    @Test
    fun syncNow_sanitizesRawSdkAndNetworkErrorsWithoutLeakingDetails() = runTest(testDispatcher) {
        val rawSecretLeak = "PERMISSION_DENIED on users/uid_secret_123/token=AIzaSecretDemoToken host=192.168.1.99"
        val failingReportSource = object : com.findit.app.data.remote.CloudReportDataSource {
            override fun observeRecentReports(limit: Int) = kotlinx.coroutines.flow.flow<List<CloudReportDto>> {
                throw java.net.UnknownHostException(rawSecretLeak)
            }
            override suspend fun fetchRecentReports(limit: Int) = Result.success(emptyList<CloudReportDto>())
            override suspend fun upsertReport(report: CloudReportDto) = Result.success(Unit)
            override suspend fun softDeleteReport(cloudId: String, ownerId: String, deletedAtEpochMillis: Long) =
                Result.success(Unit)
        }
        val failingSyncManager = CloudSyncManager(
            isCloudEnabled = { true },
            currentAuthProvider = { AuthState.Authenticated(activeUser, isGuest = false, 10_000L) },
            reportDao = reportDao,
            recoveryRequestDao = recoveryDao,
            notificationDao = notificationDao,
            reportMatchDao = matchDao,
            matchRepository = matchRepository,
            userPreferencesRepository = prefsRepository,
            cloudReportDataSource = failingReportSource,
            cloudRecoveryRequestDataSource = null,
            cloudNotificationDataSource = null,
            cloudUserDataSource = cloudUserSource,
            cloudMatchPreferenceDataSource = cloudMatchPrefSource,
            cloudImageStorageService = cloudImageService,
            networkMonitor = networkMonitor,
            syncScheduler = syncScheduler,
            deviceIdProvider = { "device_1" },
            nowProvider = { clock++ },
            scope = syncScope,
        )

        failingSyncManager.startRealtimeSyncIfEligible(AuthState.Authenticated(activeUser, isGuest = false, 10_000L))
        testScheduler.advanceUntilIdle()
        failingSyncManager.stopRealtimeSync()

        val status = failingSyncManager.syncStatus.value as CloudSyncStatus.SyncFailed
        assertEquals("Network error while syncing. Changes remain saved locally.", status.message)
        assertEquals("NETWORK_IO_ERROR", status.diagnosticCode)
        assertFalse(status.message.contains("uid_secret_123"))
        assertFalse(status.message.contains("AIzaSecretDemoToken"))
        assertFalse(status.message.contains("192.168.1.99"))

        val permissionSanitized = CloudSyncManager.sanitizeFirestoreCodeName("PERMISSION_DENIED")
        assertEquals("You do not have permission to sync some items.", permissionSanitized.userMessage)
        assertEquals("FIRESTORE_PERMISSION_DENIED", permissionSanitized.diagnosticCode)

        val unauthSanitized = CloudSyncManager.sanitizeFirestoreCodeName("UNAUTHENTICATED")
        assertEquals("Please sign in again to continue syncing.", unauthSanitized.userMessage)
        assertEquals("FIRESTORE_UNAUTHENTICATED", unauthSanitized.diagnosticCode)

        val unavailableSanitized = CloudSyncManager.sanitizeFirestoreCodeName("UNAVAILABLE")
        assertEquals(
            "Cloud service is temporarily unreachable. Changes remain saved locally.",
            unavailableSanitized.userMessage,
        )
        assertEquals("FIRESTORE_UNAVAILABLE", unavailableSanitized.diagnosticCode)

        val runtimeLeak = IllegalStateException("Unexpected internal endpoint https://internal.example/path?key=secret")
        val sanitizedRuntime = CloudSyncManager.sanitizeSyncError(runtimeLeak)
        assertEquals("Sync could not complete right now. Please try again.", sanitizedRuntime.userMessage)
        assertEquals("SYNC_IllegalStateException", sanitizedRuntime.diagnosticCode)
        assertFalse(sanitizedRuntime.userMessage.contains("internal.example"))
        assertFalse(sanitizedRuntime.diagnosticCode.contains("secret"))

        val securitySanitized = CloudSyncManager.sanitizeSyncError(
            SecurityException("Binder token leak uid=uid_999"),
        )
        assertEquals("Access denied while syncing data.", securitySanitized.userMessage)
        assertEquals("SECURITY_ERROR", securitySanitized.diagnosticCode)
    }
}
