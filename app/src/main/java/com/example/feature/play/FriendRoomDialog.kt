package com.example.feature.play

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.TimeControl
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalInk

private const val ROYAL_CHESS_APKPURE_URL = "https://apkpure.com/p/com.aistudio.royalchess.krmvqt"
private val WhatsAppGreen = Color(0xFF25D366)

/**
 * Dialog allowing players to create a unique 6-character Private Room Code stored in
 * Firebase Firestore (`private_rooms`), copy it or invite via WhatsApp (`https://wa.me/?text=...`),
 * or enter a friend's room code in "Join Room" to connect both players to the live chess match.
 */
@Composable
fun FriendRoomDialog(
    defaultTimeControl: TimeControl,
    isBusy: Boolean,
    errorMessage: String?,
    generatedRoomCode: String?,
    isCloudOnlineEnabled: Boolean,
    onClearState: () -> Unit,
    onCreateRoom: () -> Unit,
    onJoinRoom: (String) -> Unit,
    onEnterCreatedRoom: (roomCode: String, color: PieceColor) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val extended = RoyalChessThemeTokens.extendedColors

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var joinCodeInput by rememberSaveable { mutableStateOf("") }
    var copiedFeedback by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {
            onClearState()
            onDismiss()
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GroupAdd,
                    contentDescription = null,
                    tint = RoyalBlue
                )
                Text(
                    text = "Play with Friend",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = {
                            selectedTab = 0
                            onClearState()
                        },
                        text = {
                            Text(
                                text = "Create Room",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("friend_tab_create")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = {
                            selectedTab = 1
                            onClearState()
                        },
                        text = {
                            Text(
                                text = "Join Room",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("friend_tab_join")
                    )
                }

                if (selectedTab == 0) {
                    Text(
                        text = "Generate a unique 6-character Room Code (${defaultTimeControl.category} ${defaultTimeControl.label}) and invite your friend on WhatsApp.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (generatedRoomCode == null) {
                        Button(
                            onClick = onCreateRoom,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("friend_generate_code_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalBlue,
                                contentColor = PureWhite
                            )
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    color = PureWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text(
                                    text = "Create Room",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.5.dp, RoyalGold)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp, horizontal = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "PRIVATE ROOM CODE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RoyalBlue
                                )
                                Text(
                                    text = generatedRoomCode,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 5.sp
                                    ),
                                    color = RoyalBlue,
                                    modifier = Modifier.testTag("friend_generated_code_text")
                                )
                                Text(
                                    text = if (isCloudOnlineEnabled) {
                                        "Waiting for friend to join — match starts automatically when they enter this code."
                                    } else {
                                        "Local Preview Room • Connect Firebase for cross-device friend matches."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(generatedRoomCode))
                                copiedFeedback = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("friend_copy_code_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (copiedFeedback) "Code Copied!" else "Copy Code",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        Button(
                            onClick = { shareRoomCodeOnWhatsApp(context, generatedRoomCode, defaultTimeControl) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("friend_share_whatsapp_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WhatsAppGreen,
                                contentColor = PureWhite
                            )
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Share on WhatsApp",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        Button(
                            onClick = { onEnterCreatedRoom(generatedRoomCode, PieceColor.WHITE) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("friend_enter_room_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalGold,
                                contentColor = RoyalInk
                            )
                        ) {
                            Text(
                                text = "Enter Match Room",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Enter the 6-character Room Code shared by your friend to join their live chess match.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = { input ->
                            val filtered = input.uppercase().filter { it.isLetterOrDigit() }.take(6)
                            joinCodeInput = filtered
                        },
                        label = { Text("6-Character Room Code") },
                        placeholder = { Text("e.g., K7M9QP") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("friend_join_code_input")
                    )

                    Button(
                        onClick = { onJoinRoom(joinCodeInput) },
                        enabled = !isBusy && joinCodeInput.length == 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("friend_join_submit_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoyalBlue,
                            contentColor = PureWhite
                        )
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                color = PureWhite,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Join Room",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, extended.cardBorder)
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = {
                    onClearState()
                    onDismiss()
                },
                modifier = Modifier.testTag("friend_dialog_close_button")
            ) {
                Text("Close")
            }
        }
    )
}

fun buildFriendInviteMessage(roomCode: String, timeControl: TimeControl): String {
    return "Join my ROYAL CHESS match (${timeControl.category} ${timeControl.label})!\n\n" +
        "Room Code: $roomCode\n" +
        "Open Royal Chess → Play with Friend → Join Room and enter code $roomCode.\n\n" +
        "Download Royal Chess: $ROYAL_CHESS_APKPURE_URL"
}

/**
 * Opens WhatsApp via `https://wa.me/?text=...` with a ready-made invite message containing
 * the 6-character Room Code and APKPure download link, falling back safely to Android's
 * system share sheet if no WhatsApp/browser handler is available.
 */
fun shareRoomCodeOnWhatsApp(context: Context, roomCode: String, timeControl: TimeControl) {
    val message = buildFriendInviteMessage(roomCode, timeControl)
    val whatsAppUrl = "https://wa.me/?text=${Uri.encode(message)}"
    val whatsAppIntent = Intent(Intent.ACTION_VIEW, Uri.parse(whatsAppUrl)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(whatsAppIntent)
    } catch (_: Throwable) {
        shareRoomCodeInvite(context, roomCode, timeControl)
    }
}

fun shareRoomCodeInvite(context: Context, roomCode: String, timeControl: TimeControl) {
    val message = buildFriendInviteMessage(roomCode, timeControl)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "ROYAL CHESS Match Invite ($roomCode)")
        putExtra(Intent.EXTRA_TEXT, message)
    }
    context.startActivity(Intent.createChooser(intent, "Share Royal Chess Room Code"))
}
