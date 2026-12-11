package com.giathinh.uthconnect.presentation.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.uthInputFieldColors
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme

/**
 * Bước 1 (Identifier Step): Giảm tải nhận thức tối đa.
 * Chỉ yêu cầu nhập MSSV/Email trường hoặc Đăng nhập nhanh Google.
 */
@Composable
internal fun ModernIdentifierContent(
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
            text = stringResource(R.string.auth_title_identifier),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.auth_subtitle_identifier),
            style = MaterialTheme.typography.bodyMedium,
            color = extended.textSecondary,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xl))

        OutlinedTextField(
            value = uiState.identifier,
            onValueChange = { onAction(AuthAction.IdentifierChanged(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_identifier"),
            enabled = enabled,
            singleLine = true,
            shape = textFieldShape,
            colors = uthInputFieldColors(),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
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
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onAction(AuthAction.ContinueIdentifier) }),
        )

        Spacer(Modifier.height(UthDimens.Spacing.Lg))

        ModernPrimaryButton(
            text = stringResource(R.string.auth_continue),
            onClick = { onAction(AuthAction.ContinueIdentifier) },
            enabled = enabled,
            loading = uiState.isSigningIn,
            modifier = Modifier.fillMaxWidth(),
        )

        if (uiState.googleSignInAvailable) {
            Spacer(Modifier.height(UthDimens.Spacing.Lg))
            OutlinedButton(
                onClick = { onAction(AuthAction.RequestGoogleSignIn) },
                enabled = enabled && !uiState.isSigningInWithGoogle,
                shape = textFieldShape,
                colors = ButtonDefaults.outlinedButtonColors(containerColor = extended.surfaceSubtle),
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
                    text = stringResource(R.string.auth_google_sign_in),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        AuthGoogleFailureFeedback(uiState.failure)

        Spacer(Modifier.height(UthDimens.Spacing.Xl))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.auth_already_have_account),
                style = MaterialTheme.typography.bodyMedium,
                color = extended.textSecondary,
            )
            Spacer(Modifier.width(UthDimens.Spacing.Xs))
            Text(
                text = stringResource(R.string.auth_back_to_sign_in),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(enabled = enabled) {
                        onAction(AuthAction.SelectStep(AuthScreenStep.Password))
                    }
                    .padding(horizontal = UthDimens.Spacing.Xs, vertical = UthDimens.Spacing.Xxs),
            )
        }
    }
}

