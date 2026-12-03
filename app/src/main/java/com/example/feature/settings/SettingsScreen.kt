package com.example.feature.settings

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.core.chess.model.BoardState
import com.example.core.chess.model.BoardTheme
import com.example.core.chess.model.PieceStyle
import com.example.core.chess.model.ThemeTier
import com.example.data.preferences.UserPreferences
import com.example.ui.components.BoardThemeSelectorGrid
import com.example.ui.components.ChessBoardView
import com.example.ui.components.CoinThemeUnlockDialog
import com.example.ui.components.DeleteAccountConfirmationDialog
import com.example.ui.components.PieceStyleSelectorGrid
import com.example.ui.components.PillTone
import com.example.ui.components.RoyalCoinsBadge
import com.example.ui.components.RoyalSectionHeader
import com.example.ui.components.RoyalSubScreenTopBar
import com.example.ui.components.RoyalWideActionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalError
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalGoldDeep
import com.example.ui.theme.RoyalInk

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    isCloudSyncConfigured: Boolean = false,
    isDeletingAccount: Boolean = false,
    accountActionError: String? = null,
    onSelectBoardTheme: (BoardTheme) -> Unit,
    onSelectPieceStyle: (PieceStyle) -> Unit,
    onToggleCoordinates: (Boolean) -> Unit,
    onToggleLegalMoves: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onResetLocalStats: () -> Unit,
    onOpenThemesStore: () -> Unit = {},
    onOpenVipPass: () -> Unit = {},
    onOpenFeedbackDialog: () -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit = {},
    onUnblockUser: (String) -> Unit = {},
    onOpenAuth: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: (confirmPassword: String?) -> Unit = {},
    onClearAccountError: () -> Unit = {},
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val previewBoard = remember { BoardState.initial() }
    val scrollState = rememberScrollState()
    var showResetStatsDialog by rememberSaveable { mutableStateOf(false) }
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteAccountDialog by rememberSaveable { mutableStateOf(false) }
    var pendingBoardUnlock by remember { mutableStateOf<BoardTheme?>(null) }
    var pendingPieceUnlock by remember { mutableStateOf<PieceStyle?>(null) }

    Scaffold(
        modifier = modifier.testTag("settings_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RoyalSubScreenTopBar(
                title = stringResource(R.string.settings_title),
                subtitle = stringResource(R.string.settings_subtitle),
                onNavigateBack = onNavigateBack,
                actions = {
                    RoyalCoinsBadge(
                        coins = preferences.royalCoins,
                        modifier = Modifier.padding(end = 10.dp),
                        testTag = "settings_royal_coins_badge"
                    )
                }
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
                    .widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Live Board & Pieces Preview
                RoyalSectionHeader(
                    title = "Board & Pieces",
                    trailingLabel = preferences.boardTheme.label
                )

                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extended.cardBorder),
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ChessBoardView(
                            boardState = previewBoard,
                            boardTheme = preferences.boardTheme,
                            pieceStyle = preferences.pieceStyle,
                            showCoordinates = preferences.showCoordinates,
                            interactive = false,
                            modifier = Modifier.widthIn(max = 260.dp)
                        )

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

                        Button(
                            onClick = onOpenThemesStore,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_open_themes_store_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalGold,
                                contentColor = RoyalInk
                            )
                        ) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Open Full Luxury Themes Store",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                // Royal VIP Pass & Support Quick Actions
                RoyalWideActionCard(
                    title = if (preferences.isVipActive) "Royal VIP Pass Active" else "Royal VIP Pass",
                    subtitle = if (preferences.isVipActive) {
                        "Ad-free gameplay, 24K VIP themes, VIP Crown & 2x puzzle coins enabled"
                    } else {
                        "Remove all ads, unlock 24K Gold & Diamond sets, get VIP Crown & 2x coins"
                    },
                    icon = Icons.Rounded.WorkspacePremium,
                    badgeText = if (preferences.isVipActive) "ACTIVE" else "VIP",
                    badgeTone = PillTone.GOLD,
                    iconTint = RoyalGoldDeep,
                    iconBackground = extended.goldContainer,
                    testTag = "settings_royal_vip_card",
                    onClick = onOpenVipPass
                )

                RoyalWideActionCard(
                    title = "Feedback & Contact Us",
                    subtitle = "Send a bug report, feature idea, or email ROYAL CHESS Support",
                    icon = Icons.Rounded.Feedback,
                    badgeText = null,
                    iconTint = MaterialTheme.colorScheme.primary,
                    iconBackground = MaterialTheme.colorScheme.primaryContainer,
                    testTag = "settings_feedback_contact_card",
                    onClick = onOpenFeedbackDialog
                )

                // Real Persisted Switches
                RoyalSectionHeader(title = stringResource(R.string.settings_gameplay_prefs))

                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extended.cardBorder),
                    shadowElevation = 2.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsToggleRow(
                            title = stringResource(R.string.settings_show_coordinates),
                            description = stringResource(R.string.settings_show_coordinates_desc),
                            checked = preferences.showCoordinates,
                            onCheckedChange = onToggleCoordinates,
                            testTag = "settings_switch_coordinates"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsToggleRow(
                            title = stringResource(R.string.settings_legal_hints),
                            description = stringResource(R.string.settings_legal_hints_desc),
                            checked = preferences.highlightLegalMoves,
                            onCheckedChange = onToggleLegalMoves,
                            testTag = "settings_switch_legal_moves"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsToggleRow(
                            title = stringResource(R.string.settings_sound_effects),
                            description = stringResource(R.string.settings_sound_effects_desc),
                            checked = preferences.soundEnabled,
                            onCheckedChange = onToggleSound,
                            testTag = "settings_switch_sound"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsToggleRow(
                            title = stringResource(R.string.settings_haptics),
                            description = stringResource(R.string.settings_haptics_desc),
                            checked = preferences.hapticsEnabled,
                            onCheckedChange = onToggleHaptics,
                            testTag = "settings_switch_haptics"
                        )
                    }
                }

                // Account & Session Management
                RoyalSectionHeader(title = "Account & Local Data")

                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extended.cardBorder),
                    shadowElevation = 2.dp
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = preferences.displayName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = if (preferences.isLoggedIn) {
                                        "${preferences.authEmail} • ${if (isCloudSyncConfigured) "Firebase Sync" else "Local Mode"}"
                                    } else {
                                        "Playing in Guest Mode (${if (isCloudSyncConfigured) "Firebase Ready" else "Local Fallback"})"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = if (preferences.isLoggedIn) "SIGNED IN" else "GUEST",
                                tone = if (preferences.isLoggedIn) PillTone.ROYAL else PillTone.GOLD
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!preferences.isLoggedIn) {
                                Button(
                                    onClick = onOpenAuth,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("settings_sign_in_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = PureWhite)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Sign In")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { showSignOutDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("settings_sign_out_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, RoyalError.copy(alpha = 0.6f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalError)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Sign Out")
                                }
                            }

                            OutlinedButton(
                                onClick = { showResetStatsDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_reset_stats_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reset Stats")
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenPrivacyPolicy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_privacy_policy_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Policy, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Privacy & Terms")
                            }

                            OutlinedButton(
                                onClick = {
                                    onClearAccountError()
                                    showDeleteAccountDialog = true
                                },
                                enabled = !isDeletingAccount,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_delete_account_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, RoyalError),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalError)
                            ) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Delete Account")
                            }
                        }

                        if (preferences.blockedUserIds.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "Blocked Players (${preferences.blockedUserIds.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            preferences.blockedUserIds.sorted().forEach { blockedId ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Player ID: ${blockedId.take(18)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        onClick = { onUnblockUser(blockedId) },
                                        modifier = Modifier.testTag("settings_unblock_${blockedId.take(12)}")
                                    ) {
                                        Text("Unblock")
                                    }
                                }
                            }
                        }

                        if (!accountActionError.isNullOrBlank()) {
                            Text(
                                text = accountActionError,
                                style = MaterialTheme.typography.bodySmall,
                                color = RoyalError
                            )
                        }
                    }
                }

                // About Royal Chess Card
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extended.cardBorder),
                    shadowElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.settings_about_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            StatusPill(text = "v1.1", tone = PillTone.GOLD)
                        }
                        Text(
                            text = "Built natively in Kotlin, Jetpack Compose, and Material 3 with a complete FIDE chess engine, minimax AI, playable puzzles, WebRTC voice chat, Unity Ads + Google AdMob, and Firebase Auth + Cloud Firestore sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showResetStatsDialog) {
        AlertDialog(
            onDismissRequest = { showResetStatsDialog = false },
            title = { Text("Reset Local Stats?") },
            text = { Text("This resets your local match record, ELO rating (to 1200), solved puzzles, and completed lessons on this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        showResetStatsDialog = false
                        onResetLocalStats()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalError),
                    modifier = Modifier.testTag("settings_confirm_reset_button")
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetStatsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteAccountDialog) {
        DeleteAccountConfirmationDialog(
            isSignedInEmailAccount = preferences.isLoggedIn && preferences.authEmail.isNotBlank(),
            isCloudSyncConfigured = isCloudSyncConfigured,
            isDeleting = isDeletingAccount,
            errorMessage = accountActionError,
            onConfirmDelete = { confirmPassword ->
                onDeleteAccount(confirmPassword)
            },
            onDismiss = {
                onClearAccountError()
                showDeleteAccountDialog = false
            }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Sign Out?") },
            text = {
                Text(
                    if (isCloudSyncConfigured) {
                        "You will return to the Sign In screen. Your registered account and cloud progress remain saved in Firebase."
                    } else {
                        "Return to the Login screen? Your local account and stats remain saved on this device."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalError),
                    modifier = Modifier.testTag("settings_confirm_sign_out_button")
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Cancel")
                }
            }
        )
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
private fun SettingsToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = PureWhite,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}
