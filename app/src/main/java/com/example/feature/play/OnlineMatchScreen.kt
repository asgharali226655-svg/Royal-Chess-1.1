package com.example.feature.play

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.ads.AdConfig
import com.example.core.ads.RoyalBannerAdSlot
import com.example.core.ads.UnityAdsManager
import com.example.core.chess.model.BoardTheme
import com.example.core.chess.model.ChessPiece
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceStyle
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.TimeControl
import com.example.core.voice.VoiceChatUiState
import com.example.data.firebase.OnlineRoomPhase
import com.example.data.firebase.UserReportReason
import com.example.data.preferences.MatchOutcome
import com.example.data.preferences.UserPreferences
import com.example.ui.components.BoardAppearanceActionButton
import com.example.ui.components.BoardAppearanceBottomSheet
import com.example.ui.components.ChessBoardView
import com.example.ui.components.ChessPieceVector
import com.example.ui.components.MatchEndOutcomeInfo
import com.example.ui.components.MatchEndResultDialog
import com.example.ui.components.MicrophoneRationaleDialog
import com.example.ui.components.PillTone
import com.example.ui.components.ReportOrBlockUserDialog
import com.example.ui.components.RoyalPlayerAvatar
import com.example.ui.components.RoyalSubScreenTopBar
import com.example.ui.components.SoundEffectsToggleButton
import com.example.ui.components.StatusPill
import com.example.ui.components.resolveOnlineMatchEndInfo
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalError
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalInk
import com.example.ui.theme.RoyalSuccess

