package com.example.core.chess.engine

import androidx.compose.runtime.Immutable
import com.example.core.chess.model.BoardState
import com.example.core.chess.model.ChessPiece
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.Square

fun PieceColor.opposite(): PieceColor =
    if (this == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE

@Immutable
data class CastlingRights(
    val whiteKingSide: Boolean = true,
    val whiteQueenSide: Boolean = true,
    val blackKingSide: Boolean = true,
    val blackQueenSide: Boolean = true
) {
    companion object {
        val NONE = CastlingRights(
            whiteKingSide = false,
            whiteQueenSide = false,
            blackKingSide = false,
            blackQueenSide = false
        )
    }
}

@Immutable
data class ChessMove(
    val from: Square,
    val to: Square,
    val piece: ChessPiece,
    val capturedPiece: ChessPiece? = null,
    val promotion: PieceType? = null,
    val isEnPassant: Boolean = false,
    val isCastlingKingSide: Boolean = false,
    val isCastlingQueenSide: Boolean = false,
    val san: String = ""
)

enum class GameStatus {
    IN_PROGRESS,
    CHECK,
    CHECKMATE_WHITE_WINS,
    CHECKMATE_BLACK_WINS,
    STALEMATE,
    DRAW_INSUFFICIENT_MATERIAL,
    DRAW_FIFTY_MOVE_RULE,
    DRAW_THREEFOLD_REPETITION,
    RESIGNED_WHITE,
    RESIGNED_BLACK,
    TIMEOUT_WHITE_WINS,
    TIMEOUT_BLACK_WINS;

    val isGameOver: Boolean
        get() = this != IN_PROGRESS && this != CHECK

    val isDraw: Boolean
        get() = this == STALEMATE ||
            this == DRAW_INSUFFICIENT_MATERIAL ||
            this == DRAW_FIFTY_MOVE_RULE ||
            this == DRAW_THREEFOLD_REPETITION

    val winner: PieceColor?
        get() = when (this) {
            CHECKMATE_WHITE_WINS, RESIGNED_BLACK, TIMEOUT_WHITE_WINS -> PieceColor.WHITE
            CHECKMATE_BLACK_WINS, RESIGNED_WHITE, TIMEOUT_BLACK_WINS -> PieceColor.BLACK
            else -> null
        }

    fun displaySummary(): String = when (this) {
        IN_PROGRESS -> "In Progress"
        CHECK -> "Check!"
        CHECKMATE_WHITE_WINS -> "Checkmate — White Wins"
        CHECKMATE_BLACK_WINS -> "Checkmate — Black Wins"
        STALEMATE -> "Draw by Stalemate"
        DRAW_INSUFFICIENT_MATERIAL -> "Draw — Insufficient Material"
        DRAW_FIFTY_MOVE_RULE -> "Draw — 50-Move Rule"
        DRAW_THREEFOLD_REPETITION -> "Draw — Threefold Repetition"
        RESIGNED_WHITE -> "White Resigned — Black Wins"
        RESIGNED_BLACK -> "Black Resigned — White Wins"
        TIMEOUT_WHITE_WINS -> "Time Out — White Wins"
        TIMEOUT_BLACK_WINS -> "Time Out — Black Wins"
    }
}

enum class AiDifficulty(
    val id: String,
    val label: String,
    val subtitle: String,
    val searchDepth: Int,
    val estimatedElo: Int
) {
    EASY("easy", "Easy", "Casual & forgiving", 1, 900),
    MEDIUM("medium", "Medium", "Balanced tactics", 2, 1350),
    HARD("hard", "Hard", "Sharp calculation", 3, 1750);

    companion object {
        fun fromId(id: String?): AiDifficulty = entries.find { it.id == id } ?: MEDIUM
    }
}

@Immutable
data class ChessGameState(
    val board: BoardState,
    val activeColor: PieceColor = PieceColor.WHITE,
    val castlingRights: CastlingRights = CastlingRights(),
    val enPassantTarget: Square? = null,
    val halfMoveClock: Int = 0,
    val fullMoveNumber: Int = 1,
    val moveHistory: List<ChessMove> = emptyList(),
    val capturedByWhite: List<ChessPiece> = emptyList(),
    val capturedByBlack: List<ChessPiece> = emptyList(),
    val status: GameStatus = GameStatus.IN_PROGRESS,
    val inCheckSquare: Square? = null,
    val positionCounts: Map<String, Int> = emptyMap(),
    val lastMove: ChessMove? = null
) {
    val materialAdvantageWhite: Int
        get() {
            var score = 0
            for (piece in board.pieces.values) {
                val v = pieceMaterialValue(piece.type)
                score += if (piece.color == PieceColor.WHITE) v else -v
            }
            return score
        }

    companion object {
        fun pieceMaterialValue(type: PieceType): Int = when (type) {
            PieceType.PAWN -> 1
            PieceType.KNIGHT -> 3
            PieceType.BISHOP -> 3
            PieceType.ROOK -> 5
            PieceType.QUEEN -> 9
            PieceType.KING -> 0
        }
    }
}
