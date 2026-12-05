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
    val isVip: Boolean = false,
    val vipPlan: String = "",
    val vipStatus: String = "",
    val membership: String = "",
    val vipProductId: String = ""
) {
    companion object {
        private val INACTIVE_STATUS_TOKENS = setOf(
            "", "none", "standard", "free", "inactive", "expired", "revoked", "canceled", "cancelled", "false", "0"
        )
        private val ACTIVE_VIP_TOKENS = setOf(
            "active", "vip", "approved", "enabled", "true", "royal_vip", "royal vip",
            "royal vip pass", "royal vip monthly", "royal vip yearly",
            "royal_vip_monthly", "royal_vip_yearly", "monthly", "yearly", "premium", "1"
        )

        fun resolveVipFromFields(
            isVipFlag: Boolean? = null,
            vipFlag: Boolean? = null,
            vipStatus: String? = null,
            membership: String? = null,
            vipPlan: String? = null,
            vipProductId: String? = null
        ): Boolean {
            if (isVipFlag == true || vipFlag == true) return true
            val normalizedStatus = vipStatus?.trim()?.lowercase().orEmpty()
            if (normalizedStatus in ACTIVE_VIP_TOKENS) return true
            val normalizedMembership = membership?.trim()?.lowercase().orEmpty()
            if (normalizedMembership in ACTIVE_VIP_TOKENS || normalizedMembership.contains("vip")) return true
            val normalizedPlan = vipPlan?.trim()?.lowercase().orEmpty()
            if (normalizedPlan.isNotBlank() && normalizedPlan !in INACTIVE_STATUS_TOKENS) return true
            val normalizedProduct = vipProductId?.trim()?.lowercase().orEmpty()
            if (normalizedProduct.isNotBlank() && normalizedProduct !in INACTIVE_STATUS_TOKENS) return true
            return false
        }

        fun resolveVipProductId(
            isVip: Boolean,
            vipPlan: String? = null,
            vipProductId: String? = null,
            membership: String? = null
        ): String {
            if (!isVip) return ""
            val combined = listOfNotNull(vipProductId, vipPlan, membership)
                .joinToString(" ")
                .trim()
                .lowercase()
            return when {
                combined.contains("month") -> "royal_vip_monthly"
                combined.contains("year") || combined.contains("annual") -> "royal_vip_yearly"
                !vipProductId.isNullOrBlank() -> vipProductId.trim()
                !vipPlan.isNullOrBlank() -> vipPlan.trim()
                else -> "royal_vip_yearly"
            }
        }
    }

    val resolvedPhotoUrl: String
        get() = ProfileAvatarRepository.normalizeAvatarForCloud(avatarUrl, photoUrl, avatarBase64)

    val effectiveIsVip: Boolean
        get() = resolveVipFromFields(
            isVipFlag = isVip,
            vipStatus = vipStatus,
            membership = membership,
            vipPlan = vipPlan,
            vipProductId = vipProductId
        )

    val effectiveVipProductId: String
        get() = resolveVipProductId(
            isVip = effectiveIsVip,
            vipPlan = vipPlan,
            vipProductId = vipProductId,
            membership = membership
        )

    fun toFirestoreMap(includeInactiveVip: Boolean = false): Map<String, Any> = buildMap {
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
        if (effectiveIsVip) {
            put("isVip", true)
            if (effectiveVipProductId.isNotBlank()) {
                put("vipProductId", effectiveVipProductId)
            }
        } else if (includeInactiveVip) {
            put("isVip", false)
            put("vipProductId", "")
        }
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
