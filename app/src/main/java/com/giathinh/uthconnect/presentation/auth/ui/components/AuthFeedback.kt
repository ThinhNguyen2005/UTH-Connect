package com.giathinh.uthconnect.presentation.auth.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.presentation.auth.contract.AuthFailure
import com.giathinh.uthconnect.presentation.auth.ui.failureRes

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
