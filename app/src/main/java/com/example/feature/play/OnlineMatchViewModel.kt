package com.example.feature.play

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.audio.ChessSoundEngine
import com.example.core.chess.engine.AiDifficulty
import com.example.core.chess.engine.ChessAiEngine
import com.example.core.chess.engine.ChessGameState
import com.example.core.chess.engine.ChessMove
import com.example.core.chess.engine.ChessRulesEngine
import com.example.core.chess.engine.GameStatus
import com.example.core.chess.engine.UciMoveCodec
import com.example.core.chess.engine.opposite
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.Square
import com.example.core.chess.model.TimeControl
import com.example.core.voice.VoiceChatManager
import com.example.core.voice.VoiceChatUiState
import com.example.data.firebase.HybridAuthRepository
import com.example.data.firebase.OnlineMatchRepository
import com.example.data.firebase.OnlineMatchSession
import com.example.data.firebase.OnlineRoomPhase
import com.example.data.preferences.MatchOutcome
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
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
data class OnlineMatchUiState(
    val roomCode: String = "",
    val myColor: PieceColor = PieceColor.WHITE,
    val session: OnlineMatchSession? = null,
    val gameState: ChessGameState = ChessRulesEngine.newGame(),
    val selectedSquare: Square? = null,
    val legalMovesForSelected: List<ChessMove> = emptyList(),
    val pendingPromotionMoves: List<ChessMove> = emptyList(),
    val whiteTimeMillis: Long = TimeControl.RAPID_10_0.minutes * 60_000L,
    val blackTimeMillis: Long = TimeControl.RAPID_10_0.minutes * 60_000L,
    val isReconnecting: Boolean = false,
    val opponentDisconnectCountdownSec: Int? = null,
    val matchEndSummaryOverride: String? = null,
    val lastRecordedEloDelta: Int? = null,
    val isMatchOver: Boolean = false
) {
    val legalTargetSquares: Set<Square>
        get() = legalMovesForSelected.map { it.to }.toSet()
}

data class OnlineMatchCompletedEvent(
    val roomCode: String,
    val outcome: MatchOutcome,
    val opponentElo: Int,
    val opponentLabel: String
)

class OnlineMatchViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val HEARTBEAT_INTERVAL_MS = 5_000L
        private const val OPPONENT_STALE_THRESHOLD_MS = 16_000L
        const val DISCONNECT_GRACE_SECONDS = 30
    }

    private val localPrefsRepo = UserPreferencesRepository(application)
    private val authRepo = HybridAuthRepository(application, localPrefsRepo)
    private val onlineMatchRepo = OnlineMatchRepository(application, authRepo)
    private val voiceChatManager = VoiceChatManager(application)

    private val _uiState = MutableStateFlow(OnlineMatchUiState())
    val uiState: StateFlow<OnlineMatchUiState> = _uiState.asStateFlow()

    val voiceState: StateFlow<VoiceChatUiState> = voiceChatManager.state

    private val _completedEvent = MutableStateFlow<OnlineMatchCompletedEvent?>(null)
    val completedEvent: StateFlow<OnlineMatchCompletedEvent?> = _completedEvent.asStateFlow()

    private var roomJob: Job? = null
    private var heartbeatJob: Job? = null
    private var clockJob: Job? = null
    private var graceCountdownJob: Job? = null
    private var aiOpponentJob: Job? = null

    private var activeRoomCode: String = ""
    private var activeIsPrivateRoom: Boolean = false
    private var activePreferences: UserPreferences = UserPreferences()
    private var lastKnownAudioPermission: Boolean = false
    private var voiceSessionBound: Boolean = false
    private var lastObservedMoveCount: Int = 0
    private var resultRecorded: Boolean = false
    private var soundEnabledSnapshot: Boolean = true
    private var networkCallbackRegistered: Boolean = false

    private val connectivityManager =
        application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _uiState.update { it.copy(isReconnecting = false) }
            if (activeRoomCode.isNotBlank()) {
                viewModelScope.launch {
                    onlineMatchRepo.updatePresence(
                        roomCode = activeRoomCode,
                        color = _uiState.value.myColor,
                        connected = true,
                        isPrivateRoom = activeIsPrivateRoom
                    )
                }
            }
        }

        override fun onLost(network: Network) {
            _uiState.update { it.copy(isReconnecting = true) }
        }
    }

    fun attachToRoom(
        roomCode: String,
        assignedColor: PieceColor,
        preferences: UserPreferences,
        hasAudioPermission: Boolean,
        isPrivateRoom: Boolean = false
    ) {
        soundEnabledSnapshot = preferences.soundEnabled
        activePreferences = preferences
        lastKnownAudioPermission = hasAudioPermission
        val normalized = roomCode.trim().uppercase()
        if (activeRoomCode == normalized && roomJob?.isActive == true) return

        if (activeRoomCode.isNotBlank() && activeRoomCode != normalized) {
            roomJob?.cancel()
            heartbeatJob?.cancel()
            clockJob?.cancel()
            graceCountdownJob?.cancel()
            aiOpponentJob?.cancel()
            voiceChatManager.leaveRoom()
        }

        activeRoomCode = normalized
        activeIsPrivateRoom = isPrivateRoom
        voiceSessionBound = false
        lastObservedMoveCount = 0
        resultRecorded = false
        _completedEvent.value = null

        // Static, fixed board orientation (White always at bottom, Black always at top)
        _uiState.value = OnlineMatchUiState(
            roomCode = normalized,
            myColor = assignedColor,
            whiteTimeMillis = preferences.defaultTimeControl.minutes * 60_000L,
            blackTimeMillis = preferences.defaultTimeControl.minutes * 60_000L
        )

        registerNetworkObserver()

        observeRoomUpdates(normalized, assignedColor, isPrivateRoom)
        startHeartbeatLoop(normalized, assignedColor, isPrivateRoom)
        startClockLoop()
    }

    fun updateSoundPreference(enabled: Boolean) {
        soundEnabledSnapshot = enabled
    }

    fun toggleMicMute(hasAudioPermission: Boolean) {
        if (voiceState.value.isBotMatch) return
        lastKnownAudioPermission = hasAudioPermission
        val currentlyMuted = voiceState.value.isMicMuted
        voiceChatManager.setMicMuted(muted = !currentlyMuted, hasAudioPermission = hasAudioPermission)
    }

    fun onAudioPermissionGranted(roomCode: String, preferences: UserPreferences) {
        activePreferences = preferences
        lastKnownAudioPermission = true
        val session = _uiState.value.session
        if (session?.isAiFallback == true) {
            voiceChatManager.enterBotMatchMode()
            return
        }
        val uid = onlineMatchRepo.resolvePlayerId(preferences)
        val isCaller = _uiState.value.myColor == PieceColor.WHITE
        val resolvedPrivate = session?.isPrivateRoom ?: activeIsPrivateRoom
        val waitingForPeer = session?.phase == OnlineRoomPhase.WAITING
        if (!voiceSessionBound) {
            voiceSessionBound = true
            voiceChatManager.joinRoom(
                roomCode = roomCode,
                userId = uid,
                isCaller = isCaller,
                isPrivateRoom = resolvedPrivate,
                hasAudioPermission = true,
                waitingForOpponent = waitingForPeer
            )
        }
        voiceChatManager.setMicMuted(muted = false, hasAudioPermission = true)
    }

    fun onAudioPermissionDenied() {
        lastKnownAudioPermission = false
        if (_uiState.value.session?.isAiFallback != true) {
            voiceChatManager.markPermissionDenied()
        }
    }

    fun toggleSpeaker() {
        if (voiceState.value.isBotMatch) return
        voiceChatManager.toggleIncomingSpeakerMute()
    }

    fun setOpponentAudioMuted(muted: Boolean) {
        voiceChatManager.setOpponentAudioMuted(muted)
    }

    fun onVoiceScreenDisposed() {
        voiceSessionBound = false
        voiceChatManager.leaveRoom()
    }

    fun onSquareTapped(square: Square) {
        val state = _uiState.value
        val session = state.session ?: return
        if (state.isMatchOver || state.gameState.status.isGameOver) return
        if (session.phase != OnlineRoomPhase.ACTIVE) return
        if (state.pendingPromotionMoves.isNotEmpty()) return

        // Strictly enforce turn & side ownership: each player may move ONLY their own assigned color on their turn
        if (state.gameState.activeColor != state.myColor) return

        val matchingMoves = state.legalMovesForSelected.filter { it.to == square }
        if (matchingMoves.isNotEmpty()) {
            if (matchingMoves.size > 1 && matchingMoves.all { it.promotion != null }) {
                _uiState.update { it.copy(pendingPromotionMoves = matchingMoves) }
            } else {
                submitMove(matchingMoves.first())
            }
            return
        }

        val piece = state.gameState.board.pieceAt(square)
        if (piece != null && piece.color == state.myColor && piece.color == state.gameState.activeColor) {
            if (state.selectedSquare == square) {
                _uiState.update { it.copy(selectedSquare = null, legalMovesForSelected = emptyList()) }
            } else {
                val legal = ChessRulesEngine.legalMovesForSquare(state.gameState, square)
                _uiState.update { it.copy(selectedSquare = square, legalMovesForSelected = legal) }
            }
        } else {
            _uiState.update { it.copy(selectedSquare = null, legalMovesForSelected = emptyList()) }
        }
    }

    fun onPromotionSelected(pieceType: PieceType) {
        val state = _uiState.value
        val move = state.pendingPromotionMoves.firstOrNull { it.promotion == pieceType }
        _uiState.update { it.copy(pendingPromotionMoves = emptyList()) }
        if (move != null && state.gameState.activeColor == state.myColor && move.piece.color == state.myColor) {
            submitMove(move)
        }
    }

    fun dismissPromotionDialog() {
        _uiState.update { it.copy(pendingPromotionMoves = emptyList()) }
    }

    fun resignMatch() {
        aiOpponentJob?.cancel()
        val state = _uiState.value
        if (state.isMatchOver) return
        voiceChatManager.leaveRoom()
        val winner = state.myColor.opposite()
        val isPrivate = state.session?.isPrivateRoom ?: activeIsPrivateRoom
        viewModelScope.launch {
            onlineMatchRepo.finishMatch(
                roomCode = state.roomCode,
                winnerColor = winner.name,
                endReason = "RESIGNATION",
                isPrivateRoom = isPrivate
            )
        }
    }

    fun leaveAndResignIfActive(onComplete: () -> Unit) {
        roomJob?.cancel()
        heartbeatJob?.cancel()
        clockJob?.cancel()
        graceCountdownJob?.cancel()
        aiOpponentJob?.cancel()
        val state = _uiState.value
        val isPrivate = state.session?.isPrivateRoom ?: activeIsPrivateRoom
        activeRoomCode = ""
        voiceSessionBound = false
        voiceChatManager.leaveRoom()

        if (state.isMatchOver) {
            onComplete()
            return
        }

        viewModelScope.launch {
            if (state.session?.phase == OnlineRoomPhase.ACTIVE) {
                val winner = state.myColor.opposite()
                onlineMatchRepo.finishMatch(
                    roomCode = state.roomCode,
                    winnerColor = winner.name,
                    endReason = "RESIGNATION",
                    isPrivateRoom = isPrivate
                )
            } else if (
                state.session?.phase == OnlineRoomPhase.WAITING &&
                state.myColor == PieceColor.WHITE &&
                state.session.blackUid.isBlank() &&
                state.roomCode.isNotBlank()
            ) {
                onlineMatchRepo.finishMatch(
                    roomCode = state.roomCode,
                    winnerColor = null,
                    endReason = "CANCELED",
                    isPrivateRoom = isPrivate
                )
            } else if (state.roomCode.isNotBlank()) {
                onlineMatchRepo.updatePresence(
                    roomCode = state.roomCode,
                    color = state.myColor,
                    connected = false,
                    isPrivateRoom = isPrivate
                )
            }
            onComplete()
        }
    }

    fun acknowledgeEloDelta(delta: Int) {
        _uiState.update { it.copy(lastRecordedEloDelta = delta) }
        _completedEvent.value = null
    }

    private fun submitMove(move: ChessMove) {
        val state = _uiState.value
        val session = state.session ?: return
        if (state.isMatchOver || state.gameState.activeColor != state.myColor || move.piece.color != state.myColor) {
            return
        }
        val after = ChessRulesEngine.applyMove(state.gameState, move)
        val uci = UciMoveCodec.encode(move)
        val updatedUcis = session.moveUciList + uci
        val timeControl = TimeControl.fromId(session.timeControlId)
        val incrementMs = timeControl.incrementSeconds * 1_000L

        val nextWhiteTime = if (state.gameState.activeColor == PieceColor.WHITE) {
            state.whiteTimeMillis + incrementMs
        } else {
            state.whiteTimeMillis
        }
        val nextBlackTime = if (state.gameState.activeColor == PieceColor.BLACK) {
            state.blackTimeMillis + incrementMs
        } else {
            state.blackTimeMillis
        }

        // Play synthesized chess sound immediately for zero-latency tactile feel
        ChessSoundEngine.playForMoveTransition(
            move = move,
            resultingStatus = after.status,
            playerSide = state.myColor,
            soundEnabled = soundEnabledSnapshot
        )
        lastObservedMoveCount = updatedUcis.size

        _uiState.update {
            it.copy(
                gameState = after,
                selectedSquare = null,
                legalMovesForSelected = emptyList(),
                pendingPromotionMoves = emptyList(),
                whiteTimeMillis = nextWhiteTime,
                blackTimeMillis = nextBlackTime,
                isMatchOver = after.status.isGameOver
            )
        }

        val endReason = when {
            after.status.isDraw -> "DRAW"
            after.status == GameStatus.CHECKMATE_WHITE_WINS || after.status == GameStatus.CHECKMATE_BLACK_WINS -> "CHECKMATE"
            else -> null
        }

        viewModelScope.launch {
            onlineMatchRepo.submitMove(
                roomCode = state.roomCode,
                updatedMoveUciList = updatedUcis,
                whiteTimeMillis = nextWhiteTime,
                blackTimeMillis = nextBlackTime,
                winnerColor = after.status.winner?.name,
                endReason = endReason,
                isPrivateRoom = session.isPrivateRoom || activeIsPrivateRoom
            )
        }
    }

    private fun observeRoomUpdates(roomCode: String, myColor: PieceColor, isPrivateRoom: Boolean) {
        roomJob?.cancel()
        roomJob = viewModelScope.launch {
            onlineMatchRepo.observeRoom(roomCode, isPrivateRoom = isPrivateRoom).collect { session ->
                if (session == null) return@collect

                val currentPly = _uiState.value.gameState.moveHistory.size
                if (session.moveUciList.size < currentPly &&
                    session.phase != OnlineRoomPhase.FINISHED &&
                    !session.isAiFallback
                ) {
                    return@collect
                }

                val replayed = UciMoveCodec.replay(session.moveUciList)
                if (session.moveUciList.size > lastObservedMoveCount) {
                    val lastMove = replayed.lastMove
                    if (lastMove != null) {
                        ChessSoundEngine.playForMoveTransition(
                            move = lastMove,
                            resultingStatus = replayed.status,
                            playerSide = myColor,
                            soundEnabled = soundEnabledSnapshot
                        )
                    }
                    lastObservedMoveCount = session.moveUciList.size
                }

                val isFinished = session.phase == OnlineRoomPhase.FINISHED || replayed.status.isGameOver
                val summaryOverride = buildEndSummary(session, replayed.status)

                _uiState.update { current ->
                    current.copy(
                        session = session,
                        gameState = replayed,
                        whiteTimeMillis = session.whiteTimeMillis,
                        blackTimeMillis = session.blackTimeMillis,
                        isReconnecting = session.isFromCache && session.isCloudBacked,
                        matchEndSummaryOverride = summaryOverride,
                        isMatchOver = isFinished
                    )
                }

                if (!isFinished && !session.isAiFallback) {
                    voiceChatManager.setRoomWaitingForOpponent(session.phase == OnlineRoomPhase.WAITING)
                }

                if (!voiceSessionBound && !isFinished) {
                    voiceSessionBound = true
                    if (session.isAiFallback) {
                        voiceChatManager.enterBotMatchMode()
                    } else {
                        val uid = onlineMatchRepo.resolvePlayerId(activePreferences)
                        voiceChatManager.joinRoom(
                            roomCode = session.roomCode,
                            userId = uid,
                            isCaller = myColor == PieceColor.WHITE,
                            isPrivateRoom = session.isPrivateRoom || isPrivateRoom,
                            hasAudioPermission = lastKnownAudioPermission,
                            waitingForOpponent = session.phase == OnlineRoomPhase.WAITING
                        )
                    }
                }

                evaluateOpponentConnection(session, myColor, isFinished)

                if (isFinished) {
                    aiOpponentJob?.cancel()
                    graceCountdownJob?.cancel()
                    clockJob?.cancel()
                    voiceChatManager.leaveRoom()
                    emitCompletionIfNeeded(session, replayed.status, myColor)
                } else if (session.isAiFallback && session.phase == OnlineRoomPhase.ACTIVE && replayed.activeColor != myColor) {
                    scheduleAiFallbackMove(session, replayed)
                }
            }
        }
    }

    private fun scheduleAiFallbackMove(session: OnlineMatchSession, currentGameState: ChessGameState) {
        if (aiOpponentJob?.isActive == true) return
        val difficulty = AiDifficulty.fromId(session.aiDifficultyId)
        val expectedMoveCount = session.moveUciList.size

        aiOpponentJob = viewModelScope.launch {
            // Natural, human-like timed bot move (1.5 to 3.0 seconds)
            val thinkDelayMs = Random.nextLong(1_500L, 3_000L)
            delay(thinkDelayMs)
            val latestState = _uiState.value
            val latestSession = latestState.session ?: return@launch
            if (latestState.isMatchOver || latestSession.moveUciList.size != expectedMoveCount) return@launch

            val chosenMove = withContext(Dispatchers.Default) {
                ChessAiEngine.chooseBestMove(currentGameState, difficulty)
            } ?: return@launch

            val after = ChessRulesEngine.applyMove(currentGameState, chosenMove)
            val uci = UciMoveCodec.encode(chosenMove)
            val updatedUcis = latestSession.moveUciList + uci
            val timeControl = TimeControl.fromId(latestSession.timeControlId)
            val incrementMs = timeControl.incrementSeconds * 1_000L

            val nextWhiteTime = if (currentGameState.activeColor == PieceColor.WHITE) {
                (latestState.whiteTimeMillis - thinkDelayMs + incrementMs).coerceAtLeast(1_000L)
            } else {
                latestState.whiteTimeMillis
            }
            val nextBlackTime = if (currentGameState.activeColor == PieceColor.BLACK) {
                (latestState.blackTimeMillis - thinkDelayMs + incrementMs).coerceAtLeast(1_000L)
            } else {
                latestState.blackTimeMillis
            }

            val endReason = when {
                after.status.isDraw -> "DRAW"
                after.status == GameStatus.CHECKMATE_WHITE_WINS || after.status == GameStatus.CHECKMATE_BLACK_WINS -> "CHECKMATE"
                else -> null
            }

            onlineMatchRepo.submitMove(
                roomCode = latestSession.roomCode,
                updatedMoveUciList = updatedUcis,
                whiteTimeMillis = nextWhiteTime,
                blackTimeMillis = nextBlackTime,
                winnerColor = after.status.winner?.name,
                endReason = endReason,
                isPrivateRoom = latestSession.isPrivateRoom || activeIsPrivateRoom
            )
        }
    }

    private fun evaluateOpponentConnection(
        session: OnlineMatchSession,
        myColor: PieceColor,
        isFinished: Boolean
    ) {
        if (isFinished || session.phase != OnlineRoomPhase.ACTIVE || session.isAiFallback) {
            graceCountdownJob?.cancel()
            _uiState.update { it.copy(opponentDisconnectCountdownSec = null) }
            return
        }

        val opponentConnected = if (myColor == PieceColor.WHITE) session.blackConnected else session.whiteConnected
        val opponentLastSeen = if (myColor == PieceColor.WHITE) session.blackLastSeenMs else session.whiteLastSeenMs
        val isStale = session.isCloudBacked && opponentLastSeen > 0L &&
            (System.currentTimeMillis() - opponentLastSeen) > OPPONENT_STALE_THRESHOLD_MS

        if (!opponentConnected || isStale) {
            if (graceCountdownJob?.isActive != true) {
                startOpponentGraceCountdown(session.roomCode, myColor)
            }
        } else {
            graceCountdownJob?.cancel()
            _uiState.update { it.copy(opponentDisconnectCountdownSec = null) }
        }
    }

    private fun startOpponentGraceCountdown(roomCode: String, myColor: PieceColor) {
        graceCountdownJob?.cancel()
        graceCountdownJob = viewModelScope.launch {
            for (remaining in DISCONNECT_GRACE_SECONDS downTo 1) {
                if (_uiState.value.isMatchOver) return@launch
                _uiState.update { it.copy(opponentDisconnectCountdownSec = remaining) }
                delay(1_000L)
            }
            if (!_uiState.value.isMatchOver) {
                _uiState.update { it.copy(opponentDisconnectCountdownSec = 0) }
                val isPrivate = _uiState.value.session?.isPrivateRoom ?: activeIsPrivateRoom
                onlineMatchRepo.finishMatch(
                    roomCode = roomCode,
                    winnerColor = myColor.name,
                    endReason = "ABANDONMENT",
                    isPrivateRoom = isPrivate
                )
            }
        }
    }

    private fun startHeartbeatLoop(roomCode: String, myColor: PieceColor, isPrivateRoom: Boolean) {
        heartbeatJob?.cancel()
        heartbeatJob = viewModelScope.launch {
            while (true) {
                if (_uiState.value.isMatchOver) break
                onlineMatchRepo.updatePresence(
                    roomCode = roomCode,
                    color = myColor,
                    connected = true,
                    isPrivateRoom = isPrivateRoom
                )
                val session = _uiState.value.session
                if (session != null) {
                    evaluateOpponentConnection(session, myColor, _uiState.value.isMatchOver)
                }
                delay(HEARTBEAT_INTERVAL_MS)
            }
        }
    }

    private fun startClockLoop() {
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            while (true) {
                delay(500L)
                val state = _uiState.value
                val session = state.session ?: continue
                if (state.isMatchOver || session.phase != OnlineRoomPhase.ACTIVE || state.gameState.moveHistory.isEmpty()) {
                    continue
                }
                val isPrivate = session.isPrivateRoom || activeIsPrivateRoom
                if (state.gameState.activeColor == PieceColor.WHITE) {
                    val next = (state.whiteTimeMillis - 500L).coerceAtLeast(0L)
                    _uiState.update { it.copy(whiteTimeMillis = next) }
                    if (next == 0L && state.myColor == PieceColor.WHITE) {
                        onlineMatchRepo.finishMatch(state.roomCode, PieceColor.BLACK.name, "TIMEOUT", isPrivateRoom = isPrivate)
                    }
                } else {
                    val next = (state.blackTimeMillis - 500L).coerceAtLeast(0L)
                    _uiState.update { it.copy(blackTimeMillis = next) }
                    if (next == 0L && state.myColor == PieceColor.BLACK) {
                        onlineMatchRepo.finishMatch(state.roomCode, PieceColor.WHITE.name, "TIMEOUT", isPrivateRoom = isPrivate)
                    }
                }
            }
        }
    }

    private fun buildEndSummary(session: OnlineMatchSession, status: GameStatus): String? {
        if (session.phase != OnlineRoomPhase.FINISHED && !status.isGameOver) return null
        val winnerLabel = when (session.winnerColor) {
            PieceColor.WHITE.name -> "White Wins"
            PieceColor.BLACK.name -> "Black Wins"
            else -> null
        }
        return when (session.endReason) {
            "ABANDONMENT" -> "Opponent Abandoned — ${winnerLabel ?: "Victory"}"
            "RESIGNATION" -> "Match Resigned — ${winnerLabel ?: "Game Over"}"
            "TIMEOUT" -> "Time Out — ${winnerLabel ?: "Game Over"}"
            "DRAW" -> status.displaySummary()
            else -> if (status.isGameOver) status.displaySummary() else winnerLabel
        }
    }

    private fun emitCompletionIfNeeded(
        session: OnlineMatchSession,
        status: GameStatus,
        myColor: PieceColor
    ) {
        if (resultRecorded) return
        resultRecorded = true

        val winnerColor = session.winnerColor?.let { runCatching { PieceColor.valueOf(it) }.getOrNull() }
            ?: status.winner
        val isDraw = session.endReason == "DRAW" || status.isDraw || winnerColor == null
        val outcome = when {
            isDraw -> MatchOutcome.DRAW
            winnerColor == myColor -> MatchOutcome.WIN
            else -> MatchOutcome.LOSS
        }

        ChessSoundEngine.playGameOver(
            isVictory = outcome == MatchOutcome.WIN,
            isDraw = outcome == MatchOutcome.DRAW,
            soundEnabled = soundEnabledSnapshot
        )

        val opponentName = if (myColor == PieceColor.WHITE) session.blackName else session.whiteName
        val opponentElo = if (myColor == PieceColor.WHITE) session.blackElo else session.whiteElo

        _completedEvent.value = OnlineMatchCompletedEvent(
            roomCode = session.roomCode,
            outcome = outcome,
            opponentElo = opponentElo,
            opponentLabel = opponentName
        )
    }

    private fun registerNetworkObserver() {
        if (networkCallbackRegistered) return
        val cm = connectivityManager ?: return
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, networkCallback)
            networkCallbackRegistered = true
        }
    }

    override fun onCleared() {
        super.onCleared()
        roomJob?.cancel()
        heartbeatJob?.cancel()
        clockJob?.cancel()
        graceCountdownJob?.cancel()
        aiOpponentJob?.cancel()
        if (networkCallbackRegistered) {
            runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
            networkCallbackRegistered = false
        }
        voiceChatManager.leaveRoom()
    }
}
