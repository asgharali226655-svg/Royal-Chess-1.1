package com.example.data.firebase

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
@Immutable
data class CloudUserProfile(
    @DocumentId
    val uid: String = "",
    val displayName: String = "Royal Player",
    val email: String = "",
    val regionCode: String = "INTL",
    val avatarBase64: String = "",
    val photoUrl: String = "",
    val avatarUrl: String = "",
    val gamesPlayed: Int = 0,
    val gamesWon: Int = 0,
    val gamesDrawn: Int = 0,
    val gamesLost: Int = 0,
    val elo: Int = 1200,
    val puzzlesSolvedCount: Int = 0,
    val puzzleStreak: Int = 0,
    val rankTitle: String = "Unranked",
    val royalCoins: Int = 50,
    val isVip: Boolean = false
) {
    val resolvedPhotoUrl: String
        get() = ProfileAvatarRepository.normalizeAvatarForCloud(avatarUrl, photoUrl, avatarBase64)

    fun toFirestoreMap(): Map<String, Any> = buildMap {
        put("displayName", displayName)
        put("email", email)
        put("regionCode", regionCode)
        val cloudPhoto = resolvedPhotoUrl
        if (cloudPhoto.isNotBlank()) {
            put("avatarUrl", cloudPhoto)
            put("photoUrl", cloudPhoto)
            val rawBase64 = ProfileAvatarRepository.extractRawBase64(cloudPhoto)
            if (rawBase64.isNotBlank()) {
                put("avatarBase64", rawBase64)
            }
        }
        put("gamesPlayed", gamesPlayed)
        put("gamesWon", gamesWon)
        put("gamesDrawn", gamesDrawn)
        put("gamesLost", gamesLost)
        put("elo", elo)
        put("puzzlesSolvedCount", puzzlesSolvedCount)
        put("puzzleStreak", puzzleStreak)
        put("rankTitle", rankTitle)
        put("royalCoins", royalCoins)
        put("isVip", isVip)
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
@Immutable
data class CloudMatchRecord(
    @DocumentId
    val matchId: String = "",
    val mode: String = "engine",
    val opponentLabel: String = "Royal AI",
    val opponentElo: Int = 1200,
    val outcome: String = "DRAW",
    val eloDelta: Int = 0,
    val resultingElo: Int = 1200,
    val division: String = "Rapid"
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "mode" to mode,
        "opponentLabel" to opponentLabel,
        "opponentElo" to opponentElo,
        "outcome" to outcome,
        "eloDelta" to eloDelta,
        "resultingElo" to resultingElo,
        "division" to division,
        "playedAt" to FieldValue.serverTimestamp()
    )
}

@Immutable
data class LeaderboardEntry(
    val uid: String,
    val displayName: String,
    val regionCode: String,
    val avatarUrl: String = "",
    val elo: Int,
    val gamesPlayed: Int,
    val gamesWon: Int,
    val gamesDrawn: Int,
    val gamesLost: Int,
    val rankTitle: String,
    val division: String,
    val isCurrentUser: Boolean = false,
    val isVip: Boolean = false
) {
    val winRatePercent: Int
        get() = if (gamesPlayed == 0) 0 else ((gamesWon * 100f) / gamesPlayed).toInt()
}

@Immutable
data class LeaderboardUiState(
    val isCloudSynced: Boolean = false,
    val isLoading: Boolean = false,
    val entries: List<LeaderboardEntry> = emptyList(),
    val statusNote: String = ""
)
