package com.example.feature.play

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.ads.AdConfig
import com.example.core.ads.RoyalBannerAdSlot
import com.example.core.ads.UnityAdsManager
import com.example.core.chess.engine.AiDifficulty
import com.example.core.chess.engine.GameStatus
import com.example.core.chess.model.BoardTheme
import com.example.core.chess.model.ChessPiece
import com.example.core.chess.model.OfflineOpponentMode
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceStyle
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.PreferredSide
import com.example.core.chess.model.TimeControl
import com.example.data.preferences.MatchOutcome
import com.example.data.preferences.UserPreferences
import com.example.ui.components.BoardAppearanceActionButton
import com.example.ui.components.BoardAppearanceBottomSheet
import com.example.ui.components.ChessBoardView
import com.example.ui.components.ChessPieceVector
import com.example.ui.components.MatchEndOutcomeInfo
import com.example.ui.components.MatchEndResultDialog
import com.example.ui.components.PillTone
import com.example.ui.components.RoyalSubScreenTopBar
import com.example.ui.components.SoundEffectsToggleButton
import com.example.ui.components.StatusPill
import com.example.ui.components.resolveOfflineMatchEndInfo
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalError
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalInk
import com.example.ui.theme.RoyalSuccess
import com.example.ui.theme.SkyBlue

