package com.giathinh.uthconnect.presentation.auth.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme

@Composable
internal fun AuthGoogleFooter(
    onClick: () -> Unit,
    enabled: Boolean,
    loading: Boolean,
    modifier: Modifier = Modifier,
) {
    val actionLabel = stringResource(R.string.auth_google_sign_in)
    val loadingLabel = stringResource(R.string.auth_google_signing_in)
    val extended = UthTheme.extendedColors

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                thickness = UthDimens.Size.Stroke,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Text(
                text = stringResource(R.string.auth_divider_or),
                style = MaterialTheme.typography.bodySmall,
                color = extended.textSecondary,
                modifier = Modifier.padding(horizontal = UthDimens.Spacing.Md),
            )
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                thickness = UthDimens.Size.Stroke,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }

        OutlinedButton(
            onClick = onClick,
            enabled = enabled && !loading,
            modifier = Modifier
                .size(UthDimens.Size.AuthGoogleButtonSize)
                .testTag("auth_google_sign_in")
                .semantics {
                    contentDescription = actionLabel
                    if (loading) stateDescription = loadingLabel
                },
            shape = CircleShape,
            contentPadding = PaddingValues(UthDimens.Spacing.Sm),
            border = BorderStroke(UthDimens.Size.Stroke, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(UthDimens.Size.ProgressInline)
                        .clearAndSetSemantics { },
                    strokeWidth = UthDimens.Size.ProgressInlineStroke,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_google_logo),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
        }
        Text(
            text = if (loading) loadingLabel else actionLabel,
            style = MaterialTheme.typography.bodySmall,
            color = extended.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}
