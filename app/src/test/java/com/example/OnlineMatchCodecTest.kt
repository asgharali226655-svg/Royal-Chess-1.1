package com.example

import com.example.core.ads.UnityAdsManager
import com.example.core.billing.BillingUiState
import com.example.core.billing.RoyalVipPaymentConfig
import com.example.core.chess.engine.ChessRulesEngine
import com.example.core.chess.engine.GameStatus
import com.example.core.chess.engine.UciMoveCodec
import com.example.core.chess.model.BoardTheme
import com.example.core.chess.model.OfflineOpponentMode
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceStyle
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.Square
import com.example.core.chess.model.ThemeTier
import com.example.core.voice.VoiceChatManager
import com.example.core.voice.VoiceIceConfig
import com.example.data.firebase.CloudUserProfile
import com.example.data.firebase.OnlineMatchRepository
import com.example.data.firebase.ProfileAvatarRepository
import com.example.ui.GlobalMatchmakingUiState
import com.example.ui.components.resolveOfflineMatchEndInfo
import com.example.ui.components.resolveOnlineMatchEndInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineMatchCodecTest {

    @Test
    fun uciReplayReachesCheckmateDeterministically() {
        // Scholar's Mate: 1. e4 e5 2. Qh5 Nc6 3. Bc4 Nf6 4. Qxf7#
        val moves = listOf("e2e4", "e7e5", "d1h5", "b8c6", "f1c4", "g8f6", "h5f7")
        val state = UciMoveCodec.replay(moves)

        assertEquals(moves.size, state.moveHistory.size)
        assertEquals(GameStatus.CHECKMATE_WHITE_WINS, state.status)
    }

    @Test
    fun uciEncodeAndReplaySupportsCastling() {
        // 1. e4 e5 2. Nf3 Nc6 3. Bc4 Bc5 4. O-O
        val opening = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5")
        val beforeCastle = UciMoveCodec.replay(opening)
        val castleMove = UciMoveCodec.findMatchingLegalMove(beforeCastle, "e1g1")
        assertNotNull("Kingside castling should be legal", castleMove)
        assertEquals("e1g1", UciMoveCodec.encode(castleMove!!))

        val afterCastle = ChessRulesEngine.applyMove(beforeCastle, castleMove)
        assertEquals(PieceType.KING, afterCastle.board.pieceAt(Square(6, 0))?.type) // g1
        assertEquals(PieceType.ROOK, afterCastle.board.pieceAt(Square(5, 0))?.type) // f1
    }

    @Test
    fun roomCodeGeneratorProducesSixUnambiguousAlphanumericChars() {
        val allowed = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toSet()
        val generated = (1..20).map { OnlineMatchRepository.generateRoomCode() }
        generated.forEach { code ->
            assertEquals(6, code.length)
            assertTrue("Code $code contains disallowed characters", code.all { it in allowed })
        }
        assertTrue("Expected distinct codes across samples", generated.toSet().size > 15)
    }

    @Test
    fun boardThemesAndPieceStylesResolveAndMigrateLegacyIds() {
        assertEquals(11, BoardTheme.entries.size)
        assertEquals(5, PieceStyle.entries.size)
        assertEquals(BoardTheme.TOURNAMENT_GREEN, BoardTheme.fromId(null))
        assertEquals(BoardTheme.TOURNAMENT_GREEN, BoardTheme.fromId("unknown_id"))
        assertEquals(BoardTheme.ROYAL_BLUE, BoardTheme.fromId("royal_classic"))
        assertEquals(BoardTheme.IMPERIAL_GOLD_MARBLE, BoardTheme.fromId("marble_gold"))
        assertEquals(PieceStyle.CLASSIC_STAUNTON, PieceStyle.fromId(null))
        assertEquals(PieceStyle.ROYAL_CROWN_GOLD, PieceStyle.fromId("royal_gold_obsidian"))

        BoardTheme.entries.forEach { theme ->
            assertEquals("Round-trip resolution failed for ${theme.id}", theme, BoardTheme.fromId(theme.id))
        }

        assertEquals(ThemeTier.FREE, BoardTheme.TOURNAMENT_GREEN.tier)
        assertEquals(ThemeTier.FREE, BoardTheme.CLASSIC_WOOD.tier)
        assertEquals(ThemeTier.FREE, BoardTheme.MIDNIGHT_DARK.tier)
        assertEquals(75, BoardTheme.ARCTIC_SLATE.coinPrice)
        assertEquals(100, BoardTheme.ROYAL_BLUE.coinPrice)
        assertEquals(100, BoardTheme.SUNSET_AMBER.coinPrice)
        assertEquals(125, BoardTheme.ROYAL_BLUE_GOLD.coinPrice)
        assertEquals(150, BoardTheme.CLASSIC_WALNUT.coinPrice)
        assertEquals(150, BoardTheme.EMERALD_MARBLE.coinPrice)
        assertEquals(ThemeTier.VIP_EXCLUSIVE, BoardTheme.IMPERIAL_GOLD_MARBLE.tier)
        assertEquals(ThemeTier.VIP_EXCLUSIVE, BoardTheme.EMERALD_DIAMOND_PALACE.tier)

        assertEquals(ThemeTier.FREE, PieceStyle.CLASSIC_STAUNTON.tier)
        assertEquals(120, PieceStyle.CARVED_WOOD.coinPrice)
        assertEquals(180, PieceStyle.MODERN_NEO.coinPrice)
        assertEquals(ThemeTier.VIP_EXCLUSIVE, PieceStyle.ROYAL_CROWN_GOLD.tier)
        assertEquals(ThemeTier.VIP_EXCLUSIVE, PieceStyle.CRYSTAL_SAPPHIRE.tier)
    }

    @Test
    fun matchEndOutcomeInfoClearlyIdentifiesWinnerLoserAndDraws() {
        val onlineWin = resolveOnlineMatchEndInfo(
            status = GameStatus.CHECKMATE_WHITE_WINS,
            endReason = "CHECKMATE",
            winnerColorName = PieceColor.WHITE.name,
            myColor = PieceColor.WHITE,
            whiteName = "AsgharALi",
            blackName = "GrandMaster99"
        )
        assertEquals("Victory!", onlineWin.headline)
        assertEquals("Checkmate", onlineWin.reason)
        assertEquals("AsgharALi", onlineWin.winnerName)
        assertEquals("White", onlineWin.winnerColorLabel)
        assertEquals("GrandMaster99", onlineWin.loserName)
        assertEquals("Black", onlineWin.loserColorLabel)
        assertFalse(onlineWin.isDraw)

        val offlineLoss = resolveOfflineMatchEndInfo(
            status = GameStatus.RESIGNED_WHITE,
            mode = OfflineOpponentMode.ENGINE,
            humanSide = PieceColor.WHITE,
            humanName = "AsgharALi",
            aiDifficultyLabel = "Medium"
        )
        assertEquals("Defeat", offlineLoss.headline)
        assertEquals("Resignation", offlineLoss.reason)
        assertEquals("Royal AI (Medium)", offlineLoss.winnerName)
        assertEquals("AsgharALi", offlineLoss.loserName)

        val stalemateDraw = resolveOnlineMatchEndInfo(
            status = GameStatus.STALEMATE,
            endReason = "DRAW",
            winnerColorName = null,
            myColor = PieceColor.BLACK,
            whiteName = "Alice",
            blackName = "Bob"
        )
        assertTrue(stalemateDraw.isDraw)
        assertEquals("Match Drawn", stalemateDraw.headline)
        assertEquals("Stalemate", stalemateDraw.reason)
    }

    @Test
    fun realisticGlobalFallbackOpponentStaysCalibratedInTargetRange() {
        repeat(20) {
            val opponent = OnlineMatchRepository.generateRealisticOpponent()
            assertTrue("Opponent name must not be blank", opponent.displayName.isNotBlank())
            assertEquals("Country code should be 2 chars", 2, opponent.countryCode.length)
            assertTrue(
                "Opponent ELO ${opponent.elo} should be within 1150..1300",
                opponent.elo in 1150..1300
            )
            assertEquals("", opponent.avatarUrl)
        }
    }

    @Test
    fun avatarCodecAndCloudProfileNormalizeBase64AndHttpUrls() {
        val rawB64 = "A".repeat(48)
        val expectedDataUri = "data:image/jpeg;base64,$rawB64"

        assertEquals(expectedDataUri, ProfileAvatarRepository.normalizeAvatarForCloud(rawB64))
        assertEquals(expectedDataUri, ProfileAvatarRepository.normalizeAvatarForCloud(expectedDataUri))
        assertEquals(rawB64, ProfileAvatarRepository.extractRawBase64(expectedDataUri))
        assertTrue(ProfileAvatarRepository.isValidAvatarValue(expectedDataUri))
        assertTrue(ProfileAvatarRepository.isValidAvatarValue("https://example.com/a.jpg"))
        assertFalse(ProfileAvatarRepository.isValidAvatarValue("content://media/picker/123"))

        val profileFromRawB64 = CloudUserProfile(avatarBase64 = rawB64)
        assertEquals(expectedDataUri, profileFromRawB64.resolvedPhotoUrl)
        val map = profileFromRawB64.toFirestoreMap()
        assertEquals(rawB64, map["avatarBase64"])
        assertEquals(expectedDataUri, map["avatarUrl"])
    }

    @Test
    fun unityAdsAndMatchmakingConfigurationMatchRequirements() {
        assertEquals("800484667", UnityAdsManager.UNITY_ANDROID_GAME_ID)
        assertEquals("BP_Interstitial_Android", UnityAdsManager.PLACEMENT_INTERSTITIAL)
        assertEquals("BP_Rewarded_Android", UnityAdsManager.PLACEMENT_REWARDED)
        assertEquals("BP_Banner_Android", UnityAdsManager.PLACEMENT_BANNER)
        assertEquals(25, UnityAdsManager.REWARDED_COINS_AMOUNT)
        assertEquals(15, OnlineMatchRepository.GLOBAL_MATCHMAKING_TIMEOUT_SECONDS)
    }

    @Test
    fun vipPlansUsePkrPricingAndWhatsAppProofIncludesUserDetails() {
        val plans = BillingUiState.defaultFallbackPlans()
        assertEquals(2, plans.size)
        val yearly = plans.first { it.productId == BillingUiState.PRODUCT_ROYAL_VIP_YEARLY }
        val monthly = plans.first { it.productId == BillingUiState.PRODUCT_ROYAL_VIP_MONTHLY }

        assertEquals("PKR 2,999", yearly.formattedPrice)
        assertEquals("/ year", yearly.periodLabel)
        assertEquals("BEST VALUE", yearly.badgeText)
        assertEquals("PKR 499", monthly.formattedPrice)
        assertEquals("/ month", monthly.periodLabel)

        assertEquals("Asghar Ali", RoyalVipPaymentConfig.EASYPAISA_ACCOUNT_TITLE)
        assertEquals("03430974092", RoyalVipPaymentConfig.EASYPAISA_MOBILE_NUMBER)
        assertEquals("National Bank of Pakistan (NBP)", RoyalVipPaymentConfig.BANK_NAME)
        assertEquals("Asghar Ali", RoyalVipPaymentConfig.BANK_ACCOUNT_TITLE)
        assertEquals("PK59NBPA1327004517611244", RoyalVipPaymentConfig.BANK_IBAN)
        assertEquals("03432313950", RoyalVipPaymentConfig.WHATSAPP_DISPLAY_NUMBER)
        assertEquals("923432313950", RoyalVipPaymentConfig.WHATSAPP_NUMBER_INTL)

        val message = RoyalVipPaymentConfig.buildWhatsAppProofMessage(
            displayName = "AsgharALi",
            email = "mrali66475@gmail.com",
            userUid = "uid_12345",
            selectedProductId = BillingUiState.PRODUCT_ROYAL_VIP_YEARLY
        )
        assertTrue(message.contains("AsgharALi"))
        assertTrue(message.contains("mrali66475@gmail.com"))
        assertTrue(message.contains("uid_12345"))
        assertTrue(message.contains("Royal VIP Yearly - PKR 2,999"))

        val url = RoyalVipPaymentConfig.buildWhatsAppProofUrl(
            displayName = "AsgharALi",
            email = "mrali66475@gmail.com",
            userUid = "uid_12345",
            selectedProductId = BillingUiState.PRODUCT_ROYAL_VIP_MONTHLY
        )
        assertTrue(url.startsWith("https://wa.me/923432313950?text="))
        assertTrue(url.contains("Royal%20VIP%20Monthly%20-%20PKR%20499"))
    }

    @Test
    fun cloudUserProfileResolvesVipAcrossSupportedFirestoreFields() {
        assertTrue(CloudUserProfile.resolveVipFromFields(isVipFlag = true))
        assertTrue(CloudUserProfile.resolveVipFromFields(vipFlag = true))
        assertTrue(CloudUserProfile.resolveVipFromFields(vipStatus = "active"))
        assertTrue(CloudUserProfile.resolveVipFromFields(membership = "Royal VIP Pass"))
        assertTrue(CloudUserProfile.resolveVipFromFields(vipPlan = "Royal VIP Yearly"))
        assertFalse(CloudUserProfile.resolveVipFromFields(isVipFlag = false, membership = "Standard", vipStatus = "none"))

        assertEquals(
            "royal_vip_monthly",
            CloudUserProfile.resolveVipProductId(isVip = true, vipPlan = "Royal VIP Monthly")
        )
        assertEquals(
            "royal_vip_yearly",
            CloudUserProfile.resolveVipProductId(isVip = true, vipPlan = "Royal VIP Yearly")
        )
    }

    @Test
    fun webrtcIceServersSupportStunDefaultsAndOptionalTurnConfig() {
        val defaultServers = VoiceChatManager.buildIceServers(VoiceIceConfig())
        assertEquals(VoiceChatManager.DEFAULT_STUN_URLS.size, defaultServers.size)

        val placeholderIgnored = VoiceChatManager.buildIceServers(
            VoiceIceConfig(turnUrl = VoiceChatManager.TURN_URL_PLACEHOLDER)
        )
        assertEquals(VoiceChatManager.DEFAULT_STUN_URLS.size, placeholderIgnored.size)

        val withTurn = VoiceChatManager.buildIceServers(
            VoiceIceConfig(
                turnUrl = "turn:relay.royalchess.test:3478?transport=udp, turns:relay.royalchess.test:5349?transport=tcp",
                turnUsername = "royal_user",
                turnCredential = "royal_secret"
            )
        )
        assertEquals(VoiceChatManager.DEFAULT_STUN_URLS.size + 2, withTurn.size)
        val turnServer = withTurn.last()
        assertEquals("royal_user", turnServer.username)
        assertEquals("royal_secret", turnServer.password)
    }

    @Test
    fun globalMatchmakingStateDefaultsToNotSearchingAndNoInternetDialogHidden() {
        val state = GlobalMatchmakingUiState()
        assertFalse(state.isSearching)
        assertFalse(state.showNoInternetDialog)
        assertEquals(15, state.remainingSeconds)
    }
}
