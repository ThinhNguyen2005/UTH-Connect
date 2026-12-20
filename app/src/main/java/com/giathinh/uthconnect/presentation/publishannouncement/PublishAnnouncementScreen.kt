@file:Suppress("TooManyFunctions")

package com.giathinh.uthconnect.presentation.publishannouncement

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthContentSkeleton
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthFeatureHeader
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.NotificationCategory

@Composable
fun PublishAnnouncementScreen(
    state: PublishAnnouncementUiState,
    onAction: (PublishAnnouncementAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPickCover: () -> Unit = {},
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        UthFeatureHeader(
            title = stringResource(R.string.module_publish_announcement_title),
            onNavigateBack = onBack,
        )
        when (state.access) {
            PublishAnnouncementAccess.LOADING -> UthContentSkeleton()

            PublishAnnouncementAccess.DENIED -> UthEmptyState(
                title = stringResource(R.string.publish_announcement_access_denied),
                body = stringResource(R.string.publish_announcement_access_roles),
                actionLabel = stringResource(R.string.notification_back),
                onAction = onBack,
            )

            PublishAnnouncementAccess.ALLOWED -> PublishAnnouncementForm(state, onAction, onPickCover)
        }
    }
    if (state.showConfirmation) PublishAnnouncementConfirmation(state, onAction)
}

@Composable
private fun ColumnScope.PublishAnnouncementForm(
    state: PublishAnnouncementUiState,
    onAction: (PublishAnnouncementAction) -> Unit,
    onPickCover: () -> Unit,
) {
    val enabled = !state.isPublishing
    if (!state.organizerOnly) {
        SecondaryTabRow(selectedTabIndex = state.scope.ordinal) {
            PublishAnnouncementScope.entries.forEach { scope ->
                Tab(
                    selected = scope == state.scope,
                    enabled = enabled,
                    onClick = { onAction(PublishAnnouncementAction.SelectScope(scope)) },
                    text = { Text(stringResource(scope.labelRes())) },
                )
            }
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(UthDimens.Spacing.Lg),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Lg),
    ) {
        PublishAnnouncementFeedback(state)
        if (state.scope == PublishAnnouncementScope.PERSONAL) {
            UthCard(modifier = Modifier.fillMaxWidth()) {
                RecipientLookup(state, onAction)
            }
        }
        UthCard(modifier = Modifier.fillMaxWidth()) {
            AnnouncementContentFields(state, onAction, onPickCover)
        }
    }
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            UthPrimaryButton(
                text = stringResource(R.string.publish_announcement_submit),
                onClick = { onAction(PublishAnnouncementAction.RequestConfirmation) },
                modifier = Modifier.fillMaxWidth().padding(UthDimens.Spacing.Lg),
                enabled = state.canPublish,
                loading = state.isPublishing,
            )
        }
    }
}

@Composable
private fun AnnouncementContentFields(
    state: PublishAnnouncementUiState,
    onAction: (PublishAnnouncementAction) -> Unit,
    onPickCover: () -> Unit,
) {
    val enabled = !state.isPublishing
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Lg)) {
        if (!state.organizerOnly) {
            AnnouncementCategoryPicker(state.category, enabled) {
                onAction(PublishAnnouncementAction.SelectCategory(it))
            }
        }
        OutlinedTextField(
            value = state.title,
            onValueChange = { onAction(PublishAnnouncementAction.EditTitle(it)) },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            shape = UthDimens.Radius.MdShape,
            singleLine = true,
            label = { Text(stringResource(R.string.publish_announcement_title)) },
        )
        if (state.scope == PublishAnnouncementScope.GENERAL) {
            OutlinedTextField(
                value = state.summary,
                onValueChange = { onAction(PublishAnnouncementAction.EditSummary(it)) },
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                shape = UthDimens.Radius.MdShape,
                minLines = 2,
                label = { Text(stringResource(R.string.publish_announcement_summary)) },
                supportingText = { Text(stringResource(R.string.publish_announcement_summary_hint)) },
            )
        }
        OutlinedTextField(
            value = state.content,
            onValueChange = { onAction(PublishAnnouncementAction.EditContent(it)) },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            shape = UthDimens.Radius.MdShape,
            minLines = 5,
            label = { Text(stringResource(R.string.publish_announcement_content)) },
        )
        if (state.scope == PublishAnnouncementScope.GENERAL) {
            AnnouncementCoverField(state, onPickCover) { onAction(PublishAnnouncementAction.RemoveCover) }
        }
    }
}

