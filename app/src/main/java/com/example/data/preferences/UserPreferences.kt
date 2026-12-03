package com.example.data.preferences

import androidx.compose.runtime.Immutable
import com.example.core.chess.engine.AiDifficulty
import com.example.core.chess.model.BoardTheme
import com.example.core.chess.model.OfflineOpponentMode
import com.example.core.chess.model.PieceStyle
import com.example.core.chess.model.PreferredSide
import com.example.core.chess.model.ThemeTier
import com.example.core.chess.model.TimeControl

@Immutable
data class UserPreferences(
    // Account & Session State
    val hasCompletedAuthGate: Boolean = false,
    val isLoggedIn: Boolean = false,
    val isGuest: Boolean = false,
    val authEmail: String = "",
    val registeredEmail: String = "",
    val displayName: String = "Royal Player",
    val regionCode: String = "INTL",
    val avatarUrl: String = "",

    // Board & Gameplay Settings
    val boardTheme: BoardTheme = BoardTheme.TOURNAMENT_GREEN,
    val pieceStyle: PieceStyle = PieceStyle.CLASSIC_STAUNTON,
    val showCoordinates: Boolean = true,
    val highlightLegalMoves: Boolean = true,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val defaultTimeControl: TimeControl = TimeControl.RAPID_10_0,
    val offlineMode: OfflineOpponentMode = OfflineOpponentMode.ENGINE,
    val preferredSide: PreferredSide = PreferredSide.WHITE,
    val aiDifficulty: AiDifficulty = AiDifficulty.MEDIUM,

    // Royal Coins Economy & VIP Entitlements
    val royalCoins: Int = DEFAULT_WELCOME_COINS,
    val unlockedBoardThemeIds: Set<String> = setOf(BoardTheme.TOURNAMENT_GREEN.id),
    val unlockedPieceStyleIds: Set<String> = setOf(PieceStyle.CLASSIC_STAUNTON.id),
    val rewardedLessonIds: Set<String> = emptySet(),
    val isVipActive: Boolean = false,
    val vipProductId: String = "",

    // Local Match, Puzzle & Learning Stats
    val gamesPlayed: Int = 0,
    val gamesWon: Int = 0,
    val gamesDrawn: Int = 0,
    val gamesLost: Int = 0,
    val localElo: Int = 1200,
    val puzzlesSolvedCount: Int = 0,
    val puzzleStreak: Int = 0,
    val solvedPuzzleIds: Set<String> = emptySet(),
    val completedLessonIds: Set<String> = emptySet(),
    val blockedUserIds: Set<String> = emptySet()
) {
    companion object {
        const val DEFAULT_WELCOME_COINS = 50
        const val DAILY_PUZZLE_COINS = 25
        const val DAILY_PUZZLE_ELO_BONUS = 5
        const val LESSON_COMPLETE_COINS = 50
    }

    val winRatePercent: Int
        get() = if (gamesPlayed == 0) 0 else ((gamesWon * 100f) / gamesPlayed).toInt()

    val rankTitle: String
        get() = when {
            gamesPlayed == 0 -> "Unranked"
            localElo >= 1800 -> "Royal Grandmaster"
            localElo >= 1550 -> "Royal Master"
            localElo >= 1350 -> "Candidate Master"
            localElo >= 1150 -> "Club Contender"
            else -> "Rising Knight"
        }

    fun isBoardThemeUnlocked(theme: BoardTheme): Boolean = when (theme.tier) {
        ThemeTier.FREE -> true
        ThemeTier.ROYAL_COINS -> theme.id in unlockedBoardThemeIds
        ThemeTier.VIP_EXCLUSIVE -> isVipActive
    }

    fun isPieceStyleUnlocked(style: PieceStyle): Boolean = when (style.tier) {
        ThemeTier.FREE -> true
        ThemeTier.ROYAL_COINS -> style.id in unlockedPieceStyleIds
        ThemeTier.VIP_EXCLUSIVE -> isVipActive
    }
}
