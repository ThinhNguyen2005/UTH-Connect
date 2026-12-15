@file:Suppress("TooManyFunctions")

package com.giathinh.uthconnect.presentation.notification

import android.content.ActivityNotFoundException
import android.content.res.Configuration
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthContentSkeleton
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthPullToRefreshBox
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonText
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.PostNotification
import kotlinx.coroutines.flow.first
import java.util.Locale

private const val FIRST_NOTIFICATION_SECTION_KEY = "header_first"
private const val NOTIFICATION_DISPLAY_PAGE_SIZE = 5
private const val NOTIFICATION_IMAGE_ASPECT_RATIO = 16f / 9f

private val categoryLabels = mapOf(
    null to R.string.notification_category_all,
    NotificationCategory.ACADEMIC to R.string.notification_category_study,
    NotificationCategory.ACTIVITIES to R.string.notification_category_event,
    NotificationCategory.TUITION to R.string.notification_category_tuition,
    NotificationCategory.GENERAL to R.string.notification_category_system,
)

/**
 * Màn hình Thông Báo (Notifications Screen) chuẩn Material 3 & UTH Design System.
 * Thiết kế giao diện pixel-perfect theo HTML/DESIGN spec và đính kèm của người dùng.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationScreen(
    uiState: NotificationUiState,
    onAction: (NotificationAction) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSource: (String, String) -> Unit = { _, _ -> },
    focusedNotificationId: String? = null,
) {
    val focusedTab = uiState.notifications.firstOrNull { it.id == focusedNotificationId }?.inboxTab()
    LaunchedEffect(focusedNotificationId, focusedTab) {
        if (focusedTab != null && focusedTab != uiState.selectedTab && uiState.detailId == focusedNotificationId) {
            onAction(NotificationAction.SelectTab(focusedTab))
        }
    }
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val openAttachment: (String) -> Unit = { attachmentUrl ->
        val uri = Uri.parse(attachmentUrl)
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if ((scheme != "http" && scheme != "https") || uri.host.isNullOrBlank()) {
            Toast.makeText(context, R.string.notification_attachment_unavailable, Toast.LENGTH_SHORT).show()
        } else {
            try {
                uriHandler.openUri(uri.toString())
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.notification_attachment_unavailable, Toast.LENGTH_SHORT).show()
            } catch (_: IllegalArgumentException) {
                Toast.makeText(context, R.string.notification_attachment_unavailable, Toast.LENGTH_SHORT).show()
            }
        }
    }
    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        NotificationTopBar(
            onBack = { onAction(NotificationAction.Back) },
            onMarkAllRead = { onAction(NotificationAction.MarkAllAsRead) },
            markAllEnabled = uiState.canMarkAllAsRead,
        )
        NotificationTabs(uiState.selectedTab) { onAction(NotificationAction.SelectTab(it)) }
        NotificationCategoryFilter(uiState) { onAction(NotificationAction.SelectCategory(it)) }
        UthPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { onAction(NotificationAction.Refresh) },
            modifier = Modifier.weight(1f),
        ) {
            Column(Modifier.fillMaxSize()) {
                val refreshError = uiState.inboxRefreshFailure?.let { stringResource(it.message) }
                val inboxError = refreshError ?: uiState.inboxErrorMessage
                NotificationInboxMessages(uiState, inboxError, onAction)
                when {
                    uiState.isLoading && uiState.notifications.isEmpty() -> {
                        if (!uiState.isDetailLoading) NotificationLoadingState()
                    }

                    inboxError != null && uiState.notifications.isEmpty() -> {
                        NotificationErrorState(
                            message = inboxError,
                            onRetry = { onAction(NotificationAction.RetryInbox) },
                        )
                    }

                    uiState.filteredNotifications.isEmpty() -> NotificationEmptyState(
                        tab = uiState.selectedTab,
                        isCategoryEmpty = uiState.isCategoryEmpty,
                        onClearFilter = { onAction(NotificationAction.SelectCategory(null)) },
                    )

                    else -> NotificationFeed(
                        uiState = uiState,
                        onAction = onAction,
                        onOpenAttachment = openAttachment,
                        onOpenSource = onOpenSource,
                        focusedNotificationId = focusedNotificationId,
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationInboxMessages(
    uiState: NotificationUiState,
    inboxError: String?,
    onAction: (NotificationAction) -> Unit,
) {
    val expandedId = uiState.detailId
    if (uiState.isDetailLoading && uiState.notifications.none { it.id == expandedId }) {
        UthContentSkeleton(detail = true)
    }
    val detailError = if (uiState.detailUnavailable) {
        stringResource(R.string.notification_detail_unavailable_on_server)
    } else {
        uiState.errorMessage
    }
    if (expandedId != null && detailError != null) {
        NotificationInlineError(
            message = detailError,
            onRetry = { onAction(NotificationAction.RefreshDetail(expandedId)) },
        )
    }
    if (uiState.readMutationFailed) {
        NotificationInlineError(
            message = stringResource(R.string.notification_read_update_failed),
            onRetry = { onAction(NotificationAction.RetryReadMutations) },
        )
    }
    if (inboxError != null && uiState.notifications.isNotEmpty()) {
        NotificationInlineError(
            message = inboxError,
            onRetry = { onAction(NotificationAction.RetryInbox) },
        )
    }
}

@Composable
private fun NotificationTopBar(onBack: () -> Unit, onMarkAllRead: () -> Unit, markAllEnabled: Boolean) {
    var showMarkAllConfirmation by rememberSaveable { mutableStateOf(false) }
    UthBrandTopBar(
        title = stringResource(R.string.notification_title),
        onNavigateBack = onBack,
        trailingAction = {
            TextButton(
                onClick = { showMarkAllConfirmation = true },
                enabled = markAllEnabled,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContentColor = MaterialTheme.colorScheme.onPrimary.copy(
                        alpha = UthDimens.Opacity.SubtleDivider,
                    ),
                ),
            ) {
                Text(stringResource(R.string.notification_mark_all_read))
            }
        },
    )
    if (showMarkAllConfirmation) {
        AlertDialog(
            onDismissRequest = { showMarkAllConfirmation = false },
            title = { Text(stringResource(R.string.notification_mark_all_read_title)) },
            text = { Text(stringResource(R.string.notification_mark_all_read_scope)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMarkAllConfirmation = false
                        onMarkAllRead()
                    },
                    enabled = markAllEnabled,
                ) {
                    Text(stringResource(R.string.notification_mark_all_read))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMarkAllConfirmation = false }) {
                    Text(stringResource(R.string.notification_cancel))
                }
            },
        )
    }
}

@Composable
private fun NotificationTabs(selectedTab: NotificationTab, onSelectTab: (NotificationTab) -> Unit) {
    SecondaryTabRow(selectedTabIndex = selectedTab.ordinal) {
        NotificationTab.entries.forEach { tab ->
            val label = when (tab) {
                NotificationTab.GENERAL -> R.string.notification_tab_general
                NotificationTab.PERSONAL -> R.string.notification_tab_personal
            }
            Tab(selected = tab == selectedTab, onClick = { onSelectTab(tab) }, text = { Text(stringResource(label)) })
        }
    }
}

@Composable
private fun NotificationCategoryFilter(
    uiState: NotificationUiState,
    onSelectCategory: (NotificationCategory?) -> Unit,
) {
    var expanded by rememberSaveable(uiState.selectedTab) { mutableStateOf(false) }
    val current = uiState.selectedCategory.takeUnless { it == NotificationCategory.ALL }
    val selectedLabel = stringResource(categoryLabels[current] ?: R.string.notification_category_all)

    Box(modifier = Modifier.padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm)) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
            shape = UthDimens.Radius.MdShape,
        ) {
            Text(stringResource(R.string.notification_category_filter, selectedLabel))
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.padding(start = UthDimens.Spacing.Sm),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            categoryLabels.forEach { (category, label) ->
                val isSelected = category == current
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                R.string.notification_category_option,
                                stringResource(label),
                                uiState.countForCategory(category),
                            ),
                        )
                    },
                    leadingIcon = {
                        if (isSelected) Icon(Icons.Filled.Check, contentDescription = null)
                    },
                    modifier = Modifier.semantics { selected = isSelected },
                    onClick = {
                        onSelectCategory(category)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun NotificationLoadingState() {
    val progress = rememberUthSkeletonProgress()
    val typography = MaterialTheme.typography
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = Modifier.fillMaxSize().progressSemantics(),
        contentPadding = notificationFeedPadding(navBarBottom),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        userScrollEnabled = false,
    ) {
        item {
            UthSkeletonText(
                progress,
                typography.labelSmall,
                Modifier.fillMaxWidth(0.3f).padding(vertical = UthDimens.Spacing.Xs),
            )
        }
        items(UthDimens.Layout.HomeSkeletonRowCount) {
            Surface(shape = UthDimens.Radius.LgShape, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(UthDimens.Spacing.Lg),
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                ) {
                    UthSkeletonBlock(progress, Modifier.size(UthDimens.Size.NotificationIconContainer), CircleShape)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                    ) {
                        UthSkeletonText(progress, typography.titleSmall, Modifier.fillMaxWidth(0.8f), lines = 2)
                        UthSkeletonText(progress, typography.bodySmall, Modifier.fillMaxWidth(), lines = 2)
                        UthSkeletonText(progress, typography.labelSmall, Modifier.fillMaxWidth(0.35f))
                    }
                }
            }
        }
    }
}

private fun notificationFeedPadding(navBarBottom: androidx.compose.ui.unit.Dp) = PaddingValues(
    start = UthDimens.Spacing.Lg,
    end = UthDimens.Spacing.Lg,
    top = UthDimens.Spacing.Sm,
    bottom = UthDimens.Spacing.Sm + navBarBottom,
)

/**
 * Trạng thái lỗi kèm nút thử lại — hiển thị khi tải inbox thất bại và chưa có dữ liệu.
 */
