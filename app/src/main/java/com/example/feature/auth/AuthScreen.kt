package com.example.feature.auth

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.components.RoyalChessWordmark
import com.example.ui.components.RoyalKnightEmblem
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDeep
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalInk
import com.example.ui.theme.SkyBlue

private enum class AuthTab {
    SIGN_IN,
    CREATE_ACCOUNT
}

@Composable
fun AuthScreen(
    registeredEmailHint: String,
    externalError: String?,
    isBusy: Boolean,
    isCloudSyncConfigured: Boolean = false,
    isSendingPasswordReset: Boolean = false,
    passwordResetFeedback: String? = null,
    passwordResetIsError: Boolean = false,
    onClearError: () -> Unit,
    onSignIn: (email: String, password: String) -> Unit,
    onCreateAccount: (displayName: String, email: String, password: String) -> Unit,
    onSendPasswordReset: (email: String) -> Unit = {},
    onClearPasswordResetFeedback: () -> Unit = {},
    onContinueAsGuest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val defaultTab = if (registeredEmailHint.isNotBlank()) AuthTab.SIGN_IN else AuthTab.CREATE_ACCOUNT

    var selectedTab by rememberSaveable { mutableStateOf(defaultTab) }
    var displayName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf(registeredEmailHint) }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var confirmPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var localValidationError by rememberSaveable { mutableStateOf<String?>(null) }
    var showForgotPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var resetEmailInput by rememberSaveable { mutableStateOf(registeredEmailHint) }
    var localResetValidationError by rememberSaveable { mutableStateOf<String?>(null) }

    val activeError = localValidationError ?: externalError

    fun submit() {
        localValidationError = null
        onClearError()

        val trimmedEmail = email.trim()
        if (selectedTab == AuthTab.CREATE_ACCOUNT && displayName.trim().length < 2) {
            localValidationError = "Please enter a display name (at least 2 characters)."
            return
        }
        val emailParts = trimmedEmail.split("@")
        if (emailParts.size != 2 || emailParts[0].isBlank() || !emailParts[1].contains(".")) {
            localValidationError = "Please enter a valid email address."
            return
        }
        if (password.length < 6) {
            localValidationError = "Password must be at least 6 characters."
            return
        }
        if (selectedTab == AuthTab.CREATE_ACCOUNT && password != confirmPassword) {
            localValidationError = "Passwords do not match."
            return
        }

        if (selectedTab == AuthTab.SIGN_IN) {
            onSignIn(trimmedEmail, password)
        } else {
            onCreateAccount(displayName.trim(), trimmedEmail, password)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(RoyalBlue, RoyalBlueDeep, MaterialTheme.colorScheme.background),
                    startY = 0f,
                    endY = 920f
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("auth_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Brand Header
            RoyalKnightEmblem(
                size = 78.dp,
                shape = RoundedCornerShape(22.dp),
                borderWidth = 2.dp
            )
            Spacer(modifier = Modifier.height(14.dp))
            RoyalChessWordmark(
                onDarkBackground = true,
                showTagline = true
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Main Auth Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extended.cardBorder),
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Segmented Switch: Sign In / Create Account
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, extended.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AuthModeSegment(
                                label = "Sign In",
                                selected = selectedTab == AuthTab.SIGN_IN,
                                testTag = "auth_tab_sign_in",
                                onClick = {
                                    selectedTab = AuthTab.SIGN_IN
                                    localValidationError = null
                                    onClearError()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            AuthModeSegment(
                                label = "Create Account",
                                selected = selectedTab == AuthTab.CREATE_ACCOUNT,
                                testTag = "auth_tab_create_account",
                                onClick = {
                                    selectedTab = AuthTab.CREATE_ACCOUNT
                                    localValidationError = null
                                    onClearError()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = if (selectedTab == AuthTab.SIGN_IN) {
                            "Welcome back to the Royal Board"
                        } else if (isCloudSyncConfigured) {
                            "Create your Royal Chess cloud account"
                        } else {
                            "Create your Royal Chess player profile"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RoyalBlue,
                        focusedLabelColor = RoyalBlue,
                        cursorColor = RoyalBlue
                    )

                    AnimatedVisibility(visible = selectedTab == AuthTab.CREATE_ACCOUNT) {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = {
                                if (it.length <= 24) displayName = it
                                localValidationError = null
                                onClearError()
                            },
                            label = { Text("Display Name") },
                            placeholder = { Text("e.g., MagnusK") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_display_name_input")
                        )
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            localValidationError = null
                            onClearError()
                        },
                        label = { Text("Email Address") },
                        placeholder = { Text("player@royalchess.app") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Email,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_email_input")
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            localValidationError = null
                            onClearError()
                        },
                        label = { Text("Password") },
                        placeholder = { Text("Minimum 6 characters") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { passwordVisible = !passwordVisible },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("auth_password_visibility_toggle")
                            ) {
                                Icon(
                                    imageVector = if (passwordVisible) {
                                        Icons.Rounded.VisibilityOff
                                    } else {
                                        Icons.Rounded.Visibility
                                    },
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (selectedTab == AuthTab.CREATE_ACCOUNT) ImeAction.Next else ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (selectedTab == AuthTab.SIGN_IN && !isBusy) {
                                    submit()
                                }
                            }
                        ),
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_password_input")
                    )

                    AnimatedVisibility(visible = selectedTab == AuthTab.SIGN_IN) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    resetEmailInput = email.trim()
                                    localResetValidationError = null
                                    onClearPasswordResetFeedback()
                                    showForgotPasswordDialog = true
                                },
                                enabled = !isBusy && !isSendingPasswordReset,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("auth_forgot_password_button")
                            ) {
                                Text(
                                    text = "Forgot Password?",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = RoyalBlue
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = selectedTab == AuthTab.CREATE_ACCOUNT) {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it
                                localValidationError = null
                                onClearError()
                            },
                            label = { Text("Confirm Password") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { confirmPasswordVisible = !confirmPasswordVisible },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("auth_confirm_password_visibility_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (confirmPasswordVisible) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = if (confirmPasswordVisible) {
                                            "Hide confirm password"
                                        } else {
                                            "Show confirm password"
                                        },
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            visualTransformation = if (confirmPasswordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (!isBusy) submit()
                                }
                            ),
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_confirm_password_input")
                        )
                    }

                    AnimatedVisibility(visible = activeError != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = activeError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    Button(
                        onClick = ::submit,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("auth_submit_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoyalBlue,
                            contentColor = PureWhite
                        )
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                color = PureWhite,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Text(
                                text = if (selectedTab == AuthTab.SIGN_IN) "Sign In" else "Create Account",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = extended.cardBorder)
                        Text(
                            text = "  OR  ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = extended.cardBorder)
                    }

                    OutlinedButton(
                        onClick = onContinueAsGuest,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("auth_guest_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, SkyBlue),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = RoyalBlue
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Continue as Guest",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Text(
                        text = if (isCloudSyncConfigured) {
                            "Signed-in accounts sync profile, match stats, and leaderboard standing via Firebase Authentication & Cloud Firestore."
                        } else {
                            "Running in safe Local Mode until app/google-services.json is configured. Your profile, ELO, and puzzle stats persist locally."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showForgotPasswordDialog) {
        val activeResetError = localResetValidationError ?: passwordResetFeedback?.takeIf { passwordResetIsError }
        val activeResetSuccess = passwordResetFeedback?.takeIf { !passwordResetIsError && localResetValidationError == null }

        fun submitPasswordReset() {
            localResetValidationError = null
            val trimmed = resetEmailInput.trim()
            val parts = trimmed.split("@")
            if (parts.size != 2 || parts[0].isBlank() || !parts[1].contains(".")) {
                localResetValidationError = "Please enter a valid email address."
                return
            }
            onSendPasswordReset(trimmed)
        }

        AlertDialog(
            onDismissRequest = {
                if (!isSendingPasswordReset) {
                    showForgotPasswordDialog = false
                    localResetValidationError = null
                    onClearPasswordResetFeedback()
                }
            },
            title = {
                Text(
                    text = "Reset Password",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.testTag("auth_forgot_password_dialog")
                ) {
                    Text(
                        text = "Enter your registered Gmail or email address and we will send a Firebase password reset link.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = resetEmailInput,
                        onValueChange = {
                            resetEmailInput = it
                            localResetValidationError = null
                            if (passwordResetFeedback != null) onClearPasswordResetFeedback()
                        },
                        label = { Text("Email Address") },
                        placeholder = { Text("player@gmail.com") },
                        enabled = !isSendingPasswordReset,
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Email,
                                contentDescription = null,
                                tint = RoyalBlue
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (!isSendingPasswordReset) submitPasswordReset()
                            }
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_reset_email_input")
                    )

                    AnimatedVisibility(visible = activeResetError != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = activeResetError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = activeResetSuccess != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircleOutline,
                                    contentDescription = null,
                                    tint = RoyalBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = activeResetSuccess.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = ::submitPasswordReset,
                    enabled = !isSendingPasswordReset,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RoyalBlue,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("auth_send_reset_button")
                ) {
                    if (isSendingPasswordReset) {
                        CircularProgressIndicator(
                            color = PureWhite,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sending...")
                    } else {
                        Text("Send Reset Link")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showForgotPasswordDialog = false
                        localResetValidationError = null
                        onClearPasswordResetFeedback()
                    },
                    enabled = !isSendingPasswordReset,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("auth_reset_dismiss_button")
                ) {
                    Text(if (activeResetSuccess != null) "Done" else "Cancel")
                }
            }
        )
    }
}

@Composable
private fun AuthModeSegment(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(11.dp))
            .testTag(testTag),
        shape = RoundedCornerShape(11.dp),
        color = if (selected) RoyalBlue else MaterialTheme.colorScheme.surfaceVariant,
        shadowElevation = if (selected) 2.dp else 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) PureWhite else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
