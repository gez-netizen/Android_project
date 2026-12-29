package com.findit.app.data.local.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.findit.app.domain.repository.SessionRecord
import com.findit.app.domain.repository.SessionStorage

class SharedPrefsSessionStorage(
    context: Context,
) : SessionStorage {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    override fun readSession(): SessionRecord? {
        val userId = prefs.getString(KEY_USER_ID, null)?.takeIf { it.isNotBlank() } ?: return null
        val isGuest = prefs.getBoolean(KEY_IS_GUEST, false)
        val issuedAt = prefs.getLong(KEY_ISSUED_AT, 0L)
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        if (issuedAt <= 0L || expiresAt <= 0L) return null
        return SessionRecord(
            userId = userId,
            isGuest = isGuest,
            issuedAtEpochMillis = issuedAt,
            expiresAtEpochMillis = expiresAt,
        )
    }

    override fun saveSession(record: SessionRecord) {
        prefs.edit {
            putString(KEY_USER_ID, record.userId)
            putBoolean(KEY_IS_GUEST, record.isGuest)
            putLong(KEY_ISSUED_AT, record.issuedAtEpochMillis)
            putLong(KEY_EXPIRES_AT, record.expiresAtEpochMillis)
        }
    }

    override fun clearSession() {
        prefs.edit {
            remove(KEY_USER_ID)
            remove(KEY_IS_GUEST)
            remove(KEY_ISSUED_AT)
            remove(KEY_EXPIRES_AT)
        }
    }

    private companion object {
        const val PREFS_NAME = "findit_auth_session"
        const val KEY_USER_ID = "session_user_id"
        const val KEY_IS_GUEST = "session_is_guest"
        const val KEY_ISSUED_AT = "session_issued_at"
        const val KEY_EXPIRES_AT = "session_expires_at"
    }
}
