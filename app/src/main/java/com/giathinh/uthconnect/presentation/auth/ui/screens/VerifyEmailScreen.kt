package com.giathinh.uthconnect.presentation.auth.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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
import com.giathinh.uthconnect.presentation.auth.ui.failureRes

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
    OutlinedTextField(
        value = uiState.verifyOtp,
        onValueChange = { onAction(AuthAction.VerifyOtpChanged(it)) },
        modifier = Modifier.authInputShadow()
            .fillMaxWidth()
            .testTag("auth_verify_otp"),
        enabled = enabled && !uiState.isVerifyingOtp,
        singleLine = true,
        shape = authInputShape,
        colors = authInputColors(),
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
