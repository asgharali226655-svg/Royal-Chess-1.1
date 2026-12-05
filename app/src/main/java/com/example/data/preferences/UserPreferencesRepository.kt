package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.chess.engine.AiDifficulty
import com.example.core.chess.model.BoardTheme
import com.example.core.chess.model.OfflineOpponentMode
import com.example.core.chess.model.PieceStyle
import com.example.core.chess.model.PreferredSide
import com.example.core.chess.model.ThemeTier
import com.example.core.chess.model.TimeControl
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import kotlin.math.pow
import kotlin.math.roundToInt

private val Context.royalChessDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "royal_chess_preferences"
)

sealed interface AuthResult {
    data object Success : AuthResult
    data class Error(val message: String) : AuthResult
}

enum class MatchOutcome {
    WIN,
    DRAW,
    LOSS
}

data class PuzzleRewardResult(
    val newlySolved: Boolean,
    val coinsEarned: Int,
    val eloDelta: Int,
    val isVipDoubled: Boolean
)

data class LessonRewardResult(
    val isNowCompleted: Boolean,
    val coinsEarned: Int
)

sealed interface ThemeUnlockResult {
    data object Unlocked : ThemeUnlockResult
    data class InsufficientCoins(val required: Int, val current: Int) : ThemeUnlockResult
    data object RequiresVip : ThemeUnlockResult
}

class UserPreferencesRepository(context: Context) {

    private val dataStore = context.applicationContext.royalChessDataStore

    private object Keys {
        val HAS_COMPLETED_AUTH_GATE = booleanPreferencesKey("has_completed_auth_gate")
        val IS_LOGGED_IN = booleanPreferencesKey("is_logged_in")
        val IS_GUEST = booleanPreferencesKey("is_guest")
        val AUTH_EMAIL = stringPreferencesKey("auth_email")
        val LAST_CLOUD_UID = stringPreferencesKey("last_cloud_uid")
        val REGISTERED_EMAIL = stringPreferencesKey("registered_email")
        val REGISTERED_NAME = stringPreferencesKey("registered_name")
        val PASSWORD_HASH = stringPreferencesKey("password_hash")
        val PASSWORD_SALT = stringPreferencesKey("password_salt")

        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val REGION_CODE = stringPreferencesKey("region_code")
        val AVATAR_URL = stringPreferencesKey("avatar_url")
        val BOARD_THEME = stringPreferencesKey("board_theme")
        val PIECE_STYLE = stringPreferencesKey("piece_style")
        val SHOW_COORDINATES = booleanPreferencesKey("show_coordinates")
        val HIGHLIGHT_LEGAL_MOVES = booleanPreferencesKey("highlight_legal_moves")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val DEFAULT_TIME_CONTROL = stringPreferencesKey("default_time_control")
        val OFFLINE_MODE = stringPreferencesKey("offline_mode")
        val PREFERRED_SIDE = stringPreferencesKey("preferred_side")
        val AI_DIFFICULTY = stringPreferencesKey("ai_difficulty")

        val GAMES_PLAYED = intPreferencesKey("games_played")
        val GAMES_WON = intPreferencesKey("games_won")
        val GAMES_DRAWN = intPreferencesKey("games_drawn")
        val GAMES_LOST = intPreferencesKey("games_lost")
        val LOCAL_ELO = intPreferencesKey("local_elo")
        val PUZZLES_SOLVED = intPreferencesKey("puzzles_solved")
        val PUZZLE_STREAK = intPreferencesKey("puzzle_streak")
        val SOLVED_PUZZLE_IDS = stringSetPreferencesKey("solved_puzzle_ids")
        val COMPLETED_LESSON_IDS = stringSetPreferencesKey("completed_lesson_ids")
        val REWARDED_LESSON_IDS = stringSetPreferencesKey("rewarded_lesson_ids")
        val BLOCKED_USER_IDS = stringSetPreferencesKey("blocked_user_ids")

        val ROYAL_COINS = intPreferencesKey("royal_coins")
        val UNLOCKED_BOARD_THEME_IDS = stringSetPreferencesKey("unlocked_board_theme_ids")
        val UNLOCKED_PIECE_STYLE_IDS = stringSetPreferencesKey("unlocked_piece_style_ids")
        val IS_VIP_ACTIVE = booleanPreferencesKey("is_vip_active")
        val VIP_PRODUCT_ID = stringPreferencesKey("vip_product_id")
    }

