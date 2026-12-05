package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.chess.engine.GameStatus
import com.example.core.chess.model.OfflineOpponentMode
import com.example.core.chess.model.PieceColor
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDeep
import com.example.ui.theme.RoyalBlueMidnight
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalError
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalGoldContainer
import com.example.ui.theme.RoyalGoldDeep
import com.example.ui.theme.RoyalGoldRich
import com.example.ui.theme.RoyalInk
import com.example.ui.theme.RoyalSlate
import com.example.ui.theme.RoyalSuccess
import com.example.ui.theme.RoyalSuccessContainer

data class MatchEndOutcomeInfo(
    val headline: String,
    val reason: String,
    val isDraw: Boolean,
    val isVictory: Boolean?,
    val winnerName: String,
    val winnerColorLabel: String,
    val loserName: String,
    val loserColorLabel: String,
    val whiteName: String,
    val blackName: String
) {
    fun compactSummary(): String = when {
        isDraw -> "Draw — $reason"
        else -> "Winner: $winnerName ($winnerColorLabel) • $reason"
    }
}

fun GameStatus.endReasonLabel(): String = when (this) {
    GameStatus.CHECKMATE_WHITE_WINS, GameStatus.CHECKMATE_BLACK_WINS -> "Checkmate"
    GameStatus.RESIGNED_WHITE, GameStatus.RESIGNED_BLACK -> "Resignation"
    GameStatus.TIMEOUT_WHITE_WINS, GameStatus.TIMEOUT_BLACK_WINS -> "Time Out"
    GameStatus.STALEMATE -> "Stalemate"
    GameStatus.DRAW_INSUFFICIENT_MATERIAL -> "Insufficient Material"
    GameStatus.DRAW_FIFTY_MOVE_RULE -> "50-Move Rule"
    GameStatus.DRAW_THREEFOLD_REPETITION -> "Threefold Repetition"
    GameStatus.CHECK -> "Check"
    GameStatus.IN_PROGRESS -> "In Progress"
}

fun resolveOfflineMatchEndInfo(
    status: GameStatus,
    mode: OfflineOpponentMode,
    humanSide: PieceColor,
    humanName: String,
    aiDifficultyLabel: String
): MatchEndOutcomeInfo {
    val cleanHuman = humanName.trim().ifBlank { "You" }
    val whiteName: String
    val blackName: String
    if (mode == OfflineOpponentMode.ENGINE) {
        val aiName = "Royal AI ($aiDifficultyLabel)"
        whiteName = if (humanSide == PieceColor.WHITE) cleanHuman else aiName
        blackName = if (humanSide == PieceColor.BLACK) cleanHuman else aiName
    } else {
        whiteName = "$cleanHuman (White)"
        blackName = "Player 2 (Black)"
    }

    val reason = status.endReasonLabel()
    val winnerColor = status.winner
    if (status.isDraw || winnerColor == null) {
        return MatchEndOutcomeInfo(
            headline = "Match Drawn",
            reason = reason,
            isDraw = true,
            isVictory = null,
            winnerName = "",
            winnerColorLabel = "",
            loserName = "",
            loserColorLabel = "",
            whiteName = whiteName,
            blackName = blackName
        )
    }

    val winnerIsWhite = winnerColor == PieceColor.WHITE
    val winnerName = if (winnerIsWhite) whiteName else blackName
    val loserName = if (winnerIsWhite) blackName else whiteName
    val winnerColorLabel = if (winnerIsWhite) "White" else "Black"
    val loserColorLabel = if (winnerIsWhite) "Black" else "White"

    val isVictory: Boolean? = if (mode == OfflineOpponentMode.ENGINE) {
        winnerColor == humanSide
    } else {
        null
    }

    val headline = when {
        mode == OfflineOpponentMode.PASS_AND_PLAY -> "$winnerColorLabel Wins!"
        isVictory == true -> "Victory!"
        else -> "Defeat"
    }

    return MatchEndOutcomeInfo(
        headline = headline,
        reason = reason,
        isDraw = false,
        isVictory = isVictory,
        winnerName = winnerName,
        winnerColorLabel = winnerColorLabel,
        loserName = loserName,
        loserColorLabel = loserColorLabel,
        whiteName = whiteName,
        blackName = blackName
    )
}

