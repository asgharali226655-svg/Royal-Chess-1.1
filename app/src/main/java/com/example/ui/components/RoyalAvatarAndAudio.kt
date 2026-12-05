package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.firebase.ProfileAvatarRepository
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalChessThemeTokens

/**
 * Circular player avatar powered by Coil with automatic fallback to the Royal Chess
 * crowned knight emblem whenever no custom photo URL is set or while loading.
 */
@Composable
fun RoyalPlayerAvatar(
    avatarUrl: String,
    displayName: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    borderWidth: Dp = 1.5.dp,
    borderColor: Color? = null
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val ringBrush = if (borderColor != null) {
        Brush.linearGradient(listOf(borderColor, borderColor))
    } else {
        Brush.linearGradient(listOf(extended.gold, extended.skyBlue, extended.goldRich))
    }

    val context = LocalContext.current
    val fallbackPainter = painterResource(id = R.drawable.img_royal_knight)
    val trimmedAvatar = remember(avatarUrl) { avatarUrl.trim() }
    val decodedBytes = remember(trimmedAvatar) {
        ProfileAvatarRepository.decodeBase64Bytes(trimmedAvatar)
    }
    val imageModel: Any? = remember(trimmedAvatar, decodedBytes) {
        when {
            decodedBytes != null -> decodedBytes
            trimmedAvatar.startsWith("http://", ignoreCase = true) ||
                trimmedAvatar.startsWith("https://", ignoreCase = true) -> trimmedAvatar
            else -> null
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(RoyalBlue.copy(alpha = 0.12f))
            .border(width = borderWidth, brush = ringBrush, shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(imageModel)
                .crossfade(true)
                .build(),
            placeholder = fallbackPainter,
            error = fallbackPainter,
            fallback = fallbackPainter,
            contentDescription = "$displayName profile picture",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
        )
    }
}

/**
 * Compact Top App Bar toggle button for synthesized chess sound effects (ON/OFF).
 */
@Composable
fun SoundEffectsToggleButton(
    soundEnabled: Boolean,
    onToggle: (Boolean) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = { onToggle(!soundEnabled) },
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Icon(
            imageVector = if (soundEnabled) {
                Icons.AutoMirrored.Rounded.VolumeUp
            } else {
                Icons.AutoMirrored.Rounded.VolumeOff
            },
            contentDescription = if (soundEnabled) {
                "Mute chess sound effects"
            } else {
                "Enable chess sound effects"
            },
            tint = if (soundEnabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

/**
 * In-app Google Play compliant Privacy Policy & Data Safety viewer.
 */
@Composable
fun PrivacyPolicyDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Royal Chess Privacy Policy",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrivacySection(
                    heading = "1. Account & Profile Information",
                    body = "When you create an account, Royal Chess stores your email address, display name, region code, compressed profile avatar (avatarBase64 / avatarUrl), Royal Coins, ELO rating, and match history in Firebase Authentication and Cloud Firestore (or locally via Jetpack DataStore in Guest mode)."
                )
                PrivacySection(
                    heading = "2. Profile Photos & Android Photo Picker",
                    body = "Selecting a profile photo uses the zero-permission Android Photo Picker so Royal Chess only receives the single image you explicitly pick. Your photo is cropped and compressed to a compact 200x200 JPEG, encoded as Base64, and saved directly in your Cloud Firestore profile document so it persists across restarts and devices."
                )
                PrivacySection(
                    heading = "3. Real-Time Voice Chat (WebRTC)",
                    body = "During human online and private friend matches, optional two-way voice chat uses WebRTC with encrypted peer-to-peer audio signaled through Firebase Firestore. Microphone access (RECORD_AUDIO) is requested only when you unmute your microphone, and voice audio is never recorded or stored."
                )
                PrivacySection(
                    heading = "4. Advertising (Unity Ads & Google AdMob)",
                    body = "Royal Chess integrates Unity Ads (post-match interstitial and optional rewarded ads for +25 Royal Coins) and Google AdMob banners. These ad networks may collect device identifiers and ad interaction data in accordance with their privacy policies."
                )
                PrivacySection(
                    heading = "5. Account Deletion & User Control",
                    body = "You can permanently delete your Royal Chess account at any time from Profile or Settings using the Delete Account option. Deletion permanently removes your Firebase Auth user, Cloud Firestore profile/avatar/match records, Leaderboard entry, and local device data."
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("privacy_policy_close_button")
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun PrivacySection(heading: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = heading,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
