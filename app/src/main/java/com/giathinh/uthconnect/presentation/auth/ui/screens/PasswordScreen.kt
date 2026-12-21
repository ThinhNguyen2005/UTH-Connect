package com.giathinh.uthconnect.presentation.auth.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.presentation.auth.contract.AuthAction
import com.giathinh.uthconnect.presentation.auth.contract.AuthFailure
import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import com.giathinh.uthconnect.presentation.auth.contract.AuthUiState
import com.giathinh.uthconnect.presentation.auth.ui.authEntrance
import com.giathinh.uthconnect.presentation.auth.ui.authInputColors
import com.giathinh.uthconnect.presentation.auth.ui.authInputShadow
import com.giathinh.uthconnect.presentation.auth.ui.authInputShape
import com.giathinh.uthconnect.presentation.auth.ui.components.ModernPrimaryButton
import com.giathinh.uthconnect.presentation.auth.ui.components.PendingStudentVerification
import com.giathinh.uthconnect.presentation.auth.ui.failureRes
import com.giathinh.uthconnect.presentation.auth.ui.identifierErrorRes

/**
 * Giao diện Hello Again! (Password Step) chuẩn phong cách Minimalism:
 * Không lồng card thô cứng, khoảng cách thoáng đãng, các input bo góc 16dp mềm mại.
 */
