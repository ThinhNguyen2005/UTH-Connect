package com.giathinh.uthconnect.presentation.auth

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme

@Composable
internal fun ModernResetPasswordContent(
    uiState: AuthUiState,
    onAction: (AuthAction) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val extended = UthTheme.extendedColors
    val textFieldShape = UthDimens.Radius.LgShape

    Column(modifier = modifier) {
        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        Text(
            text = stringResource(R.string.auth_reset_title),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.auth_reset_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = extended.textSecondary,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xl))

        if (uiState.recoveryAccessToken != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = textFieldShape,
                color = extended.successContainer.copy(alpha = 0.5f),
            ) {
                Column(modifier = Modifier.padding(UthDimens.Spacing.Md)) {
                    Text(
                        text = stringResource(R.string.auth_recovery_email_verified_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = extended.onSuccessContainer,
                    )
                    Spacer(Modifier.height(UthDimens.Spacing.Xxs))
                    Text(
                        text = stringResource(R.string.auth_recovery_email_verified_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.onSuccessContainer,
                    )
                }
            }
        } else {
            // Card thông báo hướng dẫn mở email nhấn liên kết
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = textFieldShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            ) {
                Column(modifier = Modifier.padding(UthDimens.Spacing.Md)) {
                    Text(
                        text = stringResource(R.string.auth_recovery_link_sent_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(UthDimens.Spacing.Xxs))
                    Text(
                        text = stringResource(R.string.auth_recovery_link_sent_desc, uiState.forgotEmail),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(UthDimens.Spacing.Sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = { onAction(AuthAction.ForgotPassword) },
                enabled = enabled && uiState.forgotCooldownSeconds == 0 && !uiState.isResettingPassword,
            ) {
                Text(
                    if (uiState.forgotCooldownSeconds > 0) {
                        stringResource(R.string.auth_resend_link_cooldown, uiState.forgotCooldownSeconds)
                    } else {
                        stringResource(R.string.auth_resend_email)
                    },
                )
            }

            if (uiState.recoveryAccessToken == null) {
                TextButton(
                    onClick = { onAction(AuthAction.ToggleManualOtpInput) },
                ) {
                    Text(
                        text = if (uiState.showManualOtpField) {
                            stringResource(R.string.auth_toggle_otp_hide)
                        } else {
                            stringResource(R.string.auth_toggle_otp_show)
                        },
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        if (uiState.recoveryAccessToken == null && uiState.showManualOtpField) {
            Spacer(Modifier.height(UthDimens.Spacing.Xs))
            OutlinedTextField(
                value = uiState.resetOtp,
                onValueChange = { onAction(AuthAction.ResetOtpChanged(it)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_reset_otp"),
                enabled = enabled && !uiState.isResettingPassword,
                singleLine = true,
                shape = textFieldShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = extended.surfaceSubtle,
                    unfocusedContainerColor = extended.surfaceSubtle,
                ),
                label = { Text(stringResource(R.string.auth_reset_otp_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Sm))

        OutlinedTextField(
            value = uiState.resetNewPassword,
            onValueChange = { onAction(AuthAction.ResetNewPasswordChanged(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_reset_new_password"),
            enabled = enabled && !uiState.isResettingPassword,
            singleLine = true,
            shape = textFieldShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = extended.surfaceSubtle,
                unfocusedContainerColor = extended.surfaceSubtle,
            ),
            label = { Text(stringResource(R.string.auth_reset_new_password)) },
            visualTransformation = if (uiState.resetPasswordVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(
                    onClick = { onAction(AuthAction.ToggleResetPasswordVisibility) },
                    modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
                ) {
                    Icon(
                        painter = painterResource(
                            if (uiState.resetPasswordVisible) R.drawable.ic_auth_eye else R.drawable.ic_auth_eye_off,
                        ),
                        contentDescription = null,
                        tint = extended.textSecondary,
                        modifier = Modifier.size(UthDimens.Size.IconInline),
                    )
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
        )
        Spacer(Modifier.height(UthDimens.Spacing.Sm))

        OutlinedTextField(
            value = uiState.resetConfirmPassword,
            onValueChange = { onAction(AuthAction.ResetConfirmPasswordChanged(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_reset_confirm_password"),
            enabled = enabled && !uiState.isResettingPassword,
            singleLine = true,
            shape = textFieldShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = extended.surfaceSubtle,
                unfocusedContainerColor = extended.surfaceSubtle,
            ),
            label = { Text(stringResource(R.string.auth_reset_confirm_password)) },
            visualTransformation = if (uiState.resetPasswordVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAction(AuthAction.SubmitResetPassword) }),
        )

        uiState.resetPasswordError?.let { err ->
            Spacer(Modifier.height(UthDimens.Spacing.Sm))
            Text(
                text = stringResource(err.labelRes),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Spacer(Modifier.height(UthDimens.Spacing.Lg))

        val submitLabel = if (uiState.isVerifyingAuthLink) R.string.auth_link_checking else R.string.auth_reset_submit
        ModernPrimaryButton(
            text = stringResource(submitLabel),
            onClick = { onAction(AuthAction.SubmitResetPassword) },
            enabled = enabled && !uiState.isResettingPassword && !uiState.isVerifyingAuthLink,
            loading = uiState.isResettingPassword || uiState.isVerifyingAuthLink,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_reset_submit_btn"),
        )

        Spacer(Modifier.height(UthDimens.Spacing.Lg))
        TextButton(
            onClick = { onAction(AuthAction.SelectStep(AuthScreenStep.Password)) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.auth_back_to_sign_in),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/**
 * Bước 5: Chờ xác nhận Email (Verify Email Step).
 */
@Composable
internal fun ModernVerifyEmailContent(
    uiState: AuthUiState,
    onAction: (AuthAction) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val extended = UthTheme.extendedColors

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        Box(
            modifier = Modifier
                .size(UthDimens.Size.AvatarLarge)
                .clip(CircleShape)
                .background(extended.infoContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                tint = extended.onInfoContainer,
                modifier = Modifier.size(UthDimens.Size.Icon),
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Lg))
        Text(
            text = stringResource(R.string.auth_verify_email_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        val targetMailbox = uiState.registeredEmail.ifEmpty {
            stringResource(R.string.auth_verify_email_default_mailbox)
        }
        val subtitleRes = if (uiState.verifyEmailSent) {
            R.string.auth_verify_email_subtitle
        } else {
            R.string.auth_verify_email_subtitle_pending
        }
        Text(
            text = stringResource(subtitleRes, targetMailbox),
            style = MaterialTheme.typography.bodyMedium,
            color = extended.textSecondary,
            textAlign = TextAlign.Center,
        )

        uiState.failure?.let { failure ->
            Spacer(Modifier.height(UthDimens.Spacing.Md))
            Text(
                text = stringResource(failureRes(failure)),
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("auth_verify_error"),
            )
        }

        Spacer(Modifier.height(UthDimens.Spacing.Lg))

        VerifyEmailOtpSection(uiState = uiState, onAction = onAction, enabled = enabled)

        Spacer(Modifier.height(UthDimens.Spacing.Md))

        if (uiState.verifyEmailSent) {
            val context = LocalContext.current
            OutlinedButton(
                onClick = {
                    val emailIntent = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_APP_EMAIL)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(emailIntent) }
                },
                shape = UthDimens.Radius.LgShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = UthDimens.Size.ButtonHeight),
            ) {
                Text(
                    text = stringResource(R.string.auth_open_email_app),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Spacer(Modifier.height(UthDimens.Spacing.Sm))
        }

        val cooldown = uiState.verifyEmailCooldownSeconds
        OutlinedButton(
            onClick = { onAction(AuthAction.ResendVerificationEmail) },
            enabled = enabled && !uiState.isSendingVerifyEmail && cooldown == 0,
            shape = UthDimens.Radius.LgShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = UthDimens.Size.ButtonHeight)
                .testTag("auth_resend_email"),
        ) {
            val actionLabel = when {
                cooldown > 0 -> stringResource(R.string.auth_verify_email_resend_cooldown, cooldown)
                uiState.verifyEmailSent -> stringResource(R.string.auth_verify_email_resend)
                else -> stringResource(R.string.auth_verify_email_send)
            }
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
            )
        }

        Spacer(Modifier.height(UthDimens.Spacing.Lg))
        TextButton(
            onClick = { onAction(AuthAction.SelectStep(AuthScreenStep.Password)) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.auth_back_to_sign_in),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun VerifyEmailOtpSection(
    uiState: AuthUiState,
    onAction: (AuthAction) -> Unit,
    enabled: Boolean,
) {
    val extended = UthTheme.extendedColors
    OutlinedTextField(
        value = uiState.verifyOtp,
        onValueChange = { onAction(AuthAction.VerifyOtpChanged(it)) },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auth_verify_otp"),
        enabled = enabled && !uiState.isVerifyingOtp,
        singleLine = true,
        shape = UthDimens.Radius.LgShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = extended.surfaceSubtle,
            unfocusedContainerColor = extended.surfaceSubtle,
        ),
        label = { Text(stringResource(R.string.auth_verify_otp_label)) },
        placeholder = { Text("12345678") },
        isError = uiState.verifyOtpError != null,
        supportingText = {
            uiState.verifyOtpError?.let {
                Text(
                    text = stringResource(it.labelRes),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onAction(AuthAction.SubmitVerifyEmailOtp) }),
    )

    Spacer(Modifier.height(UthDimens.Spacing.Sm))

    ModernPrimaryButton(
        text = stringResource(R.string.auth_verify_otp_submit),
        onClick = { onAction(AuthAction.SubmitVerifyEmailOtp) },
        enabled = enabled && uiState.verifyOtp.length in EMAIL_OTP_MIN_LENGTH..EMAIL_OTP_MAX_LENGTH,
        loading = uiState.isVerifyingOtp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auth_verify_otp_submit"),
    )
}

private const val EMAIL_OTP_MIN_LENGTH = 6
private const val EMAIL_OTP_MAX_LENGTH = 8
