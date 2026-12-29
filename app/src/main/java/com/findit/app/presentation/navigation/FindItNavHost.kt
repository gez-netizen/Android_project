package com.findit.app.presentation.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import com.findit.app.domain.model.AuthState
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.repository.MatchRepository
import com.findit.app.domain.repository.NotificationRepository
import com.findit.app.domain.repository.RecoveryRequestRepository
import com.findit.app.domain.repository.ReportImageStorage
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.domain.repository.SyncCoordinator
import com.findit.app.domain.repository.UserPreferencesRepository
import com.findit.app.domain.repository.UserRepository
import com.findit.app.domain.service.AuthService
import com.findit.app.presentation.auth.LoginScreen
import com.findit.app.presentation.auth.LoginViewModel
import com.findit.app.presentation.auth.RegisterScreen
import com.findit.app.presentation.auth.RegisterViewModel
import com.findit.app.presentation.explore.ExploreScreen
import com.findit.app.presentation.explore.ExploreViewModel
import com.findit.app.presentation.home.HomeScreen
import com.findit.app.presentation.home.HomeViewModel
import com.findit.app.presentation.matches.PotentialMatchesScreen
import com.findit.app.presentation.matches.PotentialMatchesViewModel
import com.findit.app.presentation.notifications.NotificationClickResult
import com.findit.app.presentation.notifications.NotificationsScreen
import com.findit.app.presentation.notifications.NotificationsViewModel
import com.findit.app.presentation.onboarding.OnboardingScreen
import com.findit.app.presentation.profile.ProfileScreen
import com.findit.app.presentation.profile.ProfileViewModel
import com.findit.app.presentation.recovery.detail.RecoveryRequestDetailScreen
import com.findit.app.presentation.recovery.detail.RecoveryRequestDetailViewModel
import com.findit.app.presentation.recovery.form.RecoveryRequestFormScreen
import com.findit.app.presentation.recovery.form.RecoveryRequestFormViewModel
import com.findit.app.presentation.recovery.list.RecoveryRequestsScreen
import com.findit.app.presentation.recovery.list.RecoveryRequestsTab
import com.findit.app.presentation.recovery.list.RecoveryRequestsViewModel
import com.findit.app.presentation.reportdetail.ReportDetailScreen
import com.findit.app.presentation.reportdetail.ReportDetailViewModel
import com.findit.app.presentation.reportform.ReportFormScreen
import com.findit.app.presentation.reportform.ReportFormViewModel
import com.findit.app.presentation.reports.MyReportsScreen
import com.findit.app.presentation.reports.MyReportsViewModel
import com.findit.app.presentation.splash.SplashScreen
import com.findit.app.presentation.welcome.WelcomeScreen
import kotlinx.coroutines.launch

