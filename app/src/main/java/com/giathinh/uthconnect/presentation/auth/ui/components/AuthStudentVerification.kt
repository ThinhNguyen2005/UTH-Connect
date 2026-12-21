package com.giathinh.uthconnect.presentation.auth.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.repository.VerificationStatus
import com.giathinh.uthconnect.presentation.auth.contract.AuthAction
import com.giathinh.uthconnect.presentation.auth.contract.AuthUiState
import com.giathinh.uthconnect.presentation.auth.ui.authInputColors
import com.giathinh.uthconnect.presentation.auth.ui.authInputShadow
import com.giathinh.uthconnect.presentation.auth.ui.authInputShape

@Composable
internal fun PendingStudentVerification(
    uiState: AuthUiState,
    onAction: (AuthAction) -> Unit,
    enabled: Boolean,
) {
    val notice = uiState.pendingStudentVerification ?: return
    val extended = UthTheme.extendedColors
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
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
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

@Composable
private fun PendingVerificationForm(
    uiState: AuthUiState,
    onAction: (AuthAction) -> Unit,
    enabled: Boolean,
) {
    val isPending = uiState.verificationStatus == VerificationStatus.PENDING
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
            shape = authInputShape,
            colors = authInputColors(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
            ),
            modifier = Modifier.authInputShadow().fillMaxWidth(),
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
