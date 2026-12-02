@file:Suppress("TooManyFunctions")

package com.giathinh.uthconnect.presentation.publishannouncement

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthContentSkeleton
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.domain.model.NotificationCategory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublishAnnouncementScreen(
    state: PublishAnnouncementUiState,
    onAction: (PublishAnnouncementAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        TopAppBar(
            title = { Text(stringResource(R.string.module_publish_announcement_title)) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.size(UthDimens.Size.MinTouchTarget)) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.notification_back),
                    )
                }
            },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        )
        when (state.access) {
            PublishAnnouncementAccess.LOADING -> UthContentSkeleton()

            PublishAnnouncementAccess.DENIED -> UthEmptyState(
                title = stringResource(R.string.publish_announcement_access_denied),
                body = stringResource(R.string.publish_announcement_access_roles),
                actionLabel = stringResource(R.string.notification_back),
                onAction = onBack,
            )

            PublishAnnouncementAccess.ALLOWED -> PublishAnnouncementForm(state, onAction)
        }
    }
    if (state.showConfirmation) PublishAnnouncementConfirmation(state, onAction)
}

@Composable
private fun PublishAnnouncementForm(
    state: PublishAnnouncementUiState,
    onAction: (PublishAnnouncementAction) -> Unit,
) {
    val enabled = !state.isPublishing
    SecondaryTabRow(selectedTabIndex = state.scope.ordinal) {
        PublishAnnouncementScope.entries.forEach { scope ->
            val label = if (scope == PublishAnnouncementScope.GENERAL) {
                R.string.notification_tab_general
            } else {
                R.string.notification_tab_personal
            }
            Tab(
                selected = scope == state.scope,
                enabled = enabled,
                onClick = { onAction(PublishAnnouncementAction.SelectScope(scope)) },
                text = { Text(stringResource(label)) },
            )
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = UthDimens.Spacing.Xl, vertical = UthDimens.Spacing.Lg),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Lg),
    ) {
        PublishAnnouncementFeedback(state)
        if (state.scope == PublishAnnouncementScope.PERSONAL) {
            RecipientLookup(state, onAction)
        }
        AnnouncementCategoryPicker(state.category, enabled) { onAction(PublishAnnouncementAction.SelectCategory(it)) }
        OutlinedTextField(
            value = state.title,
            onValueChange = { onAction(PublishAnnouncementAction.EditTitle(it)) },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            singleLine = true,
            label = { Text(stringResource(R.string.publish_announcement_title)) },
        )
        OutlinedTextField(
            value = state.content,
            onValueChange = { onAction(PublishAnnouncementAction.EditContent(it)) },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            minLines = 5,
            label = { Text(stringResource(R.string.publish_announcement_content)) },
        )
        UthPrimaryButton(
            text = stringResource(R.string.publish_announcement_submit),
            onClick = { onAction(PublishAnnouncementAction.RequestConfirmation) },
            modifier = Modifier.fillMaxWidth(),
            enabled = state.canPublish,
            loading = state.isPublishing,
        )
    }
}

@Composable
private fun PublishAnnouncementFeedback(state: PublishAnnouncementUiState) {
    val message = when {
        state.published -> R.string.publish_announcement_success
        state.publishFailed -> R.string.publish_announcement_failure
        else -> return
    }
    Text(
        text = stringResource(message),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = if (state.publishFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
    )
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
            singleLine = true,
            label = { Text(stringResource(R.string.publish_announcement_recipient)) },
            isError = state.lookupFailure != null,
            supportingText = supportingText?.let { message ->
                { Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            },
        )
        val lookupReady = state.recipientQuery.isNotBlank() && !state.isLookingUp
        OutlinedButton(
            onClick = { onAction(PublishAnnouncementAction.FindRecipient) },
            modifier = Modifier.heightIn(min = UthDimens.Size.ButtonHeight),
            enabled = lookupReady && !state.isPublishing,
        ) {
            val label = if (state.isLookingUp) R.string.common_loading else R.string.publish_announcement_find_recipient
            Text(stringResource(label))
        }
    }
}

@Composable
private fun AnnouncementCategoryPicker(
    category: NotificationCategory,
    enabled: Boolean,
    onSelect: (NotificationCategory) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
        Text(stringResource(R.string.publish_announcement_category), style = MaterialTheme.typography.labelLarge)
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = UthDimens.Size.ButtonHeight),
                enabled = enabled,
            ) {
                Text(stringResource(categoryLabel(category)))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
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
}

@StringRes
private fun categoryLabel(category: NotificationCategory): Int = when (category) {
    NotificationCategory.ACADEMIC -> R.string.publish_announcement_category_academic
    NotificationCategory.EXAMINATION -> R.string.publish_announcement_category_exam
    NotificationCategory.TUITION -> R.string.publish_announcement_category_tuition
    NotificationCategory.ACTIVITIES -> R.string.publish_announcement_category_activities
    NotificationCategory.ALL, NotificationCategory.GENERAL -> R.string.publish_announcement_category_general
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
            val message = if (state.scope == PublishAnnouncementScope.GENERAL) {
                stringResource(R.string.publish_announcement_confirm_general)
            } else {
                stringResource(R.string.publish_announcement_confirm_personal, state.recipientLabel)
            }
            Text(message)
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
