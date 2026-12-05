package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.chess.model.BoardState
import com.example.core.chess.model.BoardTheme
import com.example.core.chess.model.PieceStyle
import com.example.core.chess.model.Square
import com.example.ui.theme.BoardArcticSlateDark
import com.example.ui.theme.BoardArcticSlateLight
import com.example.ui.theme.BoardCheckHighlight
import com.example.ui.theme.BoardClassicWoodDark
import com.example.ui.theme.BoardClassicWoodLight
import com.example.ui.theme.BoardDiamondSheen
import com.example.ui.theme.BoardEmeraldMarbleDark
import com.example.ui.theme.BoardEmeraldMarbleLight
import com.example.ui.theme.BoardEmeraldMarbleVein
import com.example.ui.theme.BoardEmeraldPalaceDark
import com.example.ui.theme.BoardEmeraldPalaceLight
import com.example.ui.theme.BoardImperialGoldVein
import com.example.ui.theme.BoardImperialMarbleDark
import com.example.ui.theme.BoardImperialMarbleLight
import com.example.ui.theme.BoardLastMoveDark
import com.example.ui.theme.BoardLastMoveLight
import com.example.ui.theme.BoardMidnightDarkDark
import com.example.ui.theme.BoardMidnightDarkLight
import com.example.ui.theme.BoardRoyalBlueDark
import com.example.ui.theme.BoardRoyalBlueGoldDark
import com.example.ui.theme.BoardRoyalBlueGoldLight
import com.example.ui.theme.BoardRoyalBlueLight
import com.example.ui.theme.BoardSelectedSquare
import com.example.ui.theme.BoardSunsetAmberDark
import com.example.ui.theme.BoardSunsetAmberLight
import com.example.ui.theme.BoardTournamentGreenDark
import com.example.ui.theme.BoardTournamentGreenLight
import com.example.ui.theme.BoardWalnutDark
import com.example.ui.theme.BoardWalnutLight
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalGold

/**
 * Single source of truth mapping each BoardTheme palette across all 3 tiers
 * to its (lightSquare, darkSquare) colors.
 */
fun boardThemeColors(boardTheme: BoardTheme): Pair<Color, Color> = when (boardTheme) {
    BoardTheme.TOURNAMENT_GREEN -> BoardTournamentGreenLight to BoardTournamentGreenDark
    BoardTheme.CLASSIC_WOOD -> BoardClassicWoodLight to BoardClassicWoodDark
    BoardTheme.MIDNIGHT_DARK -> BoardMidnightDarkLight to BoardMidnightDarkDark
    BoardTheme.ARCTIC_SLATE -> BoardArcticSlateLight to BoardArcticSlateDark
    BoardTheme.ROYAL_BLUE -> BoardRoyalBlueLight to BoardRoyalBlueDark
    BoardTheme.SUNSET_AMBER -> BoardSunsetAmberLight to BoardSunsetAmberDark
    BoardTheme.ROYAL_BLUE_GOLD -> BoardRoyalBlueGoldLight to BoardRoyalBlueGoldDark
    BoardTheme.CLASSIC_WALNUT -> BoardWalnutLight to BoardWalnutDark
    BoardTheme.EMERALD_MARBLE -> BoardEmeraldMarbleLight to BoardEmeraldMarbleDark
    BoardTheme.IMPERIAL_GOLD_MARBLE -> BoardImperialMarbleLight to BoardImperialMarbleDark
    BoardTheme.EMERALD_DIAMOND_PALACE -> BoardEmeraldPalaceLight to BoardEmeraldPalaceDark
}

/**
 * Reusable, responsive, playable 8x8 Jetpack Compose chessboard supporting:
 * - 100% static, fixed orientation (White always at bottom, Black always at top — never flips)
 * - 3-tier board palettes including Ultra-Luxury 24K Gold Marble & Emerald Diamond Palace
 * - 5 solid, high-contrast custom vector chess piece styles with drop shadows & bold outlines
 * - Selected piece highlight, last-move highlight, check threat highlight, & legal move hints
 */
