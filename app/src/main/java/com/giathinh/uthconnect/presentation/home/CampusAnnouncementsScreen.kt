package com.giathinh.uthconnect.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthFeatureHeader
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.Announcement

@Composable
internal fun CampusAnnouncementsScreen(
    state: CampusAnnouncementsUiState,
    onQueryChange: (String) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        UthFeatureHeader(title = stringResource(R.string.home_archive_title), onNavigateBack = onBack)
        ArchiveSearch(state.query, onQueryChange)
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(UthDimens.Spacing.Lg),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            items(state.items, key = Announcement::id) { announcement ->
                UthCard(modifier = Modifier.fillMaxWidth(), contentPadding = false) {
                    AnnouncementRow(announcement, onClick = { onOpen(announcement.id) })
                }
            }
            item(key = "archive_status") {
                ArchiveStatus(state, onRetry, onLoadMore, onClearQuery = { onQueryChange("") })
            }
        }
    }
}

@Composable
private fun ArchiveSearch(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm),
        label = { Text(stringResource(R.string.home_archive_search)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.home_archive_clear_search))
                }
            }
        } else {
            null
        },
        singleLine = true,
        shape = UthDimens.Radius.MdShape,
    )
}

@Composable
private fun ArchiveStatus(
    state: CampusAnnouncementsUiState,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onClearQuery: () -> Unit,
) {
    when {
        state.failed -> HomeError(onRetry = onRetry)

        state.isLoading && state.items.isEmpty() -> HomeLoading()

        state.isLoading -> Text(stringResource(R.string.home_loading))

        state.items.isEmpty() -> {
            val searching = state.query.isNotBlank()
            val emptyBody = if (searching) R.string.home_archive_no_results_body else R.string.home_empty_body
            UthEmptyState(
                title = stringResource(if (searching) R.string.home_archive_no_results else R.string.home_empty_title),
                body = stringResource(emptyBody),
                actionLabel = if (searching) stringResource(R.string.home_archive_clear_search) else null,
                onAction = if (searching) onClearQuery else null,
            )
        }

        state.nextCursor != null -> TextButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_archive_load_more))
        }
    }
}