/** Bước 3: Hoàn thiện thông tin tân sinh viên lần đầu đăng nhập. */
@Composable
internal fun ModernFirstTimeSetupContent(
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
            text = stringResource(R.string.auth_new_student_title),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.auth_new_student_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = extended.textSecondary,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xl))

        FirstTimeSetupFields(uiState = uiState, onAction = onAction, enabled = enabled)

        uiState.setupError?.let { error ->
            Spacer(Modifier.height(UthDimens.Spacing.Md))
            FirstTimeSetupErrorBanner(
                error = error,
                enabled = enabled,
                onAction = onAction,
            )
        }

        Spacer(Modifier.height(UthDimens.Spacing.Lg))

        ModernPrimaryButton(
            text = stringResource(R.string.auth_new_student_submit),
            onClick = { onAction(AuthAction.SubmitFirstTimeSetup) },
            enabled = enabled,
            loading = uiState.isSigningIn,
            modifier = Modifier.fillMaxWidth(),
        )

        if (uiState.googleSignInAvailable) {
            Spacer(Modifier.height(UthDimens.Spacing.Md))
            FirstTimeSetupGoogleButton(
                enabled = enabled && !uiState.isSigningInWithGoogle,
                onClick = { onAction(AuthAction.RequestGoogleSignIn) },
            )
        }
        AuthGoogleFailureFeedback(uiState.failure)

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
private fun FirstTimeSetupFields(
    uiState: AuthUiState,
    onAction: (AuthAction) -> Unit,
    enabled: Boolean,
) {
    val textFieldShape = UthDimens.Radius.LgShape
    val fieldColors = uthInputFieldColors()

    OutlinedTextField(
        value = uiState.identifier,
        onValueChange = { onAction(AuthAction.IdentifierChanged(it)) },
        modifier = Modifier.fillMaxWidth().testTag("auth_setup_identifier"),
        enabled = enabled,
        singleLine = true,
        isError = uiState.setupError == AuthMessage.EmailAlreadyExists ||
            uiState.setupError == AuthMessage.InvalidIdentifier,
        shape = textFieldShape,
        colors = fieldColors,
        label = { Text(stringResource(R.string.auth_forgot_email_label)) },
        placeholder = { Text("sinhvien@ut.edu.vn") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
    )
    Spacer(Modifier.height(UthDimens.Spacing.Sm))

    OutlinedTextField(
        value = uiState.newStudentId,
        onValueChange = { onAction(AuthAction.NewStudentIdChanged(it)) },
        modifier = Modifier.fillMaxWidth().testTag("auth_setup_student_id"),
        enabled = enabled,
        singleLine = true,
        shape = textFieldShape,
        colors = fieldColors,
        label = { Text(stringResource(R.string.auth_setup_student_id_label)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
    )
    Spacer(Modifier.height(UthDimens.Spacing.Sm))

    OutlinedTextField(
        value = uiState.newStudentName,
        onValueChange = { onAction(AuthAction.NewStudentNameChanged(it)) },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        shape = textFieldShape,
        colors = fieldColors,
        label = { Text(stringResource(R.string.auth_new_student_name)) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
    )
    Spacer(Modifier.height(UthDimens.Spacing.Sm))

    OutlinedTextField(
        value = uiState.newStudentFaculty,
        onValueChange = { onAction(AuthAction.NewStudentFacultyChanged(it)) },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        shape = textFieldShape,
        colors = fieldColors,
        label = { Text(stringResource(R.string.auth_new_student_faculty)) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
    )
    Spacer(Modifier.height(UthDimens.Spacing.Sm))

    OutlinedTextField(
        value = uiState.password,
        onValueChange = { onAction(AuthAction.PasswordChanged(it)) },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        shape = textFieldShape,
        colors = fieldColors,
        label = { Text(stringResource(R.string.auth_new_student_password)) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
    )
    Spacer(Modifier.height(UthDimens.Spacing.Sm))

    OutlinedTextField(
        value = uiState.confirmPassword,
        onValueChange = { onAction(AuthAction.ConfirmPasswordChanged(it)) },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        shape = textFieldShape,
        colors = fieldColors,
        label = { Text(stringResource(R.string.auth_new_student_confirm_password)) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onAction(AuthAction.SubmitFirstTimeSetup) }),
    )
}

@Composable
private fun FirstTimeSetupErrorBanner(
    error: AuthMessage,
    enabled: Boolean,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = UthDimens.Radius.MdShape,
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(
            UthDimens.Size.Stroke,
            MaterialTheme.colorScheme.error.copy(alpha = UthDimens.Opacity.AuthSuccessBannerBorder),
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("auth_setup_error"),
    ) {
        Column(modifier = Modifier.padding(UthDimens.Spacing.Md)) {
            Text(
                text = stringResource(error.labelRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            if (error == AuthMessage.EmailAlreadyExists) {
                Spacer(Modifier.height(UthDimens.Spacing.Xs))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                ) {
                    TextButton(
                        onClick = { onAction(AuthAction.SelectStep(AuthScreenStep.Password)) },
                        enabled = enabled,
                        modifier = Modifier
                            .heightIn(min = UthDimens.Size.MinTouchTarget)
                            .testTag("auth_setup_existing_sign_in"),
                    ) {
                        Text(
                            text = stringResource(R.string.auth_back_to_sign_in),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    TextButton(
                        onClick = { onAction(AuthAction.ForgotPassword) },
                        enabled = enabled,
                        modifier = Modifier
                            .heightIn(min = UthDimens.Size.MinTouchTarget)
                            .testTag("auth_setup_existing_forgot"),
                    ) {
                        Text(
                            text = stringResource(R.string.auth_forgot),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FirstTimeSetupGoogleButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val extended = UthTheme.extendedColors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = UthDimens.Radius.LgShape,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = extended.surfaceSubtle),
        border = BorderStroke(
            UthDimens.Size.Stroke,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = UthDimens.Opacity.AuthOutlineButtonBorder),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = UthDimens.Size.ButtonHeight)
            .testTag("auth_setup_google_sign_in"),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_google_logo),
            contentDescription = null,
            tint = Color.Unspecified,
            modifier = Modifier.size(UthDimens.Size.IconInline),
        )
        Spacer(Modifier.width(UthDimens.Spacing.Sm))
        Text(
            text = stringResource(R.string.auth_google_sign_in),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Bước 4: Đặt lại mật khẩu (Reset Password Step).
 */
@Composable
internal fun PendingVerificationForm(
    uiState: AuthUiState,
    onAction: (AuthAction) -> Unit,
    enabled: Boolean,
) {
    val isPending = uiState.verificationStatus == com.giathinh.uthconnect.domain.repository.VerificationStatus.PENDING
    uiState.verificationNotice?.let {
        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        Text(stringResource(it.labelRes), style = MaterialTheme.typography.bodySmall)
    }
    if (uiState.verificationStatusCheckFailed && !isPending) {
        TextButton(
            onClick = { onAction(AuthAction.RetryVerificationStatus) },
            enabled = enabled && !uiState.isCheckingVerificationStatus,
            modifier = Modifier
                .heightIn(min = UthDimens.Size.MinTouchTarget)
                .testTag("auth_verification_retry"),
        ) {
            Text(stringResource(R.string.common_retry))
        }
    } else if (!isPending && !uiState.isCheckingVerificationStatus) {
        val canEdit = enabled && !uiState.isSubmittingVerification
        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        OutlinedTextField(
            value = uiState.verificationStudentId,
            onValueChange = { onAction(AuthAction.VerificationStudentIdChanged(it)) },
            label = { Text(stringResource(R.string.auth_verification_input_label)) },
            enabled = canEdit,
            singleLine = true,
            shape = UthDimens.Radius.LgShape,
            colors = uthInputFieldColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(
            onClick = { onAction(AuthAction.SubmitVerificationRequest) },
            enabled = canEdit && uiState.verificationStudentId.isNotBlank(),
            modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
        ) {
            Text(stringResource(R.string.auth_verification_submit))
        }
    }
}
