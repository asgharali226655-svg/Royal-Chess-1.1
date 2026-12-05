package com.example.feature.play

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.chess.model.OfflineOpponentMode
import com.example.core.chess.model.TimeControl
import com.example.data.firebase.OnlineMatchRepository
import com.example.data.preferences.UserPreferences
import com.example.ui.GlobalMatchmakingUiState
import com.example.ui.components.PillTone
import com.example.ui.components.RoadmapMilestone
import com.example.ui.components.RoadmapTransparencyCard
import com.example.ui.components.RoyalPlayerAvatar
import com.example.ui.components.RoyalSectionHeader
import com.example.ui.components.RoyalSubScreenTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDeep
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalError
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalInk
import com.example.ui.theme.RoyalSuccess
import com.example.ui.theme.SkyBlue

@Composable
fun PlayOnlineScreen(
    preferences: UserPreferences,
    matchmakingState: GlobalMatchmakingUiState,
    isCloudSyncConfigured: Boolean,
    onSelectTimeControl: (TimeControl) -> Unit,
    onStartGlobalMatchmaking: () -> Unit,
    onCancelGlobalMatchmaking: () -> Unit,
    onDismissNoInternetDialog: () -> Unit = {},
    onPlayWithFriend: () -> Unit,
    onLaunchOfflinePractice: (OfflineOpponentMode) -> Unit,
    onOpenAuth: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val scrollState = rememberScrollState()
    val latestMatchmakingState by rememberUpdatedState(matchmakingState)

    BackHandler(enabled = matchmakingState.isSearching && matchmakingState.matchedOpponentName == null) {
        onCancelGlobalMatchmaking()
    }

    // Ensure queue ticket is cleaned up if user navigates away while searching
    DisposableEffect(Unit) {
        onDispose {
            if (latestMatchmakingState.isSearching && latestMatchmakingState.matchedOpponentName == null) {
                onCancelGlobalMatchmaking()
            }
        }
    }

    Scaffold(
        modifier = modifier.testTag("play_online_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RoyalSubScreenTopBar(
                title = stringResource(R.string.online_title),
                subtitle = "Global Arena Lobby",
                onNavigateBack = {
                    onCancelGlobalMatchmaking()
                    onNavigateBack()
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val columns = if (maxWidth >= 600.dp) 3 else 2

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Arena Lobby Header Card
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.2.dp, RoyalGold.copy(alpha = 0.48f))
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
                                    size = 54.dp,
                                    borderWidth = 1.8.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    StatusPill(
                                        text = if (isCloudSyncConfigured) "GLOBAL CLOUD LIVE" else "GLOBAL ARENA READY",
                                        tone = PillTone.GOLD
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "${preferences.displayName} • ${preferences.localElo} ELO",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = PureWhite
                                    )
                                    Text(
                                        text = "Queue preset: ${preferences.defaultTimeControl.category} (${preferences.defaultTimeControl.label})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SkyBlue
                                    )
                                }
                            }

                            if (!preferences.isLoggedIn) {
                                OutlinedButton(
                                    onClick = onOpenAuth,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("online_sign_in_prompt_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, RoyalGold),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalGold)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Login,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Sign In or Create Account for Cloud Profile Sync",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }

                    // Active Global Matchmaking Search Card (15-Second Smart Pairing)
                    AnimatedVisibility(visible = matchmakingState.isSearching) {
                        val isMatched = matchmakingState.matchedOpponentName != null
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("global_matchmaking_searching_card"),
                            shape = MaterialTheme.shapes.large,
                            color = if (isMatched) {
                                RoyalSuccess.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                            },
                            border = BorderStroke(
                                width = 1.5.dp,
                                color = if (isMatched) RoyalSuccess else RoyalBlue
                            ),
                            shadowElevation = 3.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (isMatched) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = RoyalSuccess,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    } else {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(26.dp),
                                            strokeWidth = 3.dp,
                                            color = RoyalBlue
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        val countryTag = matchmakingState.matchedOpponentCountry
                                            ?.takeIf { it.isNotBlank() && it != "INTL" }
                                            ?.let { " [$it]" }
                                            .orEmpty()
                                        Text(
                                            text = if (isMatched) {
                                                "Matched: ${matchmakingState.matchedOpponentName}$countryTag (${matchmakingState.matchedOpponentElo} ELO)"
                                            } else {
                                                "Finding Global Opponent (${matchmakingState.remainingSeconds}s)"
                                            },
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (isMatched) RoyalSuccess else RoyalBlue
                                        )
                                        Text(
                                            text = matchmakingState.statusMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(
                                        text = "${preferences.defaultTimeControl.label}",
                                        tone = if (isMatched) PillTone.GOLD else PillTone.ROYAL
                                    )
                                }

                                if (!isMatched) {
                                    val elapsedFraction =
                                        (OnlineMatchRepository.GLOBAL_MATCHMAKING_TIMEOUT_SECONDS - matchmakingState.remainingSeconds)
                                            .coerceIn(0, OnlineMatchRepository.GLOBAL_MATCHMAKING_TIMEOUT_SECONDS)
                                            .toFloat() / OnlineMatchRepository.GLOBAL_MATCHMAKING_TIMEOUT_SECONDS.toFloat()
                                    LinearProgressIndicator(
                                        progress = { elapsedFraction.coerceAtLeast(0.06f) },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = RoyalBlue
                                    )
                                    OutlinedButton(
                                        onClick = onCancelGlobalMatchmaking,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("cancel_global_matchmaking_button"),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, RoyalError.copy(alpha = 0.65f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalError)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Cancel Search", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }

                    // Selectable Time Control Presets (Saved & carried directly into matches)
                    RoyalSectionHeader(
                        title = stringResource(R.string.online_preferred_clock),
                        trailingLabel = "Active"
                    )

                    val rows = TimeControl.entries.chunked(columns)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { tc ->
                                    val isSelected = preferences.defaultTimeControl == tc
                                    Card(
                                        onClick = {
                                            if (!matchmakingState.isSearching) {
                                                onSelectTimeControl(tc)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("time_control_${tc.id}"),
                                        shape = MaterialTheme.shapes.medium,
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            }
                                        ),
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) RoyalGold else extended.cardBorder
                                        ),
                                        elevation = CardDefaults.cardElevation(
                                            defaultElevation = if (isSelected) 4.dp else 1.dp
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Timer,
                                                    contentDescription = null,
                                                    tint = if (isSelected) RoyalGold else MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.CheckCircle,
                                                        contentDescription = null,
                                                        tint = RoyalGold,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = tc.label,
                                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (isSelected) PureWhite else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = tc.category,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isSelected) SkyBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                repeat(columns - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Primary Online Matchmaking + Friend Rooms + Offline Practice
                    Surface(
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
                            Text(
                                text = "Play Online (${preferences.defaultTimeControl.category} ${preferences.defaultTimeControl.label})",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Search for a real waiting player worldwide in Firebase Firestore for 15 seconds, with instant automatic pairing against a realistic AI opponent if no human joins.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Button(
                                onClick = onStartGlobalMatchmaking,
                                enabled = !matchmakingState.isSearching,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("online_find_global_match_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RoyalBlue,
                                    contentColor = PureWhite
                                )
                            ) {
                                Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (matchmakingState.isSearching) {
                                        "Searching Global Arena..."
                                    } else {
                                        "Find Global Match"
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }

                            Button(
                                onClick = onPlayWithFriend,
                                enabled = !matchmakingState.isSearching,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("online_play_with_friend_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RoyalGold,
                                    contentColor = RoyalInk
                                )
                            ) {
                                Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Play with Friend (Create / Join Room Code)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onLaunchOfflinePractice(OfflineOpponentMode.ENGINE) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("online_launch_ai_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.2.dp, RoyalBlue)
                                ) {
                                    Icon(Icons.Rounded.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Play vs AI", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                }

                                OutlinedButton(
                                    onClick = { onLaunchOfflinePractice(OfflineOpponentMode.PASS_AND_PLAY) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("online_launch_pass_play_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.2.dp, RoyalBlue)
                                ) {
                                    Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pass & Play", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                }
                            }
                        }
                    }

                    RoadmapTransparencyCard(
                        badgeText = "ONLINE ARENA ENGINE",
                        title = "Real-Time Matchmaking & WebRTC Voice",
                        description = "Live Cloud Firestore matchmaking searches for real players for 15 seconds and automatically pairs you with a realistic AI opponent (1150–1300 ELO) so matches start immediately.",
                        milestones = listOf(
                            RoadmapMilestone("Real-time Firestore matchmaking + 15-second auto AI Bot fallback", isReady = true),
                            RoadmapMilestone("Private 6-character Friend Rooms with WhatsApp invite & WebRTC voice chat", isReady = true),
                            RoadmapMilestone("Auto-reconnect & 30-second opponent disconnect protection", isReady = true)
                        )
                    )
                }
            }
        }
    }

    if (matchmakingState.showNoInternetDialog) {
        AlertDialog(
            onDismissRequest = onDismissNoInternetDialog,
            modifier = Modifier.testTag("play_online_no_internet_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WifiOff,
                    contentDescription = null,
                    tint = RoyalError,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = "No Internet Connection",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    text = matchmakingState.noInternetMessage.ifBlank {
                        "Mobile data or Wi-Fi is off, or there is no active internet package. Please turn on internet access and try again."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissNoInternetDialog()
                        onStartGlobalMatchmaking()
                    },
                    modifier = Modifier.testTag("no_internet_retry_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RoyalBlue,
                        contentColor = PureWhite
                    )
                ) {
                    Text("Try Again")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissNoInternetDialog,
                    modifier = Modifier.testTag("no_internet_dismiss_button")
                ) {
                    Text("OK")
                }
            }
        )
    }
}