@Composable
private fun NotificationErrorState(
    message: String,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(UthDimens.Spacing.Xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.AvatarLarge),
                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.6f),
            )
            Text(
                text = stringResource(R.string.notification_error_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onRetry) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconBadge),
                )
                Spacer(modifier = Modifier.size(UthDimens.Spacing.Xs))
                Text(text = stringResource(R.string.notification_retry))
            }
        }
    }
}

@Composable
private fun NotificationInlineError(
    message: String,
    onRetry: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.notification_retry))
        }
    }
}

/**
 * Danh sách thông báo chia hai nhóm: hôm nay và các ngày trước.
 */
@Composable
private fun NotificationFeed(
    uiState: NotificationUiState,
    onAction: (NotificationAction) -> Unit,
    onOpenAttachment: (String) -> Unit,
    onOpenSource: (String, String) -> Unit,
    focusedNotificationId: String?,
) {
    val listState = key(uiState.selectedTab, uiState.selectedCategory) { rememberLazyListState() }
    val clock = rememberNotificationClock()
    val today = uiState.todayNotifications
    val previous = uiState.previousNotifications
    var displayedCount by rememberSaveable(uiState.selectedTab, uiState.selectedCategory) {
        mutableIntStateOf(NOTIFICATION_DISPLAY_PAGE_SIZE)
    }
    var didScrollToFocus by rememberSaveable(focusedNotificationId) { mutableStateOf(false) }
    val focusIndex = focusedNotificationId?.takeUnless { didScrollToFocus }?.let { id ->
        val todayIndex = today.indexOfFirst { it.id == id }
        if (todayIndex >= 0) {
            todayIndex
        } else {
            previous.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { today.size + it }
        }
    }
    // Include a push target in the first layout even when it is past the first page.
    val visibleLimit = maxOf(displayedCount, (focusIndex ?: -1) + 1)
    val visibleToday = today.take(visibleLimit)
    val visiblePrevious = previous.take((visibleLimit - today.size).coerceAtLeast(0))
    LaunchedEffect(listState, focusedNotificationId, focusIndex) {
        if (focusIndex != null) {
            displayedCount = visibleLimit
            val sectionHeaders = if (focusIndex >= today.size && today.isNotEmpty()) 2 else 1
            listState.scrollToItem(focusIndex + sectionHeaders)
            didScrollToFocus = true
        }
    }

    val footerKey = "notification_page_$visibleLimit".takeIf { visibleLimit < today.size + previous.size }
    if (footerKey != null) {
        LaunchedEffect(listState, footerKey) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.any { it.key == footerKey } }.first { it }
            displayedCount = visibleLimit + NOTIFICATION_DISPLAY_PAGE_SIZE
        }
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = notificationFeedPadding(navBarBottom),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        if (today.isNotEmpty()) {
            item(key = FIRST_NOTIFICATION_SECTION_KEY) {
                NotificationSectionHeader(
                    title = stringResource(R.string.notification_section_today),
                    badgeText = uiState.todayNewCount.takeIf { it > 0 }?.let {
                        stringResource(R.string.notification_new_count, it)
                    },
                )
            }
            items(items = visibleToday, key = { "today_${it.id}" }) { item ->
                NotificationFeedItem(item, uiState, clock, onAction, onOpenAttachment, onOpenSource)
            }
        }
        if (visiblePrevious.isNotEmpty()) {
            // Preserve the top of the list when today's section appears after the cached inbox.
            item(key = if (today.isEmpty()) FIRST_NOTIFICATION_SECTION_KEY else "header_previous") {
                NotificationSectionHeader(title = stringResource(R.string.notification_section_previous))
            }
            items(items = visiblePrevious, key = { "prev_${it.id}" }) { item ->
                NotificationFeedItem(item, uiState, clock, onAction, onOpenAttachment, onOpenSource)
            }
        }
        if (footerKey != null) {
            item(key = footerKey) { Spacer(Modifier.height(UthDimens.Spacing.Sm)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationFeedItem(
    item: PostNotification,
    uiState: NotificationUiState,
    clock: State<Long>,
    onAction: (NotificationAction) -> Unit,
    onOpenAttachment: (String) -> Unit,
    onOpenSource: (String, String) -> Unit,
) {
    var confirmDismiss by rememberSaveable(item.id) { mutableStateOf(false) }
    val swipeState = rememberSwipeToDismissBoxState()
    LaunchedEffect(swipeState.settledValue) {
        if (swipeState.settledValue == SwipeToDismissBoxValue.EndToStart) {
            confirmDismiss = true
            swipeState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }
    val isExpanded = uiState.detailId == item.id
    val deleteLabel = stringResource(R.string.notification_delete)
    SwipeToDismissBox(
        state = swipeState,
        enableDismissFromStartToEnd = false,
        modifier = Modifier
            .clip(UthDimens.Radius.LgShape)
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(deleteLabel) {
                        confirmDismiss = true
                        true
                    },
                )
            },
        backgroundContent = { NotificationSwipeBackground() },
    ) {
        NotificationCardItem(
            item = item,
            isUnread = item.id !in uiState.readNotificationIds,
            clock = clock,
            onClick = { onAction(NotificationAction.ClickNotification(item.id)) },
            expandedContent = if (isExpanded) {
                {
                    NotificationExpandedContent(
                        item = item,
                        onOpenAttachment = onOpenAttachment,
                        onOpenSource = onOpenSource,
                    )
                }
            } else {
                null
            },
        )
    }
    if (item.id in uiState.failedDismissIds) {
        NotificationInlineError(
            message = stringResource(R.string.notification_delete_failed),
            onRetry = { onAction(NotificationAction.DismissNotification(item.id)) },
        )
    }
    if (confirmDismiss) {
        NotificationDeleteDialog(
            onCancel = { confirmDismiss = false },
            onConfirm = {
                confirmDismiss = false
                onAction(NotificationAction.DismissNotification(item.id))
            },
        )
    }
}

@Composable
private fun NotificationSwipeBackground() {
    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = UthDimens.Spacing.Xl),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
    }
}