@Composable
private fun AnnouncementCoverField(
    state: PublishAnnouncementUiState,
    onPick: () -> Unit,
    onRemove: () -> Unit,
) {
    val image = state.coverImage
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        Text(
            text = stringResource(R.string.publish_announcement_cover),
            style = MaterialTheme.typography.titleSmall,
        )
        if (image != null) {
            AsyncImage(
                model = image.bytes,
                contentDescription = stringResource(R.string.publish_announcement_cover_preview),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(UthDimens.Layout.CoverAspectRatio)
                    .clip(MaterialTheme.shapes.medium),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
            OutlinedButton(onClick = onPick, enabled = !state.isPublishing && !state.isPreparingCover) {
                val label = if (image == null) {
                    R.string.publish_announcement_cover_choose
                } else {
                    R.string.publish_announcement_cover_change
                }
                Text(stringResource(label))
            }
            if (image != null) {
                TextButton(onClick = onRemove, enabled = !state.isPublishing) {
                    Text(stringResource(R.string.publish_announcement_cover_remove))
                }
            }
        }
        if (state.isPreparingCover) {
            Text(
                text = stringResource(R.string.publish_announcement_cover_preparing),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (state.coverImageFailed) {
            Text(
                text = stringResource(R.string.publish_announcement_cover_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun PublishAnnouncementFeedback(state: PublishAnnouncementUiState) {
    val message = when {
        state.published -> R.string.publish_announcement_success
        state.publishFailed -> R.string.publish_announcement_failure
        else -> return
    }
    val colors = MaterialTheme.colorScheme
    val extended = UthTheme.extendedColors
    Surface(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.small,
        color = if (state.publishFailed) colors.errorContainer else extended.successContainer,
        contentColor = if (state.publishFailed) colors.onErrorContainer else extended.onSuccessContainer,
    ) {
        Row(
            modifier = Modifier.padding(UthDimens.Spacing.Md),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (state.publishFailed) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                contentDescription = null,
            )
            Text(stringResource(message), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun RecipientLookup(
    state: PublishAnnouncementUiState,
    onAction: (PublishAnnouncementAction) -> Unit,
) {
    val supportingText = when (state.lookupFailure) {
        RecipientLookupFailure.NOT_FOUND -> stringResource(R.string.publish_announcement_recipient_not_found)

        RecipientLookupFailure.UNAVAILABLE -> stringResource(R.string.publish_announcement_recipient_unavailable)

        null -> state.recipientLabel.takeIf(String::isNotBlank)?.let {
            stringResource(R.string.publish_announcement_recipient_selected, it)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        OutlinedTextField(
            value = state.recipientQuery,
            onValueChange = { onAction(PublishAnnouncementAction.EditRecipient(it)) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isPublishing,
            shape = UthDimens.Radius.MdShape,
            singleLine = true,
            label = { Text(stringResource(R.string.publish_announcement_recipient)) },
            isError = state.lookupFailure != null,
            trailingIcon = if (state.lookupFailure != null) {
                { Icon(Icons.Filled.Warning, contentDescription = null) }
            } else {
                null
            },
            supportingText = supportingText?.let { message ->
                { Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            },
        )
        val lookupReady = state.recipientQuery.isNotBlank() && !state.isLookingUp
        OutlinedButton(
            onClick = { onAction(PublishAnnouncementAction.FindRecipient) },
            modifier = Modifier.heightIn(min = UthDimens.Size.ButtonHeight),
            enabled = lookupReady && !state.isPublishing,
            shape = UthDimens.Radius.MdShape,
        ) {
            val label = if (state.isLookingUp) R.string.common_loading else R.string.publish_announcement_find_recipient
            Text(stringResource(label))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnnouncementCategoryPicker(
    category: NotificationCategory,
    enabled: Boolean,
    onSelect: (NotificationCategory) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val menuOpen = expanded && enabled
    ExposedDropdownMenuBox(
        expanded = menuOpen,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = stringResource(categoryLabel(category)),
            onValueChange = {},
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled),
            enabled = enabled,
            readOnly = true,
            singleLine = true,
            shape = UthDimens.Radius.MdShape,
            label = { Text(stringResource(R.string.publish_announcement_category)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuOpen) },
        )
        ExposedDropdownMenu(expanded = menuOpen, onDismissRequest = { expanded = false }) {
            NotificationCategory.entries.filterNot { it == NotificationCategory.ALL }.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(categoryLabel(option))) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@StringRes
private fun categoryLabel(category: NotificationCategory): Int = when (category) {
    NotificationCategory.ACADEMIC -> R.string.publish_announcement_category_academic
    NotificationCategory.EXAMINATION -> R.string.publish_announcement_category_exam
    NotificationCategory.TUITION -> R.string.publish_announcement_category_tuition
    NotificationCategory.ACTIVITIES -> R.string.publish_announcement_category_activities
    NotificationCategory.ALL, NotificationCategory.GENERAL -> R.string.publish_announcement_category_general
}

@StringRes
private fun PublishAnnouncementScope.labelRes(): Int = when (this) {
    PublishAnnouncementScope.GENERAL -> R.string.notification_tab_general
    PublishAnnouncementScope.PERSONAL -> R.string.notification_tab_personal
}

@Composable
private fun PublishAnnouncementConfirmation(
    state: PublishAnnouncementUiState,
    onAction: (PublishAnnouncementAction) -> Unit,
) {
    val dismiss = { onAction(PublishAnnouncementAction.CloseConfirmation) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.publish_announcement_confirm_title)) },
        text = {
            val recipient = when (state.scope) {
                PublishAnnouncementScope.GENERAL -> stringResource(R.string.publish_announcement_confirm_campus)
                PublishAnnouncementScope.PERSONAL -> state.recipientLabel
            }
            val scope = stringResource(state.scope.labelRes())
            Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
                Text(stringResource(R.string.publish_announcement_confirm_scope, scope))
                Text(stringResource(R.string.publish_announcement_recipient_selected, recipient))
            }
        },
        confirmButton = {
            TextButton(onClick = { onAction(PublishAnnouncementAction.Confirm) }) {
                Text(stringResource(R.string.publish_announcement_submit))
            }
        },
        dismissButton = {
            TextButton(onClick = dismiss) { Text(stringResource(R.string.notification_cancel)) }
        },
    )
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Loading")
@Preview(name = "Loading dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PublishAnnouncementLoadingPreview() = PreviewPublishAnnouncement(PublishAnnouncementUiState())

@Suppress("UnusedPrivateMember")
@Preview(name = "Empty")
@Preview(name = "Empty dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PublishAnnouncementEmptyPreview() = PreviewPublishAnnouncement(
    PublishAnnouncementUiState(access = PublishAnnouncementAccess.ALLOWED),
)

@Suppress("UnusedPrivateMember")
@Preview(name = "Error")
@Preview(name = "Error dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PublishAnnouncementErrorPreview() = PreviewPublishAnnouncement(
    PublishAnnouncementUiState(access = PublishAnnouncementAccess.ALLOWED, publishFailed = true),
)

@Suppress("UnusedPrivateMember")
@Preview(name = "Content")
@Preview(name = "Content dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PublishAnnouncementContentPreview() = PreviewPublishAnnouncement(
    PublishAnnouncementUiState(
        access = PublishAnnouncementAccess.ALLOWED,
        title = "Lịch đăng ký học phần",
        content = "Sinh viên có thể đăng ký học phần từ thứ Hai.",
        category = NotificationCategory.ACADEMIC,
    ),
)

@Composable
private fun PreviewPublishAnnouncement(state: PublishAnnouncementUiState) {
    UthPreview(darkTheme = isSystemInDarkTheme()) {
        PublishAnnouncementScreen(state, onAction = {}, onBack = {})
    }
}
