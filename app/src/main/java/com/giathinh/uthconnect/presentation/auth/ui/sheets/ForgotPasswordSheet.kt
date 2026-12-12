package com.giathinh.uthconnect.presentation.auth.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthFormBottomSheet
import com.giathinh.uthconnect.core.designsystem.component.uthInputFieldColors
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.presentation.auth.contract.AuthAction
import com.giathinh.uthconnect.presentation.auth.contract.AuthUiState

/** Password recovery sheet; visibility is controlled by the owning screen. */
@Composable
internal fun ForgotPasswordSheet(
    uiState: AuthUiState,
    onAction: (AuthAction) -> Unit,
) {
    val extended = UthTheme.extendedColors
    UthFormBottomSheet(
        title = stringResource(R.string.auth_forgot_title),
        onDismiss = { onAction(AuthAction.DismissForgotPassword) },
        dismissEnabled = !uiState.isSendingForgot,
        footer = {
            if (uiState.forgotSuccessNotice) {
                Button(
                    onClick = { onAction(AuthAction.DismissForgotPassword) },
                    shape = UthDimens.Radius.MdShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = UthDimens.Size.ButtonHeight)
                        .testTag("auth_forgot_done"),
                ) {
                    Text(stringResource(R.string.auth_ok))
                }
            } else {
                OutlinedButton(
                    onClick = { onAction(AuthAction.DismissForgotPassword) },
                    enabled = !uiState.isSendingForgot,
                    shape = UthDimens.Radius.MdShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = UthDimens.Size.ButtonHeight)
                        .testTag("auth_forgot_cancel"),
                ) {
                    Text(stringResource(R.string.auth_cancel))
                }
                Button(
                    onClick = { onAction(AuthAction.SubmitForgotPassword) },
                    enabled = !uiState.isSendingForgot &&
                        uiState.forgotEmail.isNotBlank() &&
                        uiState.forgotCooldownSeconds == 0,
                    shape = UthDimens.Radius.MdShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = UthDimens.Size.ButtonHeight)
                        .testTag("auth_forgot_send"),
                ) {
                    if (uiState.isSendingForgot) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(UthDimens.Size.ProgressInline),
                            strokeWidth = UthDimens.Size.ProgressInlineStroke,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else if (uiState.forgotCooldownSeconds > 0) {
                        Text(
                            stringResource(
                                R.string.auth_verify_email_resend_cooldown,
                                uiState.forgotCooldownSeconds,
                            ),
                        )
                    } else {
                        Text(stringResource(R.string.auth_forgot_submit))
                    }
                }
            }
        },
    ) {
        Text(
            text = stringResource(R.string.auth_forgot_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (uiState.forgotSuccessNotice) {
            Surface(
                shape = UthDimens.Radius.MdShape,
                color = extended.successContainer.copy(alpha = UthDimens.Opacity.AuthSuccessBannerBorder),
                border = BorderStroke(
                    UthDimens.Size.Stroke,
                    extended.success.copy(alpha = UthDimens.Opacity.AuthSuccessBannerBorder),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_forgot_success_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(UthDimens.Spacing.Md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = extended.success,
                        modifier = Modifier.size(UthDimens.Size.IconCompact),
                    )
                    Text(
                        text = stringResource(R.string.auth_forgot_success),
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.onSuccessContainer,
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = uiState.forgotEmail,
                onValueChange = { onAction(AuthAction.ForgotEmailChanged(it)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_forgot_email"),
                enabled = !uiState.isSendingForgot,
                singleLine = true,
                label = { Text(stringResource(R.string.auth_forgot_email_label)) },
                placeholder = { Text(stringResource(R.string.auth_forgot_email_placeholder)) },
                shape = UthDimens.Radius.LgShape,
                colors = uthInputFieldColors(),
                isError = uiState.forgotError != null,
                supportingText = {
                    uiState.forgotError?.let {
                        Text(text = stringResource(it.labelRes), color = MaterialTheme.colorScheme.error)
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(
                    onSend = { onAction(AuthAction.SubmitForgotPassword) },
                ),
            )
        }
    }
}
