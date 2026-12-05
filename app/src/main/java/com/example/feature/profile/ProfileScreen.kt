package com.example.feature.profile

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.ads.UnityAdsManager
import com.example.core.chess.lessons.LessonCatalog
import com.example.core.chess.puzzles.PuzzleCatalog
import com.example.data.firebase.ProfileAvatarRepository
import com.example.data.preferences.UserPreferences
import com.example.ui.components.DeleteAccountConfirmationDialog
import com.example.ui.components.PillTone
import com.example.ui.components.RoyalCoinsBadge
import com.example.ui.components.RoyalPlayerAvatar
import com.example.ui.components.RoyalSectionHeader
import com.example.ui.components.RoyalSubScreenTopBar
import com.example.ui.components.RoyalWideActionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.VipCrownBadge
import java.io.File
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDeep
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalError
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalGoldDeep
import com.example.ui.theme.RoyalInk
import com.example.ui.theme.SkyBlue

@Composable
fun ProfileScreen(
    preferences: UserPreferences,
    isCloudSyncConfigured: Boolean = false,
    isCloudAuthSignedIn: Boolean = isCloudSyncConfigured,
    isAvatarUploading: Boolean = false,
    avatarFeedback: String? = null,
    isDeletingAccount: Boolean = false,
    accountActionError: String? = null,
    onRefreshProfile: () -> Unit = {},
    onUploadAvatar: (Uri) -> Unit = {},
    onUploadAvatarFile: (File) -> Unit = {},
    onAvatarReadError: (String) -> Unit = {},
    onUpdateProfile: (displayName: String, regionCode: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVipPass: () -> Unit = {},
    onWatchRewardedAdCoins: (Int) -> Unit = {},
    onOpenFeedbackDialog: () -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit = {},
    onOpenAuth: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: (confirmPassword: String?) -> Unit = {},
    onClearAccountError: () -> Unit = {},
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findProfileHostActivity() }
    val unityAdsState by UnityAdsManager.state.collectAsStateWithLifecycle()
    val extended = RoyalChessThemeTokens.extendedColors
    var showEditDialog by rememberSaveable { mutableStateOf(false) }
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteAccountDialog by rememberSaveable { mutableStateOf(false) }
    var rewardedAdMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val scrollState = rememberScrollState()

    LaunchedEffect(preferences.isLoggedIn, isCloudAuthSignedIn) {
        onRefreshProfile()
    }

    // Zero-permission Android Photo Picker (Google Play policy compliant).
    // Immediately copies ContentResolver stream to app cache on the caller context before switching dispatchers
    // so temporary URI read grants never expire.
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { selectedUri ->
        if (selectedUri != null) {
            val cachedFile = ProfileAvatarRepository.copyUriToTempCacheFile(context, selectedUri)
            if (cachedFile != null) {
                onUploadAvatarFile(cachedFile)
            } else {
                onAvatarReadError("Could not read the selected image. Please choose another photo.")
            }
        }
    }

    fun launchPhotoPicker() {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    Scaffold(
        modifier = modifier.testTag("profile_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RoyalSubScreenTopBar(
                title = stringResource(R.string.profile_title),
                subtitle = if (preferences.isLoggedIn) "Signed-In Account" else "Guest Session",
                onNavigateBack = onNavigateBack,
                actions = {
                    RoyalCoinsBadge(
                        coins = preferences.royalCoins,
                        modifier = Modifier.padding(end = 10.dp),
                        testTag = "profile_royal_coins_badge"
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
                // Royal Identity Header Card with Photo Picker Circular Avatar
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.2.dp, RoyalGold.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(RoyalBlue, RoyalBlueDeep)))
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            RoyalPlayerAvatar(
                                avatarUrl = preferences.avatarUrl,
                                displayName = preferences.displayName,
                                size = 94.dp,
                                borderWidth = 2.5.dp
                            )
                            Surface(
                                onClick = ::launchPhotoPicker,
                                enabled = !isAvatarUploading,
                                shape = CircleShape,
                                color = RoyalGold,
                                border = BorderStroke(2.dp, PureWhite),
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("profile_change_photo_button")
                            ) {
                                Box(
                                    modifier = Modifier.size(34.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isAvatarUploading) {
                                        CircularProgressIndicator(
                                            color = RoyalInk,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.CameraAlt,
                                            contentDescription = "Change profile picture",
                                            tint = RoyalInk,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (!avatarFeedback.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = avatarFeedback,
                                style = MaterialTheme.typography.labelSmall,
                                color = RoyalGold,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill(
                                text = if (preferences.isLoggedIn) {
                                    "ROYAL ACCOUNT • ${preferences.regionCode}"
                                } else {
                                    "GUEST MODE • ${preferences.regionCode}"
                                },
                                tone = PillTone.GOLD
                            )
                            if (preferences.isVipActive) {
                                VipCrownBadge(
                                    label = "ROYAL VIP",
                                    testTag = "profile_vip_crown_badge"
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = preferences.displayName,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = if (preferences.isLoggedIn) {
                                "${preferences.authEmail} • ${preferences.rankTitle}"
                            } else {
                                "${preferences.rankTitle} • Guest Profile"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = SkyBlue
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { showEditDialog = true },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("profile_edit_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RoyalGold,
                                    contentColor = RoyalInk
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.profile_edit_button),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }

                            if (!preferences.isLoggedIn) {
                                OutlinedButton(
                                    onClick = onOpenAuth,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("profile_sign_in_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.5.dp, PureWhite),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Login,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Sign In",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }

                // Live Metrics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileMetricCard(
                        value = "${preferences.gamesPlayed}",
                        label = stringResource(R.string.profile_stat_games),
                        modifier = Modifier.weight(1f)
                    )
                    ProfileMetricCard(
                        value = "${preferences.localElo}",
                        label = "Rating",
                        modifier = Modifier.weight(1f)
                    )
                    ProfileMetricCard(
                        value = "${preferences.solvedPuzzleIds.size}/${PuzzleCatalog.puzzles.size}",
                        label = stringResource(R.string.profile_stat_puzzles),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Match Record & Backend Sync Card
                RoyalSectionHeader(title = "Match & Training Record")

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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfilePreferenceRow(
                            "Win / Draw / Loss",
                            "${preferences.gamesWon}W – ${preferences.gamesDrawn}D – ${preferences.gamesLost}L"
                        )
                        ProfilePreferenceRow("Win Rate", "${preferences.winRatePercent}%")
                        ProfilePreferenceRow(
                            "Lessons Completed",
                            "${preferences.completedLessonIds.size} of ${LessonCatalog.lessons.size}"
                        )
                        ProfilePreferenceRow("Board Theme", preferences.boardTheme.label)
                        ProfilePreferenceRow("Royal Coins", "${preferences.royalCoins} Coins")
                        ProfilePreferenceRow(
                            "Membership",
                            if (preferences.isVipActive) "Royal VIP Pass Active" else "Standard"
                        )
                        ProfilePreferenceRow("AI Difficulty", preferences.aiDifficulty.label)
                        ProfilePreferenceRow(
                            "Default Clock",
                            "${preferences.defaultTimeControl.category} (${preferences.defaultTimeControl.label})"
                        )
                        ProfilePreferenceRow(
                            "Backend Sync",
                            when {
                                isCloudSyncConfigured && isCloudAuthSignedIn -> "Firebase Cloud Active"
                                isCloudSyncConfigured && preferences.isLoggedIn && !isCloudAuthSignedIn -> "Sign In Again for Cloud Sync"
                                isCloudSyncConfigured -> "Firebase Ready (Sign In)"
                                else -> "Local Fallback (DataStore)"
                            }
                        )
                    }
                }

                val triggerRewardedAd = {
                    if (unityAdsState.canRetryRewarded) {
                        UnityAdsManager.retryRewardedCoinsAd(
                            activity = hostActivity,
                            onRewardEarned = { amount ->
                                onWatchRewardedAdCoins(amount)
                                rewardedAdMessage = "+$amount Royal Coins credited to your Firebase balance!"
                            },
                            onStatusMessage = { msg ->
                                rewardedAdMessage = msg
                            }
                        )
                    } else {
                        UnityAdsManager.showRewardedCoinsAd(
                            activity = hostActivity,
                            onRewardEarned = { amount ->
                                onWatchRewardedAdCoins(amount)
                                rewardedAdMessage = "+$amount Royal Coins credited to your Firebase balance!"
                            },
                            onStatusMessage = { msg ->
                                rewardedAdMessage = msg
                            }
                        )
                    }
                }

                Surface(
                    onClick = triggerRewardedAd,
                    enabled = !unityAdsState.isShowingAd && !unityAdsState.isLoadingRewarded,
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extended.cardBorder),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_watch_ad_coins_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(extended.goldContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayCircle,
                                    contentDescription = null,
                                    tint = RoyalGoldDeep,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Watch Ad for +25 Royal Coins",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = rewardedAdMessage
                                        ?: unityAdsState.rewardedStatusMessage
                                        ?: "Watch a short Unity rewarded video to earn +25 Royal Coins synced to Firebase",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(text = "+25 COINS", tone = PillTone.GOLD)

                            Button(
                                onClick = triggerRewardedAd,
                                enabled = !unityAdsState.isShowingAd && !unityAdsState.isLoadingRewarded,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RoyalBlue,
                                    contentColor = PureWhite
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("profile_watch_ad_action_button")
                            ) {
                                when {
                                    unityAdsState.isShowingAd || unityAdsState.isLoadingRewarded -> {
                                        CircularProgressIndicator(
                                            color = PureWhite,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Loading...",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    unityAdsState.canRetryRewarded -> {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Retry",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    else -> {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Watch Ad",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                RoyalWideActionCard(
                    title = if (preferences.isVipActive) "Royal VIP Pass Active" else "Upgrade to Royal VIP Pass",
                    subtitle = if (preferences.isVipActive) {
                        "100% Ad-Free • Ultra-Luxury 24K Themes • VIP Crown • 2x Puzzle Coins"
                    } else {
                        "Unlock 24K Gold & Diamond boards, remove all ads, get VIP Crown & 2x coins"
                    },
                    icon = Icons.Rounded.WorkspacePremium,
                    badgeText = if (preferences.isVipActive) "ACTIVE" else "VIP",
                    badgeTone = PillTone.GOLD,
                    iconTint = RoyalGoldDeep,
                    iconBackground = extended.goldContainer,
                    testTag = "profile_royal_vip_card",
                    onClick = onOpenVipPass
                )

                RoyalWideActionCard(
                    title = stringResource(R.string.nav_settings),
                    subtitle = stringResource(R.string.card_settings_subtitle),
                    icon = Icons.Rounded.Settings,
                    badgeText = "ACTIVE",
                    badgeTone = PillTone.ROYAL,
                    iconTint = MaterialTheme.colorScheme.primary,
                    iconBackground = MaterialTheme.colorScheme.primaryContainer,
                    testTag = "profile_open_settings_card",
                    onClick = onOpenSettings
                )

                RoyalWideActionCard(
                    title = "Feedback & Contact Us",
                    subtitle = "Report a bug, suggest a feature, or email ROYAL CHESS Support",
                    icon = Icons.Rounded.Feedback,
                    badgeText = null,
                    iconTint = MaterialTheme.colorScheme.primary,
                    iconBackground = MaterialTheme.colorScheme.primaryContainer,
                    testTag = "profile_feedback_contact_card",
                    onClick = onOpenFeedbackDialog
                )

                RoyalWideActionCard(
                    title = "Privacy Policy & Terms",
                    subtitle = "Data safety, profile photos, voice chat & account deletion policy",
                    icon = Icons.Rounded.Policy,
                    badgeText = null,
                    iconTint = extended.onSkyBlueContainer,
                    iconBackground = extended.skyBlueContainer,
                    testTag = "profile_privacy_policy_card",
                    onClick = onOpenPrivacyPolicy
                )

                if (!accountActionError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = accountActionError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Sign Out Button
                OutlinedButton(
                    onClick = { showSignOutDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("profile_sign_out_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, RoyalError.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalError)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (preferences.isLoggedIn) "Sign Out" else "Exit Guest Session",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }

                // Play Store Required Delete Account Button
                OutlinedButton(
                    onClick = {
                        onClearAccountError()
                        showDeleteAccountDialog = true
                    },
                    enabled = !isDeletingAccount,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("profile_delete_account_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, RoyalError),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalError)
                ) {
                    if (isDeletingAccount) {
                        CircularProgressIndicator(
                            color = RoyalError,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.DeleteForever,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Delete Account & Data",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                Text(
                    text = "Royal Chess • Version 1.1",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 10.dp)
                        .testTag("profile_app_version_text")
                )
            }
        }
    }

    if (showEditDialog) {
        EditLocalProfileDialog(
            initialName = preferences.displayName,
            initialRegion = preferences.regionCode,
            onDismiss = { showEditDialog = false },
            onSave = { name, region ->
                onUpdateProfile(name, region)
                showEditDialog = false
            }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text(if (preferences.isLoggedIn) "Sign Out?" else "Exit Guest Session?") },
            text = {
                Text(
                    if (preferences.isLoggedIn) {
                        "You will return to the Sign In screen. Your registered account and saved stats remain preserved."
                    } else {
                        "Return to the Login / Sign Up screen to create an account or sign in."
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
                    modifier = Modifier.testTag("profile_confirm_sign_out_button")
                ) {
                    Text(if (preferences.isLoggedIn) "Sign Out" else "Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text(stringResource(R.string.profile_cancel))
                }
            }
        )
    }

    if (showDeleteAccountDialog) {
        DeleteAccountConfirmationDialog(
            isSignedInEmailAccount = preferences.isLoggedIn && preferences.authEmail.isNotBlank(),
            isCloudSyncConfigured = isCloudSyncConfigured && isCloudAuthSignedIn,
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
}

@Composable
private fun ProfileMetricCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.cardBorder),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProfilePreferenceRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun EditLocalProfileDialog(
    initialName: String,
    initialRegion: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var region by remember { mutableStateOf(initialRegion) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.profile_dialog_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 24) name = it },
                    label = { Text(stringResource(R.string.profile_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )
                OutlinedTextField(
                    value = region,
                    onValueChange = { if (it.length <= 4) region = it.uppercase() },
                    label = { Text(stringResource(R.string.profile_region_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_region_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, region) },
                modifier = Modifier.testTag("profile_save_button")
            ) {
                Text(stringResource(R.string.profile_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("profile_cancel_button")
            ) {
                Text(stringResource(R.string.profile_cancel))
            }
        }
    )
}

private tailrec fun Context.findProfileHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findProfileHostActivity()
    else -> null
}
