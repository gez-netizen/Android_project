package com.findit.app.data.remote

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage

/**
 * Safely checks whether Firebase has been configured via `google-services.json`.
 * When unconfigured (e.g., before manual Firebase project setup), FindIt continues running
 * reliably in offline/local mode without crashing.
 */
object FirebaseRuntimeConfig {
    @Volatile
    private var emulatorConfigured = false

    fun isFirebaseConfigured(context: Context): Boolean {
        return try {
            val appContext = context.applicationContext
            if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                true
            } else {
                FirebaseApp.initializeApp(appContext) != null
            }
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Optional helper for local Firebase Emulator Suite testing (10.0.2.2 on Android Emulator).
     */
    fun useEmulatorIfNeeded(
        host: String = "10.0.2.2",
        authPort: Int = 9099,
        firestorePort: Int = 8080,
        storagePort: Int = 9199,
    ) {
        if (emulatorConfigured) return
        synchronized(this) {
            if (emulatorConfigured) return
            FirebaseAuth.getInstance().useEmulator(host, authPort)
            FirebaseFirestore.getInstance().useEmulator(host, firestorePort)
            FirebaseStorage.getInstance().useEmulator(host, storagePort)
            emulatorConfigured = true
        }
    }
}
