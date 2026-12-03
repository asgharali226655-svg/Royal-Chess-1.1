package com.example.core.chess.puzzles

import androidx.compose.runtime.Immutable
import com.example.core.chess.engine.CastlingRights
import com.example.core.chess.engine.ChessGameState
import com.example.core.chess.engine.ChessRulesEngine
import com.example.core.chess.model.BoardState
import com.example.core.chess.model.ChessPiece
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.Square

@Immutable
data class ChessPuzzle(
    val id: String,
    val title: String,
    val theme: String,
    val difficultyLabel: String,
    val prompt: String,
    val hintText: String,
    val solutionFrom: Square,
    val solutionTo: Square,
    val promotion: PieceType? = null,
    val initialState: ChessGameState
)

/**
 * Curated playable tactical puzzles powered directly by ChessRulesEngine.
 */
object PuzzleCatalog {

    val puzzles: List<ChessPuzzle> = listOf(
        // 1. Classic Back-Rank Mate in 1: Rd8#
        ChessPuzzle(
            id = "puzzle_back_rank",
            title = "Royal Back-Rank Strike",
            theme = "Back-Rank Mate",
            difficultyLabel = "Easy • 1050",
            prompt = "White to move and deliver checkmate in 1.",
            hintText = "Look along the open d-file with your Rook on d1.",
            solutionFrom = Square(3, 0), // d1
            solutionTo = Square(3, 7),   // d8
            initialState = ChessRulesEngine.fromPosition(
                board = BoardState.sampleBackRankPosition(),
                activeColor = PieceColor.WHITE,
                castlingRights = CastlingRights.NONE
            )
        ),
        // 2. Queen + Bishop Battery Mate: Qg7#
        ChessPuzzle(
            id = "puzzle_queen_battery",
            title = "Diagonal Royal Battery",
            theme = "Checkmate in 1",
            difficultyLabel = "Easy • 1100",
            prompt = "White to move and finish the attack with checkmate.",
            hintText = "Your Queen on f6 is supported along the diagonal by the Bishop on c3.",
            solutionFrom = Square(5, 5), // f6
            solutionTo = Square(6, 6),   // g7
            initialState = ChessRulesEngine.fromPosition(
                board = BoardState(
                    mapOf(
                        Square(6, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK),   // g8
                        Square(5, 7) to ChessPiece(PieceType.ROOK, PieceColor.BLACK),   // f8
                        Square(5, 6) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),   // f7
                        Square(7, 6) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),   // h7
                        Square(5, 5) to ChessPiece(PieceType.QUEEN, PieceColor.WHITE),  // f6
                        Square(2, 2) to ChessPiece(PieceType.BISHOP, PieceColor.WHITE), // c3
                        Square(6, 0) to ChessPiece(PieceType.KING, PieceColor.WHITE),   // g1
                        Square(6, 1) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),   // g2
                        Square(7, 1) to ChessPiece(PieceType.PAWN, PieceColor.WHITE)    // h2
                    )
                ),
                activeColor = PieceColor.WHITE
            )
        ),
        // 3. Royal Knight Fork: Nc7+ winning the Queen/Rook
        ChessPuzzle(
            id = "puzzle_knight_fork",
            title = "The Crowned Knight's Fork",
            theme = "Royal Fork",
            difficultyLabel = "Medium • 1250",
            prompt = "White to move: find the Knight leap that forks King and Queen.",
            hintText = "Check where the Knight on d5 can attack both e8 and a8/d6 — try c7!",
            solutionFrom = Square(3, 4), // d5
            solutionTo = Square(2, 6),   // c7
            initialState = ChessRulesEngine.fromPosition(
                board = BoardState(
                    mapOf(
                        Square(4, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK),   // e8
                        Square(0, 7) to ChessPiece(PieceType.ROOK, PieceColor.BLACK),   // a8
                        Square(3, 5) to ChessPiece(PieceType.QUEEN, PieceColor.BLACK),  // d6
                        Square(5, 6) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),   // f7
                        Square(6, 6) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),   // g7
                        Square(3, 4) to ChessPiece(PieceType.KNIGHT, PieceColor.WHITE), // d5
                        Square(4, 0) to ChessPiece(PieceType.KING, PieceColor.WHITE),   // e1
                        Square(4, 1) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),   // e2
                        Square(5, 1) to ChessPiece(PieceType.PAWN, PieceColor.WHITE)    // f2
                    )
                ),
                activeColor = PieceColor.WHITE
            )
        ),
        // 4. Smothered Knight Mate in 1: Nf7#
        ChessPuzzle(
            id = "puzzle_smothered_mate",
            title = "Smothered Throne",
            theme = "Smothered Mate",
            difficultyLabel = "Medium • 1350",
            prompt = "White to move and deliver a classic smothered checkmate.",
            hintText = "The Black King on h8 is trapped by its own pieces. Leap with the Knight on g5.",
            solutionFrom = Square(6, 4), // g5
            solutionTo = Square(5, 6),   // f7
            initialState = ChessRulesEngine.fromPosition(
                board = BoardState(
                    mapOf(
                        Square(7, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK),   // h8
                        Square(6, 7) to ChessPiece(PieceType.ROOK, PieceColor.BLACK),   // g8
                        Square(6, 6) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),   // g7
                        Square(7, 6) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),   // h7
                        Square(6, 4) to ChessPiece(PieceType.KNIGHT, PieceColor.WHITE), // g5
                        Square(6, 0) to ChessPiece(PieceType.KING, PieceColor.WHITE),   // g1
                        Square(5, 1) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),   // f2
                        Square(6, 1) to ChessPiece(PieceType.PAWN, PieceColor.WHITE)    // g2
                    )
                ),
                activeColor = PieceColor.WHITE
            )
        ),
        // 5. Pawn Promotion Checkmate: e8=Q#
        ChessPuzzle(
            id = "puzzle_promotion_mate",
            title = "Coronation Checkmate",
            theme = "Promotion Mate",
            difficultyLabel = "Medium • 1400",
            prompt = "Advance and crown the passed pawn to deliver checkmate.",
            hintText = "Push your pawn from e7 to e8 and promote to a Queen.",
            solutionFrom = Square(4, 6), // e7
            solutionTo = Square(4, 7),   // e8
            promotion = PieceType.QUEEN,
            initialState = ChessRulesEngine.fromPosition(
                board = BoardState(
                    mapOf(
                        Square(7, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK),  // h8
                        Square(6, 6) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),  // g7
                        Square(7, 6) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),  // h7
                        Square(4, 6) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),  // e7
                        Square(5, 4) to ChessPiece(PieceType.KING, PieceColor.WHITE),  // f5
                        Square(3, 0) to ChessPiece(PieceType.ROOK, PieceColor.WHITE)   // d1
                    )
                ),
                activeColor = PieceColor.WHITE
            )
        ),
        // 6. Arabian Mate in 1: Rh7#
        ChessPuzzle(
            id = "puzzle_arabian_mate",
            title = "Arabian Knight & Rook",
            theme = "Checkmate Pattern",
            difficultyLabel = "Hard • 1550",
            prompt = "Combine Rook and Knight for the classic corner checkmate.",
            hintText = "Your Knight on f6 guards both h7 and g8. Slide the Rook from b7 to h7.",
            solutionFrom = Square(1, 6), // b7
            solutionTo = Square(7, 6),   // h7
            initialState = ChessRulesEngine.fromPosition(
                board = BoardState(
                    mapOf(
                        Square(7, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK),   // h8
                        Square(0, 6) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),   // a7
                        Square(5, 5) to ChessPiece(PieceType.KNIGHT, PieceColor.WHITE), // f6
                        Square(1, 6) to ChessPiece(PieceType.ROOK, PieceColor.WHITE),   // b7
                        Square(4, 0) to ChessPiece(PieceType.KING, PieceColor.WHITE)    // e1
                    )
                ),
                activeColor = PieceColor.WHITE
            )
        )
    )
}
