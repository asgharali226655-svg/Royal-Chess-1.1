package com.example.feature.leaderboard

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.chess.lessons.LessonCatalog
import com.example.core.chess.puzzles.PuzzleCatalog
import com.example.data.firebase.LeaderboardEntry
import com.example.data.firebase.LeaderboardUiState
import com.example.data.firebase.UserReportReason
import com.example.data.preferences.UserPreferences
import com.example.ui.components.PillTone
import com.example.ui.components.ReportOrBlockUserDialog
import com.example.ui.components.RoyalPlayerAvatar
import com.example.ui.components.RoyalSectionHeader
import com.example.ui.components.RoyalSubScreenTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.VipCrownBadge
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDeep
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalError
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalInk
import com.example.ui.theme.SkyBlue

@Composable
fun LeaderboardScreen(
    preferences: UserPreferences,
    leaderboardState: LeaderboardUiState,
    selectedDivision: String,
    onSelectDivision: (String) -> Unit,
    onPlayRatedOffline: () -> Unit,
    onReportUser: (
        reportedUserId: String,
        reportedDisplayName: String,
        reason: UserReportReason,
        details: String,
        alsoBlock: Boolean,
        onComplete: (String) -> Unit
    ) -> Unit = { _, _, _, _, _, _ -> },
    onBlockUser: (String) -> Unit = {},
    onUnblockUser: (String) -> Unit = {},
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val divisions = remember { listOf("Bullet", "Blitz", "Rapid", "Classical") }
    val scrollState = rememberScrollState()
    var selectedPlayerForSafety by remember { mutableStateOf<LeaderboardEntry?>(null) }
    var safetyFeedback by remember { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier.testTag("leaderboard_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RoyalSubScreenTopBar(
                title = stringResource(R.string.leaderboard_title),
                subtitle = if (leaderboardState.isCloudSynced) {
                    "Live Cloud Firestore Rankings"
                } else {
                    "Local Standings • Cloud Sync Ready"
                },
                onNavigateBack = onNavigateBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 780.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Player Standing Card
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.2.dp, RoyalGold.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.horizontalGradient(listOf(RoyalBlue, RoyalBlueDeep)))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            RoyalPlayerAvatar(
                                avatarUrl = preferences.avatarUrl,
                                displayName = preferences.displayName,
                                size = 58.dp,
                                borderWidth = 2.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    StatusPill(
                                        text = "${preferences.rankTitle.uppercase()} • ${preferences.regionCode}",
                                        tone = PillTone.GOLD
                                    )
                                    if (preferences.isVipActive) {
                                        VipCrownBadge(
                                            label = "VIP",
                                            testTag = "leaderboard_self_vip_badge"
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = preferences.displayName,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = PureWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (preferences.gamesPlayed == 0) {
                                        "Play your first match to establish your rating"
                                    } else {
                                        "${preferences.gamesWon}W – ${preferences.gamesDrawn}D – ${preferences.gamesLost}L (${preferences.winRatePercent}% win rate)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SkyBlue
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${preferences.localElo}",
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = RoyalGold
                                )
                                Text(
                                    text = if (leaderboardState.isCloudSynced) "SYNCED ELO" else "LOCAL ELO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureWhite.copy(alpha = 0.78f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StandingMiniChip(
                                label = "Matches",
                                value = "${preferences.gamesPlayed}",
                                modifier = Modifier.weight(1f)
                            )
                            StandingMiniChip(
                                label = "Puzzles",
                                value = "${preferences.solvedPuzzleIds.size}/${PuzzleCatalog.puzzles.size}",
                                modifier = Modifier.weight(1f)
                            )
                            StandingMiniChip(
                                label = "Lessons",
                                value = "${preferences.completedLessonIds.size}/${LessonCatalog.lessons.size}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Division Selector
                RoyalSectionHeader(
                    title = "Competitive Divisions",
                    trailingLabel = selectedDivision
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    divisions.forEach { division ->
                        val isSelected = selectedDivision == division
                        Surface(
                            selected = isSelected,
                            onClick = { onSelectDivision(division) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) RoyalBlue else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) RoyalBlue else extended.cardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("leaderboard_tab_${division.lowercase()}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = division,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) PureWhite else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Cloud Sync Status Banner
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extended.cardBorder),
                    shadowElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (leaderboardState.isCloudSynced) {
                                Icons.Rounded.CloudDone
                            } else {
                                Icons.Rounded.CloudOff
                            },
                            contentDescription = null,
                            tint = if (leaderboardState.isCloudSynced) RoyalBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (leaderboardState.isCloudSynced) {
                                        "Cloud Firestore Real-Time Sync"
                                    } else {
                                        "Local Fallback Mode"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                StatusPill(
                                    text = if (leaderboardState.isCloudSynced) "LIVE" else "LOCAL",
                                    tone = if (leaderboardState.isCloudSynced) PillTone.ROYAL else PillTone.GOLD
                                )
                            }
                            if (leaderboardState.statusNote.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = leaderboardState.statusNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Ranked Standings Table
                if (leaderboardState.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = RoyalBlue)
                    }
                } else if (leaderboardState.entries.isNotEmpty()) {
                    RoyalSectionHeader(
                        title = "$selectedDivision Standings",
                        trailingLabel = "${leaderboardState.entries.size} ${if (leaderboardState.entries.size == 1) "player" else "players"}"
                    )

                    if (!safetyFeedback.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = safetyFeedback!!,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        leaderboardState.entries.forEachIndexed { index, entry ->
                            val isBlocked = entry.uid in preferences.blockedUserIds
                            LeaderboardRowCard(
                                rank = index + 1,
                                entry = entry,
                                isBlocked = isBlocked,
                                onSafetyClick = if (entry.isCurrentUser) {
                                    null
                                } else {
                                    { selectedPlayerForSafety = entry }
                                }
                            )
                        }
                    }
                }

                // Actionable Rated Match CTA
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extended.cardBorder),
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = RoyalBlue,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Text(
                            text = "Climb the $selectedDivision Rankings",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = "Your ELO (${preferences.localElo}) and W-D-L record update automatically after every match and sync to Firestore when cloud auth is active.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        Button(
                            onClick = onPlayRatedOffline,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("leaderboard_play_match_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalGold,
                                contentColor = RoyalInk
                            )
                        ) {
                            Icon(Icons.Rounded.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Play Rated Match vs AI",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    val targetPlayer = selectedPlayerForSafety
    if (targetPlayer != null) {
        val isTargetBlocked = targetPlayer.uid in preferences.blockedUserIds
        ReportOrBlockUserDialog(
            targetUserId = targetPlayer.uid,
            targetDisplayName = targetPlayer.displayName,
            isBlocked = isTargetBlocked,
            showMuteAudioOption = false,
            onToggleBlock = { shouldBlock ->
                if (shouldBlock) {
                    onBlockUser(targetPlayer.uid)
                    safetyFeedback = "Blocked ${targetPlayer.displayName}. Their custom avatar is now hidden."
                } else {
                    onUnblockUser(targetPlayer.uid)
                    safetyFeedback = "Unblocked ${targetPlayer.displayName}."
                }
                selectedPlayerForSafety = null
            },
            onSubmitReport = { reason, details, alsoBlock ->
                onReportUser(
                    targetPlayer.uid,
                    targetPlayer.displayName,
                    reason,
                    details,
                    alsoBlock
                ) { feedback ->
                    safetyFeedback = feedback
                }
                selectedPlayerForSafety = null
            },
            onDismiss = { selectedPlayerForSafety = null }
        )
    }
}

@Composable
private fun LeaderboardRowCard(
    rank: Int,
    entry: LeaderboardEntry,
    isBlocked: Boolean = false,
    onSafetyClick: (() -> Unit)? = null
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val badgeColor = when (rank) {
        1 -> RoyalGold
        2 -> SkyBlue
        3 -> RoyalBlue
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeTextColor = when (rank) {
        1 -> RoyalInk
        2, 3 -> PureWhite
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("leaderboard_row_$rank"),
        shape = MaterialTheme.shapes.medium,
        color = if (entry.isCurrentUser) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (entry.isCurrentUser) 1.5.dp else 1.dp,
            color = if (entry.isCurrentUser) RoyalBlue else extended.cardBorder
        ),
        shadowElevation = if (entry.isCurrentUser) 2.dp else 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(badgeColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "#$rank",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = badgeTextColor
                )
            }

            RoyalPlayerAvatar(
                avatarUrl = if (isBlocked) "" else entry.avatarUrl,
                displayName = entry.displayName,
                size = 42.dp,
                borderWidth = 1.5.dp
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (entry.isVip) {
                        VipCrownBadge(
                            label = "VIP",
                            testTag = "leaderboard_row_vip_$rank"
                        )
                    }
                    if (entry.isCurrentUser) {
                        StatusPill(text = "YOU", tone = PillTone.ROYAL)
                    } else if (isBlocked) {
                        StatusPill(text = "BLOCKED", tone = PillTone.NEUTRAL)
                    }
                }
                Text(
                    text = "${entry.gamesPlayed} matches • ${entry.winRatePercent}% win • ${entry.gamesWon}W-${entry.gamesDrawn}D-${entry.gamesLost}L",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${entry.elo}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = RoyalBlue
                )
                Text(
                    text = "ELO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (onSafetyClick != null) {
                IconButton(
                    onClick = onSafetyClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("leaderboard_report_block_$rank")
                ) {
                    Icon(
                        imageVector = if (isBlocked) Icons.Rounded.Block else Icons.Rounded.Report,
                        contentDescription = "Report or block ${entry.displayName}",
                        tint = if (isBlocked) RoyalError else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StandingMiniChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = PureWhite.copy(alpha = 0.12f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = PureWhite
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = PureWhite.copy(alpha = 0.78f)
            )
        }
    }
}
