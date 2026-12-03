package com.example.feature.play

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.audio.ChessSoundEngine
import com.example.core.chess.engine.AiDifficulty
import com.example.core.chess.engine.ChessAiEngine
import com.example.core.chess.engine.ChessGameState
import com.example.core.chess.engine.ChessMove
import com.example.core.chess.engine.ChessRulesEngine
import com.example.core.chess.engine.opposite
import com.example.core.chess.model.OfflineOpponentMode
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.PreferredSide
import com.example.core.chess.model.Square
import com.example.core.chess.model.TimeControl
import com.example.data.preferences.MatchOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

@Immutable
data class OfflineMatchUiState(
    val gameState: ChessGameState = ChessRulesEngine.newGame(),
    val mode: OfflineOpponentMode = OfflineOpponentMode.ENGINE,
    val aiDifficulty: AiDifficulty = AiDifficulty.MEDIUM,
    val humanSide: PieceColor = PieceColor.WHITE,
    val selectedSquare: Square? = null,
    val legalMovesForSelected: List<ChessMove> = emptyList(),
    val pendingPromotionMoves: List<ChessMove> = emptyList(),
    val isAiThinking: Boolean = false,
    val useClock: Boolean = true,
    val timeControl: TimeControl = TimeControl.RAPID_10_0,
    val whiteTimeMillis: Long = TimeControl.RAPID_10_0.minutes * 60_000L,
    val blackTimeMillis: Long = TimeControl.RAPID_10_0.minutes * 60_000L,
    val canUndo: Boolean = false,
    val lastRecordedEloDelta: Int? = null,
    val resultRecordedForGameId: Int = -1,
    val gameId: Int = 1
) {
    val legalTargetSquares: Set<Square>
        get() = legalMovesForSelected.map { it.to }.toSet()
}

data class CompletedMatchEvent(
    val gameId: Int,
    val outcome: MatchOutcome,
    val opponentElo: Int
)

class PlayOfflineViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(OfflineMatchUiState())
    val uiState: StateFlow<OfflineMatchUiState> = _uiState.asStateFlow()

    private val _completedMatchEvent = MutableStateFlow<CompletedMatchEvent?>(null)
    val completedMatchEvent: StateFlow<CompletedMatchEvent?> = _completedMatchEvent.asStateFlow()

    private val undoStack = ArrayDeque<ChessGameState>()
    private var aiJob: Job? = null
    private var clockJob: Job? = null
    private var initializedFromPrefs = false
    private var soundEnabled: Boolean = true

    fun updateSoundEnabled(enabled: Boolean) {
        soundEnabled = enabled
    }

    fun syncInitialConfig(
        mode: OfflineOpponentMode,
        difficulty: AiDifficulty,
        preferredSide: PreferredSide,
        timeControl: TimeControl
    ) {
        if (initializedFromPrefs) return
        initializedFromPrefs = true
        startNewGame(
            mode = mode,
            difficulty = difficulty,
            preferredSide = preferredSide,
            timeControl = timeControl,
            useClock = true
        )
    }

    fun startNewGame(
        mode: OfflineOpponentMode = _uiState.value.mode,
        difficulty: AiDifficulty = _uiState.value.aiDifficulty,
        preferredSide: PreferredSide = PreferredSide.WHITE,
        timeControl: TimeControl = _uiState.value.timeControl,
        useClock: Boolean = _uiState.value.useClock
    ) {
        aiJob?.cancel()
        clockJob?.cancel()
        undoStack.clear()

        val resolvedHumanSide = when {
            mode == OfflineOpponentMode.PASS_AND_PLAY -> PieceColor.WHITE
            preferredSide == PreferredSide.WHITE -> PieceColor.WHITE
            preferredSide == PreferredSide.BLACK -> PieceColor.BLACK
            else -> if (Random.nextBoolean()) PieceColor.WHITE else PieceColor.BLACK
        }

        val initialMillis = timeControl.minutes * 60_000L
        val nextGameId = _uiState.value.gameId + 1

        _completedMatchEvent.value = null
        _uiState.value = OfflineMatchUiState(
            gameState = ChessRulesEngine.newGame(),
            mode = mode,
            aiDifficulty = difficulty,
            humanSide = resolvedHumanSide,
            useClock = useClock,
            timeControl = timeControl,
            whiteTimeMillis = initialMillis,
            blackTimeMillis = initialMillis,
            canUndo = false,
            lastRecordedEloDelta = null,
            resultRecordedForGameId = -1,
            gameId = nextGameId
        )

        if (mode == OfflineOpponentMode.ENGINE && resolvedHumanSide == PieceColor.BLACK) {
            triggerAiTurn()
        }
    }

    fun setClockEnabled(enabled: Boolean) {
        val current = _uiState.value
        if (current.gameState.moveHistory.isEmpty()) {
            val initialMillis = current.timeControl.minutes * 60_000L
            _uiState.update {
                it.copy(
                    useClock = enabled,
                    whiteTimeMillis = initialMillis,
                    blackTimeMillis = initialMillis
                )
            }
        } else {
            _uiState.update { it.copy(useClock = enabled) }
            if (!enabled) clockJob?.cancel() else ensureClockRunning()
        }
    }

    fun onSquareTapped(square: Square) {
        val state = _uiState.value
        if (state.gameState.status.isGameOver || state.isAiThinking) return
        if (state.pendingPromotionMoves.isNotEmpty()) return

        // In vs AI mode, ignore taps when it's AI's turn
        if (state.mode == OfflineOpponentMode.ENGINE && state.gameState.activeColor != state.humanSide) {
            return
        }

        // Check if tapping a legal destination square for the currently selected piece
        val matchingMoves = state.legalMovesForSelected.filter { it.to == square }
        if (matchingMoves.isNotEmpty()) {
            if (matchingMoves.size > 1 && matchingMoves.all { it.promotion != null }) {
                // Show Pawn Promotion selector dialog
                _uiState.update { it.copy(pendingPromotionMoves = matchingMoves) }
            } else {
                executeMove(matchingMoves.first())
            }
            return
        }

        // Otherwise select a friendly piece or clear selection
        val piece = state.gameState.board.pieceAt(square)
        if (piece != null && piece.color == state.gameState.activeColor) {
            if (state.selectedSquare == square) {
                _uiState.update { it.copy(selectedSquare = null, legalMovesForSelected = emptyList()) }
            } else {
                val legal = ChessRulesEngine.legalMovesForSquare(state.gameState, square)
                _uiState.update {
                    it.copy(
                        selectedSquare = square,
                        legalMovesForSelected = legal
                    )
                }
            }
        } else {
            _uiState.update { it.copy(selectedSquare = null, legalMovesForSelected = emptyList()) }
        }
    }

    fun onPromotionSelected(pieceType: PieceType) {
        val move = _uiState.value.pendingPromotionMoves.firstOrNull { it.promotion == pieceType }
        _uiState.update { it.copy(pendingPromotionMoves = emptyList()) }
        if (move != null) {
            executeMove(move)
        }
    }

    fun dismissPromotionDialog() {
        _uiState.update { it.copy(pendingPromotionMoves = emptyList()) }
    }

    fun undoMove() {
        aiJob?.cancel()
        val current = _uiState.value
        if (undoStack.isEmpty()) return

        val restored = if (current.mode == OfflineOpponentMode.ENGINE) {
            // Pop back to human's turn cleanly
            var popped = undoStack.removeLast()
            if (popped.activeColor != current.humanSide && undoStack.isNotEmpty()) {
                popped = undoStack.removeLast()
            }
            popped
        } else {
            undoStack.removeLast()
        }

        _uiState.update {
            it.copy(
                gameState = restored,
                selectedSquare = null,
                legalMovesForSelected = emptyList(),
                pendingPromotionMoves = emptyList(),
                isAiThinking = false,
                canUndo = undoStack.isNotEmpty()
            )
        }

        if (restored.status.isGameOver || restored.moveHistory.isEmpty()) {
            clockJob?.cancel()
        } else {
            ensureClockRunning()
        }
    }

    fun resignCurrentGame() {
        aiJob?.cancel()
        clockJob?.cancel()
        val current = _uiState.value
        if (current.gameState.status.isGameOver) return

        val resigningColor = if (current.mode == OfflineOpponentMode.ENGINE) {
            current.humanSide
        } else {
            current.gameState.activeColor
        }
        val ended = ChessRulesEngine.resign(current.gameState, resigningColor)
        ChessSoundEngine.playGameOver(
            isVictory = false,
            isDraw = false,
            soundEnabled = soundEnabled
        )
        _uiState.update {
            it.copy(
                gameState = ended,
                selectedSquare = null,
                legalMovesForSelected = emptyList(),
                pendingPromotionMoves = emptyList(),
                isAiThinking = false
            )
        }
        emitCompletionIfNeeded(ended)
    }

    fun acknowledgeEloDelta(gameId: Int, delta: Int) {
        _uiState.update {
            if (it.gameId == gameId) {
                it.copy(lastRecordedEloDelta = delta, resultRecordedForGameId = gameId)
            } else {
                it
            }
        }
        _completedMatchEvent.value = null
    }

    private fun executeMove(move: ChessMove) {
        val before = _uiState.value
        undoStack.addLast(before.gameState)
        val after = ChessRulesEngine.applyMove(before.gameState, move)
        val incrementMillis = if (before.useClock) before.timeControl.incrementSeconds * 1_000L else 0L

        val nextWhiteTime = if (before.gameState.activeColor == PieceColor.WHITE) {
            before.whiteTimeMillis + incrementMillis
        } else {
            before.whiteTimeMillis
        }
        val nextBlackTime = if (before.gameState.activeColor == PieceColor.BLACK) {
            before.blackTimeMillis + incrementMillis
        } else {
            before.blackTimeMillis
        }

        _uiState.update {
            it.copy(
                gameState = after,
                selectedSquare = null,
                legalMovesForSelected = emptyList(),
                pendingPromotionMoves = emptyList(),
                whiteTimeMillis = nextWhiteTime,
                blackTimeMillis = nextBlackTime,
                canUndo = undoStack.isNotEmpty()
            )
        }

        ChessSoundEngine.playForMoveTransition(
            move = move,
            resultingStatus = after.status,
            playerSide = if (before.mode == OfflineOpponentMode.ENGINE) before.humanSide else null,
            soundEnabled = soundEnabled
        )

        if (after.status.isGameOver) {
            clockJob?.cancel()
            emitCompletionIfNeeded(after)
            return
        }

        ensureClockRunning()

        if (before.mode == OfflineOpponentMode.ENGINE && after.activeColor == before.humanSide.opposite()) {
            triggerAiTurn()
        }
    }

    private fun triggerAiTurn() {
        aiJob?.cancel()
        val snapshot = _uiState.value
        if (snapshot.gameState.status.isGameOver) return

        _uiState.update { it.copy(isAiThinking = true) }
        aiJob = viewModelScope.launch {
            // Brief natural cadence so move animation feels legible
            delay(260L)
            val chosenMove = withContext(Dispatchers.Default) {
                ChessAiEngine.chooseBestMove(snapshot.gameState, snapshot.aiDifficulty)
            }
            _uiState.update { it.copy(isAiThinking = false) }
            if (chosenMove != null && !_uiState.value.gameState.status.isGameOver) {
                executeMove(chosenMove)
            }
        }
    }

    private fun ensureClockRunning() {
        if (!_uiState.value.useClock) return
        if (clockJob?.isActive == true) return

        clockJob = viewModelScope.launch {
            while (true) {
                delay(250L)
                val current = _uiState.value
                if (!current.useClock || current.gameState.status.isGameOver) {
                    break
                }
                if (current.gameState.activeColor == PieceColor.WHITE) {
                    val remaining = (current.whiteTimeMillis - 250L).coerceAtLeast(0L)
                    if (remaining == 0L) {
                        val timedOut = ChessRulesEngine.timeout(current.gameState, PieceColor.WHITE)
                        aiJob?.cancel()
                        ChessSoundEngine.playGameOver(
                            isVictory = current.mode == OfflineOpponentMode.ENGINE && current.humanSide == PieceColor.BLACK,
                            isDraw = false,
                            soundEnabled = soundEnabled
                        )
                        _uiState.update {
                            it.copy(
                                whiteTimeMillis = 0L,
                                gameState = timedOut,
                                isAiThinking = false,
                                selectedSquare = null,
                                legalMovesForSelected = emptyList()
                            )
                        }
                        emitCompletionIfNeeded(timedOut)
                        break
                    } else {
                        _uiState.update { it.copy(whiteTimeMillis = remaining) }
                    }
                } else {
                    val remaining = (current.blackTimeMillis - 250L).coerceAtLeast(0L)
                    if (remaining == 0L) {
                        val timedOut = ChessRulesEngine.timeout(current.gameState, PieceColor.BLACK)
                        aiJob?.cancel()
                        ChessSoundEngine.playGameOver(
                            isVictory = current.mode == OfflineOpponentMode.ENGINE && current.humanSide == PieceColor.WHITE,
                            isDraw = false,
                            soundEnabled = soundEnabled
                        )
                        _uiState.update {
                            it.copy(
                                blackTimeMillis = 0L,
                                gameState = timedOut,
                                isAiThinking = false,
                                selectedSquare = null,
                                legalMovesForSelected = emptyList()
                            )
                        }
                        emitCompletionIfNeeded(timedOut)
                        break
                    } else {
                        _uiState.update { it.copy(blackTimeMillis = remaining) }
                    }
                }
            }
        }
    }

    private fun emitCompletionIfNeeded(endedState: ChessGameState) {
        val current = _uiState.value
        if (current.resultRecordedForGameId == current.gameId) return

        val winner = endedState.status.winner
        val outcome = when {
            endedState.status.isDraw -> MatchOutcome.DRAW
            current.mode == OfflineOpponentMode.ENGINE -> {
                if (winner == current.humanSide) MatchOutcome.WIN else MatchOutcome.LOSS
            }
            else -> {
                // In local 2-player Pass-and-Play, record from White's seat cleanly
                if (winner == PieceColor.WHITE) MatchOutcome.WIN else MatchOutcome.LOSS
            }
        }
        val opponentElo = if (current.mode == OfflineOpponentMode.ENGINE) {
            current.aiDifficulty.estimatedElo
        } else {
            1200
        }
        _completedMatchEvent.value = CompletedMatchEvent(
            gameId = current.gameId,
            outcome = outcome,
            opponentElo = opponentElo
        )
    }

    override fun onCleared() {
        super.onCleared()
        aiJob?.cancel()
        clockJob?.cancel()
    }
}
