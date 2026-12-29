package com.findit.app.domain.model

/** Supported app appearance modes controlled from Profile settings. */
enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

const val SECOND_DEMO_USER_ID = "campus_helper_demo"

/**
 * Local demo personas allowing single-device testing of two-party recovery
 * and ownership verification without Firebase authentication.
 */
enum class DemoPersona(
    val userId: String,
    val displayName: String,
    val initials: String,
    val roleLabel: String,
) {
    GUEST_OWNER(
        userId = GUEST_DEMO_USER_ID,
        displayName = "Alex (Guest Demo)",
        initials = "AG",
        roleLabel = "Primary Demo Account",
    ),
    CAMPUS_FINDER(
        userId = SECOND_DEMO_USER_ID,
        displayName = "Sam (Demo User 2)",
        initials = "SD",
        roleLabel = "Second Demo Account",
    ),
    ;

    companion object {
        fun fromUserId(userId: String): DemoPersona {
            return entries.firstOrNull { it.userId == userId } ?: GUEST_OWNER
        }
    }
}

/** Persistent user preferences for onboarding, theme, and guest session state. */
data class UserPreferences(
    val hasCompletedOnboarding: Boolean = false,
    val isGuestSignedIn: Boolean = false,
    val activeUserId: String = GUEST_DEMO_USER_ID,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val pushAlertsEnabled: Boolean = true,
) {
    val activePersona: DemoPersona
        get() = DemoPersona.fromUserId(activeUserId)
}
