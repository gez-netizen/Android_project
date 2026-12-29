package com.findit.app.domain.service

import com.findit.app.domain.model.PasswordStrength
import com.findit.app.domain.model.PasswordStrengthEvaluation

/**
 * Pure Kotlin validation helpers shared by ViewModels and [AuthService].
 * Kept framework-free so validation is 100% testable in JVM unit tests.
 */
object AuthValidator {
    private const val MIN_NAME_LENGTH = 2
    private const val MAX_NAME_LENGTH = 80
    private const val MIN_PASSWORD_LENGTH = 8
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$")

    fun normalizeEmail(raw: String): String = raw.trim().lowercase()

    fun normalizeFullName(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

    fun validateFullName(raw: String): String? {
        val cleaned = normalizeFullName(raw)
        return when {
            cleaned.isEmpty() -> "Full name is required."
            cleaned.length < MIN_NAME_LENGTH -> "Full name must be at least $MIN_NAME_LENGTH characters."
            cleaned.length > MAX_NAME_LENGTH -> "Full name must be $MAX_NAME_LENGTH characters or fewer."
            else -> null
        }
    }

    fun validateEmail(raw: String): String? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return "Email address is required."
        if (cleaned.contains("..") || cleaned.startsWith(".") || cleaned.endsWith(".")) {
            return "Enter a valid email address."
        }
        val atIndex = cleaned.indexOf('@')
        if (atIndex <= 0 || atIndex == cleaned.lastIndex) {
            return "Enter a valid email address."
        }
        val localPart = cleaned.substring(0, atIndex)
        val domainPart = cleaned.substring(atIndex + 1)
        if (localPart.endsWith(".") || domainPart.startsWith(".") || domainPart.startsWith("-")) {
            return "Enter a valid email address."
        }
        val tld = domainPart.substringAfterLast('.', "")
        if (tld.length < 2 || !EMAIL_REGEX.matches(cleaned)) {
            return "Enter a valid email address."
        }
        return null
    }

    fun evaluatePasswordStrength(password: String): PasswordStrengthEvaluation {
        if (password.isEmpty()) {
            return PasswordStrengthEvaluation(
                strength = PasswordStrength.EMPTY,
                meetsMinimumRequirements = false,
                hasMinLength = false,
                hasLetter = false,
                hasDigit = false,
                hasUpperAndLowerOrSymbol = false,
                guidanceMessage = "Use 8+ characters with letters and numbers.",
            )
        }

        val hasMinLength = password.length >= MIN_PASSWORD_LENGTH
        val hasLetter = password.any { it.isLetter() }
        val hasDigit = password.any { it.isDigit() }
        val hasUpper = password.any { it.isUpperCase() }
        val hasLower = password.any { it.isLowerCase() }
        val hasSymbol = password.any { !it.isLetterOrDigit() }
        val hasVariety = (hasUpper && hasLower) || hasSymbol

        val meetsMinimum = hasMinLength && hasLetter && hasDigit
        val strength = when {
            !meetsMinimum -> PasswordStrength.WEAK
            password.length >= 10 && hasVariety -> PasswordStrength.STRONG
            password.length >= 12 -> PasswordStrength.STRONG
            else -> PasswordStrength.FAIR
        }

        val guidance = when (strength) {
            PasswordStrength.EMPTY -> "Use 8+ characters with letters and numbers."
            PasswordStrength.WEAK -> when {
                !hasMinLength -> "Add at least ${MIN_PASSWORD_LENGTH - password.length} more character(s) (8 minimum)."
                !hasLetter -> "Add at least one letter."
                else -> "Add at least one number."
            }
            PasswordStrength.FAIR -> "Good start. Add uppercase letters or a symbol (10+ chars) for a strong password."
            PasswordStrength.STRONG -> "Strong password."
        }

        return PasswordStrengthEvaluation(
            strength = strength,
            meetsMinimumRequirements = meetsMinimum,
            hasMinLength = hasMinLength,
            hasLetter = hasLetter,
            hasDigit = hasDigit,
            hasUpperAndLowerOrSymbol = hasVariety,
            guidanceMessage = guidance,
        )
    }

    fun validateNewPassword(password: String): String? {
        if (password.isEmpty()) return "Password is required."
        val eval = evaluatePasswordStrength(password)
        if (!eval.hasMinLength) return "Password must be at least $MIN_PASSWORD_LENGTH characters."
        if (!eval.hasLetter || !eval.hasDigit) {
            return "Password must include at least one letter and one number."
        }
        return null
    }

    fun validateConfirmPassword(password: String, confirmPassword: String): String? {
        return when {
            confirmPassword.isEmpty() -> "Please confirm your password."
            password != confirmPassword -> "Passwords do not match."
            else -> null
        }
    }

    fun validateLoginPassword(password: String): String? {
        return if (password.isEmpty()) "Password is required." else null
    }
}