@Composable
fun PlayOfflineScreen(
    preferences: UserPreferences,
    onSelectOfflineMode: (OfflineOpponentMode) -> Unit,
    onSelectPreferredSide: (PreferredSide) -> Unit,
    onSelectAiDifficulty: (AiDifficulty) -> Unit,
    onSelectTimeControl: (TimeControl) -> Unit,
    onSelectBoardTheme: (BoardTheme) -> Unit,
    onSelectPieceStyle: (PieceStyle) -> Unit,
    onOpenVipPass: () -> Unit = {},
    onToggleSound: (Boolean) -> Unit,
    onRecordMatchResult: (MatchOutcome, Int, (Int) -> Unit) -> Unit,
    onNavigateBack: () -> Unit,
    onReturnHome: () -> Unit = onNavigateBack,
    modifier: Modifier = Modifier,
    matchViewModel: PlayOfflineViewModel = viewModel()
) {
    val uiState by matchViewModel.uiState.collectAsStateWithLifecycle()
    val completedEvent by matchViewModel.completedMatchEvent.collectAsStateWithLifecycle()

    var showSetupSheet by rememberSaveable { mutableStateOf(false) }
    var showAppearanceSheet by rememberSaveable { mutableStateOf(false) }
    var showResignDialog by rememberSaveable { mutableStateOf(false) }
    var showLeaveMatchDialog by rememberSaveable { mutableStateOf(false) }
    var dismissedResultForGameId by rememberSaveable { mutableStateOf(-1) }

    LaunchedEffect(uiState.gameState.status.isGameOver) {
        if (uiState.gameState.status.isGameOver) {
            showLeaveMatchDialog = false
            showResignDialog = false
        }
    }

    LaunchedEffect(Unit) {
        matchViewModel.syncInitialConfig(
            mode = preferences.offlineMode,
            difficulty = preferences.aiDifficulty,
            preferredSide = preferences.preferredSide,
            timeControl = preferences.defaultTimeControl
        )
    }

    LaunchedEffect(preferences.soundEnabled) {
        matchViewModel.updateSoundEnabled(preferences.soundEnabled)
    }

    val context = LocalContext.current
    val hostActivity = remember(context) { context.findHostingActivity() }

    val isActiveMatchInProgress = uiState.gameState.moveHistory.isNotEmpty() && !uiState.gameState.status.isGameOver
    BackHandler(enabled = isActiveMatchInProgress) {
        showLeaveMatchDialog = true
    }

    fun exitHomeWithOptionalInterstitial() {
        if (uiState.gameState.status.isGameOver) {
            UnityAdsManager.showPostMatchInterstitial(hostActivity) {
                onReturnHome()
            }
        } else {
            onNavigateBack()
        }
    }

    fun handleNavigateBack() {
        if (isActiveMatchInProgress) {
            showLeaveMatchDialog = true
        } else {
            exitHomeWithOptionalInterstitial()
        }
    }

    LaunchedEffect(completedEvent) {
        val event = completedEvent ?: return@LaunchedEffect
        onRecordMatchResult(event.outcome, event.opponentElo) { delta ->
            matchViewModel.acknowledgeEloDelta(event.gameId, delta)
        }
    }

    // Strictly static orientation: Black at top, White at bottom
    val topColor = PieceColor.BLACK
    val bottomColor = PieceColor.WHITE

    fun playerLabel(color: PieceColor): String {
        return if (uiState.mode == OfflineOpponentMode.ENGINE) {
            if (color == uiState.humanSide) {
                preferences.displayName
            } else {
                "Royal AI (${uiState.aiDifficulty.label})"
            }
        } else {
            if (color == PieceColor.WHITE) "${preferences.displayName} (White)" else "Player 2 (Black)"
        }
    }

    fun capturedBy(color: PieceColor): List<ChessPiece> =
        if (color == PieceColor.WHITE) uiState.gameState.capturedByWhite else uiState.gameState.capturedByBlack

    fun materialBonus(color: PieceColor): Int {
        val adv = uiState.gameState.materialAdvantageWhite
        return if (color == PieceColor.WHITE) adv.coerceAtLeast(0) else (-adv).coerceAtLeast(0)
    }

    fun clockMillis(color: PieceColor): Long =
        if (color == PieceColor.WHITE) uiState.whiteTimeMillis else uiState.blackTimeMillis

    val subtitleText = if (uiState.mode == OfflineOpponentMode.ENGINE) {
        "vs AI • ${uiState.aiDifficulty.label} • ${if (uiState.useClock) uiState.timeControl.label else "Untimed"}"
    } else {
        "Pass & Play • ${if (uiState.useClock) uiState.timeControl.label else "Untimed"}"
    }

    val matchEndInfo: MatchEndOutcomeInfo? = if (uiState.gameState.status.isGameOver) {
        resolveOfflineMatchEndInfo(
            status = uiState.gameState.status,
            mode = uiState.mode,
            humanSide = uiState.humanSide,
            humanName = preferences.displayName,
            aiDifficultyLabel = uiState.aiDifficulty.label
        )
    } else {
        null
    }

    Scaffold(
        modifier = modifier.testTag("play_offline_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RoyalSubScreenTopBar(
                title = stringResource(R.string.offline_title),
                subtitle = subtitleText,
                onNavigateBack = ::handleNavigateBack,
                centerTitle = false,
                actions = {
                    BoardAppearanceActionButton(
                        onClick = { showAppearanceSheet = true },
                        testTag = "offline_appearance_button"
                    )
                    SoundEffectsToggleButton(
                        soundEnabled = preferences.soundEnabled,
                        onToggle = onToggleSound,
                        testTag = "offline_sound_toggle_button"
                    )
                    IconButton(
                        onClick = { showSetupSheet = !showSetupSheet },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("offline_toggle_setup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Match Setup",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 740.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(visible = showSetupSheet) {
                    MatchSetupPanel(
                        preferences = preferences,
                        useClock = uiState.useClock,
                        onSelectMode = { mode ->
                            onSelectOfflineMode(mode)
                            matchViewModel.startNewGame(
                                mode = mode,
                                difficulty = preferences.aiDifficulty,
                                preferredSide = preferences.preferredSide,
                                timeControl = preferences.defaultTimeControl,
                                useClock = uiState.useClock
                            )
                        },
                        onSelectDifficulty = { diff ->
                            onSelectAiDifficulty(diff)
                            matchViewModel.startNewGame(
                                mode = preferences.offlineMode,
                                difficulty = diff,
                                preferredSide = preferences.preferredSide,
                                timeControl = preferences.defaultTimeControl,
                                useClock = uiState.useClock
                            )
                        },
                        onSelectSide = { side ->
                            onSelectPreferredSide(side)
                            matchViewModel.startNewGame(
                                mode = preferences.offlineMode,
                                difficulty = preferences.aiDifficulty,
                                preferredSide = side,
                                timeControl = preferences.defaultTimeControl,
                                useClock = uiState.useClock
                            )
                        },
                        onSelectTimeControl = { tc ->
                            onSelectTimeControl(tc)
                            matchViewModel.startNewGame(
                                mode = preferences.offlineMode,
                                difficulty = preferences.aiDifficulty,
                                preferredSide = preferences.preferredSide,
                                timeControl = tc,
                                useClock = uiState.useClock
                            )
                        },
                        onToggleClock = matchViewModel::setClockEnabled,
                        onClose = { showSetupSheet = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 980.dp)
                            .padding(bottom = 14.dp)
                    )
                }

                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 1020.dp),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1.1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PlayerMatchBanner(
                                name = playerLabel(topColor),
                                pieceColor = topColor,
                                isActiveTurn = uiState.gameState.activeColor == topColor && !uiState.gameState.status.isGameOver,
                                isAiThinking = uiState.isAiThinking && topColor != uiState.humanSide && uiState.mode == OfflineOpponentMode.ENGINE,
                                capturedPieces = capturedBy(topColor),
                                materialBonus = materialBonus(topColor),
                                timeMillis = clockMillis(topColor),
                                showClock = uiState.useClock
                            )

                            ChessBoardView(
                                boardState = uiState.gameState.board,
                                boardTheme = preferences.boardTheme,
                                pieceStyle = preferences.pieceStyle,
                                showCoordinates = preferences.showCoordinates,
                                selectedSquare = uiState.selectedSquare,
                                highlightedSquares = if (preferences.highlightLegalMoves) uiState.legalTargetSquares else emptySet(),
                                lastMoveFrom = uiState.gameState.lastMove?.from,
                                lastMoveTo = uiState.gameState.lastMove?.to,
                                inCheckSquare = uiState.gameState.inCheckSquare,
                                onSquareClick = matchViewModel::onSquareTapped
                            )

                            PlayerMatchBanner(
                                name = playerLabel(bottomColor),
                                pieceColor = bottomColor,
                                isActiveTurn = uiState.gameState.activeColor == bottomColor && !uiState.gameState.status.isGameOver,
                                isAiThinking = uiState.isAiThinking && bottomColor != uiState.humanSide && uiState.mode == OfflineOpponentMode.ENGINE,
                                capturedPieces = capturedBy(bottomColor),
                                materialBonus = materialBonus(bottomColor),
                                timeMillis = clockMillis(bottomColor),
                                showClock = uiState.useClock
                            )
                        }

                        Column(
                            modifier = Modifier.weight(0.9f),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            MatchStatusBanner(
                                status = uiState.gameState.status,
                                activeColor = uiState.gameState.activeColor,
                                matchEndInfo = matchEndInfo,
                                eloDelta = uiState.lastRecordedEloDelta,
                                isVipAdFree = preferences.isVipActive,
                                onPlayAgain = {
                                    matchViewModel.startNewGame(
                                        mode = preferences.offlineMode,
                                        difficulty = preferences.aiDifficulty,
                                        preferredSide = preferences.preferredSide,
                                        timeControl = preferences.defaultTimeControl,
                                        useClock = uiState.useClock
                                    )
                                },
                                onReturnHome = ::exitHomeWithOptionalInterstitial,
                                onOpenResultSummary = { dismissedResultForGameId = -1 }
                            )

                            MatchActionControls(
                                canUndo = uiState.canUndo,
                                isGameOver = uiState.gameState.status.isGameOver,
                                onUndo = matchViewModel::undoMove,
                                onNewGame = {
                                    matchViewModel.startNewGame(
                                        mode = preferences.offlineMode,
                                        difficulty = preferences.aiDifficulty,
                                        preferredSide = preferences.preferredSide,
                                        timeControl = preferences.defaultTimeControl,
                                        useClock = uiState.useClock
                                    )
                                },
                                onResign = { showResignDialog = true }
                            )

                            MoveHistoryCard(moves = uiState.gameState.moveHistory.map { it.san })
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MatchStatusBanner(
                            status = uiState.gameState.status,
                            activeColor = uiState.gameState.activeColor,
                            matchEndInfo = matchEndInfo,
                            eloDelta = uiState.lastRecordedEloDelta,
                            isVipAdFree = preferences.isVipActive,
                            onPlayAgain = {
                                matchViewModel.startNewGame(
                                    mode = preferences.offlineMode,
                                    difficulty = preferences.aiDifficulty,
                                    preferredSide = preferences.preferredSide,
                                    timeControl = preferences.defaultTimeControl,
                                    useClock = uiState.useClock
                                )
                            },
                            onReturnHome = ::exitHomeWithOptionalInterstitial,
                            onOpenResultSummary = { dismissedResultForGameId = -1 }
                        )

                        PlayerMatchBanner(
                            name = playerLabel(topColor),
                            pieceColor = topColor,
                            isActiveTurn = uiState.gameState.activeColor == topColor && !uiState.gameState.status.isGameOver,
                            isAiThinking = uiState.isAiThinking && topColor != uiState.humanSide && uiState.mode == OfflineOpponentMode.ENGINE,
                            capturedPieces = capturedBy(topColor),
                            materialBonus = materialBonus(topColor),
                            timeMillis = clockMillis(topColor),
                            showClock = uiState.useClock
                        )

                        ChessBoardView(
                            boardState = uiState.gameState.board,
                            boardTheme = preferences.boardTheme,
                            pieceStyle = preferences.pieceStyle,
                            showCoordinates = preferences.showCoordinates,
                            selectedSquare = uiState.selectedSquare,
                            highlightedSquares = if (preferences.highlightLegalMoves) uiState.legalTargetSquares else emptySet(),
                            lastMoveFrom = uiState.gameState.lastMove?.from,
                            lastMoveTo = uiState.gameState.lastMove?.to,
                            inCheckSquare = uiState.gameState.inCheckSquare,
                            onSquareClick = matchViewModel::onSquareTapped
                        )

                        PlayerMatchBanner(
                            name = playerLabel(bottomColor),
                            pieceColor = bottomColor,
                            isActiveTurn = uiState.gameState.activeColor == bottomColor && !uiState.gameState.status.isGameOver,
                            isAiThinking = uiState.isAiThinking && bottomColor != uiState.humanSide && uiState.mode == OfflineOpponentMode.ENGINE,
                            capturedPieces = capturedBy(bottomColor),
                            materialBonus = materialBonus(bottomColor),
                            timeMillis = clockMillis(bottomColor),
                            showClock = uiState.useClock
                        )

                        MatchActionControls(
                            canUndo = uiState.canUndo,
                            isGameOver = uiState.gameState.status.isGameOver,
                            onUndo = matchViewModel::undoMove,
                            onNewGame = {
                                matchViewModel.startNewGame(
                                    mode = preferences.offlineMode,
                                    difficulty = preferences.aiDifficulty,
                                    preferredSide = preferences.preferredSide,
                                    timeControl = preferences.defaultTimeControl,
                                    useClock = uiState.useClock
                                )
                            },
                            onResign = { showResignDialog = true }
                        )

                        MoveHistoryCard(moves = uiState.gameState.moveHistory.map { it.san })
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Pawn Promotion Picker Dialog
    if (uiState.pendingPromotionMoves.isNotEmpty()) {
        val color = uiState.pendingPromotionMoves.first().piece.color
        AlertDialog(
            onDismissRequest = matchViewModel::dismissPromotionDialog,
            title = {
                Text(
                    text = "Promote Pawn",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(
                        PieceType.QUEEN,
                        PieceType.ROOK,
                        PieceType.BISHOP,
                        PieceType.KNIGHT
                    ).forEach { promoType ->
                        Surface(
                            onClick = { matchViewModel.onPromotionSelected(promoType) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, RoyalBlue),
                            modifier = Modifier
                                .size(62.dp)
                                .testTag("promote_${promoType.name.lowercase()}")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(4.dp)
                            ) {
                                ChessPieceVector(
                                    type = promoType,
                                    color = color,
                                    pieceStyle = preferences.pieceStyle,
                                    modifier = Modifier.size(38.dp)
                                )
                                Text(
                                    text = promoType.displayName.take(1),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RoyalBlue
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = matchViewModel::dismissPromotionDialog) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showLeaveMatchDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveMatchDialog = false },
            title = { Text("Leave Match?") },
            text = { Text("Leaving an active match will end your current game in progress. Are you sure you want to exit?") },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveMatchDialog = false
                        onNavigateBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalError),
                    modifier = Modifier.testTag("offline_confirm_leave_button")
                ) {
                    Text("Leave Match")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveMatchDialog = false }) {
                    Text("Keep Playing")
                }
            }
        )
    }

    if (showResignDialog) {
        AlertDialog(
            onDismissRequest = { showResignDialog = false },
            title = { Text("Resign Match?") },
            text = { Text("Concede this game and record the result to your match history?") },
            confirmButton = {
                Button(
                    onClick = {
                        showResignDialog = false
                        matchViewModel.resignCurrentGame()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalError),
                    modifier = Modifier.testTag("confirm_resign_button")
                ) {
                    Text("Resign")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResignDialog = false }) {
                    Text("Keep Playing")
                }
            }
        )
    }

    if (showAppearanceSheet) {
        BoardAppearanceBottomSheet(
            preferences = preferences,
            onSelectBoardTheme = onSelectBoardTheme,
            onSelectPieceStyle = onSelectPieceStyle,
            onOpenVipPass = {
                showAppearanceSheet = false
                onOpenVipPass()
            },
            onDismiss = { showAppearanceSheet = false }
        )
    }

    if (uiState.gameState.status.isGameOver && matchEndInfo != null && dismissedResultForGameId != uiState.gameId) {
        MatchEndResultDialog(
            outcomeInfo = matchEndInfo,
            eloDelta = uiState.lastRecordedEloDelta,
            onGoToHome = ::exitHomeWithOptionalInterstitial,
            onRematch = {
                dismissedResultForGameId = uiState.gameId
                matchViewModel.startNewGame(
                    mode = preferences.offlineMode,
                    difficulty = preferences.aiDifficulty,
                    preferredSide = preferences.preferredSide,
                    timeControl = preferences.defaultTimeControl,
                    useClock = uiState.useClock
                )
            },
            onDismissToBoard = { dismissedResultForGameId = uiState.gameId },
            dialogTestTag = "offline_match_end_dialog",
            goHomeTestTag = "offline_match_end_go_home_button",
            rematchTestTag = "offline_match_end_rematch_button",
            viewBoardTestTag = "offline_match_end_view_board_button"
        )
    }
}

@Composable
private fun PlayerMatchBanner(
    name: String,
    pieceColor: PieceColor,
    isActiveTurn: Boolean,
    isAiThinking: Boolean,
    capturedPieces: List<ChessPiece>,
    materialBonus: Int,
    timeMillis: Long,
    showClock: Boolean
) {
    val extended = RoyalChessThemeTokens.extendedColors

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (isActiveTurn) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isActiveTurn) 1.5.dp else 1.dp,
            color = if (isActiveTurn) RoyalBlue else extended.cardBorder
        ),
        shadowElevation = if (isActiveTurn) 3.dp else 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (pieceColor == PieceColor.WHITE) PureWhite else RoyalInk)
                        .padding(1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (pieceColor == PieceColor.WHITE) "♔" else "♚",
                        color = if (pieceColor == PieceColor.WHITE) RoyalInk else RoyalGold,
                        style = MaterialTheme.typography.titleSmall
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isAiThinking) {
                            StatusPill(text = "THINKING", tone = PillTone.SKY)
                        }
                    }

                    val capturedText = buildString {
                        capturedPieces.forEach { append(it.glyph) }
                        if (materialBonus > 0) {
                            if (isNotEmpty()) append(" ")
                            append("+$materialBonus")
                        }
                    }
                    Text(
                        text = capturedText.ifEmpty { if (pieceColor == PieceColor.WHITE) "White" else "Black" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (showClock) {
                val lowTime = timeMillis < 30_000L
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        lowTime && isActiveTurn -> RoyalError
                        isActiveTurn -> RoyalBlue
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = if (isActiveTurn) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = formatClock(timeMillis),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (isActiveTurn) PureWhite else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchStatusBanner(
    status: GameStatus,
    activeColor: PieceColor,
    matchEndInfo: MatchEndOutcomeInfo?,
    eloDelta: Int?,
    isVipAdFree: Boolean,
    onPlayAgain: () -> Unit,
    onReturnHome: () -> Unit,
    onOpenResultSummary: () -> Unit
) {
    val isCheck = status == GameStatus.CHECK
    val isOver = status.isGameOver
    val bgColor = when {
        isOver -> RoyalBlue
        isCheck -> RoyalError.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        isOver -> RoyalGold
        isCheck -> RoyalError
        else -> RoyalChessThemeTokens.extendedColors.cardBorder
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = bgColor,
            border = BorderStroke(1.2.dp, borderColor),
            shadowElevation = if (isOver) 4.dp else 1.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isOver) {
                                matchEndInfo?.let { "${it.headline} — ${it.reason}" } ?: status.displaySummary()
                            } else if (isCheck) {
                                "Check! ${if (activeColor == PieceColor.WHITE) "White" else "Black"} to respond"
                            } else {
                                "${if (activeColor == PieceColor.WHITE) "White" else "Black"} to Move"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = when {
                                isOver -> PureWhite
                                isCheck -> RoyalError
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                        if (isOver && matchEndInfo != null) {
                            Text(
                                text = matchEndInfo.compactSummary(),
                                style = MaterialTheme.typography.bodySmall,
                                color = PureWhite.copy(alpha = 0.9f)
                            )
                        }
                        if (isOver && eloDelta != null) {
                            val sign = if (eloDelta >= 0) "+" else ""
                            Text(
                                text = "Rating Update: $sign$eloDelta ELO",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = RoyalGold
                            )
                        }
                    }

                    if (isOver) {
                        TextButton(
                            onClick = onOpenResultSummary,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Result",
                                color = PureWhite,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }

                if (isOver) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onReturnHome,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalGold,
                                contentColor = RoyalInk
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("offline_return_home_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Go to Home",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        OutlinedButton(
                            onClick = onPlayAgain,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.78f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("offline_play_again_button")
                        ) {
                            Text(
                                text = "Rematch",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }

        // Dedicated Post-Match Banner Ad slot shown ONLY after match completion for non-VIP players
        AnimatedVisibility(visible = isOver && !isVipAdFree) {
            RoyalBannerAdSlot(
                adUnitId = AdConfig.BANNER_POST_MATCH_AD_UNIT_ID,
                testTag = "post_match_banner_ad",
                isVipAdFree = isVipAdFree
            )
        }
    }
}

private tailrec fun Context.findHostingActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostingActivity()
    else -> null
}

@Composable
private fun MatchActionControls(
    canUndo: Boolean,
    isGameOver: Boolean,
    onUndo: () -> Unit,
    onNewGame: () -> Unit,
    onResign: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onUndo,
            enabled = canUndo,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("offline_undo_button"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 6.dp)
        ) {
            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Undo", style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }

        OutlinedButton(
            onClick = onNewGame,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("offline_new_game_button"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 6.dp)
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("New", style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }

        OutlinedButton(
            onClick = onResign,
            enabled = !isGameOver,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("offline_resign_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalError),
            border = BorderStroke(1.dp, if (isGameOver) MaterialTheme.colorScheme.outline else RoyalError.copy(alpha = 0.5f)),
            contentPadding = PaddingValues(horizontal = 6.dp)
        ) {
            Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Resign", style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun MoveHistoryCard(moves: List<String>) {
    val extended = RoyalChessThemeTokens.extendedColors
    val movePairs = moves.chunked(2)

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Move History",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${moves.size} ply",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (movePairs.isEmpty()) {
                Text(
                    text = "Tap any White piece on the board to begin the match.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    movePairs.forEachIndexed { index, pair ->
                        val text = buildString {
                            append("${index + 1}. ")
                            append(pair[0])
                            if (pair.size > 1) {
                                append(" ")
                                append(pair[1])
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchSetupPanel(
    preferences: UserPreferences,
    useClock: Boolean,
    onSelectMode: (OfflineOpponentMode) -> Unit,
    onSelectDifficulty: (AiDifficulty) -> Unit,
    onSelectSide: (PreferredSide) -> Unit,
    onSelectTimeControl: (TimeControl) -> Unit,
    onToggleClock: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors

    Surface(
        modifier = modifier.testTag("offline_setup_panel"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, SkyBlue.copy(alpha = 0.55f)),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Match Configuration",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = RoyalBlue
                )
                TextButton(onClick = onClose) {
                    Text("Done")
                }
            }

            // Mode
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OfflineOpponentMode.entries.forEach { mode ->
                    val selected = preferences.offlineMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectMode(mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("offline_mode_${mode.id}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RoyalBlue,
                            selectedLabelColor = PureWhite
                        )
                    )
                }
            }

            // AI Difficulty + Side when vs AI
            if (preferences.offlineMode == OfflineOpponentMode.ENGINE) {
                Text(
                    text = "AI Difficulty",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiDifficulty.entries.forEach { diff ->
                        val selected = preferences.aiDifficulty == diff
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectDifficulty(diff) },
                            label = { Text(diff.label) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("offline_difficulty_${diff.id}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RoyalBlue,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }

                Text(
                    text = "Play As",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PreferredSide.entries.forEach { side ->
                        val selected = preferences.preferredSide == side
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectSide(side) },
                            label = { Text(side.label) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("offline_side_${side.id}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extended.skyBlueContainer,
                                selectedLabelColor = extended.onSkyBlueContainer
                            )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Enable Game Clock",
                    style = MaterialTheme.typography.titleSmall
                )
                Switch(
                    checked = useClock,
                    onCheckedChange = onToggleClock,
                    modifier = Modifier.testTag("offline_clock_switch")
                )
            }

            if (useClock) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimeControl.entries.forEach { tc ->
                        val selected = preferences.defaultTimeControl == tc
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectTimeControl(tc) },
                            label = { Text("${tc.category} ${tc.label}") },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("offline_tc_${tc.id}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RoyalBlue,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }
            }
        }
    }
}

private fun formatClock(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%02d:%02d".format(minutes, seconds)
}
