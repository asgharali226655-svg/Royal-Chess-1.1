package com.example.core.chess.lessons

import androidx.compose.runtime.Immutable
import com.example.core.chess.model.BoardState
import com.example.core.chess.model.ChessPiece
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.Square

@Immutable
data class ChessLesson(
    val id: String,
    val title: String,
    val category: String,
    val durationLabel: String,
    val summary: String,
    val keyTakeaways: List<String>,
    val boardState: BoardState,
    val focusSquare: Square,
    val highlightedSquares: Set<Square>
)

object LessonCatalog {

    val lessons: List<ChessLesson> = listOf(
        ChessLesson(
            id = "lesson_center_control",
            title = "Controlling the Center",
            category = "Opening Principles",
            durationLabel = "2 min",
            summary = "Pieces placed near the central four squares (d4, e4, d5, e5) control more of the board and transition rapidly to either flank.",
            keyTakeaways = listOf(
                "Claim the center early with e4 or d4 pawns.",
                "Develop Knights and Bishops toward the center before moving the same piece twice.",
                "Connect your Rooks by castling early."
            ),
            boardState = BoardState(
                mapOf(
                    Square(4, 3) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),
                    Square(3, 3) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),
                    Square(5, 2) to ChessPiece(PieceType.KNIGHT, PieceColor.WHITE),
                    Square(2, 2) to ChessPiece(PieceType.KNIGHT, PieceColor.WHITE),
                    Square(4, 0) to ChessPiece(PieceType.KING, PieceColor.WHITE),
                    Square(4, 4) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),
                    Square(2, 5) to ChessPiece(PieceType.KNIGHT, PieceColor.BLACK),
                    Square(4, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK)
                )
            ),
            focusSquare = Square(4, 3),
            highlightedSquares = setOf(Square(3, 3), Square(3, 4), Square(4, 4))
        ),
        ChessLesson(
            id = "lesson_castling",
            title = "Castling & King Safety",
            category = "Special Moves",
            durationLabel = "3 min",
            summary = "Castling moves the King two squares toward a Rook while the Rook leaps over to guard the center, uniting safety and Rook activation.",
            keyTakeaways = listOf(
                "Neither the King nor the castling Rook may have moved previously.",
                "All squares between them must be unoccupied.",
                "The King cannot castle out of, through, or into check."
            ),
            boardState = BoardState(
                mapOf(
                    Square(6, 0) to ChessPiece(PieceType.KING, PieceColor.WHITE),
                    Square(5, 0) to ChessPiece(PieceType.ROOK, PieceColor.WHITE),
                    Square(5, 1) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),
                    Square(6, 1) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),
                    Square(7, 1) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),
                    Square(4, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK)
                )
            ),
            focusSquare = Square(6, 0),
            highlightedSquares = setOf(Square(4, 0), Square(5, 0), Square(7, 0))
        ),
        ChessLesson(
            id = "lesson_en_passant",
            title = "En Passant Mastery",
            category = "Special Moves",
            durationLabel = "2 min",
            summary = "When an opponent's pawn advances two squares from its start rank and lands directly beside your pawn on the 5th rank, you may capture it in passing on the very next turn.",
            keyTakeaways = listOf(
                "Must be played immediately on the reply turn — the right expires if delayed.",
                "Your pawn moves diagonally to the skipped square behind the enemy pawn.",
                "The captured enemy pawn is removed from the adjacent file."
            ),
            boardState = BoardState(
                mapOf(
                    Square(4, 4) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),
                    Square(3, 4) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),
                    Square(4, 0) to ChessPiece(PieceType.KING, PieceColor.WHITE),
                    Square(4, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK)
                )
            ),
            focusSquare = Square(4, 4),
            highlightedSquares = setOf(Square(3, 5))
        ),
        ChessLesson(
            id = "lesson_forks_pins",
            title = "Tactical Forks & Pins",
            category = "Tactics",
            durationLabel = "3 min",
            summary = "A fork attacks two or more valuable targets simultaneously; Knights excel at forks because no other piece moves in an L-shape.",
            keyTakeaways = listOf(
                "Always scan for undefended pieces or Kings aligned on the same square color.",
                "A pin immobilizes an enemy piece shielding a more valuable piece behind it.",
                "Combine checks with forks to force material gains."
            ),
            boardState = BoardState(
                mapOf(
                    Square(2, 6) to ChessPiece(PieceType.KNIGHT, PieceColor.WHITE),
                    Square(4, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK),
                    Square(0, 7) to ChessPiece(PieceType.ROOK, PieceColor.BLACK),
                    Square(3, 4) to ChessPiece(PieceType.QUEEN, PieceColor.BLACK),
                    Square(4, 0) to ChessPiece(PieceType.KING, PieceColor.WHITE)
                )
            ),
            focusSquare = Square(2, 6),
            highlightedSquares = setOf(Square(4, 7), Square(0, 7), Square(3, 4))
        ),
        ChessLesson(
            id = "lesson_endgame_promotion",
            title = "Passed Pawns & Promotion",
            category = "Endgame",
            durationLabel = "3 min",
            summary = "In the endgame, a passed pawn with no opposing pawns blocking its path becomes a decisive weapon that can promote to a Queen on the 8th rank.",
            keyTakeaways = listOf(
                "Use your King actively in the endgame to escort passed pawns forward.",
                "Pushing a passed pawn ties down the opponent's defenders.",
                "Usually promote to a Queen, or choose a Knight if an immediate fork/mate exists."
            ),
            boardState = BoardState(
                mapOf(
                    Square(4, 6) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),
                    Square(3, 5) to ChessPiece(PieceType.KING, PieceColor.WHITE),
                    Square(7, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK)
                )
            ),
            focusSquare = Square(4, 6),
            highlightedSquares = setOf(Square(4, 7))
        )
    )
}