@Composable
internal fun PasswordScreen(
    uiState: AuthUiState,
    onAction: (AuthAction) -> Unit,
    enabled: Boolean,
    largeText: Boolean,
    modifier: Modifier = Modifier,
) {
    val extended = UthTheme.extendedColors
    val canSignIn = enabled && uiState.pendingStudentVerification == null

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
    ) {
        // Welcome Header
        Text(
            text = stringResource(R.string.auth_login_title),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.auth_login_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = extended.textSecondary,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xl))

        // Success notice after new student setup or password reset
        AnimatedVisibility(visible = uiState.setupSuccessNotice || uiState.resetSuccessNotice) {
            val noticeRes = if (uiState.resetSuccessNotice) {
                R.string.auth_reset_success
            } else {
                R.string.auth_new_student_success
            }
            Surface(
                shape = UthDimens.Radius.MdShape,
                color = extended.successContainer,
                border = BorderStroke(
                    UthDimens.Size.Stroke,
                    extended.success.copy(alpha = UthDimens.Opacity.AuthSuccessBannerBorder),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = UthDimens.Spacing.Lg)
                    .testTag("auth_success_notice"),
            ) {
                Row(
                    modifier = Modifier.padding(UthDimens.Spacing.Md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(noticeRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.onSuccessContainer,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Field 1: MSSV / Email sinh viên (Single line, no bloated label)
        OutlinedTextField(
            value = uiState.identifier,
            onValueChange = { onAction(AuthAction.IdentifierChanged(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .authEntrance(65)
                .authInputShadow().testTag("auth_identifier"),
            enabled = canSignIn,
            singleLine = true,
            shape = authInputShape,
            colors = authInputColors(),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            },
            label = { Text(stringResource(R.string.auth_login_identifier_label)) },
            isError = uiState.identifierError != null,
            supportingText = if (uiState.identifierError != null) {
                { Text(stringResource(identifierErrorRes(uiState.identifierError))) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
        )
        Spacer(Modifier.height(UthDimens.Spacing.Md))

        // Field 2: Mật khẩu với Eye toggle
        OutlinedTextField(
            value = uiState.password,
            onValueChange = { onAction(AuthAction.PasswordChanged(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .authEntrance(110)
                .authInputShadow().testTag("auth_password"),
            enabled = canSignIn,
            singleLine = true,
            shape = authInputShape,
            colors = authInputColors(),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            },
            label = { Text(stringResource(R.string.auth_password_label)) },
            visualTransformation = if (uiState.passwordVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(
                    onClick = { onAction(AuthAction.TogglePassword) },
                    enabled = canSignIn,
                    modifier = Modifier
                        .size(UthDimens.Size.MinTouchTarget)
                        .testTag("auth_password_toggle"),
                ) {
                    Icon(
                        painter = painterResource(
                            if (uiState.passwordVisible) R.drawable.ic_auth_eye else R.drawable.ic_auth_eye_off,
                        ),
                        contentDescription = stringResource(
                            if (uiState.passwordVisible) R.string.auth_hide else R.string.auth_show,
                        ),
                        tint = extended.textSecondary,
                        modifier = Modifier.size(UthDimens.Size.IconInline),
                    )
                }
            },
            isError = uiState.passwordError != null,
            supportingText = if (uiState.passwordError != null) {
                { Text(stringResource(R.string.auth_required)) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onAction(AuthAction.Submit) }),
        )
        Spacer(Modifier.height(UthDimens.Spacing.Sm))

        // Remember me & Forgot Password Row
        if (largeText) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            ) {
                RememberMeOption(
                    checked = uiState.rememberMe,
                    enabled = canSignIn,
                    onCheckedChange = { onAction(AuthAction.RememberChanged(it)) },
                    modifier = Modifier.testTag("auth_remember_checkbox"),
                )
                TextButton(
                    onClick = { onAction(AuthAction.ForgotPassword) },
                    modifier = Modifier
                        .heightIn(min = UthDimens.Size.MinTouchTarget)
                        .testTag("auth_forgot_password"),
                ) {
                    Text(
                        text = stringResource(R.string.auth_forgot),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                RememberMeOption(
                    checked = uiState.rememberMe,
                    enabled = canSignIn,
                    onCheckedChange = { onAction(AuthAction.RememberChanged(it)) },
                    modifier = Modifier.testTag("auth_remember_checkbox"),
                )
                TextButton(
                    onClick = { onAction(AuthAction.ForgotPassword) },
                    modifier = Modifier
                        .heightIn(min = UthDimens.Size.MinTouchTarget)
                        .testTag("auth_forgot_password"),
                ) {
                    Text(
                        text = stringResource(R.string.auth_forgot),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Failure feedback & Retry
        uiState.failure?.let { failure ->
            Spacer(Modifier.height(UthDimens.Spacing.Sm))
            Text(
                text = stringResource(failureRes(failure)),
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("auth_error"),
            )
            Spacer(Modifier.height(UthDimens.Spacing.Sm))
            if (failure == AuthFailure.InvalidCredentials || failure == AuthFailure.Unexpected ||
                failure == AuthFailure.SessionRestore
            ) {
                OutlinedButton(
                    onClick = { onAction(AuthAction.Retry) },
                    enabled = canSignIn,
                    shape = UthDimens.Radius.LgShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = UthDimens.Size.ButtonHeight)
                        .testTag("auth_retry"),
                ) { Text(stringResource(R.string.auth_login_retry)) }
            }
        }

        Spacer(Modifier.height(UthDimens.Spacing.Lg))

        // Nút Đăng nhập chính (Full width, bo tròn 16dp)
        ModernPrimaryButton(
            text = stringResource(R.string.auth_sign_in),
            onClick = { onAction(AuthAction.Submit) },
            enabled = canSignIn,
            loading = uiState.isSigningIn,
            modifier = Modifier
                .fillMaxWidth()
                .authEntrance(155).testTag("auth_sign_in"),
        )

        PendingStudentVerification(uiState, onAction, enabled)
        Spacer(Modifier.height(UthDimens.Spacing.Md))
        AuthSignUpFooter(
            enabled = enabled,
            onClick = { onAction(AuthAction.SelectStep(AuthScreenStep.FirstTimeSetup)) },
        )
    }
}

@Composable
private fun RememberMeOption(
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
        val colors = MaterialTheme.colorScheme
        Surface(
            modifier = Modifier.size(UthDimens.Size.Icon).alpha(if (enabled) 1f else UthDimens.Opacity.SubtleDivider),
            shape = UthDimens.Radius.MdShape,
            color = if (checked) colors.primary else colors.surface,
            border = if (checked) null else BorderStroke(UthDimens.Size.StrokeFocused, colors.outline),
        ) {
            if (checked) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.padding(UthDimens.Spacing.Xxs),
                )
            }
        }
        Spacer(Modifier.width(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.auth_remember),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun AuthSignUpFooter(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val largeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (largeText || maxWidth < UthDimens.Layout.AuthCompactHeaderWidth) {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                AuthSignUpPrompt()
                AuthSignUpLink(enabled, onClick)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AuthSignUpPrompt(modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(UthDimens.Spacing.Xs))
                AuthSignUpLink(enabled, onClick)
            }
        }
    }
}

@Composable
private fun AuthSignUpPrompt(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.auth_dont_have_account),
        style = MaterialTheme.typography.bodyMedium,
        color = UthTheme.extendedColors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

@Composable
private fun AuthSignUpLink(enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = UthDimens.Size.MinTouchTarget)
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = UthDimens.Spacing.Xs, vertical = UthDimens.Spacing.Xxs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.auth_sign_up),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
        )
    }
}
