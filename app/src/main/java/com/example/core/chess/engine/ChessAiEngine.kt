package com.example.core.chess.engine

import com.example.core.chess.model.BoardState
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.Square
import kotlin.random.Random

/**
 * Minimax + Alpha-Beta pruning chess AI supporting Easy, Medium, and Hard difficulty tiers.
 * Uses material values, piece-square positional tables, and MVV-LVA capture ordering.
 */
object ChessAiEngine {

    private const val INF = 1_000_000
    private const val CHECKMATE_SCORE = 100_000

    fun chooseBestMove(
        state: ChessGameState,
        difficulty: AiDifficulty,
        random: Random = Random.Default
    ): ChessMove? {
        val legalMoves = ChessRulesEngine.allLegalMoves(state)
        if (legalMoves.isEmpty()) return null
        if (legalMoves.size == 1) return legalMoves.first()

        val ordered = orderMoves(legalMoves)
        val maximizing = state.activeColor == PieceColor.WHITE
        val depth = difficulty.searchDepth

        val scoredMoves = ordered.map { move ->
            val next = ChessRulesEngine.applyMove(state, move)
            val score = alphaBeta(
                state = next,
                depth = depth - 1,
                alpha = -INF,
                beta = INF,
                maximizing = !maximizing
            )
            move to score
        }

        val sorted = if (maximizing) {
            scoredMoves.sortedByDescending { it.second }
        } else {
            scoredMoves.sortedBy { it.second }
        }

        return when (difficulty) {
            AiDifficulty.EASY -> {
                // Pick from top few moves with casual noise so beginners can enjoy winning
                val poolSize = sorted.size.coerceAtMost(4)
                val pickIndex = if (random.nextFloat() < 0.45f) 0 else random.nextInt(poolSize)
                sorted[pickIndex].first
            }
            AiDifficulty.MEDIUM -> {
                // Pick among moves very close to best for natural variety
                val bestScore = sorted.first().second
                val nearBest = sorted.filter { kotlin.math.abs(it.second - bestScore) <= 25 }
                nearBest[random.nextInt(nearBest.size)].first
            }
            AiDifficulty.HARD -> {
                val bestScore = sorted.first().second
                val tiedBest = sorted.filter { it.second == bestScore }
                tiedBest[random.nextInt(tiedBest.size)].first
            }
        }
    }

    private fun alphaBeta(
        state: ChessGameState,
        depth: Int,
        alpha: Int,
        beta: Int,
        maximizing: Boolean
    ): Int {
        if (state.status.isGameOver) {
            return when (state.status) {
                GameStatus.CHECKMATE_WHITE_WINS -> CHECKMATE_SCORE + depth
                GameStatus.CHECKMATE_BLACK_WINS -> -CHECKMATE_SCORE - depth
                else -> 0
            }
        }
        if (depth <= 0) {
            return evaluateBoard(state.board)
        }

        val moves = orderMoves(ChessRulesEngine.allLegalMoves(state))
        if (moves.isEmpty()) return 0

        var a = alpha
        var b = beta

        return if (maximizing) {
            var maxEval = -INF
            for (move in moves) {
                val child = ChessRulesEngine.applyMove(state, move)
                val eval = alphaBeta(child, depth - 1, a, b, false)
                if (eval > maxEval) maxEval = eval
                if (eval > a) a = eval
                if (b <= a) break
            }
            maxEval
        } else {
            var minEval = INF
            for (move in moves) {
                val child = ChessRulesEngine.applyMove(state, move)
                val eval = alphaBeta(child, depth - 1, a, b, true)
                if (eval < minEval) minEval = eval
                if (eval < b) b = eval
                if (b <= a) break
            }
            minEval
        }
    }

    private fun orderMoves(moves: List<ChessMove>): List<ChessMove> {
        return moves.sortedByDescending { move ->
            var score = 0
            if (move.capturedPiece != null) {
                score += 10 * pieceScore(move.capturedPiece.type) - pieceScore(move.piece.type)
            }
            if (move.promotion != null) {
                score += pieceScore(move.promotion)
            }
            if (move.isCastlingKingSide || move.isCastlingQueenSide) {
                score += 60
            }
            score
        }
    }

