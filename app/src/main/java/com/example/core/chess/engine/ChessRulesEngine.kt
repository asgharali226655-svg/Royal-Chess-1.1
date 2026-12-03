package com.example.core.chess.engine

import com.example.core.chess.model.BoardState
import com.example.core.chess.model.ChessPiece
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.Square
import kotlin.math.abs

/**
 * Complete standard FIDE chess rules engine supporting:
 * - Full piece movement & blocking for Pawn, Rook, Knight, Bishop, Queen, King
 * - Castling (kingside & queenside, checking empty squares & non-attacked transit squares)
 * - En passant capture
 * - Pawn promotion (Queen, Rook, Bishop, Knight)
 * - Check, Checkmate, Stalemate, Insufficient Material, 50-Move Rule, Threefold Repetition
 * - Standard Algebraic Notation (SAN)
 */
object ChessRulesEngine {

    fun newGame(): ChessGameState {
        val board = BoardState.initial()
        val castling = CastlingRights()
        val key = positionKey(board, PieceColor.WHITE, castling, null)
        return ChessGameState(
            board = board,
            activeColor = PieceColor.WHITE,
            castlingRights = castling,
            enPassantTarget = null,
            halfMoveClock = 0,
            fullMoveNumber = 1,
            positionCounts = mapOf(key to 1)
        )
    }

    fun fromPosition(
        board: BoardState,
        activeColor: PieceColor = PieceColor.WHITE,
        castlingRights: CastlingRights = CastlingRights.NONE,
        enPassantTarget: Square? = null
    ): ChessGameState {
        val key = positionKey(board, activeColor, castlingRights, enPassantTarget)
        val initialState = ChessGameState(
            board = board,
            activeColor = activeColor,
            castlingRights = castlingRights,
            enPassantTarget = enPassantTarget,
            positionCounts = mapOf(key to 1)
        )
        return evaluateStatus(initialState)
    }

    fun legalMovesForSquare(state: ChessGameState, square: Square): List<ChessMove> {
        if (state.status.isGameOver) return emptyList()
        val piece = state.board.pieceAt(square) ?: return emptyList()
        if (piece.color != state.activeColor) return emptyList()
        return pseudoLegalMovesForSquare(state, square, piece)
            .filter { move -> !leavesKingInCheck(state.board, move, piece.color) }
    }

    fun allLegalMoves(state: ChessGameState): List<ChessMove> {
        if (state.status.isGameOver) return emptyList()
        val moves = mutableListOf<ChessMove>()
        for ((square, piece) in state.board.pieces) {
            if (piece.color == state.activeColor) {
                for (move in pseudoLegalMovesForSquare(state, square, piece)) {
                    if (!leavesKingInCheck(state.board, move, piece.color)) {
                        moves.add(move)
                    }
                }
            }
        }
        return moves
    }

