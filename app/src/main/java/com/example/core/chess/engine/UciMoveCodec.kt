package com.example.core.chess.engine

import com.example.core.chess.model.PieceType
import com.example.core.chess.model.Square

/**
 * Encodes and replays chess moves in compact UCI notation (e.g. "e2e4", "e7e8q")
 * for deterministic cross-device Firestore synchronization.
 */
object UciMoveCodec {

    fun encode(move: ChessMove): String {
        val promo = when (move.promotion) {
            PieceType.QUEEN -> "q"
            PieceType.ROOK -> "r"
            PieceType.BISHOP -> "b"
            PieceType.KNIGHT -> "n"
            else -> ""
        }
        return "${move.from.algebraic}${move.to.algebraic}$promo"
    }

    fun replay(uciMoves: List<String>): ChessGameState {
        var state = ChessRulesEngine.newGame()
        for (uci in uciMoves) {
            val move = findMatchingLegalMove(state, uci) ?: break
            state = ChessRulesEngine.applyMove(state, move)
        }
        return state
    }

    fun findMatchingLegalMove(state: ChessGameState, uci: String): ChessMove? {
        if (uci.length < 4) return null
        val from = parseSquare(uci.substring(0, 2)) ?: return null
        val to = parseSquare(uci.substring(2, 4)) ?: return null
        val promo = when (uci.getOrNull(4)?.lowercaseChar()) {
            'q' -> PieceType.QUEEN
            'r' -> PieceType.ROOK
            'b' -> PieceType.BISHOP
            'n' -> PieceType.KNIGHT
            else -> null
        }
        return ChessRulesEngine.legalMovesForSquare(state, from).firstOrNull { candidate ->
            candidate.to == to && candidate.promotion == promo
        }
    }

    private fun parseSquare(algebraic: String): Square? {
        if (algebraic.length != 2) return null
        val file = algebraic[0].lowercaseChar() - 'a'
        val rankNumber = algebraic[1].digitToIntOrNull() ?: return null
        val rank = rankNumber - 1
        return if (file in 0..7 && rank in 0..7) Square(file = file, rank = rank) else null
    }
}
