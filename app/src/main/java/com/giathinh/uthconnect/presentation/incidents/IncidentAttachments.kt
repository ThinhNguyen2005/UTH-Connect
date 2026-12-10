package com.giathinh.uthconnect.presentation.incidents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.SubcomposeAsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.IncidentReport

@Composable
internal fun IncidentAttachments(report: IncidentReport) {
    if (report.imageUrls.isEmpty()) return

    var selectedIndex by rememberSaveable(report.id) { mutableStateOf<Int?>(null) }
    Text(stringResource(R.string.incident_attachments), style = MaterialTheme.typography.titleSmall)
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        report.imageUrls.forEachIndexed { index, url ->
            IncidentAttachmentImage(
                url = url,
                label = stringResource(R.string.incident_image_item, index + 1),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(UthDimens.Size.Thumbnail)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Button) { selectedIndex = index },
            )
        }
    }

    selectedIndex?.let { index ->
        report.imageUrls.getOrNull(index)?.let { url ->
            IncidentPhotoDialog(
                url = url,
                title = stringResource(R.string.incident_image_item, index + 1),
                onClose = { selectedIndex = null },
            )
        }
    }
}

@Composable
private fun IncidentPhotoDialog(url: String, title: String, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.common_close))
                    }
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                IncidentAttachmentImage(
                    url = url,
                    label = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(UthDimens.Spacing.Sm),
                )
            }
        }
    }
}

@Composable
private fun IncidentAttachmentImage(url: String, label: String, contentScale: ContentScale, modifier: Modifier) {
    SubcomposeAsyncImage(
        model = url,
        contentDescription = label,
        modifier = modifier,
        contentScale = contentScale,
        loading = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(UthDimens.Size.Icon))
            }
        },
        error = {
            Box(Modifier.fillMaxSize().padding(UthDimens.Spacing.Xs), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.incident_attachment_error),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                )
            }
        },
    )
}
