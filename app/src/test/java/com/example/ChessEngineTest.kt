package com.example

import com.example.core.chess.engine.AiDifficulty
import com.example.core.chess.engine.CastlingRights
import com.example.core.chess.engine.ChessAiEngine
import com.example.core.chess.engine.ChessRulesEngine
import com.example.core.chess.engine.GameStatus
import com.example.core.chess.model.BoardState
import com.example.core.chess.model.ChessPiece
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.Square
import com.example.core.chess.puzzles.PuzzleCatalog
import com.example.data.preferences.PasswordHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEngineTest {

    @Test
    fun initialPositionHas20LegalMoves() {
        val state = ChessRulesEngine.newGame()
        assertEquals(20, ChessRulesEngine.allLegalMoves(state).size)
        assertEquals(GameStatus.IN_PROGRESS, state.status)
    }

    @Test
    fun foolsMateDetectsCheckmate() {
        var state = ChessRulesEngine.newGame()
        // 1. f3 e5 2. g4 Qh4#
        state = play(state, Square(5, 1), Square(5, 2)) // f2-f3
        state = play(state, Square(4, 6), Square(4, 4)) // e7-e5
        state = play(state, Square(6, 1), Square(6, 3)) // g2-g4
        state = play(state, Square(3, 7), Square(7, 3)) // Qd8-h4#

        assertEquals(GameStatus.CHECKMATE_BLACK_WINS, state.status)
        assertTrue(state.lastMove?.san?.endsWith("#") == true)
        assertEquals(Square(4, 0), state.inCheckSquare)
    }

    @Test
    fun enPassantCaptureRemovesAdjacentPawn() {
        var state = ChessRulesEngine.newGame()
        state = play(state, Square(4, 1), Square(4, 3)) // e2-e4
        state = play(state, Square(0, 6), Square(0, 5)) // a7-a6
        state = play(state, Square(4, 3), Square(4, 4)) // e4-e5
        state = play(state, Square(3, 6), Square(3, 4)) // d7-d5

        assertEquals(Square(3, 5), state.enPassantTarget)
        val epMoves = ChessRulesEngine.legalMovesForSquare(state, Square(4, 4))
            .filter { it.isEnPassant }
        assertEquals(1, epMoves.size)
        assertEquals(Square(3, 5), epMoves.first().to)

        val afterEp = ChessRulesEngine.applyMove(state, epMoves.first())
        assertNull(afterEp.board.pieceAt(Square(3, 4))) // captured d5 pawn removed
        assertEquals(PieceType.PAWN, afterEp.board.pieceAt(Square(3, 5))?.type)
        assertEquals(PieceColor.WHITE, afterEp.board.pieceAt(Square(3, 5))?.color)
    }

    @Test
    fun castlingKingSideMovesKingAndRookAndBlocksThroughCheck() {
        val clearBoard = BoardState(
            mapOf(
                Square(4, 0) to ChessPiece(PieceType.KING, PieceColor.WHITE),
                Square(7, 0) to ChessPiece(PieceType.ROOK, PieceColor.WHITE),
                Square(4, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK)
            )
        )
        val state = ChessRulesEngine.fromPosition(
            board = clearBoard,
            activeColor = PieceColor.WHITE,
            castlingRights = CastlingRights(whiteKingSide = true, whiteQueenSide = false, blackKingSide = false, blackQueenSide = false)
        )
        val castleMove = ChessRulesEngine.legalMovesForSquare(state, Square(4, 0))
            .firstOrNull { it.isCastlingKingSide }
        assertNotNull(castleMove)

        val afterCastle = ChessRulesEngine.applyMove(state, castleMove!!)
        assertEquals(PieceType.KING, afterCastle.board.pieceAt(Square(6, 0))?.type)
        assertEquals(PieceType.ROOK, afterCastle.board.pieceAt(Square(5, 0))?.type)
        assertEquals("O-O", afterCastle.lastMove?.san)

        // Now place an enemy rook attacking f1 -> castling must be forbidden
        val attackedBoard = BoardState(clearBoard.pieces + (Square(5, 7) to ChessPiece(PieceType.ROOK, PieceColor.BLACK)))
        val blockedState = ChessRulesEngine.fromPosition(
            board = attackedBoard,
            activeColor = PieceColor.WHITE,
            castlingRights = CastlingRights(whiteKingSide = true, whiteQueenSide = false, blackKingSide = false, blackQueenSide = false)
        )
        val blockedCastle = ChessRulesEngine.legalMovesForSquare(blockedState, Square(4, 0))
            .firstOrNull { it.isCastlingKingSide }
        assertNull(blockedCastle)
    }

    @Test
    fun pawnPromotionGeneratesFourOptionsAndPromotesCleanly() {
        val promoBoard = BoardState(
            mapOf(
                Square(0, 6) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),
                Square(4, 0) to ChessPiece(PieceType.KING, PieceColor.WHITE),
                Square(7, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK)
            )
        )
        val state = ChessRulesEngine.fromPosition(promoBoard, PieceColor.WHITE)
        val moves = ChessRulesEngine.legalMovesForSquare(state, Square(0, 6))
        assertEquals(4, moves.size)

        val queenPromo = moves.first { it.promotion == PieceType.QUEEN }
        val after = ChessRulesEngine.applyMove(state, queenPromo)
        assertEquals(PieceType.QUEEN, after.board.pieceAt(Square(0, 7))?.type)
        assertTrue(after.lastMove?.san?.contains("=Q") == true)
    }

    @Test
    fun stalemateAndInsufficientMaterialAreDetected() {
        val stalemateBoard = BoardState(
            mapOf(
                Square(7, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK),
                Square(5, 6) to ChessPiece(PieceType.QUEEN, PieceColor.WHITE),
                Square(6, 5) to ChessPiece(PieceType.KING, PieceColor.WHITE)
            )
        )
        val stalemateState = ChessRulesEngine.fromPosition(stalemateBoard, PieceColor.BLACK)
        assertEquals(GameStatus.STALEMATE, stalemateState.status)

        val kvKBoard = BoardState(
            mapOf(
                Square(0, 0) to ChessPiece(PieceType.KING, PieceColor.WHITE),
                Square(7, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK)
            )
        )
        val insufficientState = ChessRulesEngine.fromPosition(kvKBoard, PieceColor.WHITE)
        assertEquals(GameStatus.DRAW_INSUFFICIENT_MATERIAL, insufficientState.status)
    }

    @Test
    fun allPuzzlesHaveValidLegalSolutions() {
        val matePuzzleIds = setOf(
            "puzzle_back_rank",
            "puzzle_queen_battery",
            "puzzle_smothered_mate",
            "puzzle_promotion_mate",
            "puzzle_arabian_mate"
        )
        for (puzzle in PuzzleCatalog.puzzles) {
            assertFalse(
                "Puzzle ${puzzle.id} should not start with White king in check",
                ChessRulesEngine.isKingInCheck(puzzle.initialState.board, PieceColor.WHITE)
            )
            assertFalse(
                "Puzzle ${puzzle.id} should not start with Black king in check",
                ChessRulesEngine.isKingInCheck(puzzle.initialState.board, PieceColor.BLACK)
            )
            val legal = ChessRulesEngine.legalMovesForSquare(puzzle.initialState, puzzle.solutionFrom)
            val solutionMove = legal.firstOrNull {
                it.to == puzzle.solutionTo && (puzzle.promotion == null || it.promotion == puzzle.promotion)
            }
            assertNotNull("Puzzle ${puzzle.id} solution must be legal", solutionMove)
            val after = ChessRulesEngine.applyMove(puzzle.initialState, solutionMove!!)
            if (puzzle.id in matePuzzleIds) {
                assertEquals(
                    "Puzzle ${puzzle.id} should deliver checkmate",
                    GameStatus.CHECKMATE_WHITE_WINS,
                    after.status
                )
            } else {
                assertEquals(
                    "Puzzle ${puzzle.id} should deliver check",
                    GameStatus.CHECK,
                    after.status
                )
            }
        }
    }

    @Test
    fun aiSelectsLegalMoveForAllDifficulties() {
        val state = ChessRulesEngine.newGame()
        for (difficulty in AiDifficulty.entries) {
            val move = ChessAiEngine.chooseBestMove(state, difficulty)
            assertNotNull("AI move should not be null for $difficulty", move)
            val after = ChessRulesEngine.applyMove(state, move!!)
            assertEquals(PieceColor.BLACK, after.activeColor)
        }
    }

    @Test
    fun passwordHasherVerifiesSaltedHashes() {
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword("RoyalKnight123", salt)
        assertTrue(PasswordHasher.verify("RoyalKnight123", salt, hash))
        assertFalse(PasswordHasher.verify("WrongPassword", salt, hash))
    }

    private fun play(
        state: com.example.core.chess.engine.ChessGameState,
        from: Square,
        to: Square
    ): com.example.core.chess.engine.ChessGameState {
        val move = ChessRulesEngine.legalMovesForSquare(state, from).first { it.to == to }
        return ChessRulesEngine.applyMove(state, move)
    }
}
