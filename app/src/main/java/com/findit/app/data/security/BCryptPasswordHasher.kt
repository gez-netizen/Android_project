package com.findit.app.data.security

import at.favre.lib.crypto.bcrypt.BCrypt
import com.findit.app.domain.service.PasswordHasher

/**
 * Salted bcrypt password hasher backed by `at.favre.lib:bcrypt`.
 * Generates a unique random salt for every hash and verifies in constant time.
 */
class BCryptPasswordHasher(
    private val cost: Int = DEFAULT_COST,
) : PasswordHasher {

    override fun hash(password: String): String {
        val chars = password.toCharArray()
        return try {
            BCrypt.withDefaults().hashToString(cost, chars)
        } finally {
            chars.fill('\u0000')
        }
    }

    override fun verify(password: String, storedHash: String): Boolean {
        if (password.isEmpty() || storedHash.isBlank()) return false
        val chars = password.toCharArray()
        return try {
            BCrypt.verifyer().verify(chars, storedHash).verified
        } catch (_: Exception) {
            false
        } finally {
            chars.fill('\u0000')
        }
    }

    private companion object {
        const val DEFAULT_COST = 12
    }
}