fun resolveOnlineMatchEndInfo(
    status: GameStatus,
    endReason: String?,
    winnerColorName: String?,
    myColor: PieceColor,
    whiteName: String,
    blackName: String
): MatchEndOutcomeInfo {
    val cleanWhite = whiteName.trim().ifBlank { "White Player" }
    val cleanBlack = blackName.trim().ifBlank { "Black Player" }

    val resolvedWinnerColor = winnerColorName?.let {
        runCatching { PieceColor.valueOf(it) }.getOrNull()
    } ?: status.winner

    val reason = when (endReason) {
        "ABANDONMENT" -> "Opponent Abandoned"
        "RESIGNATION" -> "Resignation"
        "TIMEOUT" -> "Time Out"
        "CHECKMATE" -> "Checkmate"
        "CANCELED" -> "Match Canceled"
        "DRAW" -> if (status.isDraw) status.endReasonLabel() else "Agreement / Draw"
        else -> if (status.isGameOver) status.endReasonLabel() else "Match Ended"
    }

    val isDraw = endReason == "DRAW" || endReason == "CANCELED" || status.isDraw || resolvedWinnerColor == null
    if (isDraw) {
        return MatchEndOutcomeInfo(
            headline = if (endReason == "CANCELED") "Match Canceled" else "Match Drawn",
            reason = reason,
            isDraw = true,
            isVictory = null,
            winnerName = "",
            winnerColorLabel = "",
            loserName = "",
            loserColorLabel = "",
            whiteName = cleanWhite,
            blackName = cleanBlack
        )
    }

    val winnerIsWhite = resolvedWinnerColor == PieceColor.WHITE
    val winnerName = if (winnerIsWhite) cleanWhite else cleanBlack
    val loserName = if (winnerIsWhite) cleanBlack else cleanWhite
    val winnerColorLabel = if (winnerIsWhite) "White" else "Black"
    val loserColorLabel = if (winnerIsWhite) "Black" else "White"
    val isVictory = resolvedWinnerColor == myColor

    return MatchEndOutcomeInfo(
        headline = if (isVictory) "Victory!" else "Defeat",
        reason = reason,
        isDraw = false,
        isVictory = isVictory,
        winnerName = winnerName,
        winnerColorLabel = winnerColorLabel,
        loserName = loserName,
        loserColorLabel = loserColorLabel,
        whiteName = cleanWhite,
        blackName = cleanBlack
    )
}

/**
 * Prominent, clear Match-End Result dialog shown across both Online & Offline matches.
 * Explicitly identifies Winner, Loser (or Draw), end reason, ELO rating delta, and
 * provides a prominent "Go to Home" button that cleanly returns to the Home screen.
 */
