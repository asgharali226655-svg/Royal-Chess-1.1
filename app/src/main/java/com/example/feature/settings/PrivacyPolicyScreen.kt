package com.example.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.PillTone
import com.example.ui.components.RoyalSubScreenTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDeep
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalInk
import com.example.ui.theme.SkyBlue

private const val EXTERNAL_PRIVACY_POLICY_URL = "https://royalchess.app/privacy-policy"

@Composable
fun PrivacyPolicyScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extended = RoyalChessThemeTokens.extendedColors
    val scrollState = rememberScrollState()
    var browserStatusMessage by remember { mutableStateOf<String?>(null) }

    fun openExternalPrivacyPolicy() {
        val opened = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(EXTERNAL_PRIVACY_POLICY_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
        if (!opened) {
            browserStatusMessage = "No browser app found. You can read the complete policy directly on this screen or visit $EXTERNAL_PRIVACY_POLICY_URL."
        } else {
            browserStatusMessage = null
        }
    }

    Scaffold(
        modifier = modifier.testTag("privacy_policy_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RoyalSubScreenTopBar(
                title = "Privacy Policy & Terms",
                subtitle = "Google Play Data Safety & User Rights",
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header Banner
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.2.dp, RoyalGold.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.horizontalGradient(listOf(RoyalBlue, RoyalBlueDeep)))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Policy,
                                contentDescription = null,
                                tint = RoyalGold,
                                modifier = Modifier.size(28.dp)
                            )
                            StatusPill(text = "DATA SAFETY DISCLOSURE", tone = PillTone.GOLD)
                        }
                        Text(
                            text = "Royal Chess Privacy Policy & Terms of Service",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite
                        )
                        Text(
                            text = "Transparent summary of what data Royal Chess collects, how profile photos, voice chat, and ads operate, and how you can delete your account at any time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SkyBlue
                        )

                        Button(
                            onClick = ::openExternalPrivacyPolicy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("privacy_open_browser_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalGold,
                                contentColor = RoyalInk
                            )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Open Full Policy in Browser",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        if (!browserStatusMessage.isNullOrBlank()) {
                            Text(
                                text = browserStatusMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = RoyalGold
                            )
                        }
                    }
                }

                PolicyCard(
                    icon = Icons.Rounded.Security,
                    title = "1. Data We Collect & Why",
                    body = "When you register an account, Royal Chess collects your email address (for sign-in and account recovery), display name, region code, optional profile photo, chess ELO rating, Royal Coins balance, puzzle progress, and match statistics. Data is stored in Firebase Authentication and Cloud Firestore when cloud sync is active, or locally on your device via Jetpack DataStore in Guest/Local mode."
                )

                PolicyCard(
                    icon = Icons.Rounded.PhotoLibrary,
                    title = "2. Profile Photos & Zero-Permission Picker",
                    body = "Royal Chess uses the system Android Photo Picker so you never have to grant broad storage or gallery permissions (READ_EXTERNAL_STORAGE / READ_MEDIA_IMAGES are never requested). Only the single image you explicitly select is cropped and compressed into a compact 200x200 JPEG Base64 string and saved directly in your Cloud Firestore profile document (avatarBase64 / avatarUrl) so your avatar persists across restarts and devices."
                )

                PolicyCard(
                    icon = Icons.Rounded.Mic,
                    title = "3. Real-Time In-Game Voice Chat (WebRTC)",
                    body = "Optional two-way voice chat during human online and private friend matches uses peer-to-peer WebRTC audio with ephemeral Cloud Firestore signaling (offer, answer, ICE candidates). Microphone access (RECORD_AUDIO) is requested only after you confirm our in-app rationale and choose to unmute your mic. Live voice audio is transmitted solely between active match participants and is never recorded or stored."
                )

                PolicyCard(
                    icon = Icons.Rounded.Shield,
                    title = "4. User Safety, Moderation & Reporting (UGC)",
                    body = "Players must keep usernames, profile pictures, and voice communications respectful. You can mute an opponent's voice audio, block a player (hiding their custom avatar and silencing audio), or submit a moderation report directly from an online match or Leaderboard profile. Submitted reports are logged in Cloud Firestore (user_reports) with the reported player ID, reason, and optional match room code for review."
                )

                PolicyCard(
                    icon = Icons.Rounded.Policy,
                    title = "5. Advertising (Unity Ads & Google AdMob)",
                    body = "Royal Chess integrates Unity Ads (post-match interstitial and opt-in rewarded video ads for +25 Royal Coins) and Google AdMob (non-intrusive banners) that never obstruct active gameplay. Ad networks may process your device's Advertising ID, IP address, and ad diagnostics according to their privacy policies. Royal VIP Pass removes banner and interstitial ads. You can reset or opt out of personalized ads in Android Settings > Privacy > Ads."
                )

                PolicyCard(
                    icon = Icons.Rounded.DeleteForever,
                    title = "6. Account Deletion & Data Retention",
                    body = "You have full control over your data. Tap 'Delete Account' in Settings or Profile at any time to permanently delete your Firebase Authentication account, Cloud Firestore user profile and avatar, match records, Leaderboard entry, and all local preferences on your device."
                )

                PolicyCard(
                    icon = Icons.Rounded.Gavel,
                    title = "7. Terms of Service & Fair Play",
                    body = "By using Royal Chess, you agree to play fairly without automated external chess engines during online competitive matches, refrain from harassment or offensive profile images, and respect other players. Accounts violating community guidelines may be suspended or removed. Contact support@royalchess.app for privacy inquiries."
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extended.cardBorder)
                ) {
                    Text(
                        text = "Policy URL: $EXTERNAL_PRIVACY_POLICY_URL\nEffective for Royal Chess Android v1.1",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun PolicyCard(
    icon: ImageVector,
    title: String,
    body: String
) {
    val extended = RoyalChessThemeTokens.extendedColors
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.cardBorder),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = RoyalBlue,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
