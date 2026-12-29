package com.findit.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.findit.app.domain.model.ThemeMode
import com.findit.app.presentation.navigation.FindItNavHost
import com.findit.app.presentation.theme.FindItTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as FindItApp).container

        setContent {
            val userPreferences by container.userPreferencesRepository.preferences.collectAsStateWithLifecycle()
            val darkTheme = when (userPreferences.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            FindItTheme(darkTheme = darkTheme) {
                FindItNavHost(
                    navController = rememberNavController(),
                    reportRepository = container.reportRepository,
                    recoveryRequestRepository = container.recoveryRequestRepository,
                    notificationRepository = container.notificationRepository,
                    matchRepository = container.matchRepository,
                    syncCoordinator = container.syncCoordinator,
                    reportImageStorage = container.reportImageStorage,
                    userPreferencesRepository = container.userPreferencesRepository,
                    userRepository = container.userRepository,
                    authService = container.authService,
                )
            }
        }
    }
}
