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
    suspend fun pushUserProfileAndStanding(
        preferences: UserPreferences,
        syncVipStatusToCloud: Boolean = false
    )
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

    override suspend fun pushUserProfileAndStanding(
        preferences: UserPreferences,
        syncVipStatusToCloud: Boolean
    ) {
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
            isVip = preferences.isVipActive,
            vipProductId = preferences.vipProductId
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
            if (preferences.isVipActive) {
                put("isVip", true)
            } else if (syncVipStatusToCloud) {
                put("isVip", false)
            }
            put("updatedAt", FieldValue.serverTimestamp())
        }

        runCatching {
            db.collection(COLLECTION_USERS)
                .document(uid)
                .set(profile.toFirestoreMap(includeInactiveVip = syncVipStatusToCloud), SetOptions.merge())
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
            val userSnap = db.collection(COLLECTION_USERS).document(uid).get().awaitResult()
            val leaderboardSnap = runCatching {
                db.collection(COLLECTION_LEADERBOARD).document(uid).get().awaitResult()
            }.getOrNull()

            if (!userSnap.exists() && leaderboardSnap?.exists() != true) {
                return@runCatching null
            }

            val primarySnap = if (userSnap.exists()) userSnap else leaderboardSnap!!

            val normalizedAvatar = ProfileAvatarRepository.normalizeAvatarForCloud(
                userSnap.readStringField("avatarUrl"),
                userSnap.readStringField("photoUrl"),
                userSnap.readStringField("avatarBase64"),
                leaderboardSnap?.readStringField("avatarUrl"),
                leaderboardSnap?.readStringField("photoUrl"),
                leaderboardSnap?.readStringField("avatarBase64")
            )
            val rawBase64 = ProfileAvatarRepository.extractRawBase64(normalizedAvatar)

            val vipPlan = userSnap.readStringField("vipPlan")
                ?: leaderboardSnap?.readStringField("vipPlan")
                ?: ""
            val vipStatus = userSnap.readStringField("vipStatus")
                ?: leaderboardSnap?.readStringField("vipStatus")
                ?: ""
            val membership = userSnap.readStringField("membership")
                ?: leaderboardSnap?.readStringField("membership")
                ?: ""
            val vipProductId = userSnap.readStringField("vipProductId")
                ?: leaderboardSnap?.readStringField("vipProductId")
                ?: ""

            val resolvedVip = CloudUserProfile.resolveVipFromFields(
                isVipFlag = userSnap.readBooleanField("isVip") ?: leaderboardSnap?.readBooleanField("isVip"),
                vipFlag = userSnap.readBooleanField("vip") ?: leaderboardSnap?.readBooleanField("vip"),
                vipStatus = vipStatus,
                membership = membership,
                vipPlan = vipPlan,
                vipProductId = vipProductId
            )

            val resolvedProductId = CloudUserProfile.resolveVipProductId(
                isVip = resolvedVip,
                vipPlan = vipPlan,
                vipProductId = vipProductId,
                membership = membership
            )

            CloudUserProfile(
                uid = uid,
                displayName = userSnap.readStringField("displayName")
                    ?: leaderboardSnap?.readStringField("displayName")
                    ?: "",
                email = userSnap.readStringField("email") ?: "",
                regionCode = userSnap.readStringField("regionCode")
                    ?: leaderboardSnap?.readStringField("regionCode")
                    ?: "INTL",
                avatarBase64 = rawBase64,
                photoUrl = normalizedAvatar,
                avatarUrl = normalizedAvatar,
                gamesPlayed = primarySnap.readIntField("gamesPlayed", 0),
                gamesWon = primarySnap.readIntField("gamesWon", 0),
                gamesDrawn = primarySnap.readIntField("gamesDrawn", 0),
                gamesLost = primarySnap.readIntField("gamesLost", 0),
                elo = primarySnap.readIntField("elo", 1200),
                puzzlesSolvedCount = userSnap.readIntField("puzzlesSolvedCount", 0),
                puzzleStreak = userSnap.readIntField("puzzleStreak", 0),
                rankTitle = primarySnap.readStringField("rankTitle") ?: "Unranked",
                royalCoins = userSnap.readIntField("royalCoins", UserPreferences.DEFAULT_WELCOME_COINS),
                isVip = resolvedVip,
                vipPlan = vipPlan,
                vipStatus = vipStatus,
                membership = membership,
                vipProductId = resolvedProductId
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
        val name = readStringField("displayName")?.takeIf { it.isNotBlank() } ?: return null
        val resolvedAvatar = ProfileAvatarRepository.normalizeAvatarForCloud(
            readStringField("avatarUrl"),
            readStringField("photoUrl"),
            readStringField("avatarBase64")
        )
        val resolvedVip = CloudUserProfile.resolveVipFromFields(
            isVipFlag = readBooleanField("isVip"),
            vipFlag = readBooleanField("vip"),
            vipStatus = readStringField("vipStatus"),
            membership = readStringField("membership"),
            vipPlan = readStringField("vipPlan"),
            vipProductId = readStringField("vipProductId")
        )
        return LeaderboardEntry(
            uid = id,
            displayName = name,
            regionCode = readStringField("regionCode") ?: "INTL",
            avatarUrl = resolvedAvatar,
            elo = readIntField("elo", 1200),
            gamesPlayed = readIntField("gamesPlayed", 0),
            gamesWon = readIntField("gamesWon", 0),
            gamesDrawn = readIntField("gamesDrawn", 0),
            gamesLost = readIntField("gamesLost", 0),
            rankTitle = readStringField("rankTitle") ?: "Club Contender",
            division = readStringField("division") ?: "Rapid",
            isCurrentUser = currentUid != null && id == currentUid,
            isVip = resolvedVip
        )
    }

    private fun DocumentSnapshot.readStringField(field: String): String? {
        if (!exists()) return null
        val raw = runCatching { get(field) }.getOrNull() ?: return null
        return when (raw) {
            is String -> raw.takeIf { it.isNotBlank() }
            else -> null
        }
    }

    private fun DocumentSnapshot.readBooleanField(field: String): Boolean? {
        if (!exists()) return null
        val raw = runCatching { get(field) }.getOrNull() ?: return null
        return when (raw) {
            is Boolean -> raw
            is Number -> raw.toInt() != 0
            is String -> when (raw.trim().lowercase()) {
                "true", "1", "yes", "active" -> true
                "false", "0", "no" -> false
                else -> null
            }
            else -> null
        }
    }

    private fun DocumentSnapshot.readIntField(field: String, defaultValue: Int): Int {
        if (!exists()) return defaultValue
        val raw = runCatching { get(field) }.getOrNull() ?: return defaultValue
        return when (raw) {
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull() ?: defaultValue
            else -> defaultValue
        }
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
