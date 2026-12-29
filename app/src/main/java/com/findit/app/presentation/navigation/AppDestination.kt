package com.findit.app.presentation.navigation

import androidx.annotation.DrawableRes
import com.findit.app.R
import com.findit.app.domain.model.ReportKind
import com.findit.app.presentation.recovery.list.RecoveryRequestsTab

/**
 * Centralized routes for Navigation Compose.
 */
sealed class AppDestination(val route: String) {
    data object Splash : AppDestination("splash")
    data object Onboarding : AppDestination("onboarding")
    data object Welcome : AppDestination("welcome")
    data object Login : AppDestination("login")
    data object Register : AppDestination("register")

    data object Home : AppDestination("home")
    data object Explore : AppDestination("explore")
    data object MyReports : AppDestination("my_reports")
    data object Notifications : AppDestination("notifications")
    data object Profile : AppDestination("profile")

    data object CreateLostReport : AppDestination("report/create/lost")
    data object CreateFoundReport : AppDestination("report/create/found")

    data object ReportDetail : AppDestination("report/detail/{reportId}") {
        const val ARG_REPORT_ID = "reportId"
        fun routeFor(reportId: Long): String = "report/detail/$reportId"
    }

    data object EditReport : AppDestination("report/edit/{reportId}") {
        const val ARG_REPORT_ID = "reportId"
        fun routeFor(reportId: Long): String = "report/edit/$reportId"
    }

    data object RecoveryRequestForm : AppDestination("recovery/request/{itemId}") {
        const val ARG_ITEM_ID = "itemId"
        fun routeFor(itemId: Long): String = "recovery/request/$itemId"
    }

    data object RecoveryRequests : AppDestination("recovery/requests/{initialTab}") {
        const val ARG_INITIAL_TAB = "initialTab"
        fun routeFor(tab: RecoveryRequestsTab = RecoveryRequestsTab.SUBMITTED): String {
            return "recovery/requests/${tab.name}"
        }
    }

    data object RecoveryRequestDetail : AppDestination("recovery/detail/{requestId}") {
        const val ARG_REQUEST_ID = "requestId"
        fun routeFor(requestId: Long): String = "recovery/detail/$requestId"
    }

    data object PotentialMatches : AppDestination("matches?highlightMatchId={highlightMatchId}") {
        const val ARG_HIGHLIGHT_MATCH_ID = "highlightMatchId"
        fun routeFor(highlightMatchId: Long? = null): String {
            val id = highlightMatchId ?: -1L
            return "matches?highlightMatchId=$id"
        }
    }

    companion object {
        fun createReportRoute(kind: ReportKind): String {
            return when (kind) {
                ReportKind.LOST -> CreateLostReport.route
                ReportKind.FOUND -> CreateFoundReport.route
            }
        }
    }
}

data class BottomNavItem(
    val destination: AppDestination,
    val label: String,
    @param:DrawableRes val iconRes: Int,
)

val bottomNavItems: List<BottomNavItem> = listOf(
    BottomNavItem(
        destination = AppDestination.Home,
        label = "Home",
        iconRes = R.drawable.ic_nav_home,
    ),
    BottomNavItem(
        destination = AppDestination.Explore,
        label = "Explore",
        iconRes = R.drawable.ic_nav_explore,
    ),
    BottomNavItem(
        destination = AppDestination.MyReports,
        label = "Reports",
        iconRes = R.drawable.ic_nav_reports,
    ),
    BottomNavItem(
        destination = AppDestination.Notifications,
        label = "Alerts",
        iconRes = R.drawable.ic_nav_notifications,
    ),
    BottomNavItem(
        destination = AppDestination.Profile,
        label = "Profile",
        iconRes = R.drawable.ic_nav_profile,
    ),
)

val topLevelRoutes: Set<String> = bottomNavItems.map { it.destination.route }.toSet()

val publicAuthRoutes: Set<String> = setOf(
    AppDestination.Splash.route,
    AppDestination.Onboarding.route,
    AppDestination.Welcome.route,
    AppDestination.Login.route,
    AppDestination.Register.route,
)
