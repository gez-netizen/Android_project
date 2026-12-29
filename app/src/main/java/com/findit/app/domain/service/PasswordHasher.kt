package com.findit.app.domain.service

/**
 * Abstraction for salted password hashing and constant-time verification.
 */
interface PasswordHasher {
    fun hash(password: String): String

    fun verify(password: String, storedHash: String): Boolean
}
