package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.firebase.FeedbackCategory
import com.example.data.firebase.UserFeedbackRepository
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalError
import com.example.ui.theme.RoyalSuccess
import com.example.ui.theme.RoyalSuccessContainer

/**
 * Material 3 Feedback & Contact Us dialog allowing players to:
 * 1. Submit categorized feedback directly to Cloud Firestore (`user_feedback`)
 * 2. Launch their email client via ACTION_SENDTO (`mailto:support@royalchess.app`)
 *    pre-filled with "ROYAL CHESS Support", user ID, and device info.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedbackAndContactDialog(
    supportUserId: String,
    isSubmitting: Boolean,
    onSubmitFeedback: (category: FeedbackCategory, message: String, onDone: (success: Boolean, feedbackText: String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedCategory by rememberSaveable { mutableStateOf(FeedbackCategory.BUG_REPORT) }
    var messageText by rememberSaveable { mutableStateOf("") }
    var statusText by remember { mutableStateOf<String?>(null) }
    var isSuccess by remember { mutableStateOf(false) }

    fun launchSupportEmail() {
        val subject = "ROYAL CHESS Support — ${selectedCategory.label}"
        val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        val body = buildString {
            appendLine("ROYAL CHESS Support Inquiry")
            appendLine("Category: ${selectedCategory.label}")
            appendLine("User ID: $supportUserId")
            appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: $deviceInfo")
            appendLine()
            if (messageText.isNotBlank()) {
                appendLine("Details:")
                appendLine(messageText.trim())
            } else {
                appendLine("Please describe how we can help:")
            }
        }
        val mailUri = Uri.parse(
            "mailto:${UserFeedbackRepository.SUPPORT_EMAIL}" +
                "?subject=${Uri.encode(subject)}" +
                "&body=${Uri.encode(body)}"
        )
        val intent = Intent(Intent.ACTION_SENDTO, mailUri)
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            isSuccess = false
            statusText = "No email app found on this device. You can reach us at ${UserFeedbackRepository.SUPPORT_EMAIL}."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("feedback_contact_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Rounded.Feedback,
                contentDescription = null,
                tint = RoyalBlue,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = "Feedback & Contact Us",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Select a category and share your feedback or contact our support team.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FeedbackCategory.entries.forEach { category ->
                        val selected = selectedCategory == category
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = category },
                            label = {
                                Text(
                                    text = category.label,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("feedback_category_${category.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RoyalBlue,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = messageText,
                    onValueChange = { if (it.length <= 1500) messageText = it },
                    label = { Text("Your message") },
                    placeholder = { Text("Tell us about a bug, feature idea, or account question...") },
                    minLines = 3,
                    maxLines = 5,
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("feedback_message_input")
                )

                if (!statusText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSuccess) RoyalSuccessContainer else MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isSuccess) RoyalSuccess else RoyalError.copy(alpha = 0.5f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isSuccess) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = RoyalSuccess,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = statusText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = if (isSuccess) RoyalSuccess else MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        onSubmitFeedback(selectedCategory, messageText) { ok, feedback ->
                            isSuccess = ok
                            statusText = feedback
                            if (ok) {
                                messageText = ""
                            }
                        }
                    },
                    enabled = !isSubmitting && messageText.trim().length >= 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("feedback_submit_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RoyalBlue,
                        contentColor = PureWhite
                    )
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            color = PureWhite,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Submit Feedback", fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                OutlinedButton(
                    onClick = ::launchSupportEmail,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("feedback_contact_email_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Email,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Contact via Email", fontWeight = FontWeight.Bold)
                }

                Text(
                    text = "Email: ${UserFeedbackRepository.SUPPORT_EMAIL}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("feedback_close_button")
            ) {
                Text("Close")
            }
        }
    )
}
