package com.findit.app.domain.repository

/**
 * Persisted local session metadata used to restore authentication across app restarts.
 */
data class SessionRecord(
    val userId: String,
    val isGuest: Boolean,
    val issuedAtEpochMillis: Long,
    val expiresAtEpochMillis: Long,
)

interface SessionStorage {
    fun readSession(): SessionRecord?

    fun saveSession(record: SessionRecord)

    fun clearSession()
}
