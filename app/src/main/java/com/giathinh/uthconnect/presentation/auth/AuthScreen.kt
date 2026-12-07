package com.giathinh.uthconnect.presentation.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.validation.LoginFieldError

/**
 * Màn hình đăng nhập thiết kế theo chuẩn Modern Minimalist & UTH Design System.
 *
 * Tối ưu hóa phân cấp thị giác (Visual Hierarchy), loại bỏ các khung viền hộp lồng nhau,
 * xử lý triệt để Status Bar & Navigation Bar Insets, hỗ trợ luồng Identifier-first thông minh.
 */
@Composable
fun AuthScreen(
    uiState: AuthUiState,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = !uiState.isSigningIn && !uiState.isSigningInWithGoogle && !uiState.isSwitchingAccount
    val largeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Lớp nền cong mỹ thuật nhẹ nhàng ở góc trên phải (Decorative Soft Ambient Shape)
        val ambientColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = UthDimens.Opacity.AuthAmbientShape)
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = ambientColor,
                radius = size.width * UthDimens.Layout.AuthAmbientRadiusFraction,
                center = Offset(
                    x = size.width * UthDimens.Layout.AuthAmbientCenterFractionX,
                    y = size.height * UthDimens.Layout.AuthAmbientCenterFractionY,
                ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = UthDimens.Spacing.Xl, vertical = UthDimens.Spacing.Md),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Lg),
        ) {
            // 1. Top Bar: Logo thương hiệu UTH & Nút chuyển ngôn ngữ
            AuthTopBar(
                selectedLanguage = uiState.selectedLanguage,
                onSelectLanguage = { onAction(AuthAction.SelectLanguage(it)) },
                modifier = Modifier.fillMaxWidth(),
            )

            // 2. Nội dung chính theo từng bước (Không dùng Card lồng khung gây nặng nề)
            AnimatedContent(
                targetState = uiState.screenStep,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "auth_screen_step_transition",
            ) { step ->
                when (step) {
                    AuthScreenStep.Password -> ModernPasswordContent(
                        uiState = uiState,
                        onAction = onAction,
                        enabled = enabled,
                        largeText = largeText,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    AuthScreenStep.Identifier -> ModernIdentifierContent(
                        uiState = uiState,
                        onAction = onAction,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    AuthScreenStep.FirstTimeSetup -> ModernFirstTimeSetupContent(
                        uiState = uiState,
                        onAction = onAction,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    AuthScreenStep.ResetPassword -> ModernResetPasswordContent(
                        uiState = uiState,
                        onAction = onAction,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    AuthScreenStep.VerifyEmail -> ModernVerifyEmailContent(
                        uiState = uiState,
                        onAction = onAction,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(Modifier.weight(1f, fill = false))

            // 3. Footer bảo mật & phiên bản (Thu nhỏ tinh tế, không chiếm diện tích)
            AuthSecurityFooter(modifier = Modifier.fillMaxWidth())
        }
    }

    // Forgot Password Dialog (Khôi phục mật khẩu sinh viên)
    if (uiState.forgotDialogOpen) {
        val extended = UthTheme.extendedColors
        AlertDialog(
            onDismissRequest = {
                if (!uiState.isSendingForgot) onAction(AuthAction.DismissForgotPassword)
            },
            title = {
                Text(
                    text = stringResource(R.string.auth_forgot_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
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
                            placeholder = { Text("mssv@ut.edu.vn") },
                            shape = UthDimens.Radius.LgShape,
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
            },
            dismissButton = {
                TextButton(
                    onClick = { onAction(AuthAction.DismissForgotPassword) },
                    enabled = !uiState.isSendingForgot,
                    modifier = Modifier.testTag("auth_forgot_cancel"),
                ) {
                    Text(stringResource(R.string.auth_cancel))
                }
            },
            confirmButton = {
                if (uiState.forgotSuccessNotice) {
                    Button(
                        onClick = { onAction(AuthAction.DismissForgotPassword) },
                        shape = UthDimens.Radius.MdShape,
                        modifier = Modifier.testTag("auth_forgot_done"),
                    ) {
                        Text(stringResource(R.string.auth_ok))
                    }
                } else {
                    Button(
                        onClick = { onAction(AuthAction.SubmitForgotPassword) },
                        enabled = !uiState.isSendingForgot &&
                            uiState.forgotEmail.isNotBlank() &&
                            uiState.forgotCooldownSeconds == 0,
                        shape = UthDimens.Radius.MdShape,
                        modifier = Modifier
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
        )
    }
}

/** Top Bar: Logo UTH Connect tinh gọn và Language Switch Pill. */
@Composable
internal fun AuthTopBar(
    selectedLanguage: String,
    onSelectLanguage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = UthTheme.extendedColors
    Row(
        modifier = modifier.testTag("auth_brand_header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(UthDimens.Size.Avatar)
                    .clip(UthDimens.Radius.MdShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.auth_brand_monogram),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Spacer(Modifier.width(UthDimens.Spacing.Sm))
            Column {
                Text(
                    text = stringResource(R.string.auth_brand),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        // Language Pill (VI / EN)
        Surface(
            shape = MaterialTheme.shapes.small,
            color = extended.surfaceSubtle,
            border = BorderStroke(
                UthDimens.Size.Stroke,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = UthDimens.Opacity.SubtleDivider),
            ),
            modifier = Modifier.testTag("auth_language_pill"),
        ) {
            Row(
                modifier = Modifier.padding(UthDimens.Spacing.Xxs),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
            ) {
                LanguageOption(
                    text = stringResource(R.string.auth_lang_vi),
                    isSelected = selectedLanguage == LANGUAGE_CODE_VIETNAMESE,
                    onClick = { onSelectLanguage(LANGUAGE_CODE_VIETNAMESE) },
                )
                LanguageOption(
                    text = stringResource(R.string.auth_lang_en),
                    isSelected = selectedLanguage == LANGUAGE_CODE_ENGLISH,
                    onClick = { onSelectLanguage(LANGUAGE_CODE_ENGLISH) },
                )
            }
        }
    }
}

@Composable
internal fun LanguageOption(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val extended = UthTheme.extendedColors
    Box(
        modifier = Modifier
            .width(UthDimens.Size.LanguagePillWidth)
            .height(UthDimens.Size.LanguagePillHeight)
            .clip(MaterialTheme.shapes.small)
            .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else extended.textSecondary,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

internal fun identifierErrorRes(error: LoginFieldError) = when (error) {
    LoginFieldError.Required -> R.string.auth_required
    LoginFieldError.InvalidIdentifier -> R.string.auth_invalid_identifier
}

internal fun failureRes(failure: AuthFailure) = when (failure) {
    AuthFailure.InvalidCredentials -> R.string.auth_invalid_credentials
    AuthFailure.Unexpected -> R.string.auth_unexpected
    AuthFailure.SessionRestore -> R.string.auth_restore_failed
    AuthFailure.GoogleUnavailable -> R.string.auth_google_unavailable
    AuthFailure.GoogleRejected -> R.string.auth_google_rejected
    AuthFailure.RateLimited -> R.string.auth_forgot_rate_limit
    AuthFailure.NetworkError -> R.string.auth_network_error
    AuthFailure.TokenExpired -> R.string.auth_reset_token_expired
    AuthFailure.VerificationRequired -> R.string.auth_verify_email
}

// ───────────────────────────────────────── COMPOSE PREVIEWS ─────────────────────────────────────────
