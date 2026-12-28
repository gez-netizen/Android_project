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
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.repository.NotificationRepository
import com.findit.app.domain.repository.RecoveryRequestRepository
import com.findit.app.domain.repository.ReportImageStorage
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.domain.repository.UserPreferencesRepository
import com.findit.app.presentation.explore.ExploreScreen
import com.findit.app.presentation.explore.ExploreViewModel
import com.findit.app.presentation.home.HomeScreen
import com.findit.app.presentation.home.HomeViewModel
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
    reportImageStorage: ReportImageStorage,
    userPreferencesRepository: UserPreferencesRepository,
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in topLevelRoutes

    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val showSnackbar: (String) -> Unit = { message ->
        snackbarScope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    val notificationsViewModel: NotificationsViewModel = viewModel(
        factory = NotificationsViewModel.factory(
            notificationRepository = notificationRepository,
            userPreferencesRepository = userPreferencesRepository,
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
                    onFinished = {
                        val prefs = userPreferencesRepository.preferences.value
                        val nextRoute = when {
                            !prefs.hasCompletedOnboarding -> AppDestination.Onboarding.route
                            !prefs.isGuestSignedIn -> AppDestination.Welcome.route
                            else -> AppDestination.Home.route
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
                        navController.navigate(AppDestination.Welcome.route) {
                            popUpTo(AppDestination.Onboarding.route) { inclusive = true }
                        }
                    },
                )
            }

            composable(AppDestination.Welcome.route) {
                WelcomeScreen(
                    onGuestDemoClick = {
                        userPreferencesRepository.setGuestSignedIn(true)
                        navController.navigate(AppDestination.Home.route) {
                            popUpTo(AppDestination.Welcome.route) { inclusive = true }
                        }
                    },
                )
            }

            composable(AppDestination.Home.route) {
                val viewModel: HomeViewModel = viewModel(
                    factory = HomeViewModel.factory(reportRepository),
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
                    onNotificationClick = { notification ->
                        notificationsViewModel.markAsRead(notification.id)
                        when {
                            notification.relatedRequestId != null ->
                                navigateSingleTop(
                                    AppDestination.RecoveryRequestDetail.routeFor(notification.relatedRequestId),
                                )
                            notification.relatedReportId != null ->
                                navigateSingleTop(
                                    AppDestination.ReportDetail.routeFor(notification.relatedReportId),
                                )
                        }
                    },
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
                    onLogoutClick = {
                        viewModel.logoutGuestSession()
                        navController.navigate(AppDestination.Welcome.route) {
                            popUpTo(navController.graph.id) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(AppDestination.CreateLostReport.route) {
                ReportFormRoute(
                    initialKind = ReportKind.LOST,
                    editReportId = null,
                    reportRepository = reportRepository,
                    reportImageStorage = reportImageStorage,
                    userPreferencesRepository = userPreferencesRepository,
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