    val userPreferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val isVip = prefs[Keys.IS_VIP_ACTIVE] ?: false
            val unlockedBoards = (prefs[Keys.UNLOCKED_BOARD_THEME_IDS] ?: emptySet()) + BoardTheme.TOURNAMENT_GREEN.id
            val unlockedPieces = (prefs[Keys.UNLOCKED_PIECE_STYLE_IDS] ?: emptySet()) + PieceStyle.CLASSIC_STAUNTON.id

            val rawBoard = BoardTheme.fromId(prefs[Keys.BOARD_THEME])
            val resolvedBoard = when (rawBoard.tier) {
                ThemeTier.FREE -> rawBoard
                ThemeTier.ROYAL_COINS -> if (rawBoard.id in unlockedBoards) rawBoard else BoardTheme.TOURNAMENT_GREEN
                ThemeTier.VIP_EXCLUSIVE -> if (isVip) rawBoard else BoardTheme.TOURNAMENT_GREEN
            }

            val rawPiece = PieceStyle.fromId(prefs[Keys.PIECE_STYLE])
            val resolvedPiece = when (rawPiece.tier) {
                ThemeTier.FREE -> rawPiece
                ThemeTier.ROYAL_COINS -> if (rawPiece.id in unlockedPieces) rawPiece else PieceStyle.CLASSIC_STAUNTON
                ThemeTier.VIP_EXCLUSIVE -> if (isVip) rawPiece else PieceStyle.CLASSIC_STAUNTON
            }

