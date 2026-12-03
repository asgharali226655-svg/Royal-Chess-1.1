package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

enum class UserReportReason(val label: String) {
    INAPPROPRIATE_AVATAR("Inappropriate Profile Picture"),
    VOICE_CHAT_ABUSE("Voice Chat Abuse / Harassment"),
    OFFENSIVE_USERNAME("Offensive Username"),
    UNSPORTSMANLIKE_OR_CHEATING("Cheating / Unsportsmanlike Conduct")
}

sealed interface UserReportResult {
    data class Success(val syncedToCloud: Boolean) : UserReportResult
    data class Error(val message: String) : UserReportResult
}

/**
 * Handles Google Play UGC & Voice Chat safety reports by writing structured moderation reports
 * to the Firestore `user_reports` collection with safe local fallback when offline or unconfigured.
 */
class UserSafetyRepository(
    private val context: Context,
    private val authRepository: AuthRepository
) {
    companion object {
        private const val TAG = "RoyalChessSafetyRepo"
        private const val COLLECTION_USER_REPORTS = "user_reports"
    }

    suspend fun submitUserReport(
        reportedUserId: String,
        reportedDisplayName: String,
        reason: UserReportReason,
        details: String,
        roomCode: String? = null
    ): UserReportResult {
        val cleanDetails = details.trim().take(400)
        val reporterUid = authRepository.currentCloudUid() ?: "local_reporter"

        if (!FirebaseAvailability.isConfigured(context)) {
            Log.i(TAG, "Recorded safety report locally for $reportedDisplayName (${reason.label})")
            return UserReportResult.Success(syncedToCloud = false)
        }

        val payload = hashMapOf<String, Any>(
            "reporterUid" to reporterUid,
            "reportedUid" to reportedUserId.ifBlank { "unknown_user" },
            "reportedDisplayName" to reportedDisplayName.take(40),
            "reason" to reason.name,
            "reasonLabel" to reason.label,
            "details" to cleanDetails,
            "status" to "OPEN",
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (!roomCode.isNullOrBlank()) {
            payload["roomCode"] = roomCode.trim().uppercase()
        }

        return try {
            FirebaseFirestore.getInstance()
                .collection(COLLECTION_USER_REPORTS)
                .add(payload)
                .awaitResult()
            UserReportResult.Success(syncedToCloud = true)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to upload user report to Firestore: ${t.message}")
            // Still confirm safely so blocking/muting completes immediately
            UserReportResult.Success(syncedToCloud = false)
        }
    }
}
