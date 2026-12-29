package com.giathinh.uthconnect.presentation.studentassistant

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens

@Composable
internal fun StudentAssistantConsentControls(
    state: StudentAssistantUiState,
    onAction: (StudentAssistantAction) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg),
    ) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(R.string.student_assistant_privacy_options))
        }
        if (expanded) {
            val groqLabel = stringResource(R.string.student_assistant_groq_consent)
            val viettelLabel = stringResource(R.string.student_assistant_viettel_consent)
            if (!state.aiAvailable) {
                Text(
                    text = stringResource(R.string.student_assistant_provider_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = state.groqConsent,
                    onCheckedChange = { onAction(StudentAssistantAction.GroqConsentChanged(it)) },
                    enabled = !state.isSubmitting,
                    modifier = Modifier
                        .testTag("student_assistant_groq_consent")
                        .semantics { contentDescription = groqLabel },
                )
                Text(
                    text = groqLabel,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = state.viettelConsent,
                    onCheckedChange = { onAction(StudentAssistantAction.ViettelConsentChanged(it)) },
                    enabled = !state.isSubmitting,
                    modifier = Modifier
                        .testTag("student_assistant_viettel_consent")
                        .semantics { contentDescription = viettelLabel },
                )
                Text(
                    text = viettelLabel,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