    fun applyMove(state: ChessGameState, move: ChessMove): ChessGameState {
        val allMovesBefore = allLegalMoves(state)
        val nextBoard = applyMoveToBoard(state.board, move)
        val nextColor = state.activeColor.opposite()

        // Update castling rights
        var rights = state.castlingRights
        if (move.piece.type == PieceType.KING) {
            rights = if (move.piece.color == PieceColor.WHITE) {
                rights.copy(whiteKingSide = false, whiteQueenSide = false)
            } else {
                rights.copy(blackKingSide = false, blackQueenSide = false)
            }
        }
        if (move.from == Square(0, 0) || move.to == Square(0, 0)) {
            rights = rights.copy(whiteQueenSide = false)
        }
        if (move.from == Square(7, 0) || move.to == Square(7, 0)) {
            rights = rights.copy(whiteKingSide = false)
        }
        if (move.from == Square(0, 7) || move.to == Square(0, 7)) {
            rights = rights.copy(blackQueenSide = false)
        }
        if (move.from == Square(7, 7) || move.to == Square(7, 7)) {
            rights = rights.copy(blackKingSide = false)
        }

        // Update en passant target square
        val nextEnPassant = if (
            move.piece.type == PieceType.PAWN && abs(move.to.rank - move.from.rank) == 2
        ) {
            Square(move.from.file, (move.from.rank + move.to.rank) / 2)
        } else {
            null
        }

        // Update clocks
        val isCapture = move.capturedPiece != null
        val nextHalfMove = if (move.piece.type == PieceType.PAWN || isCapture) {
            0
        } else {
            state.halfMoveClock + 1
        }
        val nextFullMove = if (state.activeColor == PieceColor.BLACK) {
            state.fullMoveNumber + 1
        } else {
            state.fullMoveNumber
        }

        // Track captured pieces
        val nextCapturedByWhite = if (move.capturedPiece != null && state.activeColor == PieceColor.WHITE) {
            (state.capturedByWhite + move.capturedPiece).sortedByDescending {
                ChessGameState.pieceMaterialValue(it.type)
            }
        } else {
            state.capturedByWhite
        }
        val nextCapturedByBlack = if (move.capturedPiece != null && state.activeColor == PieceColor.BLACK) {
            (state.capturedByBlack + move.capturedPiece).sortedByDescending {
                ChessGameState.pieceMaterialValue(it.type)
            }
        } else {
            state.capturedByBlack
        }

        // Update repetition table
        val key = positionKey(nextBoard, nextColor, rights, nextEnPassant)
        val nextCounts = state.positionCounts.toMutableMap()
        nextCounts[key] = (nextCounts[key] ?: 0) + 1

        val preStatusState = state.copy(
            board = nextBoard,
            activeColor = nextColor,
            castlingRights = rights,
            enPassantTarget = nextEnPassant,
            halfMoveClock = nextHalfMove,
            fullMoveNumber = nextFullMove,
            capturedByWhite = nextCapturedByWhite,
            capturedByBlack = nextCapturedByBlack,
            positionCounts = nextCounts,
            status = GameStatus.IN_PROGRESS
        )

        val evaluated = evaluateStatus(preStatusState)
        val sanNotation = buildSan(move, allMovesBefore, evaluated.status)
        val annotatedMove = move.copy(san = sanNotation)

        return evaluated.copy(
            moveHistory = state.moveHistory + annotatedMove,
            lastMove = annotatedMove
        )
    }

    fun resign(state: ChessGameState, resigningColor: PieceColor): ChessGameState {
        if (state.status.isGameOver) return state
        return state.copy(
            status = if (resigningColor == PieceColor.WHITE) {
                GameStatus.RESIGNED_WHITE
            } else {
                GameStatus.RESIGNED_BLACK
            }
        )
    }

    fun timeout(state: ChessGameState, timedOutColor: PieceColor): ChessGameState {
        if (state.status.isGameOver) return state
        return state.copy(
            status = if (timedOutColor == PieceColor.WHITE) {
                GameStatus.TIMEOUT_BLACK_WINS
            } else {
                GameStatus.TIMEOUT_WHITE_WINS
            }
        )
    }

    fun findKingSquare(board: BoardState, color: PieceColor): Square? {
        return board.pieces.entries.firstOrNull { (_, p) ->
            p.type == PieceType.KING && p.color == color
        }?.key
    }

    fun isKingInCheck(board: BoardState, kingColor: PieceColor): Boolean {
        val kingSquare = findKingSquare(board, kingColor) ?: return false
        return isSquareAttacked(board, kingSquare, kingColor.opposite())
    }

