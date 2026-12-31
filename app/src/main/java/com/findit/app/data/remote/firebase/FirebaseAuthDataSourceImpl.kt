package com.findit.app.data.remote.firebase

import com.findit.app.data.remote.CloudAuthDataSource
import com.findit.app.data.remote.CloudUserProfile
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthEmailException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.tasks.await

class FirebaseAuthDataSourceImpl(
    private val firebaseAuth: FirebaseAuth,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) : CloudAuthDataSource {

    override val currentUid: String?
        get() = firebaseAuth.currentUser?.uid

    override val currentEmail: String?
        get() = firebaseAuth.currentUser?.email

    override val currentDisplayName: String?
        get() = firebaseAuth.currentUser?.displayName

    override suspend fun registerWithEmail(
        fullName: String,
        email: String,
        password: String,
    ): Result<CloudUserProfile> = runCatching {
        val result = firebaseAuth.createUserWithEmailAndPassword(email, password).await()
        val user = result.user ?: error("Account creation succeeded without a Firebase user.")
        val profileUpdates = UserProfileChangeRequest.Builder()
            .setDisplayName(fullName)
            .build()
        user.updateProfile(profileUpdates).await()

        val now = nowProvider()
        CloudUserProfile(
            uid = user.uid,
            fullName = fullName,
            email = user.email ?: email,
            matchAlertsEnabled = true,
            createdAtEpochMillis = now,
            updatedAtEpochMillis = now,
        )
    }.mapError(::mapFirebaseAuthError)

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ): Result<CloudUserProfile> = runCatching {
        val result = firebaseAuth.signInWithEmailAndPassword(email, password).await()
        val user = result.user ?: error("Sign in succeeded without a Firebase user.")
        val now = nowProvider()
        CloudUserProfile(
            uid = user.uid,
            fullName = user.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore('@'),
            email = user.email ?: email,
            matchAlertsEnabled = true,
            createdAtEpochMillis = now,
            updatedAtEpochMillis = now,
        )
    }.mapError(::mapFirebaseAuthError)

    override suspend fun sendPasswordResetEmail(email: String): Result<Unit> = runCatching {
        firebaseAuth.sendPasswordResetEmail(email).await()
        Unit
    }.mapError(::mapFirebaseAuthError)

    override suspend fun updateDisplayName(fullName: String): Result<Unit> = runCatching {
        val user = firebaseAuth.currentUser ?: error("You must be signed in.")
        val updates = UserProfileChangeRequest.Builder()
            .setDisplayName(fullName)
            .build()
        user.updateProfile(updates).await()
        Unit
    }.mapError(::mapFirebaseAuthError)

    override suspend fun updatePassword(currentPassword: String, newPassword: String): Result<Unit> = runCatching {
        val user = firebaseAuth.currentUser ?: error("You must be signed in.")
        val email = user.email ?: error("No email associated with this account.")
        val credential = EmailAuthProvider.getCredential(email, currentPassword)
        user.reauthenticate(credential).await()
        user.updatePassword(newPassword).await()
        Unit
    }.mapError(::mapFirebaseAuthError)

    override suspend fun signOut() {
        firebaseAuth.signOut()
    }

    private fun mapFirebaseAuthError(error: Throwable): Throwable = sanitizeAuthError(error)

    internal companion object {
        fun sanitizeAuthError(error: Throwable): IllegalStateException {
            val message = when (error) {
                is FirebaseAuthUserCollisionException ->
                    "An account with this email already exists."
                is FirebaseAuthWeakPasswordException ->
                    "Password is too weak. Use at least 8 characters with letters and numbers."
                is FirebaseAuthInvalidCredentialsException ->
                    "Invalid email or password."
                is FirebaseAuthInvalidUserException ->
                    "No active account found for this email."
                is FirebaseAuthRecentLoginRequiredException ->
                    "Please log in again before performing this action."
                is FirebaseAuthEmailException ->
                    "Unable to process the email request right now. Please try again."
                is FirebaseTooManyRequestsException ->
                    "Too many attempts. Please wait a moment and try again."
                is FirebaseNetworkException,
                is java.io.IOException ->
                    "Unable to reach the authentication server. Check your internet connection and try again."
                else ->
                    "Authentication failed. Please check your connection and try again."
            }
            return IllegalStateException(message, error)
        }
    }

    private inline fun <T> Result<T>.mapError(transform: (Throwable) -> Throwable): Result<T> {
        return fold(
            onSuccess = { Result.success(it) },
            onFailure = { Result.failure(transform(it)) },
        )
    }
}