    internal fun evaluateBoard(board: BoardState): Int {
        var total = 0
        for ((square, piece) in board.pieces) {
            val base = pieceScore(piece.type)
            val positional = positionalBonus(piece.type, piece.color, square)
            val value = base + positional
            total += if (piece.color == PieceColor.WHITE) value else -value
        }
        return total
    }

    private fun pieceScore(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 100
        PieceType.KNIGHT -> 320
        PieceType.BISHOP -> 330
        PieceType.ROOK -> 500
        PieceType.QUEEN -> 900
        PieceType.KING -> 20_000
    }

    private fun positionalBonus(type: PieceType, color: PieceColor, square: Square): Int {
        val rankFromOwnSide = if (color == PieceColor.WHITE) square.rank else 7 - square.rank
        val file = square.file
        val index = (7 - rankFromOwnSide) * 8 + file
        return when (type) {
            PieceType.PAWN -> PAWN_TABLE[index]
            PieceType.KNIGHT -> KNIGHT_TABLE[index]
            PieceType.BISHOP -> BISHOP_TABLE[index]
            PieceType.ROOK -> ROOK_TABLE[index]
            PieceType.QUEEN -> QUEEN_TABLE[index]
            PieceType.KING -> KING_TABLE[index]
        }
    }

    // Standard simplified piece-square tables (from White's perspective, rank 8 -> rank 1)
    private val PAWN_TABLE = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        50, 50, 50, 50, 50, 50, 50, 50,
        10, 10, 20, 30, 30, 20, 10, 10,
        5, 5, 10, 25, 25, 10, 5, 5,
        0, 0, 0, 22, 22, 0, 0, 0,
        5, -5, -10, 0, 0, -10, -5, 5,
        5, 10, 10, -20, -20, 10, 10, 5,
        0, 0, 0, 0, 0, 0, 0, 0
    )

    private val KNIGHT_TABLE = intArrayOf(
        -50, -40, -30, -30, -30, -30, -40, -50,
        -40, -20, 0, 0, 0, 0, -20, -40,
        -30, 0, 10, 15, 15, 10, 0, -30,
        -30, 5, 15, 20, 20, 15, 5, -30,
        -30, 0, 15, 20, 20, 15, 0, -30,
        -30, 5, 10, 15, 15, 10, 5, -30,
        -40, -20, 0, 5, 5, 0, -20, -40,
        -50, -40, -30, -30, -30, -30, -40, -50
    )

    private val BISHOP_TABLE = intArrayOf(
        -20, -10, -10, -10, -10, -10, -10, -20,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -10, 0, 5, 10, 10, 5, 0, -10,
        -10, 5, 5, 10, 10, 5, 5, -10,
        -10, 0, 10, 10, 10, 10, 0, -10,
        -10, 10, 10, 10, 10, 10, 10, -10,
        -10, 5, 0, 0, 0, 0, 5, -10,
        -20, -10, -10, -10, -10, -10, -10, -20
    )

    private val ROOK_TABLE = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        5, 10, 10, 10, 10, 10, 10, 5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        0, 0, 0, 5, 5, 0, 0, 0
    )

    private val QUEEN_TABLE = intArrayOf(
        -20, -10, -10, -5, -5, -10, -10, -20,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -10, 0, 5, 5, 5, 5, 0, -10,
        -5, 0, 5, 5, 5, 5, 0, -5,
        0, 0, 5, 5, 5, 5, 0, -5,
        -10, 5, 5, 5, 5, 5, 0, -10,
        -10, 0, 5, 0, 0, 0, 0, -10,
        -20, -10, -10, -5, -5, -10, -10, -20
    )

    private val KING_TABLE = intArrayOf(
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -20, -30, -30, -40, -40, -30, -30, -20,
        -10, -20, -20, -20, -20, -20, -20, -10,
        20, 20, 0, 0, 0, 0, 20, 20,
        20, 30, 10, 0, 0, 10, 30, 20
    )
}
