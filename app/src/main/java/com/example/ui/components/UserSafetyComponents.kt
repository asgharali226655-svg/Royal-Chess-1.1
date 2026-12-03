package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.firebase.UserReportReason
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalError
import com.example.ui.theme.RoyalGold

/**
 * Google Play UGC & Voice Chat Safety Dialog allowing players to mute an opponent's
 * live voice audio, block/unblock the user, or submit an abuse report to Firestore `user_reports`.
 */
@Composable
fun ReportOrBlockUserDialog(
    targetUserId: String,
    targetDisplayName: String,
    isBlocked: Boolean,
    showMuteAudioOption: Boolean = false,
    isOpponentAudioMuted: Boolean = false,
    onToggleMuteAudio: ((Boolean) -> Unit)? = null,
    onToggleBlock: (Boolean) -> Unit,
    onSubmitReport: (reason: UserReportReason, details: String, alsoBlock: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedReason by remember { mutableStateOf(UserReportReason.VOICE_CHAT_ABUSE) }
    var details by remember { mutableStateOf("") }
    var alsoBlock by remember(isBlocked) { mutableStateOf(!isBlocked) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Report,
                contentDescription = null,
                tint = RoyalError,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "Safety Controls • $targetDisplayName",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Keep Royal Chess safe and respectful. You can mute, block, or report abusive voice chat, inappropriate profile pictures, or unfair play.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (showMuteAudioOption && onToggleMuteAudio != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                                    contentDescription = null,
                                    tint = if (isOpponentAudioMuted) RoyalError else RoyalBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "Mute Opponent Voice",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = "Silence incoming voice audio immediately",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = isOpponentAudioMuted,
                                onCheckedChange = onToggleMuteAudio,
                                modifier = Modifier.testTag("safety_mute_opponent_switch")
                            )
                        }
                    }
                }

                // Quick Block / Unblock Action
                OutlinedButton(
                    onClick = {
                        onToggleBlock(!isBlocked)
                        if (!isBlocked && showMuteAudioOption) {
                            onToggleMuteAudio?.invoke(true)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("safety_toggle_block_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (isBlocked) RoyalBlue else RoyalError),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (isBlocked) RoyalBlue else RoyalError
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isBlocked) "Unblock Player" else "Block Player Immediately",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "Report to Moderation Team",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                UserReportReason.entries.forEach { reason ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedReason = reason }
                            .padding(vertical = 2.dp)
                            .testTag("report_reason_${reason.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason }
                        )
                        Text(
                            text = reason.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                OutlinedTextField(
                    value = details,
                    onValueChange = { if (it.length <= 300) details = it },
                    label = { Text("Additional details (optional)") },
                    placeholder = { Text("Describe what happened...") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_details_input")
                )

                if (!isBlocked) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { alsoBlock = !alsoBlock },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = alsoBlock,
                            onCheckedChange = { alsoBlock = it }
                        )
                        Text(
                            text = "Also block $targetDisplayName and hide their avatar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (alsoBlock && showMuteAudioOption) {
                        onToggleMuteAudio?.invoke(true)
                    }
                    onSubmitReport(selectedReason, details, alsoBlock)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = RoyalError,
                    contentColor = PureWhite
                ),
                modifier = Modifier.testTag("safety_submit_report_button")
            ) {
                Text("Submit Report")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("safety_dismiss_button")
            ) {
                Text("Close")
            }
        }
    )
}

/**
 * Google Play compliant Account Deletion confirmation dialog disclosing all permanently
 * deleted data and collecting password re-authentication for signed-in cloud accounts.
 */
@Composable
fun DeleteAccountConfirmationDialog(
    isSignedInEmailAccount: Boolean,
    isCloudSyncConfigured: Boolean,
    isDeleting: Boolean,
    errorMessage: String?,
    onConfirmDelete: (confirmPassword: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    val requiresPasswordPrompt = isSignedInEmailAccount && isCloudSyncConfigured

    AlertDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Rounded.DeleteForever,
                contentDescription = null,
                tint = RoyalError,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = "Delete Account Permanently?",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Deleting your Royal Chess account permanently removes the following data and cannot be undone:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, RoyalError.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "• Firebase Authentication login account",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Cloud Firestore profile, ELO, match history & leaderboard standing",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Cloud Firestore profile picture (avatarBase64 / avatarUrl)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Local preferences, saved stats, puzzle progress & cached avatar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (requiresPasswordPrompt) {
                    Text(
                        text = "For security, re-enter your account password to confirm deletion:",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Account Password") },
                        singleLine = true,
                        enabled = !isDeleting,
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_account_password_input")
                    )
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = RoyalError
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmDelete(password.takeIf { it.isNotBlank() })
                },
                enabled = !isDeleting && (!requiresPasswordPrompt || password.isNotBlank()),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RoyalError,
                    contentColor = PureWhite
                ),
                modifier = Modifier.testTag("confirm_delete_account_button")
            ) {
                if (isDeleting) {
                    CircularProgressIndicator(
                        color = PureWhite,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Deleting...")
                } else {
                    Text("Delete Permanently")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isDeleting,
                modifier = Modifier.testTag("cancel_delete_account_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Google Play Prominent Disclosure & Runtime Rationale dialog displayed BEFORE requesting
 * the dangerous `RECORD_AUDIO` permission for real-time in-game voice chat.
 */
@Composable
fun MicrophoneRationaleDialog(
    onContinueToPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = RoyalBlue,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = "Microphone Access for Live Voice Chat",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Royal Chess requests microphone permission (RECORD_AUDIO) only so you can speak with your opponent during live online and private friend matches via WebRTC voice chat.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RoyalGold.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "• Your microphone stays muted until you unmute it.\n• Audio is streamed live during your match and is never recorded or stored.\n• You can mute yourself or silence/report an opponent at any time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onContinueToPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RoyalBlue,
                    contentColor = PureWhite
                ),
                modifier = Modifier.testTag("mic_rationale_continue_button")
            ) {
                Text("Continue")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("mic_rationale_dismiss_button")
            ) {
                Text("Not Now")
            }
        }
    )
}
