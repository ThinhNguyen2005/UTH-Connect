package com.giathinh.uthconnect.presentation.incidents

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthFormBottomSheet
import com.giathinh.uthconnect.domain.model.IncidentReport
import com.giathinh.uthconnect.domain.model.IncidentSummary

@Composable
internal fun CampusIncidentDetails(summary: IncidentSummary, report: IncidentReport?, onDismiss: () -> Unit) {
    UthFormBottomSheet(
        title = "${summary.code} · ${summary.title}",
        onDismiss = onDismiss,
        footer = {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.common_close))
            }
        },
    ) {
        Text(
            text = "${summary.campus} · ${summary.roomCode} · ${stringResource(summary.status.labelRes())}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        val category = stringResource(summary.category.labelRes())
        val severity = stringResource(summary.severity.labelRes())
        Text("$category · $severity", style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(R.string.incident_confirm_count, summary.confirmationCount.toInt()),
            style = MaterialTheme.typography.bodySmall,
        )
        report?.let {
            it.locationDetail?.takeIf(String::isNotBlank)?.let { location ->
                Text(location, style = MaterialTheme.typography.bodySmall)
            }
            Text(it.description, style = MaterialTheme.typography.bodyMedium)
            IncidentAttachments(it)
        }
    }
}
