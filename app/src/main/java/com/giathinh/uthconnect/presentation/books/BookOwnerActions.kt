package com.giathinh.uthconnect.presentation.books

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus

@Composable
internal fun BookOwnerActions(
    listing: BookListing,
    isMutating: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSetStatus: (BookListingStatus) -> Unit,
) {
    var expanded by remember(listing.id) { mutableStateOf(false) }
    val useDialog = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
    val manageLabel = stringResource(R.string.books_manage_actions)
    val dismiss = { expanded = false }
    val actions: @Composable () -> Unit = {
        BookOwnerActionItems(
            status = listing.status,
            onToggle = {
                dismiss()
                val next = if (listing.status == BookListingStatus.AVAILABLE) {
                    BookListingStatus.SOLD
                } else {
                    BookListingStatus.AVAILABLE
                }
                onSetStatus(next)
            },
            onEdit = {
                dismiss()
                onEdit()
            },
            onDelete = {
                dismiss()
                onDelete()
            },
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        if (isMutating) {
            CircularProgressIndicator(
                modifier = Modifier.size(UthDimens.Size.IconCompact),
                strokeWidth = UthDimens.Size.ProgressInlineStroke,
            )
        }
        Box {
            IconButton(
                enabled = !isMutating,
                onClick = { expanded = true },
                modifier = Modifier
                    .size(UthDimens.Size.MinTouchTarget)
                    .testTag("book_manage_${listing.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = manageLabel,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
            }
            if (useDialog && expanded) {
                // Large text needs a viewport-sized surface rather than a popup anchored to a tall card.
                AlertDialog(
                    onDismissRequest = dismiss,
                    title = { Text(manageLabel) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) { actions() }
                    },
                    confirmButton = {
                        TextButton(onClick = dismiss) { Text(stringResource(R.string.books_close)) }
                    },
                )
            } else if (!useDialog) {
                DropdownMenu(expanded = expanded, onDismissRequest = dismiss) { actions() }
            }
        }
    }
}

@Composable
private fun BookOwnerActionItems(
    status: BookListingStatus,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val toggleLabel = if (status == BookListingStatus.AVAILABLE) {
        R.string.books_mark_sold
    } else {
        R.string.books_mark_available
    }
    DropdownMenuItem(text = { Text(stringResource(toggleLabel)) }, onClick = onToggle)
    DropdownMenuItem(
        text = { Text(stringResource(R.string.books_edit)) },
        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
        onClick = onEdit,
    )
    DropdownMenuItem(
        text = { Text(stringResource(R.string.books_delete), color = MaterialTheme.colorScheme.error) },
        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        onClick = onDelete,
    )
}