@Composable
fun MatchEndResultDialog(
    outcomeInfo: MatchEndOutcomeInfo,
    eloDelta: Int?,
    onGoToHome: () -> Unit,
    onRematch: (() -> Unit)? = null,
    onDismissToBoard: () -> Unit,
    dialogTestTag: String = "match_end_result_dialog",
    goHomeTestTag: String = "match_end_go_home_button",
    rematchTestTag: String = "match_end_rematch_button",
    viewBoardTestTag: String = "match_end_view_board_button"
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val headerBrush = when {
        outcomeInfo.isDraw -> Brush.verticalGradient(listOf(RoyalBlueDeep, RoyalBlue))
        outcomeInfo.isVictory == false -> Brush.verticalGradient(listOf(Color(0xFF3E1823), Color(0xFF6B2032)))
        else -> Brush.verticalGradient(listOf(RoyalBlueMidnight, RoyalBlueDeep, RoyalBlue))
    }
    val borderAccent = when {
        outcomeInfo.isDraw -> RoyalBlue
        outcomeInfo.isVictory == false -> RoyalError.copy(alpha = 0.7f)
        else -> RoyalGold
    }
    val emblemBg = when {
        outcomeInfo.isDraw -> PureWhite.copy(alpha = 0.16f)
        outcomeInfo.isVictory == false -> RoyalError.copy(alpha = 0.25f)
        else -> RoyalGold
    }
    val emblemTint = when {
        outcomeInfo.isDraw -> PureWhite
        outcomeInfo.isVictory == false -> Color(0xFFFFD8DC)
        else -> RoyalInk
    }

    Dialog(
        onDismissRequest = onDismissToBoard,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp)
                .testTag(dialogTestTag),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.8.dp, borderAccent),
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Prominent Outcome Header Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBrush)
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(emblemBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    outcomeInfo.isDraw -> Icons.Rounded.Balance
                                    outcomeInfo.isVictory == false -> Icons.Rounded.Flag
                                    else -> Icons.Rounded.EmojiEvents
                                },
                                contentDescription = outcomeInfo.headline,
                                tint = emblemTint,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Text(
                            text = outcomeInfo.headline,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = PureWhite,
                            textAlign = TextAlign.Center
                        )

                        Surface(
                            shape = CircleShape,
                            color = PureWhite.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.3f))
                        ) {
                            Text(
                                text = "Ended by ${outcomeInfo.reason}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (outcomeInfo.isVictory == false) Color(0xFFFFE4E6) else RoyalGold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // Winner / Loser Breakdown
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!outcomeInfo.isDraw) {
                        MatchParticipantOutcomeRow(
                            roleLabel = "WINNER",
                            playerName = outcomeInfo.winnerName,
                            colorLabel = outcomeInfo.winnerColorLabel,
                            isWinner = true,
                            cardBorder = RoyalGoldRich
                        )

                        MatchParticipantOutcomeRow(
                            roleLabel = "LOST",
                            playerName = outcomeInfo.loserName,
                            colorLabel = outcomeInfo.loserColorLabel,
                            isWinner = false,
                            cardBorder = extended.cardBorder
                        )
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, extended.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "EQUAL RESULT (½ – ½)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = RoyalBlue
                                )
                                Text(
                                    text = "${outcomeInfo.whiteName} (White) vs ${outcomeInfo.blackName} (Black)",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    if (eloDelta != null) {
                        val sign = if (eloDelta >= 0) "+" else ""
                        val positive = eloDelta >= 0
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = if (positive) RoyalSuccessContainer else RoyalError.copy(alpha = 0.1f),
                            border = BorderStroke(
                                1.dp,
                                if (positive) RoyalSuccess.copy(alpha = 0.45f) else RoyalError.copy(alpha = 0.35f)
                            )
                        ) {
                            Text(
                                text = "Rating Update: $sign$eloDelta ELO",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (positive) RoyalSuccess else RoyalError,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    // Primary Easy-to-Tap "Go to Home" CTA
                    Button(
                        onClick = onGoToHome,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag(goHomeTestTag),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoyalGold,
                            contentColor = RoyalInk
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Go to Home",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold)
                        )
                    }

                    if (onRematch != null) {
                        OutlinedButton(
                            onClick = onRematch,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag(rematchTestTag),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.2.dp, RoyalBlue)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = RoyalBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Play Rematch",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = RoyalBlue
                            )
                        }
                    }

                    TextButton(
                        onClick = onDismissToBoard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag(viewBoardTestTag)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "View Final Board",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchParticipantOutcomeRow(
    roleLabel: String,
    playerName: String,
    colorLabel: String,
    isWinner: Boolean,
    cardBorder: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isWinner) RoyalGoldContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(if (isWinner) 1.4.dp else 1.dp, cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isWinner) RoyalGold else RoyalSlate.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = roleLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (isWinner) RoyalInk else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = playerName,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (isWinner) FontWeight.ExtraBold else FontWeight.SemiBold
                    ),
                    color = if (isWinner) RoyalInk else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = CircleShape,
                color = if (isWinner) RoyalGoldDeep.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (isWinner) RoyalGoldRich else cardBorder)
            ) {
                Text(
                    text = colorLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isWinner) RoyalGoldDeep else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
    }
}
