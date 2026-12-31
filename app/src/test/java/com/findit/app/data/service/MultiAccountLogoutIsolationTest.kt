package com.findit.app.data.service

import com.findit.app.data.local.entity.NotificationEntity
import com.findit.app.data.local.entity.RecoveryRequestEntity
import com.findit.app.data.local.entity.ReportEntity
import com.findit.app.data.local.entity.ReportMatchEntity
import com.findit.app.data.local.storage.LocalReportImageStorage
import com.findit.app.data.repository.MatchRepositoryImpl
import com.findit.app.data.repository.NotificationRepositoryImpl
import com.findit.app.data.repository.RecoveryRequestRepositoryImpl
import com.findit.app.data.repository.UserRepositoryImpl
import com.findit.app.data.security.BCryptPasswordHasher
import com.findit.app.data.sync.CloudSyncManager
import com.findit.app.domain.model.AuthState
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.GUEST_DEMO_USER_ID
import com.findit.app.domain.model.SECOND_DEMO_USER_ID
import com.findit.app.domain.model.SyncState
import com.findit.app.domain.model.UserPreferences
import com.findit.app.domain.repository.ReportImageStorage
import com.findit.app.fakes.FakeCloudAuthDataSource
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
import com.findit.app.fakes.FakeReportImageStorage
import com.findit.app.fakes.FakeReportMatchDao
import com.findit.app.fakes.FakeSessionStorage
import com.findit.app.fakes.FakeSyncScheduler
import com.findit.app.fakes.FakeUserDao
import com.findit.app.fakes.FakeUserPreferencesRepository
import com.findit.app.presentation.recovery.detail.RecoveryRequestDetailViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class MultiAccountLogoutIsolationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var syncScope: CoroutineScope

    private lateinit var userDao: FakeUserDao
    private lateinit var userRepository: UserRepositoryImpl
    private lateinit var passwordHasher: BCryptPasswordHasher
    private lateinit var sessionStorage: FakeSessionStorage
    private lateinit var prefsRepository: FakeUserPreferencesRepository
    private lateinit var reportDao: FakeReportDao
    private lateinit var recoveryDao: FakeRecoveryRequestDao
    private lateinit var notificationDao: FakeNotificationDao
    private lateinit var matchDao: FakeReportMatchDao
    private lateinit var cloudAuth: FakeCloudAuthDataSource
    private lateinit var cloudUsers: FakeCloudUserDataSource
    private lateinit var cloudReports: FakeCloudReportDataSource
    private lateinit var cloudRequests: FakeCloudRecoveryRequestDataSource
    private lateinit var cloudNotifications: FakeCloudNotificationDataSource
    private lateinit var networkMonitor: FakeNetworkMonitor
    private lateinit var reportImageStorage: FakeReportImageStorage
    private lateinit var localAuth: AuthServiceImpl
    private lateinit var syncManager: CloudSyncManager
    private lateinit var hybridAuth: HybridAuthService

    private var cloudEnabled = true
    private var clock = 1_000_000L

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        syncScope = CoroutineScope(SupervisorJob() + testDispatcher)

        userDao = FakeUserDao()
        userRepository = UserRepositoryImpl(userDao)
        passwordHasher = BCryptPasswordHasher(cost = 4)
        sessionStorage = FakeSessionStorage()
        prefsRepository = FakeUserPreferencesRepository(
            initial = UserPreferences(hasCompletedOnboarding = true, isGuestSignedIn = false, activeUserId = ""),
        )
        reportDao = FakeReportDao()
        recoveryDao = FakeRecoveryRequestDao()
        notificationDao = FakeNotificationDao()
        matchDao = FakeReportMatchDao()
        cloudAuth = FakeCloudAuthDataSource()
        cloudUsers = FakeCloudUserDataSource()
        cloudReports = FakeCloudReportDataSource { cloudAuth.currentUid }
        cloudRequests = FakeCloudRecoveryRequestDataSource { cloudAuth.currentUid }
        cloudNotifications = FakeCloudNotificationDataSource { cloudAuth.currentUid }
        networkMonitor = FakeNetworkMonitor(true)
        reportImageStorage = FakeReportImageStorage()

        localAuth = AuthServiceImpl(
            userRepository = userRepository,
            passwordHasher = passwordHasher,
            sessionStorage = sessionStorage,
            userPreferencesRepository = prefsRepository,
            computeDispatcher = testDispatcher,
            nowProvider = { clock++ },
            idProvider = { "local_only_uid" },
        )

        val matchRepo = MatchRepositoryImpl(
            reportMatchDao = matchDao,
            reportDao = reportDao,
            notificationDao = notificationDao,
            userPreferencesRepository = prefsRepository,
            computeDispatcher = testDispatcher,
            nowProvider = { clock++ },
        )

        syncManager = CloudSyncManager(
            isCloudEnabled = { cloudEnabled },
            currentAuthProvider = { hybridAuth.authState.value },
            reportDao = reportDao,
            recoveryRequestDao = recoveryDao,
            notificationDao = notificationDao,
            reportMatchDao = matchDao,
            matchRepository = matchRepo,
            userPreferencesRepository = prefsRepository,
            cloudReportDataSource = cloudReports,
            cloudRecoveryRequestDataSource = cloudRequests,
            cloudNotificationDataSource = cloudNotifications,
            cloudUserDataSource = cloudUsers,
            cloudMatchPreferenceDataSource = FakeCloudMatchPreferenceDataSource(),
            cloudImageStorageService = FakeCloudImageStorageService(),
            networkMonitor = networkMonitor,
            syncScheduler = FakeSyncScheduler(),
            deviceIdProvider = { "device_test" },
            nowProvider = { clock++ },
            scope = syncScope,
        )

        hybridAuth = createHybridAuth(imageStorage = reportImageStorage)
    }

    @After
    fun tearDown() {
        syncScope.cancel()
        Dispatchers.resetMain()
    }

    private fun createHybridAuth(imageStorage: ReportImageStorage = reportImageStorage): HybridAuthService {
        return HybridAuthService(
            isCloudEnabled = { cloudEnabled },
            localAuthService = localAuth,
            cloudAuthDataSource = cloudAuth,
            cloudUserDataSource = cloudUsers,
            userRepository = userRepository,
            passwordHasher = passwordHasher,
            sessionStorage = sessionStorage,
            userPreferencesRepository = prefsRepository,
            reportDao = reportDao,
            recoveryRequestDao = recoveryDao,
            notificationDao = notificationDao,
            reportMatchDao = matchDao,
            cloudSyncManager = syncManager,
            reportImageStorage = imageStorage,
            runInTransaction = ::runSimulatedRoomTransaction,
            computeDispatcher = testDispatcher,
            nowProvider = { clock++ },
        )
    }

    private suspend fun runSimulatedRoomTransaction(block: suspend () -> Unit) {
        val usersSnap = userDao.snapshot()
        val reportsSnap = reportDao.snapshot()
        val requestsSnap = recoveryDao.snapshot()
        val notifsSnap = notificationDao.snapshot()
        val matchesSnap = matchDao.snapshot()
        try {
            block()
        } catch (t: Throwable) {
            userDao.restore(usersSnap)
            reportDao.restore(reportsSnap)
            recoveryDao.restore(requestsSnap)
            notificationDao.restore(notifsSnap)
            matchDao.restore(matchesSnap)
            throw t
        }
    }

    private fun seedReport(
        ownerId: String,
        title: String,
        kind: String = "FOUND",
        syncState: SyncState = SyncState.SYNCED,
        isDeletedLocally: Boolean = false,
        cloudId: String? = "cloud_${ownerId}_${title.hashCode()}",
        imageUri: String? = null,
        cloudImagePath: String? = null,
    ): ReportEntity = ReportEntity(
        title = title,
        description = "Synthetic description for $title",
        category = "WALLET",
        kind = kind,
        status = "OPEN",
        location = "Campus",
        eventDateEpochMillis = 10_000L,
        identifyingCharacteristics = "Tag P23",
        imageUri = imageUri,
        reward = null,
        ownerId = ownerId,
        reportedAtEpochMillis = 10_000L,
        updatedAtEpochMillis = 10_000L,
        cloudId = cloudId,
        cloudImagePath = cloudImagePath,
        syncState = syncState.name,
        isDeletedLocally = isDeletedLocally,
    )

    private fun seedRequest(
        itemId: Long,
        requesterId: String,
        reporterId: String,
        syncState: SyncState = SyncState.SYNCED,
        cloudId: String = "req_${requesterId}_${reporterId}_$itemId",
        itemCloudId: String? = "cloud_item_$itemId",
    ): RecoveryRequestEntity = RecoveryRequestEntity(
        itemId = itemId,
        requesterId = requesterId,
        reporterId = reporterId,
        message = "My item explanation",
        privateVerificationDetails = "Secret inner serial 12345",
        additionalNote = "Private phone 555-0100",
        status = "PENDING",
        reporterConfirmedRecovery = false,
        requesterAcknowledgedRecovery = false,
        createdAtEpochMillis = 10_000L,
        updatedAtEpochMillis = 10_000L,
        cloudId = cloudId,
        itemCloudId = itemCloudId,
        syncState = syncState.name,
    )

    private fun seedNotification(
        recipientId: String,
        relatedReportId: Long? = null,
        relatedRequestId: Long? = null,
        syncState: SyncState = SyncState.SYNCED,
        eventKey: String = "ev_${recipientId}_${clock++}",
    ): NotificationEntity = NotificationEntity(
        recipientId = recipientId,
        relatedReportId = relatedReportId,
        relatedRequestId = relatedRequestId,
        relatedMatchId = null,
        destination = "RECOVERY_REQUEST_DETAIL",
        eventKey = eventKey,
        type = "NEW_RECOVERY_REQUEST",
        title = "Private Alert",
        message = "Private notification for $recipientId",
        isUnread = true,
        createdAtEpochMillis = 10_000L,
        cloudId = eventKey,
        syncState = syncState.name,
    )

    @Test
    fun accountALogoutFollowedByAccountBLoginClearsAccountAData() = runTest(testDispatcher) {
        cloudAuth.seedAccount("uid_a", "Account A", "a@findit.test", "PasswordA1")
        cloudAuth.seedAccount("uid_b", "Account B", "b@findit.test", "PasswordB1")

        assertTrue(hybridAuth.login("a@findit.test", "PasswordA1").isSuccess)
        val reportAId = reportDao.insert(seedReport("uid_a", "Account A Wallet"))
        val otherReportId = reportDao.insert(seedReport("uid_other", "Other User Keys", kind = "LOST"))
        val reqAId = recoveryDao.insert(seedRequest(reportAId, requesterId = "uid_other", reporterId = "uid_a"))
        val notifAId = notificationDao.insert(seedNotification("uid_a", relatedReportId = reportAId, relatedRequestId = reqAId))
        matchDao.insert(
            ReportMatchEntity(
                lostReportId = otherReportId,
                foundReportId = reportAId,
                lostOwnerId = "uid_other",
                foundOwnerId = "uid_a",
                score = 80,
                matchLevel = "STRONG",
                reasonsText = "Category",
                createdAtEpochMillis = 10_000L,
                updatedAtEpochMillis = 10_000L,
            ),
        )
        advanceUntilIdle()

        hybridAuth.logout()
        assertEquals(AuthState.Unauthenticated, hybridAuth.authState.value)
        assertNull(reportDao.getById(reportAId))
        assertNull(recoveryDao.getById(reqAId))
        assertNull(notificationDao.getById(notifAId))
        assertTrue(matchDao.getAll().isEmpty())
        assertNull(userRepository.getUserById("uid_a"))
        // Public synced report owned by a third user remains intact unless owned by Account A.
        assertNotNull(reportDao.getById(otherReportId))

        assertTrue(hybridAuth.login("b@findit.test", "PasswordB1").isSuccess)
        val authB = hybridAuth.authState.value as AuthState.Authenticated
        assertEquals("uid_b", authB.user.id)
        assertTrue(recoveryDao.observeByRequester("uid_b").first().isEmpty())
        assertTrue(recoveryDao.observeByReporter("uid_b").first().isEmpty())
        assertTrue(notificationDao.observeByRecipient("uid_b").first().isEmpty())
    }

    @Test
    fun accountAPrivateRecoveryRequestsNotAccessibleToAccountB() = runTest(testDispatcher) {
        cloudAuth.seedAccount("uid_a", "Account A", "a@findit.test", "PasswordA1")
        cloudAuth.seedAccount("uid_b", "Account B", "b@findit.test", "PasswordB1")

        assertTrue(hybridAuth.login("a@findit.test", "PasswordA1").isSuccess)
        val reportId = reportDao.insert(seedReport("uid_other", "Found Badge"))
        val syncedReqId = recoveryDao.insert(seedRequest(reportId, requesterId = "uid_a", reporterId = "uid_other"))
        // Also simulate an offline pending request that must be protected rather than discarded.
        networkMonitor.setOnline(false)
        val pendingReqId = recoveryDao.insert(
            seedRequest(
                reportId,
                requesterId = "uid_a",
                reporterId = "uid_other",
                syncState = SyncState.PENDING_UPLOAD,
                cloudId = "req_pending_a",
            ),
        )

        hybridAuth.logout()
        assertNull(recoveryDao.getById(syncedReqId))
        assertNotNull(recoveryDao.getById(pendingReqId))

        assertTrue(hybridAuth.login("b@findit.test", "PasswordB1").isSuccess)
        val recoveryRepo = RecoveryRequestRepositoryImpl(recoveryDao, reportDao, notificationDao, matchDao)
        assertTrue(recoveryRepo.observeSubmittedRequests("uid_b").first().isEmpty())
        assertTrue(recoveryRepo.observeIncomingRequests("uid_b").first().isEmpty())

        // Even if navigated directly to the preserved pending request ID, ViewModel denies authorization.
        val detailVm = RecoveryRequestDetailViewModel(
            requestId = pendingReqId,
            recoveryRequestRepository = recoveryRepo,
            userPreferencesRepository = prefsRepository,
            userRepository = userRepository,
        )
        val detailState = detailVm.uiState.first { !it.isLoading }
        assertFalse(detailState.isAuthorizedParticipant)
        assertEquals("", detailState.requesterDisplayName)
        assertEquals("", detailState.reporterDisplayName)
    }

    @Test
    fun accountANotificationsNotAccessibleToAccountB() = runTest(testDispatcher) {
        cloudAuth.seedAccount("uid_a", "Account A", "a@findit.test", "PasswordA1")
        cloudAuth.seedAccount("uid_b", "Account B", "b@findit.test", "PasswordB1")

        assertTrue(hybridAuth.login("a@findit.test", "PasswordA1").isSuccess)
        val syncedNotifId = notificationDao.insert(seedNotification("uid_a", syncState = SyncState.SYNCED))
        networkMonitor.setOnline(false)
        val pendingNotifId = notificationDao.insert(seedNotification("uid_a", syncState = SyncState.PENDING_UPLOAD))

        hybridAuth.logout()
        assertNull(notificationDao.getById(syncedNotifId))
        assertNotNull(notificationDao.getById(pendingNotifId))

        assertTrue(hybridAuth.login("b@findit.test", "PasswordB1").isSuccess)
        val notifRepo = NotificationRepositoryImpl(notificationDao)
        assertTrue(notifRepo.observeNotifications("uid_b").first().isEmpty())
        assertTrue(notifRepo.markAsReadForRecipient(pendingNotifId, "uid_b").isFailure)
    }

    @Test
    fun guestDemoAlexAndSamDataPreservedAcrossCloudLogoutAndGuestSwitch() = runTest(testDispatcher) {
        val alexReportId = reportDao.insert(seedReport(GUEST_DEMO_USER_ID, "Alex Demo Laptop", kind = "LOST", syncState = SyncState.PENDING_UPLOAD, cloudId = null))
        val samReportId = reportDao.insert(seedReport(SECOND_DEMO_USER_ID, "Sam Demo Keys", kind = "FOUND", syncState = SyncState.SYNCED))
        val guestReqId = recoveryDao.insert(seedRequest(samReportId, requesterId = GUEST_DEMO_USER_ID, reporterId = SECOND_DEMO_USER_ID, syncState = SyncState.SYNCED))
        val guestNotifId = notificationDao.insert(seedNotification(GUEST_DEMO_USER_ID, relatedReportId = samReportId, relatedRequestId = guestReqId))
        val guestMatchId = matchDao.insert(
            ReportMatchEntity(
                lostReportId = alexReportId,
                foundReportId = samReportId,
                lostOwnerId = GUEST_DEMO_USER_ID,
                foundOwnerId = SECOND_DEMO_USER_ID,
                score = 75,
                matchLevel = "POSSIBLE",
                reasonsText = "Same campus",
                createdAtEpochMillis = 10_000L,
                updatedAtEpochMillis = 10_000L,
            ),
        )

        cloudAuth.seedAccount("uid_a", "Account A", "a@findit.test", "PasswordA1")
        assertTrue(hybridAuth.login("a@findit.test", "PasswordA1").isSuccess)
        val cloudReportId = reportDao.insert(seedReport("uid_a", "Account A Cloud Report"))
        hybridAuth.logout()

        assertNull(reportDao.getById(cloudReportId))
        assertNotNull(reportDao.getById(alexReportId))
        assertNotNull(reportDao.getById(samReportId))
        assertNotNull(recoveryDao.getById(guestReqId))
        assertNotNull(notificationDao.getById(guestNotifId))
        assertNotNull(matchDao.getById(guestMatchId))

        // Guest Demo switching & guest logout preserve Alex and Sam records.
        assertTrue(hybridAuth.continueAsGuest().isSuccess)
        assertTrue(hybridAuth.switchDemoPersona(DemoPersona.CAMPUS_FINDER).isSuccess)
        assertEquals(SECOND_DEMO_USER_ID, prefsRepository.preferences.value.activeUserId)
        hybridAuth.logout()

        assertNotNull(reportDao.getById(alexReportId))
        assertNotNull(reportDao.getById(samReportId))
        assertNotNull(recoveryDao.getById(guestReqId))
        assertNotNull(notificationDao.getById(guestNotifId))
    }

    @Test
    fun localOnlyAccountAndPasswordHashPreservedAfterCloudAccountLogout() = runTest(testDispatcher) {
        cloudEnabled = false
        val localUser = hybridAuth.register("Local User", "local@campus.edu", "LocalPass1", "LocalPass1").getOrThrow()
        val localReportId = reportDao.insert(seedReport(localUser.id, "Local Backpack", syncState = SyncState.PENDING_UPLOAD, cloudId = null))
        val localNotifId = notificationDao.insert(seedNotification(localUser.id, relatedReportId = localReportId))
        hybridAuth.logout()

        val hashBefore = userRepository.getPasswordHashById(localUser.id)
        assertFalse(hashBefore.isNullOrBlank())

        cloudEnabled = true
        cloudAuth.seedAccount("uid_a", "Account A", "a@findit.test", "PasswordA1")
        assertTrue(hybridAuth.login("a@findit.test", "PasswordA1").isSuccess)
        val cloudNotifId = notificationDao.insert(seedNotification("uid_a"))
        hybridAuth.logout()

        assertNull(notificationDao.getById(cloudNotifId))
        assertEquals(hashBefore, userRepository.getPasswordHashById(localUser.id))
        assertNotNull(reportDao.getById(localReportId))
        assertNotNull(notificationDao.getById(localNotifId))

        // Local-only account can still authenticate offline afterwards.
        cloudEnabled = false
        assertTrue(hybridAuth.login("local@campus.edu", "LocalPass1").isSuccess)
    }

    @Test
    fun pendingUploadReportRequestNotificationAndReferencedParentReportPreservedOnLogout() = runTest(testDispatcher) {
        cloudAuth.seedAccount("uid_a", "Account A", "a@findit.test", "PasswordA1")
        assertTrue(hybridAuth.login("a@findit.test", "PasswordA1").isSuccess)

        // Stay offline so pending writes cannot sync yet before logout.
        networkMonitor.setOnline(false)
        val pendingReportId = reportDao.insert(
            seedReport("uid_a", "Offline Draft Watch", syncState = SyncState.PENDING_UPLOAD, cloudId = "draft_1"),
        )
        // Synced parent report referenced by a PENDING_UPLOAD recovery request must also be kept (FK safety).
        val referencedSyncedReportId = reportDao.insert(
            seedReport("uid_a", "Found Umbrella", syncState = SyncState.SYNCED, cloudId = "cloud_umbrella"),
        )
        val pendingReqId = recoveryDao.insert(
            seedRequest(
                itemId = referencedSyncedReportId,
                requesterId = "uid_a",
                reporterId = "uid_other",
                syncState = SyncState.PENDING_UPLOAD,
                cloudId = "pending_req_1",
            ),
        )
        val pendingNotifId = notificationDao.insert(
            seedNotification("uid_a", relatedReportId = pendingReportId, syncState = SyncState.PENDING_UPLOAD),
        )

        hybridAuth.logout()

        assertNotNull(reportDao.getById(pendingReportId))
        assertNotNull(reportDao.getById(referencedSyncedReportId))
        assertNotNull(recoveryDao.getById(pendingReqId))
        assertNotNull(notificationDao.getById(pendingNotifId))
    }

    @Test
    fun pendingDeleteReportPreservedOnOfflineLogout() = runTest(testDispatcher) {
        cloudAuth.seedAccount("uid_a", "Account A", "a@findit.test", "PasswordA1")
        assertTrue(hybridAuth.login("a@findit.test", "PasswordA1").isSuccess)

        networkMonitor.setOnline(false)
        val pendingDeleteId = reportDao.insert(
            seedReport(
                ownerId = "uid_a",
                title = "Deleted Offline Item",
                syncState = SyncState.PENDING_DELETE,
                isDeletedLocally = true,
                cloudId = "cloud_del_1",
            ),
        )

        hybridAuth.logout()

        val preserved = reportDao.getByIdIncludingDeleted(pendingDeleteId)
        assertNotNull(preserved)
        assertEquals(SyncState.PENDING_DELETE.name, preserved?.syncState)
        assertTrue(preserved?.isDeletedLocally == true)
    }

    @Test
    fun offlineLogoutCompletesSafelyAndClearsSessionWithoutDiscardingPendingWork() = runTest(testDispatcher) {
        cloudAuth.seedAccount("uid_a", "Account A", "a@findit.test", "PasswordA1")
        assertTrue(hybridAuth.login("a@findit.test", "PasswordA1").isSuccess)
        val syncedNotifId = notificationDao.insert(seedNotification("uid_a", syncState = SyncState.SYNCED))
        val pendingReportId = reportDao.insert(seedReport("uid_a", "Offline Unsynced Bag", syncState = SyncState.PENDING_UPLOAD))

        networkMonitor.setOnline(false)
        hybridAuth.logout()

        assertEquals(AuthState.Unauthenticated, hybridAuth.authState.value)
        assertNull(sessionStorage.readSession())
        assertEquals("", prefsRepository.preferences.value.activeUserId)
        assertNull(notificationDao.getById(syncedNotifId))
        assertNotNull(reportDao.getById(pendingReportId))
    }

    @Test
    fun cleanupTransactionRollbackPreservesConsistencyAndRetriesOnNextLogin() = runTest(testDispatcher) {
        cloudAuth.seedAccount("uid_a", "Account A", "a@findit.test", "PasswordA1")
        cloudAuth.seedAccount("uid_b", "Account B", "b@findit.test", "PasswordB1")
        assertTrue(hybridAuth.login("a@findit.test", "PasswordA1").isSuccess)

        val reportAId = reportDao.insert(seedReport("uid_a", "Synced Wallet", imageUri = "/cache/report_images/cloud_a.jpg"))
        val reqAId = recoveryDao.insert(seedRequest(reportAId, requesterId = "uid_other", reporterId = "uid_a"))
        val notifAId = notificationDao.insert(seedNotification("uid_a", relatedReportId = reportAId, relatedRequestId = reqAId))
        matchDao.insert(
            ReportMatchEntity(
                lostReportId = reportAId,
                foundReportId = 999L,
                lostOwnerId = "uid_a",
                foundOwnerId = "uid_other",
                score = 70,
                matchLevel = "POSSIBLE",
                reasonsText = "Tag",
                createdAtEpochMillis = 10_000L,
                updatedAtEpochMillis = 10_000L,
            ),
        )
        reportImageStorage.cloudCacheFiles += "/cache/report_images/cloud_a.jpg"

        // Inject failure mid-transaction on match cleanup; transaction must roll back prior deletes & skip image deletion.
        matchDao.shouldThrowOnDelete = true
        hybridAuth.logout()

        assertEquals(AuthState.Unauthenticated, hybridAuth.authState.value)
        assertNull(sessionStorage.readSession())
        assertTrue("uid_a" in sessionStorage.getPendingCleanupUserIds())
        // Rolled back cleanly (notification & request not partially wiped without the rest).
        assertNotNull(notificationDao.getById(notifAId))
        assertNotNull(recoveryDao.getById(reqAId))
        assertTrue("/cache/report_images/cloud_a.jpg" in reportImageStorage.cloudCacheFiles)

        // When Account B signs in after transient failure clears, B cannot see A's data and pending cleanup completes.
        matchDao.shouldThrowOnDelete = false
        assertTrue(hybridAuth.login("b@findit.test", "PasswordB1").isSuccess)
        assertFalse("uid_a" in sessionStorage.getPendingCleanupUserIds())
        assertNull(notificationDao.getById(notifAId))
        assertNull(recoveryDao.getById(reqAId))
        assertNull(reportDao.getById(reportAId))
        assertFalse("/cache/report_images/cloud_a.jpg" in reportImageStorage.cloudCacheFiles)
        assertTrue(notificationDao.observeByRecipient("uid_b").first().isEmpty())
    }

    @Test
    fun cloudImageReferenceSafetyDeletesOrphansAndPreservesReferencedAndLocalImages() = runTest(testDispatcher) {
        val imagesDir = tempFolder.newFolder("report_images")
        val orphanCloudFile = File(imagesDir, "cloud_orphan.jpg").apply { writeText("orphan") }
        val sharedCloudFile = File(imagesDir, "cloud_shared.jpg").apply { writeText("shared") }
        val localPickedFile = File(imagesDir, "report_local_draft.jpg").apply { writeText("local") }

        val realCleanupStorage = object : ReportImageStorage {
            override suspend fun persistImage(sourceUriString: String) = Result.success("")
            override suspend fun deleteImage(storedPath: String?) {}
            override suspend fun deleteOrphanedCloudImages(referencedPaths: Set<String>) {
                LocalReportImageStorage.deleteOrphanedCloudFilesInDir(imagesDir, referencedPaths)
            }
        }
        val authWithRealImageCleanup = createHybridAuth(imageStorage = realCleanupStorage)

        cloudAuth.seedAccount("uid_a", "Account A", "a@findit.test", "PasswordA1")
        assertTrue(authWithRealImageCleanup.login("a@findit.test", "PasswordA1").isSuccess)

        val orphanReportId = reportDao.insert(
            seedReport("uid_a", "Orphan Cloud Photo", imageUri = orphanCloudFile.absolutePath, cloudImagePath = "report_images/uid_a/1.jpg"),
        )
        val sharedReportAId = reportDao.insert(
            seedReport("uid_a", "Shared Cloud Photo A", imageUri = sharedCloudFile.absolutePath, cloudImagePath = "report_images/shared.jpg"),
        )
        // Remaining Guest report referencing the same shared cloud image + pending report referencing user-picked local image.
        val guestSharedReportId = reportDao.insert(
            seedReport(GUEST_DEMO_USER_ID, "Shared Cloud Photo Guest", imageUri = sharedCloudFile.absolutePath, cloudImagePath = "report_images/shared.jpg"),
        )
        val pendingLocalPhotoId = reportDao.insert(
            seedReport("uid_a", "Offline Draft Photo", syncState = SyncState.PENDING_UPLOAD, imageUri = localPickedFile.absolutePath),
        )

        authWithRealImageCleanup.logout()

        assertNull(reportDao.getById(orphanReportId))
        assertNull(reportDao.getById(sharedReportAId))
        assertNotNull(reportDao.getById(guestSharedReportId))
        assertNotNull(reportDao.getById(pendingLocalPhotoId))

        assertFalse(orphanCloudFile.exists())
        assertTrue(sharedCloudFile.exists())
        assertTrue(localPickedFile.exists())
    }

    @Test
    fun repeatedLogoutIsIdempotentAndPreservesProtectedData() = runTest(testDispatcher) {
        val guestReportId = reportDao.insert(seedReport(GUEST_DEMO_USER_ID, "Guest Seeded Item", syncState = SyncState.SYNCED))
        cloudAuth.seedAccount("uid_a", "Account A", "a@findit.test", "PasswordA1")
        assertTrue(hybridAuth.login("a@findit.test", "PasswordA1").isSuccess)
        val cloudNotifId = notificationDao.insert(seedNotification("uid_a"))

        hybridAuth.logout()
        hybridAuth.logout()
        hybridAuth.logout()

        assertEquals(AuthState.Unauthenticated, hybridAuth.authState.value)
        assertNull(notificationDao.getById(cloudNotifId))
        assertNotNull(reportDao.getById(guestReportId))
    }

    @Test
    fun firebaseAuthSignOutFailureStillClearsLocalSessionAndBlocksRestore() = runTest(testDispatcher) {
        cloudAuth.seedAccount("uid_a", "Account A", "a@findit.test", "PasswordA1")
        assertTrue(hybridAuth.login("a@findit.test", "PasswordA1").isSuccess)
        val notifAId = notificationDao.insert(seedNotification("uid_a"))

        cloudAuth.shouldFailSignOut = true
        hybridAuth.logout()

        // Local state and session MUST be cleared despite FirebaseAuth.signOut() throwing.
        assertEquals(AuthState.Unauthenticated, hybridAuth.authState.value)
        assertNull(sessionStorage.readSession())
        assertEquals("", prefsRepository.preferences.value.activeUserId)
        assertNull(notificationDao.getById(notifAId))
        assertTrue(sessionStorage.isPendingCloudSignOut())
        // Underlying Firebase mock still thinks uid_a is active because signOut threw.
        assertEquals("uid_a", cloudAuth.currentUid)

        // Simulating app restart: restoreSession must retry signOut and NEVER resurrect Account A.
        cloudAuth.shouldFailSignOut = false
        hybridAuth.restoreSession()
        assertEquals(AuthState.Unauthenticated, hybridAuth.authState.value)
        assertNull(cloudAuth.currentUid)
        assertFalse(sessionStorage.isPendingCloudSignOut())
    }
}
