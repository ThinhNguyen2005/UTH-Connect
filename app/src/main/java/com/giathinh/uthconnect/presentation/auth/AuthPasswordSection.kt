package com.giathinh.uthconnect.presentation.auth

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

/**
 * Giao diện Hello Again! (Password Step) chuẩn phong cách Minimalism:
 * Không lồng card thô cứng, khoảng cách thoáng đãng, các input bo góc 16dp mềm mại.
 */
@Composable
internal fun ModernPasswordContent(
    uiState: AuthUiState,
    onAction: (AuthAction) -> Unit,
    enabled: Boolean,
    largeText: Boolean,
    modifier: Modifier = Modifier,
) {
    val extended = UthTheme.extendedColors
    val textFieldShape = UthDimens.Radius.LgShape
    val canSignIn = enabled && uiState.googleVerification == null

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
    ) {
        Spacer(Modifier.height(UthDimens.Spacing.Sm))

        // Welcome Header
        Text(
            text = stringResource(R.string.auth_title_hello_again),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.auth_subtitle_welcome_back),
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
                .testTag("auth_identifier"),
            enabled = canSignIn,
            singleLine = true,
            shape = textFieldShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = extended.surfaceSubtle,
                unfocusedContainerColor = extended.surfaceSubtle,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                    alpha = UthDimens.Opacity.AuthInputUnfocusedBorder,
                ),
            ),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
                    tint = extended.textSecondary,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            },
            label = { Text(stringResource(R.string.auth_identifier_label)) },
            isError = uiState.identifierError != null,
            supportingText = {
                uiState.identifierError?.let { Text(stringResource(identifierErrorRes(it))) }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
        )
        Spacer(Modifier.height(UthDimens.Spacing.Sm))

        // Field 2: Mật khẩu với Eye toggle
        OutlinedTextField(
            value = uiState.password,
            onValueChange = { onAction(AuthAction.PasswordChanged(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_password"),
            enabled = canSignIn,
            singleLine = true,
            shape = textFieldShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = extended.surfaceSubtle,
                unfocusedContainerColor = extended.surfaceSubtle,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                    alpha = UthDimens.Opacity.AuthInputUnfocusedBorder,
                ),
            ),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = extended.textSecondary,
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
            supportingText = {
                uiState.passwordError?.let { Text(stringResource(R.string.auth_required)) }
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
                .testTag("auth_sign_in"),
        )

        AuthPasswordAlternatives(
            uiState = uiState,
            onAction = onAction,
            enabled = enabled,
            canSignIn = canSignIn,
        )
    }
}