@Composable
fun ChessBoardView(
    boardState: BoardState,
    boardTheme: BoardTheme,
    showCoordinates: Boolean,
    modifier: Modifier = Modifier,
    pieceStyle: PieceStyle = PieceStyle.CLASSIC_STAUNTON,
    selectedSquare: Square? = null,
    highlightedSquares: Set<Square> = emptySet(),
    accentSquare: Square? = null,
    lastMoveFrom: Square? = null,
    lastMoveTo: Square? = null,
    inCheckSquare: Square? = null,
    interactive: Boolean = true,
    onSquareClick: ((Square) -> Unit)? = null
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val (lightColor, darkColor) = boardThemeColors(boardTheme)

    // Fixed orientation: White (rank 0) is strictly at bottom, Black (rank 7) strictly at top
    val ranks = (7 downTo 0).toList()
    val files = (0..7).toList()

    val frameBorder = when (boardTheme) {
        BoardTheme.IMPERIAL_GOLD_MARBLE -> BorderStroke(
            width = 2.8.dp,
            brush = Brush.linearGradient(
                listOf(Color(0xFFFFE58F), RoyalGold, Color(0xFFB5800A), RoyalGold)
            )
        )
        BoardTheme.EMERALD_DIAMOND_PALACE -> BorderStroke(
            width = 2.6.dp,
            brush = Brush.linearGradient(
                listOf(BoardDiamondSheen, Color(0xFF10B981), RoyalGold, BoardDiamondSheen)
            )
        )
        BoardTheme.ROYAL_BLUE_GOLD -> BorderStroke(
            width = 2.5.dp,
            brush = Brush.linearGradient(
                listOf(RoyalGold, Color(0xFF143C8A), RoyalGold, Color(0xFFFFE58F))
            )
        )
        BoardTheme.MIDNIGHT_DARK -> BorderStroke(2.dp, Color(0xFF607494))
        else -> BorderStroke(2.dp, RoyalGold.copy(alpha = 0.82f))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .testTag("chess_board_view"),
        shape = RoundedCornerShape(18.dp),
        border = frameBorder,
        shadowElevation = if (boardTheme.tier == com.example.core.chess.model.ThemeTier.VIP_EXCLUSIVE) 8.dp else 6.dp,
        color = darkColor
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
        ) {
            val squareSize = maxWidth / 8
            val coordFontSize = (squareSize.value * 0.22f).coerceIn(7f, 11f).sp

            Column(modifier = Modifier.fillMaxSize()) {
                for ((rowIndex, rank) in ranks.withIndex()) {
                    Row(modifier = Modifier.weight(1f)) {
                        for ((colIndex, file) in files.withIndex()) {
                            val square = Square(file, rank)
                            val piece = boardState.pieceAt(square)
                            val isLight = square.isLightSquare
                            val isSelected = selectedSquare == square
                            val isAccent = accentSquare == square
                            val isHighlighted = square in highlightedSquares
                            val isLastMove = square == lastMoveFrom || square == lastMoveTo
                            val isCheck = square == inCheckSquare

                            val baseSquareColor = if (isLight) lightColor else darkColor
                            val squareBg = when {
                                isCheck -> BoardCheckHighlight
                                isSelected -> BoardSelectedSquare
                                isAccent -> extended.skyBlue.copy(alpha = 0.85f)
                                isLastMove -> if (isLight) BoardLastMoveLight else BoardLastMoveDark
                                else -> baseSquareColor
                            }

                            val coordColor = if (isLight && !isSelected && !isCheck && !isLastMove) {
                                darkColor.copy(alpha = 0.88f)
                            } else if (isSelected || (isLastMove && isLight)) {
                                Color(0xFF1A2233).copy(alpha = 0.82f)
                            } else {
                                PureWhite.copy(alpha = 0.90f)
                            }

                            val squareDescription = buildString {
                                append("Square ${square.algebraic}")
                                if (piece != null) {
                                    append(", ${piece.fullName}")
                                }
                                if (isCheck) {
                                    append(", king in check")
                                }
                                if (isHighlighted) {
                                    append(", legal move target")
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .background(squareBg)
                                    .drawBehind {
                                        if (!isCheck && !isSelected && !isLastMove && !isAccent) {
                                            when (boardTheme) {
                                                BoardTheme.IMPERIAL_GOLD_MARBLE -> {
                                                    val veinAlpha = if (isLight) 0.17f else 0.16f
                                                    val phase = ((file * 3 + rank * 5) % 4) * 0.18f
                                                    drawLine(
                                                        color = BoardImperialGoldVein.copy(alpha = veinAlpha),
                                                        start = Offset(0f, size.height * (0.2f + phase * 0.4f)),
                                                        end = Offset(size.width, size.height * (0.72f - phase * 0.35f)),
                                                        strokeWidth = (size.minDimension * 0.032f).coerceAtLeast(1f)
                                                    )
                                                    drawLine(
                                                        color = BoardImperialGoldVein.copy(alpha = veinAlpha * 0.55f),
                                                        start = Offset(size.width * 0.25f, 0f),
                                                        end = Offset(size.width * 0.88f, size.height),
                                                        strokeWidth = (size.minDimension * 0.018f).coerceAtLeast(0.75f)
                                                    )
                                                }
                                                BoardTheme.EMERALD_DIAMOND_PALACE -> {
                                                    val shimmerColor = if (isLight) {
                                                        BoardDiamondSheen.copy(alpha = 0.28f)
                                                    } else {
                                                        BoardDiamondSheen.copy(alpha = 0.13f)
                                                    }
                                                    drawLine(
                                                        color = shimmerColor,
                                                        start = Offset(0f, size.height * 0.15f),
                                                        end = Offset(size.width * 0.85f, size.height),
                                                        strokeWidth = (size.minDimension * 0.035f).coerceAtLeast(1f)
                                                    )
                                                }
                                                BoardTheme.EMERALD_MARBLE -> {
                                                    val veinColor = if (isLight) {
                                                        BoardEmeraldMarbleVein.copy(alpha = 0.22f)
                                                    } else {
                                                        BoardEmeraldMarbleVein.copy(alpha = 0.16f)
                                                    }
                                                    val phase = ((file * 5 + rank * 3) % 4) * 0.16f
                                                    drawLine(
                                                        color = veinColor,
                                                        start = Offset(0f, size.height * (0.25f + phase * 0.35f)),
                                                        end = Offset(size.width, size.height * (0.78f - phase * 0.3f)),
                                                        strokeWidth = (size.minDimension * 0.028f).coerceAtLeast(1f)
                                                    )
                                                }
                                                BoardTheme.ROYAL_BLUE_GOLD -> {
                                                    if (!isLight) {
                                                        drawLine(
                                                            color = RoyalGold.copy(alpha = 0.16f),
                                                            start = Offset(size.width * 0.12f, 0f),
                                                            end = Offset(size.width, size.height * 0.88f),
                                                            strokeWidth = (size.minDimension * 0.022f).coerceAtLeast(0.8f)
                                                        )
                                                    }
                                                }
                                                else -> Unit
                                            }
                                        }
                                    }
                                    .then(
                                        when {
                                            isCheck -> Modifier.border(2.5.dp, PureWhite)
                                            isAccent -> Modifier.border(2.dp, extended.gold)
                                            else -> Modifier
                                        }
                                    )
                                    .then(
                                        if (interactive && onSquareClick != null) {
                                            Modifier.clickable { onSquareClick(square) }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .semantics { contentDescription = squareDescription }
                                    .testTag("board_square_${square.algebraic}"),
                                contentAlignment = Alignment.Center
                            ) {
                                // Rank coordinate along left column
                                if (showCoordinates && colIndex == 0) {
                                    Text(
                                        text = "${rank + 1}",
                                        fontSize = coordFontSize,
                                        fontWeight = FontWeight.Bold,
                                        color = coordColor,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(start = 2.dp, top = 1.dp)
                                    )
                                }

                                // File coordinate along bottom row
                                if (showCoordinates && rowIndex == 7) {
                                    Text(
                                        text = "${'a' + file}",
                                        fontSize = coordFontSize,
                                        fontWeight = FontWeight.Bold,
                                        color = coordColor,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(end = 2.dp, bottom = 1.dp)
                                    )
                                }

                                // Quiet legal move dot
                                if (isHighlighted && piece == null) {
                                    Box(
                                        modifier = Modifier
                                            .size(squareSize * 0.30f)
                                            .clip(CircleShape)
                                            .background(Color(0x5A0F172A))
                                            .border(
                                                width = 1.dp,
                                                color = PureWhite.copy(alpha = 0.55f),
                                                shape = CircleShape
                                            )
                                    )
                                }

                                // Capture legal move ring around enemy piece
                                if (isHighlighted && piece != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize(0.88f)
                                            .clip(CircleShape)
                                            .border(
                                                width = 3.dp,
                                                color = Color(0xD9F5C542),
                                                shape = CircleShape
                                            )
                                    )
                                }

                                // 100% Solid High-Contrast Vector Chess Piece
                                if (piece != null) {
                                    ChessPieceVector(
                                        piece = piece,
                                        pieceStyle = pieceStyle,
                                        modifier = Modifier.fillMaxSize(0.86f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
