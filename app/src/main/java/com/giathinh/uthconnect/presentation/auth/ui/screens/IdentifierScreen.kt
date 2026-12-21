package com.giathinh.uthconnect.presentation.auth.ui.screens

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
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.presentation.auth.contract.AuthAction
import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import com.giathinh.uthconnect.presentation.auth.contract.AuthUiState
import com.giathinh.uthconnect.presentation.auth.ui.authEntrance
import com.giathinh.uthconnect.presentation.auth.ui.authInputColors
import com.giathinh.uthconnect.presentation.auth.ui.authInputShadow
import com.giathinh.uthconnect.presentation.auth.ui.authInputShape
import com.giathinh.uthconnect.presentation.auth.ui.components.AuthGoogleFailureFeedback
import com.giathinh.uthconnect.presentation.auth.ui.components.ModernPrimaryButton
import com.giathinh.uthconnect.presentation.auth.ui.identifierErrorRes

/**
 * Bước 1 (Identifier Step): Giảm tải nhận thức tối đa.
 * Chỉ yêu cầu nhập MSSV/Email trường hoặc Đăng nhập nhanh Google.
 */
@Composable
internal fun IdentifierScreen(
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
                .authEntrance(65)
                .authInputShadow().testTag("auth_identifier"),
            enabled = enabled,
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
                    .authEntrance(125)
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
