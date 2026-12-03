package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp

enum class BackendSyncMode {
    CLOUD_FIREBASE,
    LOCAL_FALLBACK
}

/**
 * Safely checks whether Firebase has been configured via app/google-services.json
 * for this app's package name (com.aistudio.royalchess.krmvqt).
 *
 * When google-services.json is absent or mismatched, all repositories gracefully stay in
 * [BackendSyncMode.LOCAL_FALLBACK] without throwing IllegalStateException.
 */
object FirebaseAvailability {

    private const val TAG = "RoyalChessFirebase"

    @Volatile
    private var cachedConfigured: Boolean? = null

    fun initializeIfConfigured(context: Context): Boolean {
        val appContext = context.applicationContext
        return try {
            val existing = FirebaseApp.getApps(appContext)
            if (existing.isNotEmpty()) {
                cachedConfigured = true
                true
            } else {
                val initialized = FirebaseApp.initializeApp(appContext) != null
                cachedConfigured = initialized
                if (!initialized) {
                    Log.i(TAG, "Firebase not configured yet (no matching app/google-services.json). Using safe local fallback.")
                }
                initialized
            }
        } catch (t: Throwable) {
            Log.i(TAG, "Firebase unavailable (${t.message}). Using safe local fallback.")
            cachedConfigured = false
            false
        }
    }

    fun isConfigured(context: Context): Boolean {
        return cachedConfigured ?: initializeIfConfigured(context)
    }

    fun syncMode(context: Context): BackendSyncMode {
        return if (isConfigured(context)) BackendSyncMode.CLOUD_FIREBASE else BackendSyncMode.LOCAL_FALLBACK
    }
}
