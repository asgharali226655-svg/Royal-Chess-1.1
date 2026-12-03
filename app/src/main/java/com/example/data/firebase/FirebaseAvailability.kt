package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

enum class BackendSyncMode {
    CLOUD_FIREBASE,
    LOCAL_FALLBACK
}

/**
 * Safely checks whether Firebase has been configured via app/google-services.json
 * for this app's package name (com.aistudio.royalchess.krmvqt).
 *
 * Never caches a negative result permanently so transient startup/provider timing
 * never locks the app into local fallback when Firebase resources are present.
 */
object FirebaseAvailability {

    private const val TAG = "RoyalChessFirebase"

    @Volatile
    private var cachedConfigured: Boolean = false

    fun initializeIfConfigured(context: Context): Boolean {
        val appContext = context.applicationContext
        return try {
            if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                cachedConfigured = true
                return true
            }

            val defaultApp = FirebaseApp.initializeApp(appContext)
            if (defaultApp != null) {
                cachedConfigured = true
                return true
            }

            val resourceOptions = FirebaseOptions.fromResource(appContext)
                ?: buildOptionsFromAndroidStrings(appContext)
            if (resourceOptions != null) {
                val explicitApp = runCatching {
                    FirebaseApp.initializeApp(appContext, resourceOptions)
                }.getOrNull()
                if (explicitApp != null || FirebaseApp.getApps(appContext).isNotEmpty()) {
                    cachedConfigured = true
                    return true
                }
            }

            Log.w(TAG, "Firebase not configured yet (missing Google Services resources for ${appContext.packageName}). Using local fallback.")
            false
        } catch (t: Throwable) {
            if (runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)) {
                cachedConfigured = true
                true
            } else {
                Log.w(TAG, "Firebase initialization check failed (${t.message}). Using local fallback.")
                false
            }
        }
    }

    fun isConfigured(context: Context): Boolean {
        if (cachedConfigured) return true
        return initializeIfConfigured(context)
    }

    fun syncMode(context: Context): BackendSyncMode {
        return if (isConfigured(context)) BackendSyncMode.CLOUD_FIREBASE else BackendSyncMode.LOCAL_FALLBACK
    }

    private fun buildOptionsFromAndroidStrings(context: Context): FirebaseOptions? {
        val res = context.resources
        val pkg = context.packageName
        fun readStringResource(name: String): String? {
            val id = res.getIdentifier(name, "string", pkg)
            if (id == 0) return null
            return runCatching { res.getString(id).trim() }.getOrNull()?.takeIf { it.isNotBlank() }
        }

        val appId = readStringResource("google_app_id") ?: return null
        val apiKey = readStringResource("google_api_key") ?: return null
        val projectId = readStringResource("project_id") ?: return null

        val builder = FirebaseOptions.Builder()
            .setApplicationId(appId)
            .setApiKey(apiKey)
            .setProjectId(projectId)

        readStringResource("gcm_defaultSenderId")?.let { builder.setGcmSenderId(it) }
        readStringResource("google_storage_bucket")?.let { builder.setStorageBucket(it) }
        return builder.build()
    }
}
