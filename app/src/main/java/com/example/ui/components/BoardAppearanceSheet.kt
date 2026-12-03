package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.chess.model.BoardState
import com.example.core.chess.model.BoardTheme
import com.example.core.chess.model.ChessPiece
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceStyle
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.Square
import com.example.core.chess.model.ThemeTier
import com.example.data.preferences.UserPreferences
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueMidnight
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalGoldDeep
import com.example.ui.theme.RoyalGoldRich
import com.example.ui.theme.RoyalInk

/**
 * Compact Top App Bar button opening the live-preview "Board & Pieces" customizer sheet.
 */
@Composable
fun BoardAppearanceActionButton(
    onClick: () -> Unit,
    testTag: String = "board_appearance_button"
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Icon(
            imageVector = Icons.Rounded.Palette,
            contentDescription = "Board & Pieces",
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * Material 3 ModalBottomSheet with a live interactive-style preview showing all 3-Tier
 * Board Themes and Piece Designs, respecting Royal Coins & Royal VIP locks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardAppearanceBottomSheet(
    preferences: UserPreferences,
    onSelectBoardTheme: (BoardTheme) -> Unit,
    onSelectPieceStyle: (PieceStyle) -> Unit,
    onOpenVipPass: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val previewBoard = remember { buildRichPreviewBoard() }

    var pendingBoardUnlock by remember { mutableStateOf<BoardTheme?>(null) }
    var pendingPieceUnlock by remember { mutableStateOf<PieceStyle?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("board_appearance_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Board & Pieces",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${preferences.boardTheme.label} • ${preferences.pieceStyle.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RoyalCoinsBadge(coins = preferences.royalCoins)
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_appearance_sheet_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close appearance picker"
                        )
                    }
                }
            }

            // Live Chessboard Preview
            ChessBoardView(
                boardState = previewBoard,
                boardTheme = preferences.boardTheme,
                pieceStyle = preferences.pieceStyle,
                showCoordinates = preferences.showCoordinates,
                lastMoveFrom = Square(4, 1),
                lastMoveTo = Square(4, 3),
                interactive = false,
                modifier = Modifier.widthIn(max = 260.dp)
            )

            // 3-Tier Board Color Themes
            BoardThemeSelectorGrid(
                preferences = preferences,
                onSelectBoardTheme = { theme ->
                    when {
                        preferences.isBoardThemeUnlocked(theme) -> onSelectBoardTheme(theme)
                        theme.tier == ThemeTier.ROYAL_COINS -> pendingBoardUnlock = theme
                        theme.tier == ThemeTier.VIP_EXCLUSIVE -> onOpenVipPass()
                    }
                }
            )

            // 3-Tier Solid Piece Designs
            PieceStyleSelectorGrid(
                preferences = preferences,
                onSelectPieceStyle = { style ->
                    when {
                        preferences.isPieceStyleUnlocked(style) -> onSelectPieceStyle(style)
                        style.tier == ThemeTier.ROYAL_COINS -> pendingPieceUnlock = style
                        style.tier == ThemeTier.VIP_EXCLUSIVE -> onOpenVipPass()
                    }
                }
            )

            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    pendingBoardUnlock?.let { theme ->
        CoinThemeUnlockDialog(
            itemName = theme.label,
            itemCategory = "Board Theme",
            coinPrice = theme.coinPrice,
            currentCoins = preferences.royalCoins,
            onConfirmUnlock = {
                onSelectBoardTheme(theme)
                pendingBoardUnlock = null
            },
            onDismiss = { pendingBoardUnlock = null }
        )
    }

    pendingPieceUnlock?.let { style ->
        CoinThemeUnlockDialog(
            itemName = style.label,
            itemCategory = "Piece Design",
            coinPrice = style.coinPrice,
            currentCoins = preferences.royalCoins,
            onConfirmUnlock = {
                onSelectPieceStyle(style)
                pendingPieceUnlock = null
            },
            onDismiss = { pendingPieceUnlock = null }
        )
    }
}

@Composable
fun BoardThemeSelectorGrid(
    preferences: UserPreferences,
    onSelectBoardTheme: (BoardTheme) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val rows = BoardTheme.entries.chunked(2)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Board Theme",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )

        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { theme ->
                    val selected = theme == preferences.boardTheme
                    val unlocked = preferences.isBoardThemeUnlocked(theme)
                    val (light, dark) = boardThemeColors(theme)
                    Card(
                        onClick = { onSelectBoardTheme(theme) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("appearance_theme_${theme.id}"),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            }
                        ),
                        border = BorderStroke(
                            width = if (selected) 1.8.dp else 1.dp,
                            color = if (selected) RoyalGold else extended.cardBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            ) {
                                Row(modifier = Modifier.weight(1f)) {
                                    Box(modifier = Modifier.weight(1f).fillMaxSize().background(light))
                                    Box(modifier = Modifier.weight(1f).fillMaxSize().background(dark))
                                }
                                Row(modifier = Modifier.weight(1f)) {
                                    Box(modifier = Modifier.weight(1f).fillMaxSize().background(dark))
                                    Box(modifier = Modifier.weight(1f).fillMaxSize().background(light))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = theme.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) RoyalBlue else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        unlocked -> theme.subtitle
                                        theme.tier == ThemeTier.ROYAL_COINS -> "${theme.coinPrice} Coins"
                                        else -> "Royal VIP"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (!unlocked && theme.tier == ThemeTier.VIP_EXCLUSIVE) {
                                        RoyalGoldDeep
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            AppearanceTierIndicator(
                                selected = selected,
                                unlocked = unlocked,
                                tier = theme.tier
                            )
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun PieceStyleSelectorGrid(
    preferences: UserPreferences,
    onSelectPieceStyle: (PieceStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val (lightSq, darkSq) = boardThemeColors(preferences.boardTheme)
    val rows = PieceStyle.entries.chunked(2)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Piece Design",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )

        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { style ->
                    val selected = style == preferences.pieceStyle
                    val unlocked = preferences.isPieceStyleUnlocked(style)
                    Card(
                        onClick = { onSelectPieceStyle(style) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("appearance_piece_${style.id}"),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            }
                        ),
                        border = BorderStroke(
                            width = if (selected) 1.8.dp else 1.dp,
                            color = if (selected) RoyalGold else extended.cardBorder
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, extended.cardBorder)
                                ) {
                                    Row(modifier = Modifier.size(width = 64.dp, height = 32.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxSize()
                                                .background(darkSq),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            ChessPieceVector(
                                                type = PieceType.KNIGHT,
                                                color = PieceColor.WHITE,
                                                pieceStyle = style,
                                                modifier = Modifier.fillMaxSize(0.84f)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxSize()
                                                .background(lightSq),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            ChessPieceVector(
                                                type = PieceType.KING,
                                                color = PieceColor.BLACK,
                                                pieceStyle = style,
                                                modifier = Modifier.fillMaxSize(0.84f)
                                            )
                                        }
                                    }
                                }
                                AppearanceTierIndicator(
                                    selected = selected,
                                    unlocked = unlocked,
                                    tier = style.tier
                                )
                            }

                            Column {
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) RoyalBlue else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        unlocked -> style.subtitle
                                        style.tier == ThemeTier.ROYAL_COINS -> "${style.coinPrice} Coins"
                                        else -> "Royal VIP"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (!unlocked && style.tier == ThemeTier.VIP_EXCLUSIVE) {
                                        RoyalGoldDeep
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AppearanceTierIndicator(
    selected: Boolean,
    unlocked: Boolean,
    tier: ThemeTier
) {
    when {
        selected -> {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Selected",
                tint = RoyalBlue,
                modifier = Modifier.size(18.dp)
            )
        }
        unlocked -> Unit
        tier == ThemeTier.ROYAL_COINS -> {
            Icon(
                imageVector = Icons.Rounded.MonetizationOn,
                contentDescription = "Unlock with Royal Coins",
                tint = RoyalGoldRich,
                modifier = Modifier.size(18.dp)
            )
        }
        else -> {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = RoyalBlueMidnight,
                border = BorderStroke(1.dp, RoyalGold)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Royal VIP Exclusive",
                    tint = RoyalGold,
                    modifier = Modifier
                        .padding(3.dp)
                        .size(13.dp)
                )
            }
        }
    }
}

private fun buildRichPreviewBoard(): BoardState {
    val initial = BoardState.initial().pieces.toMutableMap()
    initial.remove(Square(4, 1))
    initial[Square(4, 3)] = ChessPiece(PieceType.PAWN, PieceColor.WHITE)
    initial.remove(Square(4, 6))
    initial[Square(4, 4)] = ChessPiece(PieceType.PAWN, PieceColor.BLACK)
    initial.remove(Square(6, 0))
    initial[Square(5, 2)] = ChessPiece(PieceType.KNIGHT, PieceColor.WHITE)
    initial.remove(Square(1, 7))
    initial[Square(2, 5)] = ChessPiece(PieceType.KNIGHT, PieceColor.BLACK)
    return BoardState(initial)
}
