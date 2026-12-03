package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.data.preferences.MatchOutcome
import com.example.data.preferences.UserPreferences
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Cloud Firestore backend repository for user profile, avatar URL, match statistics,
 * real-time Leaderboard synchronization, and Play Store account deletion cleanup.
 */
interface CloudSyncRepository {
    val isCloudFirestoreAvailable: Boolean
    suspend fun pushUserProfileAndStanding(preferences: UserPreferences)
    suspend fun fetchUserProfile(): CloudUserProfile?
    suspend fun recordMatchResult(
        preferences: UserPreferences,
        mode: String,
        opponentLabel: String,
        opponentElo: Int,
        outcome: MatchOutcome,
        eloDelta: Int
    )
    suspend fun deleteUserCloudData(uid: String)
    fun observeLeaderboard(division: String, localPreferences: UserPreferences): Flow<LeaderboardUiState>
}

class FirestoreCloudSyncRepository(
    private val context: Context,
    private val authRepository: AuthRepository
) : CloudSyncRepository {

    companion object {
        private const val TAG = "RoyalChessCloudRepo"
        private const val COLLECTION_USERS = "users"
        private const val COLLECTION_MATCHES = "matches"
        private const val COLLECTION_LEADERBOARD = "leaderboard"
        private const val LEADERBOARD_LIMIT = 50L
    }

    override val isCloudFirestoreAvailable: Boolean
        get() = FirebaseAvailability.isConfigured(context)

    private fun firestoreOrNull(): FirebaseFirestore? {
        if (!isCloudFirestoreAvailable) return null
        return try {
            FirebaseFirestore.getInstance()
        } catch (t: Throwable) {
            Log.w(TAG, "FirebaseFirestore unavailable: ${t.message}")
            null
        }
    }

    override suspend fun pushUserProfileAndStanding(preferences: UserPreferences) {
        val db = firestoreOrNull() ?: return
        val uid = authRepository.currentCloudUid() ?: return
        if (!preferences.isLoggedIn) return

        val cloudAvatar = ProfileAvatarRepository.normalizeAvatarForCloud(preferences.avatarUrl)
        val rawBase64 = ProfileAvatarRepository.extractRawBase64(cloudAvatar)

        val profile = CloudUserProfile(
            uid = uid,
            displayName = preferences.displayName,
            email = preferences.authEmail,
            regionCode = preferences.regionCode,
            avatarBase64 = rawBase64,
            photoUrl = cloudAvatar,
            avatarUrl = cloudAvatar,
            gamesPlayed = preferences.gamesPlayed,
            gamesWon = preferences.gamesWon,
            gamesDrawn = preferences.gamesDrawn,
            gamesLost = preferences.gamesLost,
            elo = preferences.localElo,
            puzzlesSolvedCount = preferences.solvedPuzzleIds.size,
            puzzleStreak = preferences.puzzleStreak,
            rankTitle = preferences.rankTitle,
            royalCoins = preferences.royalCoins,
            isVip = preferences.isVipActive
        )

        val leaderboardDoc = buildMap<String, Any> {
            put("displayName", preferences.displayName)
            put("regionCode", preferences.regionCode)
            if (cloudAvatar.isNotBlank()) {
                put("avatarUrl", cloudAvatar)
                put("photoUrl", cloudAvatar)
                if (rawBase64.isNotBlank()) {
                    put("avatarBase64", rawBase64)
                }
            }
            put("elo", preferences.localElo)
            put("gamesPlayed", preferences.gamesPlayed)
            put("gamesWon", preferences.gamesWon)
            put("gamesDrawn", preferences.gamesDrawn)
            put("gamesLost", preferences.gamesLost)
            put("rankTitle", preferences.rankTitle)
            put("division", preferences.defaultTimeControl.category)
            put("isVip", preferences.isVipActive)
            put("updatedAt", FieldValue.serverTimestamp())
        }

        runCatching {
            db.collection(COLLECTION_USERS)
                .document(uid)
                .set(profile.toFirestoreMap(), SetOptions.merge())
                .awaitResult()

            db.collection(COLLECTION_LEADERBOARD)
                .document(uid)
                .set(leaderboardDoc, SetOptions.merge())
                .awaitResult()
        }.onFailure { error ->
            Log.w(TAG, "Failed to sync user profile to Firestore: ${error.message}")
        }
    }

    override suspend fun fetchUserProfile(): CloudUserProfile? {
        val db = firestoreOrNull() ?: return null
        val uid = authRepository.currentCloudUid() ?: return null
        return runCatching {
            val snap = db.collection(COLLECTION_USERS).document(uid).get().awaitResult()
            if (!snap.exists()) return@runCatching null
            val parsed = snap.toObject(CloudUserProfile::class.java) ?: return@runCatching null
            val normalizedAvatar = ProfileAvatarRepository.normalizeAvatarForCloud(
                snap.getString("avatarUrl"),
                snap.getString("photoUrl"),
                snap.getString("avatarBase64"),
                parsed.avatarUrl,
                parsed.photoUrl,
                parsed.avatarBase64
            )
            val rawBase64 = ProfileAvatarRepository.extractRawBase64(normalizedAvatar)
            parsed.copy(
                avatarBase64 = rawBase64,
                photoUrl = normalizedAvatar,
                avatarUrl = normalizedAvatar
            )
        }.onFailure { error ->
            Log.w(TAG, "Failed to fetch cloud profile: ${error.message}")
        }.getOrNull()
    }

    override suspend fun recordMatchResult(
        preferences: UserPreferences,
        mode: String,
        opponentLabel: String,
        opponentElo: Int,
        outcome: MatchOutcome,
        eloDelta: Int
    ) {
        val db = firestoreOrNull() ?: return
        val uid = authRepository.currentCloudUid() ?: return
        if (!preferences.isLoggedIn) return

        val record = CloudMatchRecord(
            mode = mode,
            opponentLabel = opponentLabel,
            opponentElo = opponentElo,
            outcome = outcome.name,
            eloDelta = eloDelta,
            resultingElo = preferences.localElo,
            division = preferences.defaultTimeControl.category
        )

        runCatching {
            db.collection(COLLECTION_USERS)
                .document(uid)
                .collection(COLLECTION_MATCHES)
                .add(record.toFirestoreMap())
                .awaitResult()
        }.onFailure { error ->
            Log.w(TAG, "Failed to save match record to Firestore: ${error.message}")
        }

        pushUserProfileAndStanding(preferences)
    }

    override suspend fun deleteUserCloudData(uid: String) {
        val db = firestoreOrNull() ?: return
        if (uid.isBlank()) return

        runCatching {
            val matchesSnap = db.collection(COLLECTION_USERS)
                .document(uid)
                .collection(COLLECTION_MATCHES)
                .get()
                .awaitResult()
            for (doc in matchesSnap.documents) {
                runCatching { doc.reference.delete().awaitResult() }
            }
        }

        runCatching {
            db.collection(COLLECTION_USERS).document(uid).delete().awaitResult()
        }

        runCatching {
            db.collection(COLLECTION_LEADERBOARD).document(uid).delete().awaitResult()
        }
    }

    override fun observeLeaderboard(
        division: String,
        localPreferences: UserPreferences
    ): Flow<LeaderboardUiState> {
        val db = firestoreOrNull()
        val localEntry = localLeaderboardEntry(localPreferences, division)

        if (db == null) {
            return flowOf(
                LeaderboardUiState(
                    isCloudSynced = false,
                    isLoading = false,
                    entries = listOf(localEntry),
                    statusNote = "Local fallback active. Place a Firebase app/google-services.json matching this app package to enable real-time Cloud Firestore Leaderboard sync."
                )
            )
        }

        val currentUid = authRepository.currentCloudUid()

        return callbackFlow {
            trySend(
                LeaderboardUiState(
                    isCloudSynced = true,
                    isLoading = true,
                    entries = listOf(localEntry),
                    statusNote = "Connecting to Cloud Firestore leaderboard..."
                )
            )

            val query = db.collection(COLLECTION_LEADERBOARD)
                .orderBy("elo", Query.Direction.DESCENDING)
                .limit(LEADERBOARD_LIMIT)

            val registration = query.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Leaderboard snapshot error: ${error.message}")
                    trySend(
                        LeaderboardUiState(
                            isCloudSynced = false,
                            isLoading = false,
                            entries = listOf(localEntry),
                            statusNote = "Showing local standing while Cloud Firestore reconnects."
                        )
                    )
                    return@addSnapshotListener
                }

                val cloudEntries = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    doc.toLeaderboardEntry(currentUid)
                }.filter { entry ->
                    division.equals("All", ignoreCase = true) ||
                        entry.division.equals(division, ignoreCase = true) ||
                        entry.division.isBlank()
                }

                trySend(
                    LeaderboardUiState(
                        isCloudSynced = true,
                        isLoading = false,
                        entries = if (cloudEntries.isNotEmpty()) cloudEntries else listOf(localEntry),
                        statusNote = if (cloudEntries.isNotEmpty()) {
                            "Live Cloud Firestore Leaderboard • ${cloudEntries.size} ranked players"
                        } else {
                            "Cloud Firestore connected. Complete a match while signed in to publish your score to the $division pool."
                        }
                    )
                )
            }

            awaitClose { registration.remove() }
        }
    }

    private fun DocumentSnapshot.toLeaderboardEntry(currentUid: String?): LeaderboardEntry? {
        val name = getString("displayName")?.takeIf { it.isNotBlank() } ?: return null
        val resolvedAvatar = ProfileAvatarRepository.normalizeAvatarForCloud(
            getString("avatarUrl"),
            getString("photoUrl"),
            getString("avatarBase64")
        )
        return LeaderboardEntry(
            uid = id,
            displayName = name,
            regionCode = getString("regionCode") ?: "INTL",
            avatarUrl = resolvedAvatar,
            elo = (getLong("elo") ?: 1200L).toInt(),
            gamesPlayed = (getLong("gamesPlayed") ?: 0L).toInt(),
            gamesWon = (getLong("gamesWon") ?: 0L).toInt(),
            gamesDrawn = (getLong("gamesDrawn") ?: 0L).toInt(),
            gamesLost = (getLong("gamesLost") ?: 0L).toInt(),
            rankTitle = getString("rankTitle") ?: "Club Contender",
            division = getString("division") ?: "Rapid",
            isCurrentUser = currentUid != null && id == currentUid,
            isVip = getBoolean("isVip") ?: false
        )
    }

    private fun localLeaderboardEntry(prefs: UserPreferences, division: String): LeaderboardEntry {
        return LeaderboardEntry(
            uid = "local_player",
            displayName = prefs.displayName,
            regionCode = prefs.regionCode,
            avatarUrl = prefs.avatarUrl,
            elo = prefs.localElo,
            gamesPlayed = prefs.gamesPlayed,
            gamesWon = prefs.gamesWon,
            gamesDrawn = prefs.gamesDrawn,
            gamesLost = prefs.gamesLost,
            rankTitle = prefs.rankTitle,
            division = division,
            isCurrentUser = true,
            isVip = prefs.isVipActive
        )
    }
}
