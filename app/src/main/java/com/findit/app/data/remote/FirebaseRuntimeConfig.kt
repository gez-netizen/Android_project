package com.findit.app.data.remote

import android.content.Context
import com.findit.app.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage

/**
 * Safely checks whether Firebase has been configured via `google-services.json`.
 * When unconfigured (e.g., before manual Firebase project setup), FindIt continues running
 * reliably in offline/local mode without crashing.
 */
object FirebaseRuntimeConfig {
    private const val DEBUG_EMULATOR_PROJECT_ID = "demo-findit"
    private const val DEBUG_EMULATOR_APP_ID = "1:000000000000:android:finditdemo000001"
    private const val DEBUG_EMULATOR_API_KEY = "AIzaSyFindItLocalEmulatorOnly0000000000"
    private const val DEBUG_EMULATOR_STORAGE_BUCKET = "demo-findit.appspot.com"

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
     * In DEBUG builds with `USE_FIREBASE_EMULATOR` enabled, ensures a FirebaseApp is initialized
     * (falling back to non-production `demo-findit` options when `google-services.json` is absent)
     * and routes Auth, Firestore, and Storage to the local Firebase Emulator Suite before any
     * Firebase service instance is used.
     */
    fun configureForDebugEmulatorIfEnabled(context: Context): Boolean {
        if (!BuildConfig.DEBUG || !BuildConfig.USE_FIREBASE_EMULATOR) {
            return false
        }
        val appContext = context.applicationContext
        val configured = if (isFirebaseConfigured(appContext)) {
            true
        } else {
            try {
                val options = FirebaseOptions.Builder()
                    .setProjectId(DEBUG_EMULATOR_PROJECT_ID)
                    .setApplicationId(DEBUG_EMULATOR_APP_ID)
                    .setApiKey(DEBUG_EMULATOR_API_KEY)
                    .setStorageBucket(DEBUG_EMULATOR_STORAGE_BUCKET)
                    .build()
                FirebaseApp.initializeApp(appContext, options) != null ||
                    FirebaseApp.getApps(appContext).isNotEmpty()
            } catch (_: Throwable) {
                false
            }
        }
        if (!configured) {
            return false
        }
        useEmulatorIfNeeded(host = BuildConfig.FIREBASE_EMULATOR_HOST)
        return true
    }

    /**
     * Optional helper for local Firebase Emulator Suite testing (10.0.2.2 on Android Emulator).
     * Strictly no-ops outside DEBUG builds with `USE_FIREBASE_EMULATOR` enabled.
     */
    fun useEmulatorIfNeeded(
        host: String = "10.0.2.2",
        authPort: Int = 9099,
        firestorePort: Int = 8080,
        storagePort: Int = 9199,
    ) {
        if (!BuildConfig.DEBUG || !BuildConfig.USE_FIREBASE_EMULATOR) return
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
