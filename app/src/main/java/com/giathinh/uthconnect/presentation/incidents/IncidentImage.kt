package com.giathinh.uthconnect.presentation.incidents

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil3.compose.SubcomposeAsyncImage
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens

private val SAFE_OWNER_SEGMENT_REGEX = Regex("^[A-Za-z0-9._-]+$")
private val SAFE_IMAGE_FILE_REGEX = Regex("^[A-Za-z0-9._-]+\\.(webp|png|jpe?g)$", RegexOption.IGNORE_CASE)

private fun isSafePathSegment(segment: String, regex: Regex): Boolean {
    val noTraversal = segment != "." && !segment.contains("..")
    return noTraversal && regex.matches(segment)
}

internal fun buildSafeIncidentImageUrl(baseUrl: String, path: String): String? {
    val cleanBase = baseUrl.trim().trimEnd('/')
    val validBase = cleanBase.startsWith("https://") || cleanBase.startsWith("http://")
    val segments = path.trim().split("/")
    val validOwner = segments.size == 2 && isSafePathSegment(segments[0], SAFE_OWNER_SEGMENT_REGEX)
    val validFile = segments.size == 2 && isSafePathSegment(segments[1], SAFE_IMAGE_FILE_REGEX)
    return if (validBase && validOwner && validFile) {
        "$cleanBase/storage/v1/object/public/media_uploads/${segments[0]}/${segments[1]}"
    } else {
        null
    }
}

@Composable
internal fun IncidentImage(
    path: String,
    index: Int,
    modifier: Modifier = Modifier,
) {
    var expanded by remember(path) { mutableStateOf(false) }
    var loadFailed by remember(path) { mutableStateOf(false) }
    val photoDescription = stringResource(R.string.incident_image_item, index + 1)
    val imageUrl = remember(path) { buildSafeIncidentImageUrl(BuildConfig.SUPABASE_URL, path) }
    if (imageUrl == null) {
        Text(
            text = stringResource(R.string.incident_photo_error),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = modifier
                .size(UthDimens.Size.Thumbnail)
                .clip(UthDimens.Radius.SmShape),
        )
        return
    }
    SubcomposeAsyncImage(
        model = imageUrl,
        contentDescription = photoDescription,
        onSuccess = { loadFailed = false },
        onError = { loadFailed = true },
        modifier = modifier
            .size(UthDimens.Size.Thumbnail)
            .clip(UthDimens.Radius.SmShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .semantics(mergeDescendants = true) {
                contentDescription = photoDescription
            }
            .clickable(enabled = !loadFailed) { expanded = true },
        contentScale = ContentScale.Fit,
        loading = {
            Text(
                text = stringResource(R.string.incident_photo_loading),
                style = MaterialTheme.typography.bodySmall,
            )
        },
        error = {
            Text(
                text = stringResource(R.string.incident_photo_error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        },
    )
    if (expanded) {
        AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text(photoDescription) },
            text = {
                Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SubcomposeAsyncImage(
                        model = imageUrl,
                        contentDescription = photoDescription,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(UthDimens.Size.IncidentPhotoPreview),
                        contentScale = ContentScale.Fit,
                        loading = { Text(stringResource(R.string.incident_photo_loading)) },
                        error = { Text(stringResource(R.string.incident_photo_error)) },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { expanded = false }) {
                    Text(stringResource(R.string.common_close))
                }
            },
        )
    }
}
