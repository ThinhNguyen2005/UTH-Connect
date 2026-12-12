package com.giathinh.uthconnect.presentation.auth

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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme

/** Nút chính hiện đại bo góc 16dp chuẩn visual hierarchy */
@Composable
internal fun ModernPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val loadingDescription = stringResource(R.string.common_loading)
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier
            .heightIn(min = UthDimens.Size.ButtonHeight)
            .semantics {
                if (loading) stateDescription = loadingDescription
            },
        shape = UthDimens.Radius.LgShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(UthDimens.Size.ProgressInline)
                    .clearAndSetSemantics { },
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = UthDimens.Size.ProgressInlineStroke,
            )
            Spacer(Modifier.width(UthDimens.Spacing.Sm))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
internal fun RememberMeOption(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .heightIn(min = UthDimens.Size.MinTouchTarget)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Spacer(Modifier.width(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.auth_remember),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

/** Security & Version Footer (Đủ độ tương phản WCAG AA với textSecondary #475569). */
@Composable
internal fun AuthSecurityFooter(modifier: Modifier = Modifier) {
    val extended = UthTheme.extendedColors
    Column(
        modifier = modifier.padding(top = UthDimens.Spacing.Md, bottom = UthDimens.Spacing.Xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.testTag("auth_footer_security"),
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.SecurityIconSize),
                tint = extended.textSecondary,
            )
            Spacer(Modifier.width(UthDimens.Spacing.Xs))
            Text(
                text = stringResource(R.string.auth_ssl_indicator),
                style = MaterialTheme.typography.labelSmall,
                color = extended.textSecondary,
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Xxs))
        Text(
            text = stringResource(R.string.auth_app_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.labelSmall,
            color = extended.textSecondary,
            modifier = Modifier.testTag("auth_footer_version"),
        )
    }
}

@Composable
internal fun AuthPasswordAlternatives(
    uiState: AuthUiState,
    onAction: (AuthAction) -> Unit,
    enabled: Boolean,
    canSignIn: Boolean,
    modifier: Modifier = Modifier,
) {
    val extended = UthTheme.extendedColors
    Column(modifier = modifier.fillMaxWidth()) {
        if (uiState.googleSignInAvailable) {
            Spacer(Modifier.height(UthDimens.Spacing.Lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = UthDimens.Opacity.AuthDivider),
                    thickness = UthDimens.Size.Stroke,
                )
                Text(
                    text = stringResource(R.string.auth_divider_or_continue_with),
                    style = MaterialTheme.typography.bodySmall,
                    color = extended.textSecondary,
                    modifier = Modifier.padding(horizontal = UthDimens.Spacing.Md),
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = UthDimens.Opacity.AuthDivider),
                    thickness = UthDimens.Size.Stroke,
                )
            }

            Spacer(Modifier.height(UthDimens.Spacing.Lg))
            OutlinedButton(
                onClick = { onAction(AuthAction.RequestGoogleSignIn) },
                enabled = canSignIn,
                shape = UthDimens.Radius.LgShape,
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = extended.surfaceSubtle,
                ),
                border = BorderStroke(
                    UthDimens.Size.Stroke,
                    MaterialTheme.colorScheme.outlineVariant.copy(
                        alpha = UthDimens.Opacity.AuthOutlineButtonBorder,
                    ),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = UthDimens.Size.ButtonHeight)
                    .testTag("auth_google_sign_in"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_google_logo),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Sm))
                Text(
                    text = if (uiState.isSigningInWithGoogle) {
                        stringResource(R.string.auth_google_signing_in)
                    } else {
                        stringResource(R.string.auth_google_sign_in)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        if (uiState.pendingStudentVerification != null) {
            val notice = uiState.pendingStudentVerification
            Spacer(Modifier.height(UthDimens.Spacing.Md))
            Surface(
                shape = UthDimens.Radius.MdShape,
                color = extended.infoContainer,
                border = BorderStroke(
                    UthDimens.Size.Stroke,
                    extended.info.copy(alpha = UthDimens.Opacity.AuthInfoBannerBorder),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_student_verification_pending"),
            ) {
                Column(modifier = Modifier.padding(UthDimens.Spacing.Md)) {
                    Text(
                        text = stringResource(R.string.auth_student_verification_pending_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = extended.onInfoContainer,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(UthDimens.Spacing.Xs))
                    Text(
                        text = if (notice.email.isNotBlank()) {
                            stringResource(R.string.auth_student_verification_pending_body, notice.email)
                        } else {
                            stringResource(R.string.auth_student_verification_pending_generic)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.onInfoContainer,
                    )
                    PendingVerificationForm(uiState, onAction, enabled)
                }
            }
        }

        Spacer(Modifier.height(UthDimens.Spacing.Xl))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.auth_dont_have_account),
                style = MaterialTheme.typography.bodyMedium,
                color = extended.textSecondary,
            )
            Spacer(Modifier.width(UthDimens.Spacing.Xs))
            Text(
                text = stringResource(R.string.auth_sign_up),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(enabled = enabled) {
                        onAction(AuthAction.SelectStep(AuthScreenStep.FirstTimeSetup))
                    }
                    .padding(horizontal = UthDimens.Spacing.Xs, vertical = UthDimens.Spacing.Xxs),
            )
        }

        Spacer(Modifier.height(UthDimens.Spacing.Xxs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.auth_verify_email_prompt),
                style = MaterialTheme.typography.bodySmall,
                color = extended.textSecondary,
            )
            Spacer(Modifier.width(UthDimens.Spacing.Xs))
            Text(
                text = stringResource(R.string.auth_verify_email_action),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(enabled = enabled) {
                        onAction(AuthAction.SelectStep(AuthScreenStep.VerifyEmail))
                    }
                    .padding(horizontal = UthDimens.Spacing.Xs, vertical = UthDimens.Spacing.Xxs)
                    .testTag("auth_goto_verify_email"),
            )
        }

        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        TextButton(
            onClick = { onAction(AuthAction.SwitchAccount) },
            enabled = enabled,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .heightIn(min = UthDimens.Size.MinTouchTarget)
                .testTag("auth_switch_account"),
        ) {
            Text(
                text = stringResource(R.string.auth_change_identifier),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
internal fun AuthGoogleFailureFeedback(failure: AuthFailure?) {
    if (failure != AuthFailure.GoogleUnavailable && failure != AuthFailure.GoogleRejected) return
    Spacer(Modifier.height(UthDimens.Spacing.Sm))
    Text(
        text = stringResource(failureRes(failure)),
        color = MaterialTheme.colorScheme.onErrorContainer,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag("auth_google_error"),
    )
}
