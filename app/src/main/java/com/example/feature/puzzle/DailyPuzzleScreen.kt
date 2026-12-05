package com.example.feature.puzzle

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.chess.engine.ChessMove
import com.example.core.chess.engine.ChessRulesEngine
import com.example.core.chess.model.Square
import com.example.core.chess.puzzles.ChessPuzzle
import com.example.core.chess.puzzles.PuzzleCatalog
import com.example.data.preferences.PuzzleRewardResult
import com.example.data.preferences.UserPreferences
import com.example.ui.components.ChessBoardView
import com.example.ui.components.PillTone
import com.example.ui.components.RoyalCoinIcon
import com.example.ui.components.RoyalCoinsBadge
import com.example.ui.components.RoyalSubScreenTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalError
import com.example.ui.theme.RoyalErrorContainer
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalGoldDeep
import com.example.ui.theme.RoyalInk
import com.example.ui.theme.RoyalSuccess
import com.example.ui.theme.RoyalSuccessContainer

private enum class PuzzleFeedback {
    NONE,
    WRONG_TRY_AGAIN,
    SOLVED
}

@Composable
fun DailyPuzzleScreen(
    preferences: UserPreferences,
    onPuzzleSolved: (String, (PuzzleRewardResult) -> Unit) -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val puzzles = remember { PuzzleCatalog.puzzles }
    var puzzleIndex by rememberSaveable { mutableIntStateOf(0) }
    val currentPuzzle = puzzles[puzzleIndex]

    var gameState by remember(puzzleIndex) { mutableStateOf(currentPuzzle.initialState) }
    var selectedSquare by remember(puzzleIndex) { mutableStateOf<Square?>(null) }
    var legalMoves by remember(puzzleIndex) { mutableStateOf<List<ChessMove>>(emptyList()) }
    var showHint by remember(puzzleIndex) { mutableStateOf(false) }
    var feedback by remember(puzzleIndex) { mutableStateOf(PuzzleFeedback.NONE) }
    var lastReward by remember(puzzleIndex) { mutableStateOf<PuzzleRewardResult?>(null) }

    val alreadySolvedInPrefs = currentPuzzle.id in preferences.solvedPuzzleIds
    val isSolvedNow = feedback == PuzzleFeedback.SOLVED

    LaunchedEffect(puzzleIndex) {
        gameState = currentPuzzle.initialState
        selectedSquare = null
        legalMoves = emptyList()
        showHint = false
        feedback = PuzzleFeedback.NONE
        lastReward = null
    }

    fun resetPuzzle() {
        gameState = currentPuzzle.initialState
        selectedSquare = null
        legalMoves = emptyList()
        showHint = false
        feedback = PuzzleFeedback.NONE
        lastReward = null
    }

    fun handleSquareTap(square: Square) {
        if (isSolvedNow) return

        val candidateMoves = legalMoves.filter { it.to == square }
        if (candidateMoves.isNotEmpty()) {
            val chosen = if (currentPuzzle.promotion != null) {
                candidateMoves.firstOrNull { it.promotion == currentPuzzle.promotion } ?: candidateMoves.first()
            } else {
                candidateMoves.first()
            }

            if (chosen.from == currentPuzzle.solutionFrom && chosen.to == currentPuzzle.solutionTo) {
                gameState = ChessRulesEngine.applyMove(gameState, chosen)
                selectedSquare = null
                legalMoves = emptyList()
                feedback = PuzzleFeedback.SOLVED
                onPuzzleSolved(currentPuzzle.id) { reward ->
                    lastReward = reward
                }
            } else {
                selectedSquare = null
                legalMoves = emptyList()
                feedback = PuzzleFeedback.WRONG_TRY_AGAIN
            }
            return
        }

        val piece = gameState.board.pieceAt(square)
        if (piece != null && piece.color == gameState.activeColor) {
            if (selectedSquare == square) {
                selectedSquare = null
                legalMoves = emptyList()
            } else {
                selectedSquare = square
                legalMoves = ChessRulesEngine.legalMovesForSquare(gameState, square)
                if (feedback == PuzzleFeedback.WRONG_TRY_AGAIN) {
                    feedback = PuzzleFeedback.NONE
                }
            }
        } else {
            selectedSquare = null
            legalMoves = emptyList()
        }
    }

    val legalTargets = remember(legalMoves) { legalMoves.map { it.to }.toSet() }
    val scrollState = rememberScrollState()

    Scaffold(
        modifier = modifier.testTag("daily_puzzle_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RoyalSubScreenTopBar(
                title = stringResource(R.string.puzzle_title),
                subtitle = "${preferences.solvedPuzzleIds.size} of ${puzzles.size} Solved • Streak ${preferences.puzzleStreak}",
                onNavigateBack = onNavigateBack,
                actions = {
                    RoyalCoinsBadge(
                        coins = preferences.royalCoins,
                        modifier = Modifier.padding(end = 10.dp),
                        testTag = "puzzle_royal_coins_badge"
                    )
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
                    .verticalScroll(scrollState)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 980.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        PuzzleInteractiveBoardCard(
                            puzzle = currentPuzzle,
                            puzzleNumber = puzzleIndex + 1,
                            totalPuzzles = puzzles.size,
                            alreadySolved = alreadySolvedInPrefs || isSolvedNow,
                            boardState = gameState.board,
                            inCheckSquare = gameState.inCheckSquare,
                            lastMoveFrom = gameState.lastMove?.from,
                            lastMoveTo = gameState.lastMove?.to,
                            selectedSquare = selectedSquare,
                            highlightedSquares = if (preferences.highlightLegalMoves) legalTargets else emptySet(),
                            hintSquare = if (showHint && !isSolvedNow) currentPuzzle.solutionFrom else null,
                            preferences = preferences,
                            onSquareTap = ::handleSquareTap,
                            modifier = Modifier.weight(1.1f)
                        )
                        PuzzleControlPanel(
                            puzzle = currentPuzzle,
                            puzzleIndex = puzzleIndex,
                            totalPuzzles = puzzles.size,
                            feedback = feedback,
                            lastReward = lastReward,
                            showHint = showHint,
                            onToggleHint = { showHint = !showHint },
                            onReset = ::resetPuzzle,
                            onPrevious = { puzzleIndex = (puzzleIndex - 1 + puzzles.size) % puzzles.size },
                            onNext = { puzzleIndex = (puzzleIndex + 1) % puzzles.size },
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 580.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PuzzleInteractiveBoardCard(
                            puzzle = currentPuzzle,
                            puzzleNumber = puzzleIndex + 1,
                            totalPuzzles = puzzles.size,
                            alreadySolved = alreadySolvedInPrefs || isSolvedNow,
                            boardState = gameState.board,
                            inCheckSquare = gameState.inCheckSquare,
                            lastMoveFrom = gameState.lastMove?.from,
                            lastMoveTo = gameState.lastMove?.to,
                            selectedSquare = selectedSquare,
                            highlightedSquares = if (preferences.highlightLegalMoves) legalTargets else emptySet(),
                            hintSquare = if (showHint && !isSolvedNow) currentPuzzle.solutionFrom else null,
                            preferences = preferences,
                            onSquareTap = ::handleSquareTap
                        )
                        PuzzleControlPanel(
                            puzzle = currentPuzzle,
                            puzzleIndex = puzzleIndex,
                            totalPuzzles = puzzles.size,
                            feedback = feedback,
                            lastReward = lastReward,
                            showHint = showHint,
                            onToggleHint = { showHint = !showHint },
                            onReset = ::resetPuzzle,
                            onPrevious = { puzzleIndex = (puzzleIndex - 1 + puzzles.size) % puzzles.size },
                            onNext = { puzzleIndex = (puzzleIndex + 1) % puzzles.size }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun PuzzleInteractiveBoardCard(
    puzzle: ChessPuzzle,
    puzzleNumber: Int,
    totalPuzzles: Int,
    alreadySolved: Boolean,
    boardState: com.example.core.chess.model.BoardState,
    inCheckSquare: Square?,
    lastMoveFrom: Square?,
    lastMoveTo: Square?,
    selectedSquare: Square?,
    highlightedSquares: Set<Square>,
    hintSquare: Square?,
    preferences: UserPreferences,
    onSquareTap: (Square) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.cardBorder),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = "PUZZLE $puzzleNumber / $totalPuzzles • ${puzzle.theme.uppercase()}",
                    tone = PillTone.GOLD
                )
                if (alreadySolved) {
                    StatusPill(text = "SOLVED", tone = PillTone.SKY)
                } else {
                    val rewardCoins = if (preferences.isVipActive) {
                        UserPreferences.DAILY_PUZZLE_COINS * 2
                    } else {
                        UserPreferences.DAILY_PUZZLE_COINS
                    }
                    StatusPill(
                        text = "+$rewardCoins COINS • +${UserPreferences.DAILY_PUZZLE_ELO_BONUS} ELO",
                        tone = PillTone.GOLD
                    )
                }
            }

            Text(
                text = puzzle.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = puzzle.prompt,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ChessBoardView(
                boardState = boardState,
                boardTheme = preferences.boardTheme,
                pieceStyle = preferences.pieceStyle,
                showCoordinates = preferences.showCoordinates,
                selectedSquare = selectedSquare,
                highlightedSquares = highlightedSquares,
                accentSquare = hintSquare,
                lastMoveFrom = lastMoveFrom,
                lastMoveTo = lastMoveTo,
                inCheckSquare = inCheckSquare,
                onSquareClick = onSquareTap
            )
        }
    }
}

@Composable
private fun PuzzleControlPanel(
    puzzle: ChessPuzzle,
    puzzleIndex: Int,
    totalPuzzles: Int,
    feedback: PuzzleFeedback,
    lastReward: PuzzleRewardResult?,
    showHint: Boolean,
    onToggleHint: () -> Unit,
    onReset: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Feedback Banner
        when (feedback) {
            PuzzleFeedback.SOLVED -> {
                val newlyAwardedReward = lastReward?.takeIf { it.newlySolved }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (newlyAwardedReward != null) RoyalGold.copy(alpha = 0.2f) else RoyalSuccessContainer,
                    border = BorderStroke(1.4.dp, if (newlyAwardedReward != null) RoyalGold else RoyalSuccess),
                    modifier = Modifier.testTag("puzzle_solved_reward_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (newlyAwardedReward != null) {
                            RoyalCoinIcon(modifier = Modifier.size(26.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = RoyalSuccess,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (newlyAwardedReward != null) {
                                    if (newlyAwardedReward.isVipDoubled) {
                                        "+${newlyAwardedReward.coinsEarned} Royal Coins Earned! (2x VIP)"
                                    } else {
                                        "+${newlyAwardedReward.coinsEarned} Royal Coins Earned!"
                                    }
                                } else {
                                    "Brilliant Move! Puzzle Solved"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = if (newlyAwardedReward != null) RoyalInk else RoyalSuccess
                            )
                            Text(
                                text = if (newlyAwardedReward != null) {
                                    "+${newlyAwardedReward.eloDelta} ELO Rating • Played ${puzzle.solutionFrom.algebraic} → ${puzzle.solutionTo.algebraic}"
                                } else {
                                    "Played ${puzzle.solutionFrom.algebraic} → ${puzzle.solutionTo.algebraic} • Practice replay (reward already claimed)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            PuzzleFeedback.WRONG_TRY_AGAIN -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = RoyalErrorContainer,
                    border = BorderStroke(1.dp, RoyalError.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "Not the winning tactic — look for a forcing check or checkmate and try again!",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = RoyalError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    )
                }
            }
            PuzzleFeedback.NONE -> Unit
        }

        if (showHint) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = extended.goldContainer,
                border = BorderStroke(1.dp, RoyalGold)
            ) {
                Text(
                    text = "Hint: ${puzzle.hintText}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = extended.onGoldContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                )
            }
        }

        // Action Buttons: Hint + Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onToggleHint,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("puzzle_hint_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (showHint) RoyalGold else RoyalBlue,
                    contentColor = if (showHint) RoyalInk else PureWhite
                )
            ) {
                Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (showHint) "Hide Hint" else "Hint")
            }

            OutlinedButton(
                onClick = onReset,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("puzzle_reset_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reset")
            }
        }

        // Puzzle Switcher: Previous / Next
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extended.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onPrevious,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("puzzle_prev_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Prev")
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = puzzle.difficultyLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Challenge ${puzzleIndex + 1} of $totalPuzzles",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onNext,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("puzzle_next_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = PureWhite),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text("Next")
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