    fun isSquareAttacked(board: BoardState, target: Square, attackerColor: PieceColor): Boolean {
        // 1. Pawn attacks
        val pawnAttackRank = if (attackerColor == PieceColor.WHITE) target.rank - 1 else target.rank + 1
        if (pawnAttackRank in 0..7) {
            for (df in listOf(-1, 1)) {
                val f = target.file + df
                if (f in 0..7) {
                    val p = board.pieceAt(Square(f, pawnAttackRank))
                    if (p != null && p.color == attackerColor && p.type == PieceType.PAWN) return true
                }
            }
        }

        // 2. Knight attacks
        for ((df, dr) in KNIGHT_OFFSETS) {
            val f = target.file + df
            val r = target.rank + dr
            if (f in 0..7 && r in 0..7) {
                val p = board.pieceAt(Square(f, r))
                if (p != null && p.color == attackerColor && p.type == PieceType.KNIGHT) return true
            }
        }

        // 3. King attacks
        for (df in -1..1) {
            for (dr in -1..1) {
                if (df == 0 && dr == 0) continue
                val f = target.file + df
                val r = target.rank + dr
                if (f in 0..7 && r in 0..7) {
                    val p = board.pieceAt(Square(f, r))
                    if (p != null && p.color == attackerColor && p.type == PieceType.KING) return true
                }
            }
        }

        // 4. Rook / Queen orthogonal rays
        for ((df, dr) in ORTHOGONAL_DIRS) {
            var f = target.file + df
            var r = target.rank + dr
            while (f in 0..7 && r in 0..7) {
                val p = board.pieceAt(Square(f, r))
                if (p != null) {
                    if (p.color == attackerColor && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                f += df
                r += dr
            }
        }

        // 5. Bishop / Queen diagonal rays
        for ((df, dr) in DIAGONAL_DIRS) {
            var f = target.file + df
            var r = target.rank + dr
            while (f in 0..7 && r in 0..7) {
                val p = board.pieceAt(Square(f, r))
                if (p != null) {
                    if (p.color == attackerColor && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                f += df
                r += dr
            }
        }

        return false
    }

    private fun evaluateStatus(state: ChessGameState): ChessGameState {
        val kingSq = findKingSquare(state.board, state.activeColor)
        val inCheck = kingSq != null && isSquareAttacked(state.board, kingSq, state.activeColor.opposite())
        val hasLegalMoves = hasAnyLegalMove(state)

        val status = when {
            !hasLegalMoves && inCheck -> {
                if (state.activeColor == PieceColor.WHITE) {
                    GameStatus.CHECKMATE_BLACK_WINS
                } else {
                    GameStatus.CHECKMATE_WHITE_WINS
                }
            }
            !hasLegalMoves -> GameStatus.STALEMATE
            isInsufficientMaterial(state.board) -> GameStatus.DRAW_INSUFFICIENT_MATERIAL
            state.halfMoveClock >= 100 -> GameStatus.DRAW_FIFTY_MOVE_RULE
            isThreefoldRepetition(state) -> GameStatus.DRAW_THREEFOLD_REPETITION
            inCheck -> GameStatus.CHECK
            else -> GameStatus.IN_PROGRESS
        }

        return state.copy(
            status = status,
            inCheckSquare = if (inCheck) kingSq else null
        )
    }

    private fun hasAnyLegalMove(state: ChessGameState): Boolean {
        for ((square, piece) in state.board.pieces) {
            if (piece.color == state.activeColor) {
                for (move in pseudoLegalMovesForSquare(state, square, piece)) {
                    if (!leavesKingInCheck(state.board, move, piece.color)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun leavesKingInCheck(board: BoardState, move: ChessMove, movingColor: PieceColor): Boolean {
        val nextBoard = applyMoveToBoard(board, move)
        return isKingInCheck(nextBoard, movingColor)
    }

    internal fun applyMoveToBoard(board: BoardState, move: ChessMove): BoardState {
        val nextPieces = board.pieces.toMutableMap()
        nextPieces.remove(move.from)

        if (move.isEnPassant) {
            val capturedPawnSq = Square(move.to.file, move.from.rank)
            nextPieces.remove(capturedPawnSq)
        }

        if (move.isCastlingKingSide) {
            val rank = move.from.rank
            val rookFrom = Square(7, rank)
            val rookTo = Square(5, rank)
            val rook = nextPieces.remove(rookFrom)
            if (rook != null) nextPieces[rookTo] = rook
        } else if (move.isCastlingQueenSide) {
            val rank = move.from.rank
            val rookFrom = Square(0, rank)
            val rookTo = Square(3, rank)
            val rook = nextPieces.remove(rookFrom)
            if (rook != null) nextPieces[rookTo] = rook
        }

        val placedPiece = if (move.promotion != null) {
            ChessPiece(move.promotion, move.piece.color)
        } else {
            move.piece
        }
        nextPieces[move.to] = placedPiece

        return BoardState(nextPieces)
    }

    private fun pseudoLegalMovesForSquare(
        state: ChessGameState,
        from: Square,
        piece: ChessPiece
    ): List<ChessMove> {
        val board = state.board
        val moves = mutableListOf<ChessMove>()

        fun addSlidingMoves(directions: List<Pair<Int, Int>>) {
            for ((df, dr) in directions) {
                var f = from.file + df
                var r = from.rank + dr
                while (f in 0..7 && r in 0..7) {
                    val to = Square(f, r)
                    val occupant = board.pieceAt(to)
                    if (occupant == null) {
                        moves.add(ChessMove(from, to, piece))
                    } else {
                        if (occupant.color != piece.color) {
                            moves.add(ChessMove(from, to, piece, capturedPiece = occupant))
                        }
                        break
                    }
                    f += df
                    r += dr
                }
            }
        }

        when (piece.type) {
            PieceType.PAWN -> {
                val dir = if (piece.color == PieceColor.WHITE) 1 else -1
                val startRank = if (piece.color == PieceColor.WHITE) 1 else 6
                val promoRank = if (piece.color == PieceColor.WHITE) 7 else 0

                fun addPawnMove(to: Square, captured: ChessPiece? = null, isEp: Boolean = false) {
                    if (to.rank == promoRank) {
                        for (promo in PROMOTION_PIECES) {
                            moves.add(
                                ChessMove(
                                    from = from,
                                    to = to,
                                    piece = piece,
                                    capturedPiece = captured,
                                    promotion = promo,
                                    isEnPassant = isEp
                                )
                            )
                        }
                    } else {
                        moves.add(
                            ChessMove(
                                from = from,
                                to = to,
                                piece = piece,
                                capturedPiece = captured,
                                isEnPassant = isEp
                            )
                        )
                    }
                }

                // Single step forward
                val oneStepRank = from.rank + dir
                if (oneStepRank in 0..7) {
                    val oneStep = Square(from.file, oneStepRank)
                    if (board.pieceAt(oneStep) == null) {
                        addPawnMove(oneStep)
                        // Two steps forward from starting rank
                        val twoStepRank = from.rank + 2 * dir
                        if (from.rank == startRank && twoStepRank in 0..7) {
                            val twoStep = Square(from.file, twoStepRank)
                            if (board.pieceAt(twoStep) == null) {
                                addPawnMove(twoStep)
                            }
                        }
                    }

                    // Diagonal captures & en passant
                    for (df in listOf(-1, 1)) {
                        val f = from.file + df
                        if (f in 0..7) {
                            val diag = Square(f, oneStepRank)
                            val occupant = board.pieceAt(diag)
                            if (occupant != null && occupant.color != piece.color) {
                                addPawnMove(diag, captured = occupant)
                            } else if (state.enPassantTarget == diag) {
                                val epCaptured = board.pieceAt(Square(f, from.rank))
                                if (epCaptured != null && epCaptured.color != piece.color && epCaptured.type == PieceType.PAWN) {
                                    addPawnMove(diag, captured = epCaptured, isEp = true)
                                }
                            }
                        }
                    }
                }
            }

            PieceType.KNIGHT -> {
                for ((df, dr) in KNIGHT_OFFSETS) {
                    val f = from.file + df
                    val r = from.rank + dr
                    if (f in 0..7 && r in 0..7) {
                        val to = Square(f, r)
                        val occupant = board.pieceAt(to)
                        if (occupant == null || occupant.color != piece.color) {
                            moves.add(ChessMove(from, to, piece, capturedPiece = occupant))
                        }
                    }
                }
            }

            PieceType.BISHOP -> addSlidingMoves(DIAGONAL_DIRS)
            PieceType.ROOK -> addSlidingMoves(ORTHOGONAL_DIRS)
            PieceType.QUEEN -> addSlidingMoves(ALL_DIRS)

            PieceType.KING -> {
                for (df in -1..1) {
                    for (dr in -1..1) {
                        if (df == 0 && dr == 0) continue
                        val f = from.file + df
                        val r = from.rank + dr
                        if (f in 0..7 && r in 0..7) {
                            val to = Square(f, r)
                            val occupant = board.pieceAt(to)
                            if (occupant == null || occupant.color != piece.color) {
                                moves.add(ChessMove(from, to, piece, capturedPiece = occupant))
                            }
                        }
                    }
                }

                // Castling validation
                val homeRank = if (piece.color == PieceColor.WHITE) 0 else 7
                val enemy = piece.color.opposite()
                if (from == Square(4, homeRank) && !isSquareAttacked(board, from, enemy)) {
                    val canKingSide = if (piece.color == PieceColor.WHITE) {
                        state.castlingRights.whiteKingSide
                    } else {
                        state.castlingRights.blackKingSide
                    }
                    val canQueenSide = if (piece.color == PieceColor.WHITE) {
                        state.castlingRights.whiteQueenSide
                    } else {
                        state.castlingRights.blackQueenSide
                    }

                    if (canKingSide) {
                        val rookSq = Square(7, homeRank)
                        val fSq = Square(5, homeRank)
                        val gSq = Square(6, homeRank)
                        val rook = board.pieceAt(rookSq)
                        if (rook?.type == PieceType.ROOK && rook.color == piece.color &&
                            board.pieceAt(fSq) == null && board.pieceAt(gSq) == null &&
                            !isSquareAttacked(board, fSq, enemy) &&
                            !isSquareAttacked(board, gSq, enemy)
                        ) {
                            moves.add(
                                ChessMove(
                                    from = from,
                                    to = gSq,
                                    piece = piece,
                                    isCastlingKingSide = true
                                )
                            )
                        }
                    }

                    if (canQueenSide) {
                        val rookSq = Square(0, homeRank)
                        val bSq = Square(1, homeRank)
                        val cSq = Square(2, homeRank)
                        val dSq = Square(3, homeRank)
                        val rook = board.pieceAt(rookSq)
                        if (rook?.type == PieceType.ROOK && rook.color == piece.color &&
                            board.pieceAt(bSq) == null && board.pieceAt(cSq) == null && board.pieceAt(dSq) == null &&
                            !isSquareAttacked(board, dSq, enemy) &&
                            !isSquareAttacked(board, cSq, enemy)
                        ) {
                            moves.add(
                                ChessMove(
                                    from = from,
                                    to = cSq,
                                    piece = piece,
                                    isCastlingQueenSide = true
                                )
                            )
                        }
                    }
                }
            }
        }

        return moves
    }

    private fun isInsufficientMaterial(board: BoardState): Boolean {
        val nonKings = board.pieces.entries.filter { it.value.type != PieceType.KING }
        if (nonKings.isEmpty()) return true // K vs K
        if (nonKings.size == 1) {
            val type = nonKings.first().value.type
            return type == PieceType.BISHOP || type == PieceType.KNIGHT // K+B vs K or K+N vs K
        }
        if (nonKings.size == 2) {
            val (first, second) = nonKings
            if (first.value.type == PieceType.BISHOP && second.value.type == PieceType.BISHOP &&
                first.value.color != second.value.color
            ) {
                return first.key.isLightSquare == second.key.isLightSquare
            }
        }
        return false
    }

    private fun isThreefoldRepetition(state: ChessGameState): Boolean {
        return state.positionCounts.values.any { it >= 3 }
    }

    private fun positionKey(
        board: BoardState,
        activeColor: PieceColor,
        rights: CastlingRights,
        enPassant: Square?
    ): String {
        val sb = StringBuilder(80)
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val p = board.pieceAt(Square(file, rank))
                if (p == null) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    val c = when (p.type) {
                        PieceType.KING -> 'K'
                        PieceType.QUEEN -> 'Q'
                        PieceType.ROOK -> 'R'
                        PieceType.BISHOP -> 'B'
                        PieceType.KNIGHT -> 'N'
                        PieceType.PAWN -> 'P'
                    }
                    sb.append(if (p.color == PieceColor.WHITE) c else c.lowercaseChar())
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        sb.append(' ').append(if (activeColor == PieceColor.WHITE) 'w' else 'b').append(' ')
        if (rights.whiteKingSide) sb.append('K')
        if (rights.whiteQueenSide) sb.append('Q')
        if (rights.blackKingSide) sb.append('k')
        if (rights.blackQueenSide) sb.append('q')
        sb.append(' ').append(enPassant?.algebraic ?: "-")
        return sb.toString()
    }

    private fun buildSan(
        move: ChessMove,
        allMovesBefore: List<ChessMove>,
        resultingStatus: GameStatus
    ): String {
        val suffix = when (resultingStatus) {
            GameStatus.CHECKMATE_WHITE_WINS, GameStatus.CHECKMATE_BLACK_WINS -> "#"
            GameStatus.CHECK -> "+"
            else -> ""
        }

        if (move.isCastlingKingSide) return "O-O$suffix"
        if (move.isCastlingQueenSide) return "O-O-O$suffix"

        val sb = StringBuilder()
        val isCapture = move.capturedPiece != null

        if (move.piece.type == PieceType.PAWN) {
            if (isCapture) {
                sb.append('a' + move.from.file)
                sb.append('x')
            }
            sb.append(move.to.algebraic)
            if (move.promotion != null) {
                sb.append('=')
                sb.append(pieceLetter(move.promotion))
            }
        } else {
            sb.append(pieceLetter(move.piece.type))
            val ambiguous = allMovesBefore.filter {
                it.from != move.from &&
                    it.to == move.to &&
                    it.piece.type == move.piece.type &&
                    it.piece.color == move.piece.color
            }
            if (ambiguous.isNotEmpty()) {
                val sameFile = ambiguous.any { it.from.file == move.from.file }
                val sameRank = ambiguous.any { it.from.rank == move.from.rank }
                if (!sameFile) {
                    sb.append('a' + move.from.file)
                } else if (!sameRank) {
                    sb.append(move.from.rank + 1)
                } else {
                    sb.append(move.from.algebraic)
                }
            }
            if (isCapture) sb.append('x')
            sb.append(move.to.algebraic)
        }

        sb.append(suffix)
        return sb.toString()
    }

    private fun pieceLetter(type: PieceType): Char = when (type) {
        PieceType.KING -> 'K'
        PieceType.QUEEN -> 'Q'
        PieceType.ROOK -> 'R'
        PieceType.BISHOP -> 'B'
        PieceType.KNIGHT -> 'N'
        PieceType.PAWN -> 'P'
    }

    private val KNIGHT_OFFSETS = listOf(
        2 to 1, 2 to -1, -2 to 1, -2 to -1,
        1 to 2, 1 to -2, -1 to 2, -1 to -2
    )
    private val ORTHOGONAL_DIRS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    private val DIAGONAL_DIRS = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
    private val ALL_DIRS = ORTHOGONAL_DIRS + DIAGONAL_DIRS
    private val PROMOTION_PIECES = listOf(
        PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT
    )
}