/**
 * Tiêu đề nhóm thông báo kèm badge phụ.
 */
@Composable
private fun NotificationSectionHeader(
    title: String,
    badgeText: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = UthDimens.Spacing.Xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (badgeText != null) {
            Surface(
                shape = UthDimens.Radius.PillShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(
                        horizontal = UthDimens.Spacing.Sm,
                        vertical = UthDimens.Spacing.Xxs,
                    ),
                )
            }
        }
    }
}

@Composable
private fun NotificationCardItem(
    item: PostNotification,
    isUnread: Boolean,
    clock: State<Long>,
    onClick: () -> Unit,
    expandedContent: (@Composable () -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val opensDestination = item.destinationOnTap() != null
    val isExpanded = expandedContent != null
    val body = if (isExpanded) item.content.ifBlank { item.summary } else item.summary
    val typography = MaterialTheme.typography
    val readState = stringResource(if (isUnread) R.string.notification_unread else R.string.notification_read)
    val accessibilityState = if (opensDestination) {
        readState
    } else {
        val expansion = stringResource(
            if (isExpanded) R.string.notification_expanded else R.string.notification_collapsed,
        )
        stringResource(R.string.notification_card_state, readState, expansion)
    }
    val clickLabel = stringResource(
        when {
            opensDestination -> R.string.notification_open_source
            isExpanded -> R.string.notification_collapse
            else -> R.string.notification_expand
        },
    )

    Surface(
        shape = UthDimens.Radius.LgShape,
        color = if (isUnread) colors.primaryContainer else colors.surface,
        modifier = Modifier.fillMaxWidth()
            .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
            .semantics { stateDescription = accessibilityState },
    ) {
        Row(
            modifier = Modifier.padding(UthDimens.Spacing.Lg),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            NotificationIconBadge(category = item.category)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = item.title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface,
                        fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Medium,
                        maxLines = if (expandedContent == null) 2 else Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isUnread) {
                        Box(Modifier.size(UthDimens.Size.IndicatorDot).clip(CircleShape).background(colors.primary))
                    }
                    Icon(
                        imageVector = when {
                            opensDestination -> Icons.AutoMirrored.Filled.ArrowForward
                            isExpanded -> Icons.Filled.KeyboardArrowUp
                            else -> Icons.Filled.KeyboardArrowDown
                        },
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(UthDimens.Size.IconInline),
                    )
                }
                if (item.author.isNotBlank()) {
                    Text(item.author, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
                if (item.isPinned) {
                    Text(
                        text = stringResource(R.string.notification_pinned),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primary,
                    )
                }
                if (body.isNotBlank()) {
                    Text(
                        text = body,
                        style = if (isExpanded) typography.bodyMedium else typography.bodySmall,
                        color = if (isUnread) colors.onPrimaryContainer else colors.onSurface,
                        maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                NotificationTimestamp(item.publishedAt, clock)
                expandedContent?.invoke()
            }
        }
    }
}

@Composable
private fun NotificationExpandedContent(
    item: PostNotification,
    onOpenAttachment: (String) -> Unit,
    onOpenSource: (String, String) -> Unit,
) {
    item.imageUrl?.let { imageUrl ->
        AsyncImage(
            model = imageUrl,
            contentDescription = item.title,
            modifier = Modifier.fillMaxWidth().aspectRatio(NOTIFICATION_IMAGE_ASPECT_RATIO)
                .clip(UthDimens.Radius.LgShape),
            contentScale = ContentScale.Fit,
        )
    }
    item.attachmentUrl?.let { attachmentUrl ->
        TextButton(onClick = { onOpenAttachment(attachmentUrl) }) {
            Text(stringResource(R.string.notification_open_attachment))
        }
    }
    item.destinationOnTap()?.let { source ->
        TextButton(onClick = { onOpenSource(source.type, source.id) }) {
            Text(stringResource(R.string.notification_open_source))
        }
    }
}

@Composable
private fun NotificationDeleteDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.notification_delete_title)) },
        text = { Text(stringResource(R.string.notification_delete_confirmation)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.notification_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.notification_cancel)) }
        },
    )
}

