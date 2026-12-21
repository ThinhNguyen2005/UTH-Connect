package com.giathinh.uthconnect.presentation.auth.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.presentation.auth.contract.AuthAction
import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import com.giathinh.uthconnect.presentation.auth.contract.AuthUiState
import com.giathinh.uthconnect.presentation.auth.ui.authInputColors
import com.giathinh.uthconnect.presentation.auth.ui.authInputShadow
import com.giathinh.uthconnect.presentation.auth.ui.authInputShape
import com.giathinh.uthconnect.presentation.auth.ui.components.ModernPrimaryButton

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
                modifier = Modifier.authInputShadow()
                    .fillMaxWidth()
                    .testTag("auth_reset_otp"),
                enabled = enabled && !uiState.isResettingPassword,
                singleLine = true,
                shape = authInputShape,
                colors = authInputColors(),
                label = { Text(stringResource(R.string.auth_reset_otp_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Sm))

        OutlinedTextField(
            value = uiState.resetNewPassword,
            onValueChange = { onAction(AuthAction.ResetNewPasswordChanged(it)) },
            modifier = Modifier.authInputShadow()
                .fillMaxWidth()
                .testTag("auth_reset_new_password"),
            enabled = enabled && !uiState.isResettingPassword,
            singleLine = true,
            shape = authInputShape,
            colors = authInputColors(),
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
            modifier = Modifier.authInputShadow()
                .fillMaxWidth()
                .testTag("auth_reset_confirm_password"),
            enabled = enabled && !uiState.isResettingPassword,
            singleLine = true,
            shape = authInputShape,
            colors = authInputColors(),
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