            UserPreferences(
                hasCompletedAuthGate = prefs[Keys.HAS_COMPLETED_AUTH_GATE] ?: false,
                isLoggedIn = prefs[Keys.IS_LOGGED_IN] ?: false,
                isGuest = prefs[Keys.IS_GUEST] ?: false,
                authEmail = prefs[Keys.AUTH_EMAIL] ?: "",
                registeredEmail = prefs[Keys.REGISTERED_EMAIL] ?: "",
                displayName = prefs[Keys.DISPLAY_NAME]?.takeIf { it.isNotBlank() } ?: "Royal Player",
                regionCode = prefs[Keys.REGION_CODE]?.takeIf { it.isNotBlank() } ?: "INTL",
                avatarUrl = prefs[Keys.AVATAR_URL]?.takeIf {
                    com.example.data.firebase.ProfileAvatarRepository.isValidAvatarValue(it)
                } ?: "",
                boardTheme = resolvedBoard,
                pieceStyle = resolvedPiece,
                showCoordinates = prefs[Keys.SHOW_COORDINATES] ?: true,
                highlightLegalMoves = prefs[Keys.HIGHLIGHT_LEGAL_MOVES] ?: true,
                soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
                hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
                defaultTimeControl = TimeControl.fromId(prefs[Keys.DEFAULT_TIME_CONTROL]),
                offlineMode = OfflineOpponentMode.fromId(prefs[Keys.OFFLINE_MODE]),
                preferredSide = PreferredSide.fromId(prefs[Keys.PREFERRED_SIDE]),
                aiDifficulty = AiDifficulty.fromId(prefs[Keys.AI_DIFFICULTY]),
                royalCoins = prefs[Keys.ROYAL_COINS] ?: UserPreferences.DEFAULT_WELCOME_COINS,
                unlockedBoardThemeIds = unlockedBoards,
                unlockedPieceStyleIds = unlockedPieces,
                rewardedLessonIds = prefs[Keys.REWARDED_LESSON_IDS] ?: emptySet(),
                isVipActive = isVip,
                vipProductId = prefs[Keys.VIP_PRODUCT_ID] ?: "",
                gamesPlayed = prefs[Keys.GAMES_PLAYED] ?: 0,
                gamesWon = prefs[Keys.GAMES_WON] ?: 0,
                gamesDrawn = prefs[Keys.GAMES_DRAWN] ?: 0,
                gamesLost = prefs[Keys.GAMES_LOST] ?: 0,
                localElo = prefs[Keys.LOCAL_ELO] ?: 1200,
                puzzlesSolvedCount = prefs[Keys.PUZZLES_SOLVED] ?: 0,
                puzzleStreak = prefs[Keys.PUZZLE_STREAK] ?: 0,
                solvedPuzzleIds = prefs[Keys.SOLVED_PUZZLE_IDS] ?: emptySet(),
                completedLessonIds = prefs[Keys.COMPLETED_LESSON_IDS] ?: emptySet(),
                blockedUserIds = prefs[Keys.BLOCKED_USER_IDS] ?: emptySet()
            )
        }

    suspend fun createAccount(displayName: String, email: String, password: String): AuthResult {
        val cleanName = displayName.trim().take(24)
        val cleanEmail = email.trim().lowercase()
        if (cleanName.length < 2) {
            return AuthResult.Error("Please enter a display name (at least 2 characters).")
        }
        if (!isValidEmail(cleanEmail)) {
            return AuthResult.Error("Please enter a valid email address.")
        }
        if (password.length < 6) {
            return AuthResult.Error("Password must be at least 6 characters.")
        }

        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword(password, salt)

        dataStore.edit { prefs ->
            val previousEmail = prefs[Keys.REGISTERED_EMAIL].orEmpty()
            if (previousEmail.isNotBlank() && previousEmail != cleanEmail) {
                resetAccountScopedPrefs(prefs)
            }
            prefs[Keys.REGISTERED_EMAIL] = cleanEmail
            prefs[Keys.REGISTERED_NAME] = cleanName
            prefs[Keys.PASSWORD_SALT] = salt
            prefs[Keys.PASSWORD_HASH] = hash
            prefs[Keys.AUTH_EMAIL] = cleanEmail
            prefs[Keys.DISPLAY_NAME] = cleanName
            prefs[Keys.IS_LOGGED_IN] = true
            prefs[Keys.IS_GUEST] = false
            prefs[Keys.HAS_COMPLETED_AUTH_GATE] = true
        }
        return AuthResult.Success
    }

    suspend fun signIn(email: String, password: String): AuthResult {
        val cleanEmail = email.trim().lowercase()
        if (!isValidEmail(cleanEmail)) {
            return AuthResult.Error("Please enter a valid email address.")
        }
        if (password.length < 6) {
            return AuthResult.Error("Password must be at least 6 characters.")
        }

        val current = dataStore.data.first()
        val storedEmail = current[Keys.REGISTERED_EMAIL] ?: ""
        val storedSalt = current[Keys.PASSWORD_SALT] ?: ""
        val storedHash = current[Keys.PASSWORD_HASH] ?: ""
        val storedName = current[Keys.REGISTERED_NAME]?.takeIf { it.isNotBlank() }
            ?: cleanEmail.substringBefore("@").replaceFirstChar { it.uppercase() }

        if (storedEmail.isBlank()) {
            return AuthResult.Error("No local account found on this device. Switch to Create Account to register.")
        }
        if (storedEmail != cleanEmail || !PasswordHasher.verify(password, storedSalt, storedHash)) {
            return AuthResult.Error("Incorrect email or password.")
        }

        dataStore.edit { prefs ->
            prefs[Keys.AUTH_EMAIL] = storedEmail
            prefs[Keys.DISPLAY_NAME] = prefs[Keys.DISPLAY_NAME]?.takeIf { it.isNotBlank() && it != "Guest Player" }
                ?: storedName
            prefs[Keys.IS_LOGGED_IN] = true
            prefs[Keys.IS_GUEST] = false
            prefs[Keys.HAS_COMPLETED_AUTH_GATE] = true
        }
        return AuthResult.Success
    }

    suspend fun syncAuthenticatedCloudSession(uid: String, displayName: String, email: String) {
        val cleanUid = uid.trim()
        val cleanName = displayName.trim().take(24).ifBlank { "Royal Player" }
        val cleanEmail = email.trim().lowercase()
        dataStore.edit { prefs ->
            val previousUid = prefs[Keys.LAST_CLOUD_UID].orEmpty()
            val previousEmail = prefs[Keys.REGISTERED_EMAIL].orEmpty().trim().lowercase()
            val switchingAccount = (previousUid.isNotBlank() && cleanUid.isNotBlank() && previousUid != cleanUid) ||
                (previousUid.isBlank() && previousEmail.isNotBlank() && cleanEmail.isNotBlank() && previousEmail != cleanEmail)
            if (switchingAccount) {
                resetAccountScopedPrefs(prefs)
            }
            if (cleanUid.isNotBlank()) {
                prefs[Keys.LAST_CLOUD_UID] = cleanUid
            }
            prefs[Keys.REGISTERED_EMAIL] = cleanEmail
            prefs[Keys.REGISTERED_NAME] = cleanName
            prefs[Keys.AUTH_EMAIL] = cleanEmail
            prefs[Keys.DISPLAY_NAME] = cleanName
            prefs[Keys.IS_LOGGED_IN] = true
            prefs[Keys.IS_GUEST] = false
            prefs[Keys.HAS_COMPLETED_AUTH_GATE] = true
        }
    }

    suspend fun ensureCloudSessionBound(uid: String, displayName: String, email: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val current = dataStore.data.first()
        val storedUid = current[Keys.LAST_CLOUD_UID].orEmpty()
        val storedLoggedIn = current[Keys.IS_LOGGED_IN] ?: false
        val storedEmail = current[Keys.AUTH_EMAIL].orEmpty()
        if (!storedLoggedIn || storedUid != cleanUid || storedEmail.isBlank()) {
            val preservedName = current[Keys.DISPLAY_NAME]
                ?.takeIf { it.isNotBlank() && it != "Royal Player" && it != "Guest Player" }
                ?: displayName
            syncAuthenticatedCloudSession(
                uid = cleanUid,
                displayName = preservedName,
                email = email.ifBlank { storedEmail }
            )
        }
    }

    suspend fun hydrateFromCloudProfile(
        displayName: String,
        regionCode: String,
        avatarUrl: String,
        photoUrl: String = "",
        gamesPlayed: Int,
        gamesWon: Int,
        gamesDrawn: Int,
        gamesLost: Int,
        elo: Int,
        puzzlesSolvedCount: Int,
        puzzleStreak: Int,
        royalCoins: Int = UserPreferences.DEFAULT_WELCOME_COINS,
        isVip: Boolean = false,
        vipProductId: String = "",
        forceAccountSync: Boolean = false
    ) {
        val resolvedAvatar = com.example.data.firebase.ProfileAvatarRepository.normalizeAvatarForCloud(
            photoUrl,
            avatarUrl
        )
        dataStore.edit { prefs ->
            if (displayName.isNotBlank()) prefs[Keys.DISPLAY_NAME] = displayName.take(24)
            if (regionCode.isNotBlank()) prefs[Keys.REGION_CODE] = regionCode.uppercase().take(4)
            if (resolvedAvatar.isNotBlank()) {
                prefs[Keys.AVATAR_URL] = resolvedAvatar
            } else if (forceAccountSync) {
                prefs.remove(Keys.AVATAR_URL)
            }
            val localPlayed = prefs[Keys.GAMES_PLAYED] ?: 0
            if (forceAccountSync || gamesPlayed >= localPlayed) {
                prefs[Keys.GAMES_PLAYED] = gamesPlayed
                prefs[Keys.GAMES_WON] = gamesWon
                prefs[Keys.GAMES_DRAWN] = gamesDrawn
                prefs[Keys.GAMES_LOST] = gamesLost
                prefs[Keys.LOCAL_ELO] = elo.coerceIn(600, 2800)
            }
            val localPuzzles = prefs[Keys.PUZZLES_SOLVED] ?: 0
            if (forceAccountSync || puzzlesSolvedCount > localPuzzles) {
                prefs[Keys.PUZZLES_SOLVED] = puzzlesSolvedCount
                prefs[Keys.PUZZLE_STREAK] = puzzleStreak
            }
            val localCoins = prefs[Keys.ROYAL_COINS] ?: UserPreferences.DEFAULT_WELCOME_COINS
            if (forceAccountSync || royalCoins > localCoins) {
                prefs[Keys.ROYAL_COINS] = royalCoins
            }
            if (isVip) {
                prefs[Keys.IS_VIP_ACTIVE] = true
                if (vipProductId.isNotBlank()) {
                    prefs[Keys.VIP_PRODUCT_ID] = vipProductId
                } else if (prefs[Keys.VIP_PRODUCT_ID].isNullOrBlank()) {
                    prefs[Keys.VIP_PRODUCT_ID] = "royal_vip_yearly"
                }
            } else if (forceAccountSync) {
                prefs[Keys.IS_VIP_ACTIVE] = false
                prefs[Keys.VIP_PRODUCT_ID] = ""
            }
        }
    }

    suspend fun creditRewardedAdCoins(amount: Int = 25): Int {
        var newTotal = UserPreferences.DEFAULT_WELCOME_COINS
        dataStore.edit { prefs ->
            val current = prefs[Keys.ROYAL_COINS] ?: UserPreferences.DEFAULT_WELCOME_COINS
            newTotal = current + amount.coerceAtLeast(0)
            prefs[Keys.ROYAL_COINS] = newTotal
        }
        return newTotal
    }

    suspend fun setAvatarUrl(avatarUrl: String) {
        dataStore.edit { prefs ->
            prefs[Keys.AVATAR_URL] = avatarUrl
        }
    }

    suspend fun deleteLocalAccountAndData() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.LAST_CLOUD_UID)
            prefs.remove(Keys.REGISTERED_EMAIL)
            prefs.remove(Keys.REGISTERED_NAME)
            prefs.remove(Keys.PASSWORD_HASH)
            prefs.remove(Keys.PASSWORD_SALT)
            resetAccountScopedPrefs(prefs)
            prefs[Keys.HAS_COMPLETED_AUTH_GATE] = false
            prefs[Keys.IS_LOGGED_IN] = false
            prefs[Keys.IS_GUEST] = false
            prefs[Keys.AUTH_EMAIL] = ""
        }
    }

    suspend fun continueAsGuest() {
        dataStore.edit { prefs ->
            if (!prefs[Keys.LAST_CLOUD_UID].isNullOrBlank()) {
                prefs.remove(Keys.LAST_CLOUD_UID)
                resetAccountScopedPrefs(prefs)
            }
            prefs[Keys.IS_LOGGED_IN] = false
            prefs[Keys.IS_GUEST] = true
            prefs[Keys.HAS_COMPLETED_AUTH_GATE] = true
            prefs[Keys.AUTH_EMAIL] = ""
            if (prefs[Keys.DISPLAY_NAME].isNullOrBlank() || prefs[Keys.DISPLAY_NAME] == "Royal Player") {
                prefs[Keys.DISPLAY_NAME] = "Guest Player"
            }
        }
    }

    suspend fun signOut() {
        dataStore.edit { prefs ->
            val hadCloudSession = !prefs[Keys.LAST_CLOUD_UID].isNullOrBlank()
            prefs[Keys.IS_LOGGED_IN] = false
            prefs[Keys.IS_GUEST] = false
            prefs[Keys.HAS_COMPLETED_AUTH_GATE] = false
            prefs[Keys.AUTH_EMAIL] = ""
            prefs.remove(Keys.AVATAR_URL)
            if (hadCloudSession) {
                prefs.remove(Keys.LAST_CLOUD_UID)
                resetAccountScopedPrefs(prefs)
            }
        }
    }

    private fun resetAccountScopedPrefs(prefs: androidx.datastore.preferences.core.MutablePreferences) {
        prefs.remove(Keys.AVATAR_URL)
        prefs[Keys.DISPLAY_NAME] = "Royal Player"
        prefs[Keys.REGION_CODE] = "INTL"
        prefs[Keys.GAMES_PLAYED] = 0
        prefs[Keys.GAMES_WON] = 0
        prefs[Keys.GAMES_DRAWN] = 0
        prefs[Keys.GAMES_LOST] = 0
        prefs[Keys.LOCAL_ELO] = 1200
        prefs[Keys.PUZZLES_SOLVED] = 0
        prefs[Keys.PUZZLE_STREAK] = 0
        prefs[Keys.SOLVED_PUZZLE_IDS] = emptySet()
        prefs[Keys.COMPLETED_LESSON_IDS] = emptySet()
        prefs[Keys.REWARDED_LESSON_IDS] = emptySet()
        prefs[Keys.BLOCKED_USER_IDS] = emptySet()
        prefs[Keys.ROYAL_COINS] = UserPreferences.DEFAULT_WELCOME_COINS
        prefs[Keys.UNLOCKED_BOARD_THEME_IDS] = setOf(BoardTheme.TOURNAMENT_GREEN.id)
        prefs[Keys.UNLOCKED_PIECE_STYLE_IDS] = setOf(PieceStyle.CLASSIC_STAUNTON.id)
        prefs[Keys.BOARD_THEME] = BoardTheme.TOURNAMENT_GREEN.id
        prefs[Keys.PIECE_STYLE] = PieceStyle.CLASSIC_STAUNTON.id
        prefs[Keys.IS_VIP_ACTIVE] = false
        prefs[Keys.VIP_PRODUCT_ID] = ""
    }

    suspend fun updateProfile(displayName: String, regionCode: String) {
        val cleanName = displayName.trim().take(24).ifBlank { "Royal Player" }
        val cleanRegion = regionCode.trim().uppercase().take(4).ifBlank { "INTL" }
        dataStore.edit { prefs ->
            prefs[Keys.DISPLAY_NAME] = cleanName
            prefs[Keys.REGION_CODE] = cleanRegion
            if (prefs[Keys.IS_LOGGED_IN] == true) {
                prefs[Keys.REGISTERED_NAME] = cleanName
            }
        }
    }

    suspend fun setBoardTheme(theme: BoardTheme) {
        dataStore.edit { prefs -> prefs[Keys.BOARD_THEME] = theme.id }
    }

    suspend fun setPieceStyle(style: PieceStyle) {
        dataStore.edit { prefs -> prefs[Keys.PIECE_STYLE] = style.id }
    }

    suspend fun setShowCoordinates(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.SHOW_COORDINATES] = enabled }
    }

    suspend fun setHighlightLegalMoves(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.HIGHLIGHT_LEGAL_MOVES] = enabled }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setDefaultTimeControl(timeControl: TimeControl) {
        dataStore.edit { prefs -> prefs[Keys.DEFAULT_TIME_CONTROL] = timeControl.id }
    }

    suspend fun setOfflineMode(mode: OfflineOpponentMode) {
        dataStore.edit { prefs -> prefs[Keys.OFFLINE_MODE] = mode.id }
    }

    suspend fun setPreferredSide(side: PreferredSide) {
        dataStore.edit { prefs -> prefs[Keys.PREFERRED_SIDE] = side.id }
    }

    suspend fun setAiDifficulty(difficulty: AiDifficulty) {
        dataStore.edit { prefs -> prefs[Keys.AI_DIFFICULTY] = difficulty.id }
    }

    suspend fun recordMatchResult(outcome: MatchOutcome, opponentElo: Int): Int {
        var eloDelta = 0
        dataStore.edit { prefs ->
            val currentPlayed = prefs[Keys.GAMES_PLAYED] ?: 0
            val currentWon = prefs[Keys.GAMES_WON] ?: 0
            val currentDrawn = prefs[Keys.GAMES_DRAWN] ?: 0
            val currentLost = prefs[Keys.GAMES_LOST] ?: 0
            val currentElo = prefs[Keys.LOCAL_ELO] ?: 1200

            val expected = 1.0 / (1.0 + 10.0.pow((opponentElo - currentElo) / 400.0))
            val actual = when (outcome) {
                MatchOutcome.WIN -> 1.0
                MatchOutcome.DRAW -> 0.5
                MatchOutcome.LOSS -> 0.0
            }
            val kFactor = 24.0
            eloDelta = (kFactor * (actual - expected)).roundToInt()
            val updatedElo = (currentElo + eloDelta).coerceIn(600, 2800)

            prefs[Keys.GAMES_PLAYED] = currentPlayed + 1
            prefs[Keys.LOCAL_ELO] = updatedElo
            when (outcome) {
                MatchOutcome.WIN -> prefs[Keys.GAMES_WON] = currentWon + 1
                MatchOutcome.DRAW -> prefs[Keys.GAMES_DRAWN] = currentDrawn + 1
                MatchOutcome.LOSS -> prefs[Keys.GAMES_LOST] = currentLost + 1
            }
        }
        return eloDelta
    }

    suspend fun recordPuzzleSolved(puzzleId: String): PuzzleRewardResult {
        var result = PuzzleRewardResult(
            newlySolved = false,
            coinsEarned = 0,
            eloDelta = 0,
            isVipDoubled = false
        )
        dataStore.edit { prefs ->
            val solved = prefs[Keys.SOLVED_PUZZLE_IDS] ?: emptySet()
            if (puzzleId !in solved) {
                val isVip = prefs[Keys.IS_VIP_ACTIVE] ?: false
                val coinsAwarded = if (isVip) {
                    UserPreferences.DAILY_PUZZLE_COINS * 2
                } else {
                    UserPreferences.DAILY_PUZZLE_COINS
                }
                val eloAwarded = UserPreferences.DAILY_PUZZLE_ELO_BONUS
                val currentCoins = prefs[Keys.ROYAL_COINS] ?: UserPreferences.DEFAULT_WELCOME_COINS
                val currentElo = prefs[Keys.LOCAL_ELO] ?: 1200

                prefs[Keys.SOLVED_PUZZLE_IDS] = solved + puzzleId
                prefs[Keys.PUZZLES_SOLVED] = (prefs[Keys.PUZZLES_SOLVED] ?: 0) + 1
                prefs[Keys.PUZZLE_STREAK] = (prefs[Keys.PUZZLE_STREAK] ?: 0) + 1
                prefs[Keys.ROYAL_COINS] = currentCoins + coinsAwarded
                prefs[Keys.LOCAL_ELO] = (currentElo + eloAwarded).coerceIn(600, 2800)

                result = PuzzleRewardResult(
                    newlySolved = true,
                    coinsEarned = coinsAwarded,
                    eloDelta = eloAwarded,
                    isVipDoubled = isVip
                )
            }
        }
        return result
    }

    suspend fun toggleLessonCompleted(lessonId: String): LessonRewardResult {
        var result = LessonRewardResult(isNowCompleted = false, coinsEarned = 0)
        dataStore.edit { prefs ->
            val completed = prefs[Keys.COMPLETED_LESSON_IDS] ?: emptySet()
            val rewarded = prefs[Keys.REWARDED_LESSON_IDS] ?: emptySet()
            if (lessonId in completed) {
                prefs[Keys.COMPLETED_LESSON_IDS] = completed - lessonId
                result = LessonRewardResult(isNowCompleted = false, coinsEarned = 0)
            } else {
                prefs[Keys.COMPLETED_LESSON_IDS] = completed + lessonId
                if (lessonId !in rewarded) {
                    val currentCoins = prefs[Keys.ROYAL_COINS] ?: UserPreferences.DEFAULT_WELCOME_COINS
                    prefs[Keys.REWARDED_LESSON_IDS] = rewarded + lessonId
                    prefs[Keys.ROYAL_COINS] = currentCoins + UserPreferences.LESSON_COMPLETE_COINS
                    result = LessonRewardResult(
                        isNowCompleted = true,
                        coinsEarned = UserPreferences.LESSON_COMPLETE_COINS
                    )
                } else {
                    result = LessonRewardResult(isNowCompleted = true, coinsEarned = 0)
                }
            }
        }
        return result
    }

    suspend fun unlockAndSelectBoardTheme(theme: BoardTheme): ThemeUnlockResult {
        var outcome: ThemeUnlockResult = ThemeUnlockResult.Unlocked
        dataStore.edit { prefs ->
            val isVip = prefs[Keys.IS_VIP_ACTIVE] ?: false
            val unlocked = (prefs[Keys.UNLOCKED_BOARD_THEME_IDS] ?: emptySet()) + BoardTheme.TOURNAMENT_GREEN.id
            when (theme.tier) {
                ThemeTier.FREE -> {
                    prefs[Keys.BOARD_THEME] = theme.id
                    outcome = ThemeUnlockResult.Unlocked
                }
                ThemeTier.VIP_EXCLUSIVE -> {
                    if (isVip) {
                        prefs[Keys.BOARD_THEME] = theme.id
                        outcome = ThemeUnlockResult.Unlocked
                    } else {
                        outcome = ThemeUnlockResult.RequiresVip
                    }
                }
                ThemeTier.ROYAL_COINS -> {
                    if (theme.id in unlocked) {
                        prefs[Keys.BOARD_THEME] = theme.id
                        outcome = ThemeUnlockResult.Unlocked
                    } else {
                        val coins = prefs[Keys.ROYAL_COINS] ?: UserPreferences.DEFAULT_WELCOME_COINS
                        if (coins >= theme.coinPrice) {
                            prefs[Keys.ROYAL_COINS] = coins - theme.coinPrice
                            prefs[Keys.UNLOCKED_BOARD_THEME_IDS] = unlocked + theme.id
                            prefs[Keys.BOARD_THEME] = theme.id
                            outcome = ThemeUnlockResult.Unlocked
                        } else {
                            outcome = ThemeUnlockResult.InsufficientCoins(
                                required = theme.coinPrice,
                                current = coins
                            )
                        }
                    }
                }
            }
        }
        return outcome
    }

    suspend fun unlockAndSelectPieceStyle(style: PieceStyle): ThemeUnlockResult {
        var outcome: ThemeUnlockResult = ThemeUnlockResult.Unlocked
        dataStore.edit { prefs ->
            val isVip = prefs[Keys.IS_VIP_ACTIVE] ?: false
            val unlocked = (prefs[Keys.UNLOCKED_PIECE_STYLE_IDS] ?: emptySet()) + PieceStyle.CLASSIC_STAUNTON.id
            when (style.tier) {
                ThemeTier.FREE -> {
                    prefs[Keys.PIECE_STYLE] = style.id
                    outcome = ThemeUnlockResult.Unlocked
                }
                ThemeTier.VIP_EXCLUSIVE -> {
                    if (isVip) {
                        prefs[Keys.PIECE_STYLE] = style.id
                        outcome = ThemeUnlockResult.Unlocked
                    } else {
                        outcome = ThemeUnlockResult.RequiresVip
                    }
                }
                ThemeTier.ROYAL_COINS -> {
                    if (style.id in unlocked) {
                        prefs[Keys.PIECE_STYLE] = style.id
                        outcome = ThemeUnlockResult.Unlocked
                    } else {
                        val coins = prefs[Keys.ROYAL_COINS] ?: UserPreferences.DEFAULT_WELCOME_COINS
                        if (coins >= style.coinPrice) {
                            prefs[Keys.ROYAL_COINS] = coins - style.coinPrice
                            prefs[Keys.UNLOCKED_PIECE_STYLE_IDS] = unlocked + style.id
                            prefs[Keys.PIECE_STYLE] = style.id
                            outcome = ThemeUnlockResult.Unlocked
                        } else {
                            outcome = ThemeUnlockResult.InsufficientCoins(
                                required = style.coinPrice,
                                current = coins
                            )
                        }
                    }
                }
            }
        }
        return outcome
    }

    suspend fun setVipEntitlement(active: Boolean, productId: String = "") {
        dataStore.edit { prefs ->
            prefs[Keys.IS_VIP_ACTIVE] = active
            prefs[Keys.VIP_PRODUCT_ID] = if (active) productId else ""
        }
    }

    suspend fun blockUser(userId: String) {
        val clean = userId.trim()
        if (clean.isBlank()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.BLOCKED_USER_IDS] ?: emptySet()
            prefs[Keys.BLOCKED_USER_IDS] = current + clean
        }
    }

    suspend fun unblockUser(userId: String) {
        val clean = userId.trim()
        if (clean.isBlank()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.BLOCKED_USER_IDS] ?: emptySet()
            prefs[Keys.BLOCKED_USER_IDS] = current - clean
        }
    }

    suspend fun resetLocalStats() {
        dataStore.edit { prefs ->
            prefs[Keys.GAMES_PLAYED] = 0
            prefs[Keys.GAMES_WON] = 0
            prefs[Keys.GAMES_DRAWN] = 0
            prefs[Keys.GAMES_LOST] = 0
            prefs[Keys.LOCAL_ELO] = 1200
            prefs[Keys.PUZZLES_SOLVED] = 0
            prefs[Keys.PUZZLE_STREAK] = 0
            prefs[Keys.SOLVED_PUZZLE_IDS] = emptySet()
            prefs[Keys.COMPLETED_LESSON_IDS] = emptySet()
        }
    }

    private fun isValidEmail(email: String): Boolean {
        val parts = email.split("@")
        return parts.size == 2 && parts[0].isNotBlank() && parts[1].contains(".") && parts[1].length >= 3
    }
}
