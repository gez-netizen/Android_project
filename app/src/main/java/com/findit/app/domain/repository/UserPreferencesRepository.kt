package com.findit.app.domain.repository

import com.findit.app.domain.model.ThemeMode
import com.findit.app.domain.model.UserPreferences
import kotlinx.coroutines.flow.StateFlow

/**
 * Stores lightweight local app preferences without tying screens to Android SharedPreferences.
 */
interface UserPreferencesRepository {
    val preferences: StateFlow<UserPreferences>

    fun completeOnboarding()

    fun setGuestSignedIn(signedIn: Boolean)

    fun setActiveUserId(userId: String)

    fun setThemeMode(themeMode: ThemeMode)

    fun setPushAlertsEnabled(enabled: Boolean)

    fun isMatchAlertsEnabledForUser(userId: String): Boolean = preferences.value.pushAlertsEnabled
}