/**
 * Icon container vuông mềm (36dp) phân màu theo danh mục thông báo.
 */
@Composable
private fun NotificationIconBadge(
    category: NotificationCategory,
) {
    val iconVector = when (category) {
        NotificationCategory.ACADEMIC, NotificationCategory.EXAMINATION,
        NotificationCategory.ACTIVITIES,
        -> Icons.Filled.DateRange

        else -> Icons.Filled.Notifications
    }

    Box(
        modifier = Modifier
            .size(UthDimens.Size.NotificationIconContainer)
            .clip(UthDimens.Radius.SmShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = iconVector,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(UthDimens.Size.IconInline),
        )
    }
}

@Composable
private fun NotificationEmptyState(tab: NotificationTab, isCategoryEmpty: Boolean, onClearFilter: () -> Unit) {
    val title = if (isCategoryEmpty) R.string.notification_category_empty_title else R.string.notification_empty_title
    val description = when {
        isCategoryEmpty -> R.string.notification_category_empty_desc
        tab == NotificationTab.PERSONAL -> R.string.notification_personal_empty_desc
        else -> R.string.notification_empty_desc
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Box(
                modifier = Modifier.fillParentMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                UthEmptyState(
                    title = stringResource(title),
                    body = stringResource(description),
                    icon = Icons.Filled.Notifications,
                    actionLabel = if (isCategoryEmpty) stringResource(R.string.notification_clear_filter) else null,
                    actionIcon = Icons.Filled.Close,
                    onAction = onClearFilter.takeIf { isCategoryEmpty },
                )
            }
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
@Suppress("UnusedPrivateMember")
private fun NotificationContentPreview() {
    val item = PostNotification(
        id = "preview",
        title = stringResource(R.string.notification_title),
        summary = stringResource(R.string.notification_empty_desc),
        content = "",
        category = NotificationCategory.ACTIVITIES,
        author = "UTH Connect",
        publishedAt = System.currentTimeMillis(),
        sourceTable = "notifications",
        isCampusWide = true,
    )
    PreviewNotificationScreen(NotificationUiState(notifications = listOf(item)))
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
@Suppress("UnusedPrivateMember")
private fun NotificationLoadingPreview() {
    PreviewNotificationScreen(NotificationUiState(isLoading = true))
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
@Suppress("UnusedPrivateMember")
private fun NotificationEmptyPreview() {
    PreviewNotificationScreen(NotificationUiState(selectedTab = NotificationTab.PERSONAL))
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
@Suppress("UnusedPrivateMember")
private fun NotificationErrorPreview() {
    PreviewNotificationScreen(NotificationUiState(inboxErrorMessage = stringResource(R.string.notification_retry)))
}

@Composable
private fun PreviewNotificationScreen(uiState: NotificationUiState) {
    UthPreview(darkTheme = isSystemInDarkTheme()) {
        NotificationScreen(uiState = uiState, onAction = {})
    }
}
