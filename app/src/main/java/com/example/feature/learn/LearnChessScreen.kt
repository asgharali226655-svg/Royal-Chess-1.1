package com.example.feature.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.chess.lessons.ChessLesson
import com.example.core.chess.lessons.LessonCatalog
import com.example.core.chess.model.BoardState
import com.example.core.chess.model.ChessGeometry
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.Square
import com.example.data.preferences.LessonRewardResult
import com.example.data.preferences.UserPreferences
import com.example.ui.components.ChessBoardView
import com.example.ui.components.PillTone
import com.example.ui.components.RoyalCoinsBadge
import com.example.ui.components.RoyalSectionHeader
import com.example.ui.components.RoyalSubScreenTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalGoldDeep
import com.example.ui.theme.RoyalInk
import com.example.ui.theme.RoyalSuccess

@Composable
fun LearnChessScreen(
    preferences: UserPreferences,
    onToggleLessonComplete: (String, (LessonRewardResult) -> Unit) -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val lessons = remember { LessonCatalog.lessons }
    var selectedLessonIndex by rememberSaveable { mutableIntStateOf(0) }

    var selectedPiece by remember { mutableStateOf(PieceType.KNIGHT) }
    var pieceSquare by remember { mutableStateOf(Square(3, 3)) }

    val studyBoard = remember(selectedPiece, pieceSquare) {
        BoardState.singlePieceStudy(selectedPiece, pieceSquare)
    }
    val reachableSquares = remember(selectedPiece, pieceSquare) {
        ChessGeometry.reachableSquaresOnEmptyBoard(selectedPiece, pieceSquare)
    }
    val completedCount = preferences.completedLessonIds.count { id -> lessons.any { it.id == id } }

    Scaffold(
        modifier = modifier.testTag("learn_chess_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RoyalSubScreenTopBar(
                title = stringResource(R.string.learn_title),
                subtitle = "$completedCount of ${lessons.size} Lessons Completed",
                onNavigateBack = onNavigateBack,
                actions = {
                    RoyalCoinsBadge(
                        coins = preferences.royalCoins,
                        modifier = Modifier.padding(end = 10.dp),
                        testTag = "learn_royal_coins_badge"
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = RoyalBlue
            ) {
                Tab(
                    selected = selectedTabIndex == 0,
                    onClick = { selectedTabIndex = 0 },
                    text = { Text("Lessons ($completedCount/${lessons.size})") },
                    modifier = Modifier.testTag("learn_tab_lessons")
                )
                Tab(
                    selected = selectedTabIndex == 1,
                    onClick = { selectedTabIndex = 1 },
                    text = { Text("Piece Explorer") },
                    modifier = Modifier.testTag("learn_tab_explorer")
                )
            }

            if (selectedTabIndex == 0) {
                InteractiveLessonsTab(
                    lessons = lessons,
                    selectedIndex = selectedLessonIndex,
                    completedIds = preferences.completedLessonIds,
                    preferences = preferences,
                    onSelectLesson = { selectedLessonIndex = it },
                    onToggleComplete = onToggleLessonComplete
                )
            } else {
                PieceExplorerTab(
                    selectedPiece = selectedPiece,
                    pieceSquare = pieceSquare,
                    studyBoard = studyBoard,
                    reachableSquares = reachableSquares,
                    preferences = preferences,
                    onSelectPiece = { piece ->
                        selectedPiece = piece
                        if (piece == PieceType.PAWN && pieceSquare.rank == 0) {
                            pieceSquare = Square(pieceSquare.file, 1)
                        }
                    },
                    onSquareTap = { pieceSquare = it }
                )
            }
        }
    }
}

@Composable
private fun InteractiveLessonsTab(
    lessons: List<ChessLesson>,
    selectedIndex: Int,
    completedIds: Set<String>,
    preferences: UserPreferences,
    onSelectLesson: (Int) -> Unit,
    onToggleComplete: (String, (LessonRewardResult) -> Unit) -> Unit
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val activeLesson = lessons[selectedIndex]
    val isCompleted = activeLesson.id in completedIds
    val isRewardClaimed = activeLesson.id in preferences.rewardedLessonIds
    val progress = lessons.count { it.id in completedIds }.toFloat() / lessons.size.toFloat()
    var recentCoinsEarned by remember(selectedIndex) { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 740.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 980.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Course Progress Strip
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extended.cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Royal Chess Fundamentals",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${(progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = RoyalBlue
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = RoyalBlue,
                            trackColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    }
                }

                // Lesson Chips Selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    lessons.forEachIndexed { idx, lesson ->
                        val done = lesson.id in completedIds
                        val selected = idx == selectedIndex
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectLesson(idx) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (selected) RoyalGold else if (done) RoyalSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("${idx + 1}. ${lesson.title}") },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("learn_lesson_chip_${lesson.id}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RoyalBlue,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }

                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        LessonBoardDiagramCard(
                            lesson = activeLesson,
                            preferences = preferences,
                            modifier = Modifier.weight(1f)
                        )
                        LessonExplanationCard(
                            lesson = activeLesson,
                            isCompleted = isCompleted,
                            isRewardClaimed = isRewardClaimed,
                            recentCoinsEarned = recentCoinsEarned,
                            onToggleComplete = {
                                onToggleComplete(activeLesson.id) { reward ->
                                    recentCoinsEarned = reward.coinsEarned
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    LessonBoardDiagramCard(lesson = activeLesson, preferences = preferences)
                    LessonExplanationCard(
                        lesson = activeLesson,
                        isCompleted = isCompleted,
                        isRewardClaimed = isRewardClaimed,
                        recentCoinsEarned = recentCoinsEarned,
                        onToggleComplete = {
                            onToggleComplete(activeLesson.id) { reward ->
                                recentCoinsEarned = reward.coinsEarned
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LessonBoardDiagramCard(
    lesson: ChessLesson,
    preferences: UserPreferences,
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
                StatusPill(text = lesson.category.uppercase(), tone = PillTone.SKY)
                StatusPill(text = lesson.durationLabel, tone = PillTone.GOLD)
            }
            ChessBoardView(
                boardState = lesson.boardState,
                boardTheme = preferences.boardTheme,
                pieceStyle = preferences.pieceStyle,
                showCoordinates = preferences.showCoordinates,
                selectedSquare = lesson.focusSquare,
                highlightedSquares = lesson.highlightedSquares,
                interactive = false
            )
        }
    }
}

@Composable
private fun LessonExplanationCard(
    lesson: ChessLesson,
    isCompleted: Boolean,
    isRewardClaimed: Boolean,
    recentCoinsEarned: Int,
    onToggleComplete: () -> Unit,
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
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = lesson.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    text = if (isRewardClaimed) "REWARD CLAIMED" else "+${UserPreferences.LESSON_COMPLETE_COINS} COINS",
                    tone = if (isRewardClaimed) PillTone.SKY else PillTone.GOLD
                )
            }
            Text(
                text = lesson.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Key Takeaways",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    lesson.keyTakeaways.forEach { bullet ->
                        Text(
                            text = "• $bullet",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (recentCoinsEarned > 0) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = RoyalGold.copy(alpha = 0.2f),
                    border = BorderStroke(1.3.dp, RoyalGold),
                    modifier = Modifier.testTag("lesson_coins_reward_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MonetizationOn,
                            contentDescription = null,
                            tint = RoyalGoldDeep,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "+$recentCoinsEarned Royal Coins Earned! Spend them in the Themes Store.",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = RoyalInk
                        )
                    }
                }
            }

            Button(
                onClick = onToggleComplete,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("lesson_complete_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isCompleted) RoyalGold else RoyalBlue,
                    contentColor = if (isCompleted) RoyalInk else PureWhite
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        isCompleted -> "Completed (Tap to Undo)"
                        !isRewardClaimed -> "Complete Lesson (+${UserPreferences.LESSON_COMPLETE_COINS} Coins)"
                        else -> "Mark Lesson Complete"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun PieceExplorerTab(
    selectedPiece: PieceType,
    pieceSquare: Square,
    studyBoard: BoardState,
    reachableSquares: Set<Square>,
    preferences: UserPreferences,
    onSelectPiece: (PieceType) -> Unit,
    onSquareTap: (Square) -> Unit
) {
    val extended = RoyalChessThemeTokens.extendedColors
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 740.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 980.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                RoyalSectionHeader(
                    title = stringResource(R.string.learn_select_piece),
                    trailingLabel = "Tap Board"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PieceType.entries.forEach { piece ->
                        val isSelected = selectedPiece == piece
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectPiece(piece) },
                            label = { Text("${piece.whiteGlyph} ${piece.displayName}") },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("learn_piece_chip_${piece.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RoyalBlue,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }

                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        PieceBoardSurface(
                            selectedPiece = selectedPiece,
                            pieceSquare = pieceSquare,
                            studyBoard = studyBoard,
                            reachableSquares = reachableSquares,
                            preferences = preferences,
                            onSquareTap = onSquareTap,
                            modifier = Modifier.weight(1f)
                        )
                        PieceRuleSurface(
                            selectedPiece = selectedPiece,
                            pieceSquare = pieceSquare,
                            reachableCount = reachableSquares.size,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    PieceBoardSurface(
                        selectedPiece = selectedPiece,
                        pieceSquare = pieceSquare,
                        studyBoard = studyBoard,
                        reachableSquares = reachableSquares,
                        preferences = preferences,
                        onSquareTap = onSquareTap
                    )
                    PieceRuleSurface(
                        selectedPiece = selectedPiece,
                        pieceSquare = pieceSquare,
                        reachableCount = reachableSquares.size
                    )
                }
            }
        }
    }
}

@Composable
private fun PieceBoardSurface(
    selectedPiece: PieceType,
    pieceSquare: Square,
    studyBoard: BoardState,
    reachableSquares: Set<Square>,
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
                Text(
                    text = "${selectedPiece.displayName} on ${pieceSquare.algebraic}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                StatusPill(text = "${reachableSquares.size} SQUARES", tone = PillTone.SKY)
            }
            ChessBoardView(
                boardState = studyBoard,
                boardTheme = preferences.boardTheme,
                pieceStyle = preferences.pieceStyle,
                showCoordinates = preferences.showCoordinates,
                selectedSquare = pieceSquare,
                highlightedSquares = if (preferences.highlightLegalMoves) reachableSquares else emptySet(),
                onSquareClick = onSquareTap
            )
            Text(
                text = stringResource(R.string.learn_board_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PieceRuleSurface(
    selectedPiece: PieceType,
    pieceSquare: Square,
    reachableCount: Int,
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
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${selectedPiece.whiteGlyph} ${selectedPiece.displayName} Rules",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                StatusPill(text = selectedPiece.pointValue, tone = PillTone.GOLD)
            }
            Text(
                text = selectedPiece.movementRule,
                style = MaterialTheme.typography.bodyMedium
            )
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            ) {
                Text(
                    text = "Tip: ${selectedPiece.tacticalTip} (Controlling $reachableCount squares from ${pieceSquare.algebraic}.)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}
