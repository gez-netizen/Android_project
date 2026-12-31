package com.findit.app.di

import android.content.Context
import android.provider.Settings
import androidx.room.withTransaction
import com.findit.app.BuildConfig
import com.findit.app.data.local.FindItDatabase
import com.findit.app.data.local.preferences.SharedPrefsSessionStorage
import com.findit.app.data.local.preferences.SharedPrefsUserPreferencesRepository
import com.findit.app.data.local.storage.LocalReportImageStorage
import com.findit.app.data.remote.FirebaseRuntimeConfig
import com.findit.app.data.remote.firebase.FirebaseAuthDataSourceImpl
import com.findit.app.data.remote.firebase.FirebaseStorageImageServiceImpl
import com.findit.app.data.remote.firebase.FirestoreMatchPreferenceDataSourceImpl
import com.findit.app.data.remote.firebase.FirestoreNotificationDataSourceImpl
import com.findit.app.data.remote.firebase.FirestoreRecoveryRequestDataSourceImpl
import com.findit.app.data.remote.firebase.FirestoreReportDataSourceImpl
import com.findit.app.data.remote.firebase.FirestoreUserDataSourceImpl
import com.findit.app.data.repository.MatchRepositoryImpl
import com.findit.app.data.repository.NotificationRepositoryImpl
import com.findit.app.data.repository.RecoveryRequestRepositoryImpl
import com.findit.app.data.repository.ReportRepositoryImpl
import com.findit.app.data.repository.UserRepositoryImpl
import com.findit.app.data.security.BCryptPasswordHasher
import com.findit.app.data.service.AuthServiceImpl
import com.findit.app.data.service.HybridAuthService
import com.findit.app.data.sync.AndroidNetworkMonitor
import com.findit.app.data.sync.CloudSyncManager
import com.findit.app.data.sync.WorkManagerSyncScheduler
import com.findit.app.domain.repository.MatchRepository
import com.findit.app.domain.repository.NotificationRepository
import com.findit.app.domain.repository.RecoveryRequestRepository
import com.findit.app.domain.repository.ReportImageStorage
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.domain.repository.SessionStorage
import com.findit.app.domain.repository.SyncCoordinator
import com.findit.app.domain.repository.UserPreferencesRepository
import com.findit.app.domain.repository.UserRepository
import com.findit.app.domain.service.AuthService
import com.findit.app.domain.service.PasswordHasher
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Creates the objects the app needs to run.
 * Screens talk to repositories and services, not to Room, SharedPreferences, or Firebase directly.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val database = FindItDatabase.getInstance(appContext)
    private val firebaseConfigured: Boolean = run {
        FirebaseRuntimeConfig.configureForDebugEmulatorIfEnabled(appContext)
        FirebaseRuntimeConfig.isFirebaseConfigured(appContext)
    }

    val reportRepository: ReportRepository = ReportRepositoryImpl(
        reportDao = database.reportDao(),
        recoveryRequestDao = database.recoveryRequestDao(),
        notificationDao = database.notificationDao(),
    )

    val recoveryRequestRepository: RecoveryRequestRepository = RecoveryRequestRepositoryImpl(
        recoveryRequestDao = database.recoveryRequestDao(),
        reportDao = database.reportDao(),
        notificationDao = database.notificationDao(),
        reportMatchDao = database.reportMatchDao(),
        runInTransaction = { block -> database.withTransaction { block() } },
    )

    val notificationRepository: NotificationRepository = NotificationRepositoryImpl(
        notificationDao = database.notificationDao(),
    )

    val userPreferencesRepository: UserPreferencesRepository =
        SharedPrefsUserPreferencesRepository(appContext)

    val matchRepository: MatchRepository = MatchRepositoryImpl(
        reportMatchDao = database.reportMatchDao(),
        reportDao = database.reportDao(),
        notificationDao = database.notificationDao(),
        userPreferencesRepository = userPreferencesRepository,
        runInTransaction = { block -> database.withTransaction { block() } },
    )

    val reportImageStorage: ReportImageStorage =
        LocalReportImageStorage(appContext)

    val userRepository: UserRepository = UserRepositoryImpl(
        userDao = database.userDao(),
    )

    private val passwordHasher: PasswordHasher = BCryptPasswordHasher()

    private val sessionStorage: SessionStorage = SharedPrefsSessionStorage(appContext)

    private val localAuthService: AuthService = AuthServiceImpl(
        userRepository = userRepository,
        passwordHasher = passwordHasher,
        sessionStorage = sessionStorage,
        userPreferencesRepository = userPreferencesRepository,
    )

    private val firebaseAuthDataSource = if (firebaseConfigured) {
        FirebaseAuthDataSourceImpl(FirebaseAuth.getInstance())
    } else {
        null
    }

    private val firestoreUserDataSource = if (firebaseConfigured) {
        FirestoreUserDataSourceImpl(FirebaseFirestore.getInstance())
    } else {
        null
    }

    private val firestoreReportDataSource = if (firebaseConfigured) {
        FirestoreReportDataSourceImpl(FirebaseFirestore.getInstance())
    } else {
        null
    }

    private val firestoreRecoveryDataSource = if (firebaseConfigured) {
        FirestoreRecoveryRequestDataSourceImpl(FirebaseFirestore.getInstance())
    } else {
        null
    }

    private val firestoreNotificationDataSource = if (firebaseConfigured) {
        FirestoreNotificationDataSourceImpl(FirebaseFirestore.getInstance())
    } else {
        null
    }

    private val firestoreMatchPreferenceDataSource = if (firebaseConfigured) {
        FirestoreMatchPreferenceDataSourceImpl(FirebaseFirestore.getInstance())
    } else {
        null
    }

    private val firebaseStorageImageService = if (firebaseConfigured && BuildConfig.ENABLE_CLOUD_STORAGE) {
        FirebaseStorageImageServiceImpl(appContext, FirebaseStorage.getInstance())
    } else {
        null
    }

    private val networkMonitor = AndroidNetworkMonitor(appContext)
    private val syncScheduler = WorkManagerSyncScheduler(appContext)

    @Suppress("HardwareIds")
    private val deviceId: String by lazy {
        Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
            ?.takeIf { it.isNotBlank() }
            ?: "android_device"
    }

    lateinit var authService: AuthService
        private set

    val cloudSyncManager: CloudSyncManager = CloudSyncManager(
        isCloudEnabled = { firebaseConfigured },
        currentAuthProvider = { authService.authState.value },
        reportDao = database.reportDao(),
        recoveryRequestDao = database.recoveryRequestDao(),
        notificationDao = database.notificationDao(),
        reportMatchDao = database.reportMatchDao(),
        matchRepository = matchRepository,
        userPreferencesRepository = userPreferencesRepository,
        cloudReportDataSource = firestoreReportDataSource,
        cloudRecoveryRequestDataSource = firestoreRecoveryDataSource,
        cloudNotificationDataSource = firestoreNotificationDataSource,
        cloudUserDataSource = firestoreUserDataSource,
        cloudMatchPreferenceDataSource = firestoreMatchPreferenceDataSource,
        cloudImageStorageService = firebaseStorageImageService,
        isCloudStorageEnabled = { firebaseConfigured && BuildConfig.ENABLE_CLOUD_STORAGE },
        networkMonitor = networkMonitor,
        syncScheduler = syncScheduler,
        deviceIdProvider = { deviceId },
        scope = appScope,
    )

    val syncCoordinator: SyncCoordinator = cloudSyncManager

    init {
        authService = HybridAuthService(
            isCloudEnabled = { firebaseConfigured },
            localAuthService = localAuthService,
            cloudAuthDataSource = firebaseAuthDataSource,
            cloudUserDataSource = firestoreUserDataSource,
            userRepository = userRepository,
            passwordHasher = passwordHasher,
            sessionStorage = sessionStorage,
            userPreferencesRepository = userPreferencesRepository,
            reportDao = database.reportDao(),
            recoveryRequestDao = database.recoveryRequestDao(),
            notificationDao = database.notificationDao(),
            reportMatchDao = database.reportMatchDao(),
            cloudSyncManager = cloudSyncManager,
            reportImageStorage = reportImageStorage,
            runInTransaction = { block -> database.withTransaction { block() } },
        )

        appScope.launch {
            authService.restoreSession()
            matchRepository.recomputeAllActiveMatches(actorUserId = null)
        }
    }
}