@Composable
fun FindItNavHost(
    navController: NavHostController,
    reportRepository: ReportRepository,
    recoveryRequestRepository: RecoveryRequestRepository,
    notificationRepository: NotificationRepository,
    matchRepository: MatchRepository,
    reportImageStorage: ReportImageStorage,
    userPreferencesRepository: UserPreferencesRepository,
    userRepository: UserRepository,
    authService: AuthService,
    syncCoordinator: SyncCoordinator,
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val authState by authService.authState.collectAsStateWithLifecycle()
    val showBottomBar = currentRoute in topLevelRoutes && authState is AuthState.Authenticated

    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val showSnackbar: (String) -> Unit = { message ->
        snackbarScope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(authState, currentRoute) {
        if (currentRoute == null ||
            currentRoute == AppDestination.Splash.route ||
            currentRoute == AppDestination.Onboarding.route
        ) {
            return@LaunchedEffect
        }
        when (authState) {
            is AuthState.Unauthenticated -> {
                if (currentRoute !in publicAuthRoutes) {
                    navController.navigate(AppDestination.Welcome.route) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            is AuthState.Authenticated -> {
                if (currentRoute in setOf(
                        AppDestination.Welcome.route,
                        AppDestination.Login.route,
                        AppDestination.Register.route,
                    )
                ) {
                    navController.navigate(AppDestination.Home.route) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            AuthState.Loading -> Unit
        }
    }

    val notificationsViewModel: NotificationsViewModel = viewModel(
        factory = NotificationsViewModel.factory(
            notificationRepository = notificationRepository,
            userPreferencesRepository = userPreferencesRepository,
            reportRepository = reportRepository,
            recoveryRequestRepository = recoveryRequestRepository,
            matchRepository = matchRepository,
            syncCoordinator = syncCoordinator,
        ),
    )
    val notificationsUiState by notificationsViewModel.uiState.collectAsStateWithLifecycle()

    val navigateToTopLevel: (AppDestination) -> Unit = { destination ->
        navController.navigate(destination.route) {
            popUpTo(AppDestination.Home.route) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navigateSingleTop: (String) -> Unit = { route ->
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    LaunchedEffect(notificationsViewModel) {
        notificationsViewModel.clickEvents.collect { event ->
            when (event) {
                is NotificationClickResult.OpenReport ->
                    navigateSingleTop(AppDestination.ReportDetail.routeFor(event.reportId))
                is NotificationClickResult.OpenRecoveryRequest ->
                    navigateSingleTop(AppDestination.RecoveryRequestDetail.routeFor(event.requestId))
                is NotificationClickResult.OpenPotentialMatches ->
                    navigateSingleTop(AppDestination.PotentialMatches.routeFor(event.matchId))
                is NotificationClickResult.Unavailable ->
                    showSnackbar(event.message)
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                FindItBottomBar(
                    currentRoute = currentRoute,
                    unreadNotificationsCount = notificationsUiState.unreadCount,
                    onNavigate = navigateToTopLevel,
                )
            }
        },
    ) { innerPadding ->
        val navModifier = if (showBottomBar) {
            Modifier
                .padding(innerPadding)
                .statusBarsPadding()
        } else {
            Modifier.padding(innerPadding)
        }

        NavHost(
            navController = navController,
            startDestination = AppDestination.Splash.route,
            modifier = navModifier,
            enterTransition = { fadeIn(animationSpec = tween(220)) },
            exitTransition = { fadeOut(animationSpec = tween(220)) },
            popEnterTransition = { fadeIn(animationSpec = tween(220)) },
            popExitTransition = { fadeOut(animationSpec = tween(220)) },
        ) {
            composable(AppDestination.Splash.route) {
                SplashScreen(
                    isAuthReady = authState !is AuthState.Loading,
                    onFinished = {
                        val prefs = userPreferencesRepository.preferences.value
                        val nextRoute = when {
                            !prefs.hasCompletedOnboarding -> AppDestination.Onboarding.route
                            authState is AuthState.Authenticated -> AppDestination.Home.route
                            else -> AppDestination.Welcome.route
                        }
                        navController.navigate(nextRoute) {
                            popUpTo(AppDestination.Splash.route) { inclusive = true }
                        }
                    },
                )
            }

            composable(AppDestination.Onboarding.route) {
                OnboardingScreen(
                    onCompleteOnboarding = {
                        userPreferencesRepository.completeOnboarding()
                        val nextRoute = if (authState is AuthState.Authenticated) {
                            AppDestination.Home.route
                        } else {
                            AppDestination.Welcome.route
                        }
                        navController.navigate(nextRoute) {
                            popUpTo(AppDestination.Onboarding.route) { inclusive = true }
                        }
                    },
                )
            }

            composable(AppDestination.Welcome.route) {
                WelcomeScreen(
                    onLoginClick = { navigateSingleTop(AppDestination.Login.route) },
                    onRegisterClick = { navigateSingleTop(AppDestination.Register.route) },
                    onGuestDemoClick = {
                        snackbarScope.launch {
                            authService.continueAsGuest()
                        }
                    },
                )
            }

            composable(AppDestination.Login.route) {
                val viewModel: LoginViewModel = viewModel(
                    factory = LoginViewModel.factory(authService),
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                LoginScreen(
                    uiState = uiState,
                    onEmailChange = viewModel::onEmailChange,
                    onPasswordChange = viewModel::onPasswordChange,
                    onTogglePasswordVisibility = viewModel::togglePasswordVisibility,
                    onSubmit = viewModel::submit,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToRegister = {
                        navController.navigate(AppDestination.Register.route) {
                            launchSingleTop = true
                        }
                    },
                    onLoginSuccess = {
                        // AuthState redirect LaunchedEffect above handles Home navigation cleanly once authenticated.
                    },
                    onOpenResetPassword = viewModel::openResetPasswordDialog,
                    onDismissResetPassword = viewModel::dismissResetPasswordDialog,
                    onResetEmailChange = viewModel::onResetEmailChange,
                    onSendPasswordReset = viewModel::sendPasswordReset,
                )
            }

            composable(AppDestination.Register.route) {
                val viewModel: RegisterViewModel = viewModel(
                    factory = RegisterViewModel.factory(authService),
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                RegisterScreen(
                    uiState = uiState,
                    onFullNameChange = viewModel::onFullNameChange,
                    onEmailChange = viewModel::onEmailChange,
                    onPasswordChange = viewModel::onPasswordChange,
                    onConfirmPasswordChange = viewModel::onConfirmPasswordChange,
                    onTogglePasswordVisibility = viewModel::togglePasswordVisibility,
                    onToggleConfirmPasswordVisibility = viewModel::toggleConfirmPasswordVisibility,
                    onSubmit = viewModel::submit,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToLogin = {
                        navController.navigate(AppDestination.Login.route) {
                            launchSingleTop = true
                        }
                    },
                    onRegistrationSuccess = {
                        // AuthState redirect LaunchedEffect above handles Home navigation cleanly once authenticated.
                    },
                )
            }

            composable(AppDestination.Home.route) {
                val viewModel: HomeViewModel = viewModel(
                    factory = HomeViewModel.factory(
                        reportRepository = reportRepository,
                        authService = authService,
                        matchRepository = matchRepository,
                        syncCoordinator = syncCoordinator,
                    ),
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                HomeScreen(
                    uiState = uiState,
                    onSearchQueryChange = viewModel::onSearchQueryChange,
                    onCategorySelected = viewModel::onCategorySelected,
                    onClearFilters = viewModel::clearFilters,
                    onReportLostClick = { navigateSingleTop(AppDestination.CreateLostReport.route) },
                    onReportFoundClick = { navigateSingleTop(AppDestination.CreateFoundReport.route) },
                    onReportClick = { reportId ->
                        navigateSingleTop(AppDestination.ReportDetail.routeFor(reportId))
                    },
                    onNavigateToExplore = { navigateToTopLevel(AppDestination.Explore) },
                    onOpenMatchesClick = {
                        navigateSingleTop(AppDestination.PotentialMatches.routeFor())
                    },
                    onSyncClick = viewModel::triggerSync,
                )
            }

            composable(AppDestination.Explore.route) {
                val viewModel: ExploreViewModel = viewModel(
                    factory = ExploreViewModel.factory(reportRepository),
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                ExploreScreen(
                    uiState = uiState,
                    onSearchQueryChange = viewModel::onSearchQueryChange,
                    onCategorySelected = viewModel::onCategorySelected,
                    onKindSelected = viewModel::onKindSelected,
                    onStatusSelected = viewModel::onStatusSelected,
                    onClearFilters = viewModel::clearFilters,
                    onReportClick = { reportId ->
                        navigateSingleTop(AppDestination.ReportDetail.routeFor(reportId))
                    },
                    onCreateReportClick = { navigateSingleTop(AppDestination.CreateLostReport.route) },
                )
            }

            composable(AppDestination.MyReports.route) {
                val viewModel: MyReportsViewModel = viewModel(
                    factory = MyReportsViewModel.factory(
                        reportRepository = reportRepository,
                        userPreferencesRepository = userPreferencesRepository,
                        matchRepository = matchRepository,
                        syncCoordinator = syncCoordinator,
                    ),
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                MyReportsScreen(
                    uiState = uiState,
                    onSegmentSelected = viewModel::onSegmentSelected,
                    onCreateReportClick = { kind ->
                        navigateSingleTop(AppDestination.createReportRoute(kind))
                    },
                    onReportClick = { reportId ->
                        navigateSingleTop(AppDestination.ReportDetail.routeFor(reportId))
                    },
                    onEditReportClick = { reportId ->
                        navigateSingleTop(AppDestination.EditReport.routeFor(reportId))
                    },
                    onToggleReportStatus = viewModel::toggleReportStatus,
                )
            }

            composable(AppDestination.Notifications.route) {
                NotificationsScreen(
                    uiState = notificationsUiState,
                    onNotificationClick = notificationsViewModel::onNotificationClicked,
                    onMarkAllRead = notificationsViewModel::markAllAsRead,
                    onClearAll = notificationsViewModel::clearAll,
                )
            }

            composable(AppDestination.Profile.route) {
                val viewModel: ProfileViewModel = viewModel(
                    factory = ProfileViewModel.factory(
                        reportRepository = reportRepository,
                        recoveryRequestRepository = recoveryRequestRepository,
                        userPreferencesRepository = userPreferencesRepository,
                        authService = authService,
                        syncCoordinator = syncCoordinator,
                    ),
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                ProfileScreen(
                    uiState = uiState,
                    onPersonaSelected = viewModel::onPersonaSelected,
                    onOpenRecoveryRequestsClick = {
                        navigateSingleTop(AppDestination.RecoveryRequests.routeFor(RecoveryRequestsTab.SUBMITTED))
                    },
                    onThemeModeSelected = viewModel::onThemeModeSelected,
                    onPushAlertsChanged = viewModel::onPushAlertsChanged,
                    onOpenEditProfile = viewModel::openEditProfileDialog,
                    onDismissEditProfile = viewModel::dismissEditProfileDialog,
                    onEditFullNameChange = viewModel::onEditFullNameChange,
                    onEditEmailChange = viewModel::onEditEmailChange,
                    onSaveProfile = viewModel::saveProfile,
                    onOpenChangePassword = viewModel::openChangePasswordDialog,
                    onDismissChangePassword = viewModel::dismissChangePasswordDialog,
                    onCurrentPasswordChange = viewModel::onCurrentPasswordChange,
                    onNewPasswordChange = viewModel::onNewPasswordChange,
                    onConfirmNewPasswordChange = viewModel::onConfirmNewPasswordChange,
                    onSubmitChangePassword = viewModel::submitChangePassword,
                    onConfirmLogout = viewModel::logout,
                    onShowMessage = showSnackbar,
                    onStatusMessageHandled = viewModel::clearStatusMessage,
                    onSyncNowClick = viewModel::triggerManualSync,
                )
            }

            composable(AppDestination.CreateLostReport.route) {
                ReportFormRoute(
                    initialKind = ReportKind.LOST,
                    editReportId = null,
                    reportRepository = reportRepository,
                    reportImageStorage = reportImageStorage,
                    userPreferencesRepository = userPreferencesRepository,
                    matchRepository = matchRepository,
                    syncCoordinator = syncCoordinator,
                    onNavigateBack = { navController.popBackStack() },
                    onSuccess = { message ->
                        navController.popBackStack()
                        showSnackbar(message)
                    },
                )
            }

            composable(AppDestination.CreateFoundReport.route) {
                ReportFormRoute(
                    initialKind = ReportKind.FOUND,
                    editReportId = null,
                    reportRepository = reportRepository,
                    reportImageStorage = reportImageStorage,
                    userPreferencesRepository = userPreferencesRepository,
                    matchRepository = matchRepository,
                    syncCoordinator = syncCoordinator,
                    onNavigateBack = { navController.popBackStack() },
                    onSuccess = { message ->
                        navController.popBackStack()
                        showSnackbar(message)
                    },
                )
            }

            composable(
                route = AppDestination.ReportDetail.route,
                arguments = listOf(
                    navArgument(AppDestination.ReportDetail.ARG_REPORT_ID) {
                        type = NavType.LongType
                    },
                ),
            ) { backStackEntry ->
                val reportId = backStackEntry.arguments?.getLong(AppDestination.ReportDetail.ARG_REPORT_ID) ?: 0L
                val viewModel: ReportDetailViewModel = viewModel(
                    factory = ReportDetailViewModel.factory(
                        reportId = reportId,
                        reportRepository = reportRepository,
                        recoveryRequestRepository = recoveryRequestRepository,
                        reportImageStorage = reportImageStorage,
                        userPreferencesRepository = userPreferencesRepository,
                        matchRepository = matchRepository,
                        syncCoordinator = syncCoordinator,
                    ),
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                ReportDetailScreen(
                    uiState = uiState,
                    onNavigateBack = { navController.popBackStack() },
                    onEditClick = { id ->
                        navigateSingleTop(AppDestination.EditReport.routeFor(id))
                    },
                    onRequestRecoveryClick = { id ->
                        navigateSingleTop(AppDestination.RecoveryRequestForm.routeFor(id))
                    },
                    onOpenRecoveryRequestClick = { requestId ->
                        navigateSingleTop(AppDestination.RecoveryRequestDetail.routeFor(requestId))
                    },
                    onOpenIncomingRequestsClick = {
                        navigateSingleTop(AppDestination.RecoveryRequests.routeFor(RecoveryRequestsTab.INCOMING))
                    },
                    onConfirmStatusToggle = viewModel::toggleResolvedStatus,
                    onConfirmDelete = viewModel::deleteReport,
                    onDeletedHandled = {
                        navController.popBackStack()
                        showSnackbar("Report deleted")
                    },
                    onMessageShown = viewModel::clearStatusMessage,
                )
            }

            composable(
                route = AppDestination.EditReport.route,
                arguments = listOf(
                    navArgument(AppDestination.EditReport.ARG_REPORT_ID) {
                        type = NavType.LongType
                    },
                ),
            ) { backStackEntry ->
                val reportId = backStackEntry.arguments?.getLong(AppDestination.EditReport.ARG_REPORT_ID) ?: 0L
                ReportFormRoute(
                    initialKind = ReportKind.LOST,
                    editReportId = reportId,
                    reportRepository = reportRepository,
                    reportImageStorage = reportImageStorage,
                    userPreferencesRepository = userPreferencesRepository,
                    matchRepository = matchRepository,
                    syncCoordinator = syncCoordinator,
                    onNavigateBack = { navController.popBackStack() },
                    onSuccess = { message ->
                        navController.popBackStack()
                        showSnackbar(message)
                    },
                )
            }

            composable(
                route = AppDestination.RecoveryRequestForm.route,
                arguments = listOf(
                    navArgument(AppDestination.RecoveryRequestForm.ARG_ITEM_ID) {
                        type = NavType.LongType
                    },
                ),
            ) { backStackEntry ->
                val itemId = backStackEntry.arguments?.getLong(AppDestination.RecoveryRequestForm.ARG_ITEM_ID) ?: 0L
                val viewModel: RecoveryRequestFormViewModel = viewModel(
                    factory = RecoveryRequestFormViewModel.factory(
                        itemId = itemId,
                        reportRepository = reportRepository,
                        recoveryRequestRepository = recoveryRequestRepository,
                        userPreferencesRepository = userPreferencesRepository,
                        syncCoordinator = syncCoordinator,
                    ),
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                RecoveryRequestFormScreen(
                    uiState = uiState,
                    onExplanationChange = viewModel::onExplanationChange,
                    onVerificationDetailsChange = viewModel::onVerificationDetailsChange,
                    onAdditionalNoteChange = viewModel::onAdditionalNoteChange,
                    onSubmit = viewModel::submit,
                    onNavigateBack = { navController.popBackStack() },
                    onSuccessHandled = { message ->
                        navController.popBackStack()
                        showSnackbar(message)
                    },
                )
            }

            composable(
                route = AppDestination.RecoveryRequests.route,
                arguments = listOf(
                    navArgument(AppDestination.RecoveryRequests.ARG_INITIAL_TAB) {
                        type = NavType.StringType
                    },
                ),
            ) { backStackEntry ->
                val tabName = backStackEntry.arguments?.getString(AppDestination.RecoveryRequests.ARG_INITIAL_TAB)
                val initialTab = RecoveryRequestsTab.entries.firstOrNull { it.name == tabName }
                    ?: RecoveryRequestsTab.SUBMITTED
                val viewModel: RecoveryRequestsViewModel = viewModel(
                    factory = RecoveryRequestsViewModel.factory(
                        initialTab = initialTab,
                        recoveryRequestRepository = recoveryRequestRepository,
                        userPreferencesRepository = userPreferencesRepository,
                    ),
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                RecoveryRequestsScreen(
                    uiState = uiState,
                    onTabSelected = viewModel::onTabSelected,
                    onRequestClick = { requestId ->
                        navigateSingleTop(AppDestination.RecoveryRequestDetail.routeFor(requestId))
                    },
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            composable(
                route = AppDestination.RecoveryRequestDetail.route,
                arguments = listOf(
                    navArgument(AppDestination.RecoveryRequestDetail.ARG_REQUEST_ID) {
                        type = NavType.LongType
                    },
                ),
            ) { backStackEntry ->
                val requestId =
                    backStackEntry.arguments?.getLong(AppDestination.RecoveryRequestDetail.ARG_REQUEST_ID) ?: 0L
                val viewModel: RecoveryRequestDetailViewModel = viewModel(
                    factory = RecoveryRequestDetailViewModel.factory(
                        requestId = requestId,
                        recoveryRequestRepository = recoveryRequestRepository,
                        userPreferencesRepository = userPreferencesRepository,
                        userRepository = userRepository,
                        syncCoordinator = syncCoordinator,
                    ),
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                RecoveryRequestDetailScreen(
                    uiState = uiState,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenItemClick = { itemId ->
                        navigateSingleTop(AppDestination.ReportDetail.routeFor(itemId))
                    },
                    onApproveClick = viewModel::approveRequest,
                    onRejectClick = viewModel::rejectRequest,
                    onConfirmHandoverClick = viewModel::confirmHandoverAsReporter,
                    onAcknowledgeRecoveryClick = viewModel::acknowledgeRecoveryAsRequester,
                    onMessageShown = viewModel::clearMessage,
                )
            }

            composable(
                route = AppDestination.PotentialMatches.route,
                arguments = listOf(
                    navArgument(AppDestination.PotentialMatches.ARG_HIGHLIGHT_MATCH_ID) {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                ),
            ) { backStackEntry ->
                val highlightId = backStackEntry.arguments
                    ?.getLong(AppDestination.PotentialMatches.ARG_HIGHLIGHT_MATCH_ID)
                    ?.takeIf { it > 0L }
                val viewModel: PotentialMatchesViewModel = viewModel(
                    factory = PotentialMatchesViewModel.factory(
                        highlightedMatchId = highlightId,
                        matchRepository = matchRepository,
                        recoveryRequestRepository = recoveryRequestRepository,
                        userPreferencesRepository = userPreferencesRepository,
                        syncCoordinator = syncCoordinator,
                    ),
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                PotentialMatchesScreen(
                    uiState = uiState,
                    onFilterSelected = viewModel::onFilterSelected,
                    onRefreshClick = viewModel::refreshMatches,
                    onOpenReportClick = { reportId ->
                        navigateSingleTop(AppDestination.ReportDetail.routeFor(reportId))
                    },
                    onDismissMatchClick = viewModel::dismissMatch,
                    onRequestRecoveryClick = { itemId ->
                        navigateSingleTop(AppDestination.RecoveryRequestForm.routeFor(itemId))
                    },
                    onOpenRecoveryRequestClick = { requestId ->
                        navigateSingleTop(AppDestination.RecoveryRequestDetail.routeFor(requestId))
                    },
                    onNavigateBack = { navController.popBackStack() },
                    onExploreClick = { navigateToTopLevel(AppDestination.Explore) },
                    onMessageShown = viewModel::clearStatusMessage,
                )
            }
        }
    }
}

@Composable
private fun ReportFormRoute(
    initialKind: ReportKind,
    editReportId: Long?,
    reportRepository: ReportRepository,
    reportImageStorage: ReportImageStorage,
    userPreferencesRepository: UserPreferencesRepository,
    matchRepository: MatchRepository,
    syncCoordinator: SyncCoordinator,
    onNavigateBack: () -> Unit,
    onSuccess: (String) -> Unit,
) {
    val viewModel: ReportFormViewModel = viewModel(
        factory = ReportFormViewModel.factory(
            initialKind = initialKind,
            editReportId = editReportId,
            reportRepository = reportRepository,
            reportImageStorage = reportImageStorage,
            userPreferencesRepository = userPreferencesRepository,
            matchRepository = matchRepository,
            syncCoordinator = syncCoordinator,
        ),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ReportFormScreen(
        uiState = uiState,
        onTitleChange = viewModel::onTitleChange,
        onCategoryChange = viewModel::onCategoryChange,
        onDescriptionChange = viewModel::onDescriptionChange,
        onLocationChange = viewModel::onLocationChange,
        onEventDateChange = viewModel::onEventDateChange,
        onCharacteristicsChange = viewModel::onCharacteristicsChange,
        onRewardChange = viewModel::onRewardChange,
        onImageSelected = viewModel::onImageSelected,
        onRemoveImage = viewModel::onRemoveImage,
        onSubmit = viewModel::submit,
        onNavigateBack = onNavigateBack,
        onSuccessHandled = onSuccess,
    )
}
