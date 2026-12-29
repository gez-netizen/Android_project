package com.findit.app.data.local.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.findit.app.domain.model.ThemeMode
import com.findit.app.domain.model.UserPreferences
import com.findit.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class SharedPrefsUserPreferencesRepository(
    context: Context,
) : UserPreferencesRepository {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    private val _preferences = MutableStateFlow(readInitialPreferences())
    override val preferences: StateFlow<UserPreferences> = _preferences.asStateFlow()

    override fun completeOnboarding() {
        prefs.edit { putBoolean(KEY_ONBOARDING_DONE, true) }
        _preferences.update { it.copy(hasCompletedOnboarding = true) }
    }

    override fun setGuestSignedIn(signedIn: Boolean) {
        prefs.edit { putBoolean(KEY_GUEST_SIGNED_IN, signedIn) }
        _preferences.update { it.copy(isGuestSignedIn = signedIn) }
    }

    override fun setActiveUserId(userId: String) {
        prefs.edit { putString(KEY_ACTIVE_USER_ID, userId) }
        val alertsEnabled = if (userId.isBlank()) {
            prefs.getBoolean(KEY_PUSH_ALERTS, true)
        } else {
            isMatchAlertsEnabledForUser(userId)
        }
        _preferences.update { it.copy(activeUserId = userId, pushAlertsEnabled = alertsEnabled) }
    }

    override fun setThemeMode(themeMode: ThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, themeMode.name) }
        _preferences.update { it.copy(themeMode = themeMode) }
    }

    override fun setPushAlertsEnabled(enabled: Boolean) {
        val activeUserId = _preferences.value.activeUserId
        prefs.edit {
            putBoolean(KEY_PUSH_ALERTS, enabled)
            if (activeUserId.isNotBlank()) {
                putBoolean(userAlertsKey(activeUserId), enabled)
            }
        }
        _preferences.update { it.copy(pushAlertsEnabled = enabled) }
    }

    override fun isMatchAlertsEnabledForUser(userId: String): Boolean {
        if (userId.isBlank()) return prefs.getBoolean(KEY_PUSH_ALERTS, true)
        val userKey = userAlertsKey(userId)
        return if (prefs.contains(userKey)) {
            prefs.getBoolean(userKey, true)
        } else {
            prefs.getBoolean(KEY_PUSH_ALERTS, true)
        }
    }

    private fun readInitialPreferences(): UserPreferences {
        val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val themeMode = ThemeMode.entries.firstOrNull { it.name == themeName } ?: ThemeMode.SYSTEM
        val isGuestSignedIn = prefs.getBoolean(KEY_GUEST_SIGNED_IN, false)
        val savedUserId = prefs.getString(KEY_ACTIVE_USER_ID, null)
            ?: if (isGuestSignedIn) com.findit.app.domain.model.GUEST_DEMO_USER_ID else ""
        val pushAlertsEnabled = if (savedUserId.isNotBlank() && prefs.contains(userAlertsKey(savedUserId))) {
            prefs.getBoolean(userAlertsKey(savedUserId), true)
        } else {
            prefs.getBoolean(KEY_PUSH_ALERTS, true)
        }
        return UserPreferences(
            hasCompletedOnboarding = prefs.getBoolean(KEY_ONBOARDING_DONE, false),
            isGuestSignedIn = isGuestSignedIn,
            activeUserId = savedUserId,
            themeMode = themeMode,
            pushAlertsEnabled = pushAlertsEnabled,
        )
    }

    private companion object {
        const val PREFS_NAME = "findit_user_prefs"
        const val KEY_ONBOARDING_DONE = "onboarding_done"
        const val KEY_GUEST_SIGNED_IN = "guest_signed_in"
        const val KEY_ACTIVE_USER_ID = "active_user_id"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_PUSH_ALERTS = "push_alerts"

        fun userAlertsKey(userId: String): String = "push_alerts_$userId"
    }
}