@Composable
fun OnlineMatchScreen(
    roomCode: String,
    assignedColor: PieceColor,
    isPrivateRoom: Boolean = false,
    preferences: UserPreferences,
    onSelectBoardTheme: (BoardTheme) -> Unit,
    onSelectPieceStyle: (PieceStyle) -> Unit,
    onOpenVipPass: () -> Unit = {},
    onToggleSound: (Boolean) -> Unit,
    onRecordMatchResult: (MatchOutcome, Int, String, String, (Int) -> Unit) -> Unit,
    onReportUser: (
        reportedUserId: String,
        reportedDisplayName: String,
        reason: UserReportReason,
        details: String,
        roomCode: String,
        alsoBlock: Boolean,
        onComplete: (String) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onBlockUser: (String) -> Unit = {},
    onUnblockUser: (String) -> Unit = {},
    onExitMatch: () -> Unit,
    modifier: Modifier = Modifier,
    onlineViewModel: OnlineMatchViewModel = viewModel()
) {
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findOnlineHostActivity() }
    val uiState by onlineViewModel.uiState.collectAsStateWithLifecycle()
    val voiceState by onlineViewModel.voiceState.collectAsStateWithLifecycle()
    val completedEvent by onlineViewModel.completedEvent.collectAsStateWithLifecycle()

    var showLeaveConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var showResignDialog by rememberSaveable { mutableStateOf(false) }
    var showAppearanceSheet by rememberSaveable { mutableStateOf(false) }
    var showMicRationaleDialog by rememberSaveable { mutableStateOf(false) }
    var showReportBlockDialog by rememberSaveable { mutableStateOf(false) }
    var safetyConfirmationMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var micPermissionDeniedHint by rememberSaveable { mutableStateOf(false) }
    var isExitingWithAd by rememberSaveable { mutableStateOf(false) }
    var dismissedResultDialog by rememberSaveable(roomCode) { mutableStateOf(false) }

    LaunchedEffect(uiState.isMatchOver) {
        if (uiState.isMatchOver) {
            showLeaveConfirmDialog = false
            showResignDialog = false
        }
    }

    fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDeniedHint = false
            onlineViewModel.onAudioPermissionGranted(roomCode, preferences)
        } else {
            micPermissionDeniedHint = true
            onlineViewModel.onAudioPermissionDenied()
        }
    }

    LaunchedEffect(roomCode, assignedColor, isPrivateRoom) {
        onlineViewModel.attachToRoom(
            roomCode = roomCode,
            assignedColor = assignedColor,
            preferences = preferences,
            hasAudioPermission = hasRecordAudioPermission(),
            isPrivateRoom = isPrivateRoom
        )
    }

    DisposableEffect(roomCode) {
        onDispose {
            onlineViewModel.onVoiceScreenDisposed()
        }
    }

    LaunchedEffect(preferences.soundEnabled) {
        onlineViewModel.updateSoundPreference(preferences.soundEnabled)
    }

    LaunchedEffect(completedEvent) {
        val event = completedEvent ?: return@LaunchedEffect
        val mode = when {
            uiState.session?.isAiFallback == true -> "online_ai_fallback"
            isPrivateRoom || uiState.session?.isPrivateRoom == true -> "friend_room"
            else -> "online_global"
        }
        onRecordMatchResult(event.outcome, event.opponentElo, mode, event.opponentLabel) { delta ->
            onlineViewModel.acknowledgeEloDelta(delta)
        }
    }

    val isActiveOngoing = !uiState.isMatchOver && uiState.session?.phase == OnlineRoomPhase.ACTIVE

    // Intercept system Back press during active online gameplay to prevent accidental resignations
    BackHandler(enabled = isActiveOngoing) {
        showLeaveConfirmDialog = true
    }

    fun exitMatchWithOptionalInterstitial() {
        if (isExitingWithAd) return
        if (uiState.isMatchOver) {
            isExitingWithAd = true
            UnityAdsManager.showPostMatchInterstitial(hostActivity) {
                onlineViewModel.leaveAndResignIfActive {
                    isExitingWithAd = false
                    onExitMatch()
                }
            }
        } else {
            onlineViewModel.leaveAndResignIfActive(onExitMatch)
        }
    }

    BackHandler(enabled = uiState.isMatchOver) {
        exitMatchWithOptionalInterstitial()
    }

    fun handleBackAction() {
        if (isActiveOngoing) {
            showLeaveConfirmDialog = true
        } else {
            exitMatchWithOptionalInterstitial()
        }
    }

    val session = uiState.session
    val opponentColor = if (assignedColor == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
    val opponentUserId = when {
        session == null -> "opponent_$roomCode"
        opponentColor == PieceColor.WHITE -> session.whiteUid.ifBlank { "opponent_white_$roomCode" }
        else -> session.blackUid.ifBlank { "opponent_black_$roomCode" }
    }
    val opponentDisplayName = when {
        session == null -> "Opponent"
        opponentColor == PieceColor.WHITE -> session.whiteName
        else -> session.blackName
    }
    val isOpponentBlocked = opponentUserId in preferences.blockedUserIds

    LaunchedEffect(isOpponentBlocked) {
        if (isOpponentBlocked) {
            onlineViewModel.setOpponentAudioMuted(true)
        }
    }

    // Strictly static orientation: Black at top, White at bottom
    val topColor = PieceColor.BLACK
    val bottomColor = PieceColor.WHITE

    fun nameFor(color: PieceColor): String = when {
        session == null -> if (color == assignedColor) preferences.displayName else "Opponent"
        color == PieceColor.WHITE -> session.whiteName
        else -> session.blackName
    }

    fun avatarFor(color: PieceColor): String {
        if (color == opponentColor && isOpponentBlocked) return ""
        return when {
            session == null -> if (color == assignedColor) preferences.avatarUrl else ""
            color == PieceColor.WHITE -> session.whiteAvatarUrl.ifBlank {
                if (assignedColor == PieceColor.WHITE) preferences.avatarUrl else ""
            }
            else -> session.blackAvatarUrl.ifBlank {
                if (assignedColor == PieceColor.BLACK) preferences.avatarUrl else ""
            }
        }
    }

    fun eloFor(color: PieceColor): Int = when {
        session == null -> preferences.localElo
        color == PieceColor.WHITE -> session.whiteElo
        else -> session.blackElo
    }

    fun countryFor(color: PieceColor): String = when {
        session == null -> if (color == assignedColor) preferences.regionCode else ""
        color == PieceColor.WHITE -> session.whiteCountryCode
        else -> session.blackCountryCode
    }

    fun capturedBy(color: PieceColor): List<ChessPiece> =
        if (color == PieceColor.WHITE) uiState.gameState.capturedByWhite else uiState.gameState.capturedByBlack

    fun clockMillis(color: PieceColor): Long =
        if (color == PieceColor.WHITE) uiState.whiteTimeMillis else uiState.blackTimeMillis

    val timeControl = TimeControl.fromId(session?.timeControlId ?: preferences.defaultTimeControl.id)
    val matchEndInfo: MatchEndOutcomeInfo? = if (uiState.isMatchOver) {
        resolveOnlineMatchEndInfo(
            status = uiState.gameState.status,
            endReason = session?.endReason,
            winnerColorName = session?.winnerColor,
            myColor = uiState.myColor,
            whiteName = nameFor(PieceColor.WHITE),
            blackName = nameFor(PieceColor.BLACK)
        )
    } else {
        null
    }

    Scaffold(
        modifier = modifier.testTag("online_match_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            val isGlobalArenaMatch = session?.isAiFallback == true
            val modeLabel = when {
                isGlobalArenaMatch -> "Global Arena"
                session?.isCloudBacked == true -> "Cloud Live"
                else -> "Friend Room"
            }
            RoyalSubScreenTopBar(
                title = if (isGlobalArenaMatch) "Global Match" else "Room $roomCode",
                subtitle = "${timeControl.category} (${timeControl.label}) • $modeLabel",
                onNavigateBack = ::handleBackAction,
                centerTitle = false,
                actions = {
                    BoardAppearanceActionButton(
                        onClick = { showAppearanceSheet = true },
                        testTag = "online_appearance_button"
                    )
                    SoundEffectsToggleButton(
                        soundEnabled = preferences.soundEnabled,
                        onToggle = onToggleSound,
                        testTag = "online_sound_toggle_button"
                    )
                    if (!isGlobalArenaMatch) {
                        IconButton(
                            onClick = { shareRoomCodeOnWhatsApp(context, roomCode, timeControl) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("online_share_room_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share room code on WhatsApp",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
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
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Network Auto-Reconnect Banner
                AnimatedVisibility(visible = uiState.isReconnecting) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 980.dp)
                            .testTag("online_reconnecting_banner"),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, RoyalError.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiOff,
                                contentDescription = null,
                                tint = RoyalError,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Connection interrupted — Auto-reconnecting to match state...",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                // 30-Second Opponent Disconnect Grace Countdown Banner
                val graceSec = uiState.opponentDisconnectCountdownSec
                AnimatedVisibility(visible = graceSec != null && !uiState.isMatchOver) {
                    val remaining = graceSec ?: 0
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 980.dp)
                            .testTag("online_disconnect_grace_banner"),
                        shape = RoundedCornerShape(12.dp),
                        color = RoyalGold.copy(alpha = 0.2f),
                        border = BorderStroke(1.2.dp, RoyalGold)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Opponent disconnected — Victory by abandonment in ${remaining}s",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = RoyalInk
                            )
                            LinearProgressIndicator(
                                progress = { remaining.toFloat() / OnlineMatchViewModel.DISCONNECT_GRACE_SECONDS },
                                modifier = Modifier.fillMaxWidth(),
                                color = RoyalBlue
                            )
                        }
                    }
                }

                // Compact Non-Overlapping In-Game WebRTC Voice Chat & Safety Control Bar
                OnlineVoiceControlBar(
                    voiceState = voiceState,
                    micPermissionDenied = micPermissionDeniedHint,
                    isOpponentBlocked = isOpponentBlocked,
                    onToggleMic = {
                        if (voiceState.isBotMatch) return@OnlineVoiceControlBar
                        if (voiceState.isMicMuted && !hasRecordAudioPermission()) {
                            // Play Store requirement: show clear runtime rationale BEFORE requesting RECORD_AUDIO
                            showMicRationaleDialog = true
                        } else {
                            onlineViewModel.toggleMicMute(hasRecordAudioPermission())
                        }
                    },
                    onToggleSpeaker = onlineViewModel::toggleSpeaker,
                    onOpenReportBlock = { showReportBlockDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 980.dp)
                )

                AnimatedVisibility(visible = !safetyConfirmationMessage.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 980.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = safetyConfirmationMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                // Waiting for friend banner if room is still WAITING
                AnimatedVisibility(visible = session?.phase == OnlineRoomPhase.WAITING) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 980.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Waiting for Friend to Join Room $roomCode",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = RoyalBlue
                                )
                                Text(
                                    text = "Share the code so your opponent can join directly.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { shareRoomCodeOnWhatsApp(context, roomCode, timeControl) },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("WhatsApp")
                            }
                        }
                    }
                }

                // Status + Post-Match Summary + Post-Match Banner Ad (never overlapping board)
                OnlineMatchStatusCard(
                    uiState = uiState,
                    matchEndInfo = matchEndInfo,
                    isVipAdFree = preferences.isVipActive,
                    onGoToHome = ::exitMatchWithOptionalInterstitial,
                    onOpenResultSummary = { dismissedResultDialog = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = if (isWide) 980.dp else 560.dp)
                )

                val boardColumnModifier = if (isWide) {
                    Modifier.widthIn(max = 540.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                }

                Column(
                    modifier = boardColumnModifier,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OnlinePlayerBanner(
                        displayName = nameFor(topColor),
                        countryCode = countryFor(topColor),
                        avatarUrl = avatarFor(topColor),
                        elo = eloFor(topColor),
                        pieceColor = topColor,
                        isActiveTurn = uiState.gameState.activeColor == topColor && !uiState.isMatchOver,
                        isBlocked = topColor == opponentColor && isOpponentBlocked,
                        capturedPieces = capturedBy(topColor),
                        timeMillis = clockMillis(topColor)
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
                        onSquareClick = onlineViewModel::onSquareTapped
                    )

                    OnlinePlayerBanner(
                        displayName = nameFor(bottomColor),
                        countryCode = countryFor(bottomColor),
                        avatarUrl = avatarFor(bottomColor),
                        elo = eloFor(bottomColor),
                        pieceColor = bottomColor,
                        isActiveTurn = uiState.gameState.activeColor == bottomColor && !uiState.isMatchOver,
                        isBlocked = bottomColor == opponentColor && isOpponentBlocked,
                        capturedPieces = capturedBy(bottomColor),
                        timeMillis = clockMillis(bottomColor)
                    )

                    // Match Control (Resign)
                    OutlinedButton(
                        onClick = { showResignDialog = true },
                        enabled = !uiState.isMatchOver,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("online_resign_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalError),
                        border = BorderStroke(
                            1.dp,
                            if (uiState.isMatchOver) MaterialTheme.colorScheme.outline else RoyalError.copy(alpha = 0.55f)
                        )
                    ) {
                        Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Resign Match")
                    }

                    // Compact Move History strip
                    OnlineMoveHistoryStrip(moves = uiState.gameState.moveHistory.map { it.san })
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Pawn Promotion Dialog
    if (uiState.pendingPromotionMoves.isNotEmpty()) {
        val color = uiState.pendingPromotionMoves.first().piece.color
        AlertDialog(
            onDismissRequest = onlineViewModel::dismissPromotionDialog,
            title = { Text("Promote Pawn") },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT).forEach { promoType ->
                        Surface(
                            onClick = { onlineViewModel.onPromotionSelected(promoType) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, RoyalBlue),
                            modifier = Modifier.size(62.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(6.dp)
                            ) {
                                ChessPieceVector(
                                    type = promoType,
                                    color = color,
                                    pieceStyle = preferences.pieceStyle,
                                    modifier = Modifier.size(42.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onlineViewModel::dismissPromotionDialog) {
                    Text("Cancel")
                }
            }
        )
    }

    // Accidental Back-Press Confirmation Dialog (Google Play UX Safeguard)
    if (showLeaveConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirmDialog = false },
            title = { Text("Leave Match?") },
            text = {
                Text("Leaving an active online match will count as a resignation.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveConfirmDialog = false
                        onlineViewModel.leaveAndResignIfActive(onExitMatch)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalError),
                    modifier = Modifier.testTag("online_confirm_leave_button")
                ) {
                    Text("Leave & Resign")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLeaveConfirmDialog = false },
                    modifier = Modifier.testTag("online_stay_in_match_button")
                ) {
                    Text("Keep Playing")
                }
            }
        )
    }

    if (showResignDialog) {
        AlertDialog(
            onDismissRequest = { showResignDialog = false },
            title = { Text("Resign Online Match?") },
            text = { Text("Are you sure you want to resign and award victory to your opponent?") },
            confirmButton = {
                Button(
                    onClick = {
                        showResignDialog = false
                        onlineViewModel.resignMatch()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalError)
                ) {
                    Text("Resign")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResignDialog = false }) {
                    Text("Cancel")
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

    if (showMicRationaleDialog) {
        MicrophoneRationaleDialog(
            onContinueToPermission = {
                showMicRationaleDialog = false
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onDismiss = { showMicRationaleDialog = false }
        )
    }

    if (showReportBlockDialog) {
        ReportOrBlockUserDialog(
            targetUserId = opponentUserId,
            targetDisplayName = opponentDisplayName,
            isBlocked = isOpponentBlocked,
            showMuteAudioOption = true,
            isOpponentAudioMuted = voiceState.isOpponentMuted,
            onToggleMuteAudio = onlineViewModel::setOpponentAudioMuted,
            onToggleBlock = { shouldBlock ->
                if (shouldBlock) {
                    onBlockUser(opponentUserId)
                    onlineViewModel.setOpponentAudioMuted(true)
                    safetyConfirmationMessage = "Blocked $opponentDisplayName & muted incoming voice audio."
                } else {
                    onUnblockUser(opponentUserId)
                    onlineViewModel.setOpponentAudioMuted(false)
                    safetyConfirmationMessage = "Unblocked $opponentDisplayName."
                }
                showReportBlockDialog = false
            },
            onSubmitReport = { reason, details, alsoBlock ->
                if (alsoBlock) {
                    onlineViewModel.setOpponentAudioMuted(true)
                }
                onReportUser(
                    opponentUserId,
                    opponentDisplayName,
                    reason,
                    details,
                    roomCode,
                    alsoBlock
                ) { feedback ->
                    safetyConfirmationMessage = feedback
                }
                showReportBlockDialog = false
            },
            onDismiss = { showReportBlockDialog = false }
        )
    }

    if (uiState.isMatchOver && matchEndInfo != null && !dismissedResultDialog) {
        MatchEndResultDialog(
            outcomeInfo = matchEndInfo,
            eloDelta = uiState.lastRecordedEloDelta,
            onGoToHome = ::exitMatchWithOptionalInterstitial,
            onDismissToBoard = { dismissedResultDialog = true },
            dialogTestTag = "online_match_end_dialog",
            goHomeTestTag = "online_match_end_go_home_button",
            viewBoardTestTag = "online_match_end_view_board_button"
        )
    }
}

@Composable
private fun OnlineVoiceControlBar(
    voiceState: VoiceChatUiState,
    micPermissionDenied: Boolean,
    isOpponentBlocked: Boolean,
    onToggleMic: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onOpenReportBlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val isPermissionDenied = !voiceState.isBotMatch && (micPermissionDenied || voiceState.isPermissionDenied)
    val isLiveMic = !voiceState.isBotMatch && !isPermissionDenied && !voiceState.isMicMuted
    val isSpeakerMuted = !voiceState.isBotMatch && voiceState.isOpponentMuted
    Surface(
        modifier = modifier.testTag("online_voice_control_bar"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            when {
                isLiveMic && voiceState.isConnected -> RoyalSuccess
                isPermissionDenied -> RoyalError.copy(alpha = 0.55f)
                else -> extended.cardBorder
            }
        ),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (voiceState.isBotMatch) "Bot Match" else "Voice Chat",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StatusPill(
                        text = when {
                            voiceState.isBotMatch -> "BOT MATCH"
                            isPermissionDenied -> "MIC DENIED"
                            isLiveMic -> "MIC LIVE"
                            else -> "MUTED"
                        },
                        tone = when {
                            voiceState.isBotMatch -> PillTone.NEUTRAL
                            isPermissionDenied -> PillTone.NEUTRAL
                            isLiveMic -> PillTone.ROYAL
                            else -> PillTone.NEUTRAL
                        }
                    )
                    if (isSpeakerMuted) {
                        StatusPill(
                            text = "SPEAKER MUTED",
                            tone = PillTone.NEUTRAL
                        )
                    }
                }
                Text(
                    text = when {
                        voiceState.isBotMatch -> "Bot Match — Voice chat disabled for AI opponents"
                        isPermissionDenied -> "Allow microphone permission to talk"
                        else -> voiceState.statusText
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isPermissionDenied) RoyalError else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = onToggleMic,
                    enabled = !voiceState.isBotMatch,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("online_voice_mic_toggle")
                ) {
                    Icon(
                        imageVector = if (voiceState.isBotMatch || voiceState.isMicMuted || isPermissionDenied) {
                            Icons.Rounded.MicOff
                        } else {
                            Icons.Rounded.Mic
                        },
                        contentDescription = when {
                            voiceState.isBotMatch -> "Bot match voice chat disabled"
                            isPermissionDenied -> "Microphone permission denied"
                            voiceState.isMicMuted -> "Unmute microphone"
                            else -> "Mute microphone"
                        },
                        tint = when {
                            voiceState.isBotMatch -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            isPermissionDenied || voiceState.isMicMuted -> RoyalError
                            else -> RoyalBlue
                        }
                    )
                }

                IconButton(
                    onClick = onToggleSpeaker,
                    enabled = !voiceState.isBotMatch,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("online_voice_speaker_toggle")
                ) {
                    Icon(
                        imageVector = if (!isSpeakerMuted && !voiceState.isBotMatch) {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        },
                        contentDescription = if (isSpeakerMuted) "Unmute incoming speaker" else "Mute incoming speaker",
                        tint = when {
                            voiceState.isBotMatch -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            isSpeakerMuted -> RoyalError
                            else -> RoyalBlue
                        }
                    )
                }

                IconButton(
                    onClick = onOpenReportBlock,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("online_report_block_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Report,
                        contentDescription = "Report or block opponent",
                        tint = if (isOpponentBlocked || voiceState.isOpponentMuted) RoyalError else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OnlinePlayerBanner(
    displayName: String,
    countryCode: String = "",
    avatarUrl: String,
    elo: Int,
    pieceColor: PieceColor,
    isActiveTurn: Boolean,
    isBlocked: Boolean = false,
    capturedPieces: List<ChessPiece>,
    timeMillis: Long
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
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RoyalPlayerAvatar(
                    avatarUrl = avatarUrl,
                    displayName = displayName,
                    size = 38.dp,
                    borderWidth = if (isActiveTurn) 2.dp else 1.2.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val badgeSuffix = if (countryCode.isNotBlank()) " [$countryCode]" else ""
                        Text(
                            text = "$displayName$badgeSuffix • $elo",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isBlocked) {
                            StatusPill(text = "BLOCKED", tone = PillTone.NEUTRAL)
                        }
                    }
                    val capturedStr = capturedPieces.joinToString("") { it.glyph }
                    Text(
                        text = capturedStr.ifEmpty { if (pieceColor == PieceColor.WHITE) "White" else "Black" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isActiveTurn) RoyalBlue else MaterialTheme.colorScheme.surfaceVariant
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
                        text = formatOnlineClock(timeMillis),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (isActiveTurn) PureWhite else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun OnlineMatchStatusCard(
    uiState: OnlineMatchUiState,
    matchEndInfo: MatchEndOutcomeInfo?,
    isVipAdFree: Boolean,
    onGoToHome: () -> Unit,
    onOpenResultSummary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOver = uiState.isMatchOver
    val isCheck = uiState.gameState.status == com.example.core.chess.engine.GameStatus.CHECK

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = when {
                isOver -> RoyalBlue
                isCheck -> RoyalError.copy(alpha = 0.12f)
                else -> MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                1.2.dp,
                when {
                    isOver -> RoyalGold
                    isCheck -> RoyalError
                    else -> RoyalChessThemeTokens.extendedColors.cardBorder
                }
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val mySideLabel = if (uiState.myColor == PieceColor.WHITE) "White" else "Black"
                    val isMyTurn = uiState.gameState.activeColor == uiState.myColor
                    val activeSideLabel = if (uiState.gameState.activeColor == PieceColor.WHITE) "White" else "Black"
                    Text(
                        text = when {
                            isOver -> matchEndInfo?.let { "${it.headline} — ${it.reason}" }
                                ?: (uiState.matchEndSummaryOverride ?: uiState.gameState.status.displaySummary())
                            isCheck && isMyTurn -> "Check! Your Turn ($mySideLabel)"
                            isCheck -> "Check! Opponent ($activeSideLabel) to respond"
                            isMyTurn -> "Your Turn ($mySideLabel)"
                            else -> "Opponent's Turn ($activeSideLabel)"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = when {
                            isOver -> PureWhite
                            isCheck -> RoyalError
                            isMyTurn -> RoyalBlue
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                    if (!isOver) {
                        Text(
                            text = "You play as $mySideLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        if (matchEndInfo != null) {
                            Text(
                                text = matchEndInfo.compactSummary(),
                                style = MaterialTheme.typography.bodySmall,
                                color = PureWhite.copy(alpha = 0.9f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (uiState.lastRecordedEloDelta != null) {
                            val sign = if (uiState.lastRecordedEloDelta >= 0) "+" else ""
                            Text(
                                text = "Rating Update: $sign${uiState.lastRecordedEloDelta} ELO",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = RoyalGold
                            )
                        }
                    }
                }

                if (isOver) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(
                            onClick = onOpenResultSummary,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Result",
                                color = PureWhite,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        Button(
                            onClick = onGoToHome,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalGold,
                                contentColor = RoyalInk
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("online_return_home_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Go to Home",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }

        // Dedicated Post-Match Banner Ad slot shown only when online match finishes for non-VIP players
        AnimatedVisibility(visible = isOver && !isVipAdFree) {
            RoyalBannerAdSlot(
                adUnitId = AdConfig.BANNER_POST_MATCH_AD_UNIT_ID,
                testTag = "online_post_match_banner_ad",
                isVipAdFree = isVipAdFree
            )
        }
    }
}

@Composable
private fun OnlineMoveHistoryStrip(moves: List<String>) {
    val extended = RoyalChessThemeTokens.extendedColors
    val pairs = moves.chunked(2)

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Move History (${moves.size} ply)",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (pairs.isEmpty()) {
                Text(
                    text = "Moves sync automatically in real time.",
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
                    pairs.forEachIndexed { idx, pair ->
                        val label = buildString {
                            append("${idx + 1}. ${pair[0]}")
                            if (pair.size > 1) append(" ${pair[1]}")
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatOnlineClock(millis: Long): String {
    val totalSeconds = (millis / 1_000L).coerceAtLeast(0L)
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return "%02d:%02d".format(mins, secs)
}

private tailrec fun Context.findOnlineHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findOnlineHostActivity()
    else -> null
}
