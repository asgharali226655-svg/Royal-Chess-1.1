package com.example

import com.example.core.chess.engine.ChessRulesEngine
import com.example.core.chess.engine.GameStatus
import com.example.core.chess.engine.UciMoveCodec
import com.example.core.chess.model.BoardTheme
import com.example.core.chess.model.PieceStyle
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.Square
import com.example.core.chess.model.ThemeTier
import com.example.data.firebase.OnlineMatchRepository
import org.junit.Assert.assertEquals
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
        assertEquals(5, BoardTheme.entries.size)
        assertEquals(5, PieceStyle.entries.size)
        assertEquals(BoardTheme.TOURNAMENT_GREEN, BoardTheme.fromId(null))
        assertEquals(BoardTheme.TOURNAMENT_GREEN, BoardTheme.fromId("unknown_id"))
        assertEquals(BoardTheme.ROYAL_BLUE, BoardTheme.fromId("royal_classic"))
        assertEquals(BoardTheme.IMPERIAL_GOLD_MARBLE, BoardTheme.fromId("marble_gold"))
        assertEquals(PieceStyle.CLASSIC_STAUNTON, PieceStyle.fromId(null))
        assertEquals(PieceStyle.ROYAL_CROWN_GOLD, PieceStyle.fromId("royal_gold_obsidian"))

        assertEquals(ThemeTier.FREE, BoardTheme.TOURNAMENT_GREEN.tier)
        assertEquals(100, BoardTheme.ROYAL_BLUE.coinPrice)
        assertEquals(150, BoardTheme.CLASSIC_WALNUT.coinPrice)
        assertEquals(ThemeTier.VIP_EXCLUSIVE, BoardTheme.IMPERIAL_GOLD_MARBLE.tier)
        assertEquals(ThemeTier.VIP_EXCLUSIVE, BoardTheme.EMERALD_DIAMOND_PALACE.tier)

        assertEquals(ThemeTier.FREE, PieceStyle.CLASSIC_STAUNTON.tier)
        assertEquals(120, PieceStyle.CARVED_WOOD.coinPrice)
        assertEquals(180, PieceStyle.MODERN_NEO.coinPrice)
        assertEquals(ThemeTier.VIP_EXCLUSIVE, PieceStyle.ROYAL_CROWN_GOLD.tier)
        assertEquals(ThemeTier.VIP_EXCLUSIVE, PieceStyle.CRYSTAL_SAPPHIRE.tier)
    }

    @Test
    fun realisticGlobalFallbackOpponentStaysCalibratedNearPlayerElo() {
        val playerElo = 1350
        repeat(20) {
            val opponent = OnlineMatchRepository.generateRealisticOpponent(playerElo)
            assertTrue("Opponent name must not be blank", opponent.displayName.isNotBlank())
            assertTrue(
                "Opponent ELO ${opponent.elo} should be within +/-45 of $playerElo",
                opponent.elo in (playerElo - 45)..(playerElo + 45)
            )
            assertEquals("", opponent.avatarUrl)
        }
    }
}
