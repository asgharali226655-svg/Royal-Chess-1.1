package com.example.data.firebase

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.example.data.preferences.UserPreferences
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

enum class FeedbackCategory(val label: String) {
    BUG_REPORT("Bug Report"),
    FEATURE_SUGGESTION("Feature Suggestion"),
    PAYMENT_ACCOUNT_HELP("Payment / Account Help"),
    GENERAL_FEEDBACK("General Feedback")
}

sealed interface FeedbackSubmitResult {
    data class Success(val syncedToCloud: Boolean) : FeedbackSubmitResult
    data class Error(val message: String) : FeedbackSubmitResult
}

/**
 * Persists user feedback and support inquiries to the `user_feedback` Cloud Firestore collection,
 * with a clean local-confirmation fallback if Firebase is not configured yet.
 */
class UserFeedbackRepository(
    private val context: Context,
    private val authRepository: AuthRepository
) {
    companion object {
        private const val TAG = "RoyalChessFeedback"
        private const val COLLECTION_USER_FEEDBACK = "user_feedback"
        const val SUPPORT_EMAIL = "support@royalchess.app"
    }

    suspend fun submitFeedback(
        category: FeedbackCategory,
        message: String,
        preferences: UserPreferences
    ): FeedbackSubmitResult {
        val cleanMessage = message.trim()
        if (cleanMessage.length < 6) {
            return FeedbackSubmitResult.Error("Please write a short message (at least 6 characters).")
        }

        val userId = authRepository.currentCloudUid()
            ?: if (preferences.isLoggedIn && preferences.authEmail.isNotBlank()) {
                "local_${preferences.authEmail.hashCode()}"
            } else {
                "guest_${preferences.displayName.hashCode()}"
            }

        if (!FirebaseAvailability.isConfigured(context)) {
            Log.i(TAG, "Feedback recorded locally [${category.label}]: $cleanMessage")
            return FeedbackSubmitResult.Success(syncedToCloud = false)
        }

        return runCatching {
            val db = FirebaseFirestore.getInstance()
            val payload = mapOf(
                "category" to category.label,
                "message" to cleanMessage.take(1500),
                "userId" to userId,
                "email" to preferences.authEmail,
                "displayName" to preferences.displayName,
                "isVip" to preferences.isVipActive,
                "deviceModel" to "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                "androidVersion" to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                "appVersion" to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_USER_FEEDBACK)
                .add(payload)
                .awaitResult()
            FeedbackSubmitResult.Success(syncedToCloud = true)
        }.getOrElse { error ->
            Log.w(TAG, "Could not sync feedback to Firestore, falling back cleanly: ${error.message}")
            FeedbackSubmitResult.Success(syncedToCloud = false)
        }
    }

    fun resolveSupportUserId(preferences: UserPreferences): String {
        return authRepository.currentCloudUid()
            ?: if (preferences.isLoggedIn && preferences.authEmail.isNotBlank()) {
                preferences.authEmail
            } else {
                "Guest (${preferences.displayName})"
            }
    }
}
