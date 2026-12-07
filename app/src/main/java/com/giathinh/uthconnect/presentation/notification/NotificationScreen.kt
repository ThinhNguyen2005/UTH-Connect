@file:Suppress("TooManyFunctions")

package com.giathinh.uthconnect.presentation.notification

import android.content.ActivityNotFoundException
import android.content.res.Configuration
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthContentSkeleton
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.PostNotification
import java.util.Date
import java.util.Locale

private const val NOTIFICATION_IMAGE_ASPECT_RATIO = 16f / 9f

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
            markAllEnabled = !uiState.isMarkingAllRead,
        )
        NotificationTabs(uiState.selectedTab) { onAction(NotificationAction.SelectTab(it)) }
        NotificationFilterChipsRow(uiState) { onAction(NotificationAction.SelectCategory(it)) }
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { onAction(NotificationAction.Refresh) },
            modifier = Modifier.weight(1f),
        ) {
            Column(Modifier.fillMaxSize()) {
                NotificationInboxMessages(uiState, onAction)
                when {
                    uiState.isLoading && uiState.notifications.isEmpty() -> NotificationLoadingState()

                    uiState.inboxErrorMessage != null && uiState.notifications.isEmpty() -> {
                        NotificationErrorState(
                            message = uiState.inboxErrorMessage,
                            onRetry = { onAction(NotificationAction.RetryInbox) },
                        )
                    }

                    uiState.filteredNotifications.isEmpty() -> NotificationEmptyState(uiState.selectedTab)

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
private fun NotificationInboxMessages(uiState: NotificationUiState, onAction: (NotificationAction) -> Unit) {
    val expandedId = uiState.detailId
    if (expandedId != null && uiState.errorMessage != null) {
        NotificationInlineError(
            message = uiState.errorMessage,
            onRetry = { onAction(NotificationAction.RefreshDetail(expandedId)) },
        )
    }
    if (uiState.readMutationFailed) {
        NotificationInlineError(
            message = stringResource(R.string.notification_read_update_failed),
            onRetry = { onAction(NotificationAction.RetryReadMutations) },
        )
    }
    if (uiState.inboxErrorMessage != null && uiState.notifications.isNotEmpty()) {
        NotificationInlineError(
            message = uiState.inboxErrorMessage,
            onRetry = { onAction(NotificationAction.RetryInbox) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationTopBar(onBack: () -> Unit, onMarkAllRead: () -> Unit, markAllEnabled: Boolean) {
    TopAppBar(
        title = { Text(stringResource(R.string.notification_title), style = MaterialTheme.typography.titleLarge) },
        navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.size(UthDimens.Size.MinTouchTarget)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.notification_back),
                )
            }
        },
        actions = {
            TextButton(onClick = onMarkAllRead, enabled = markAllEnabled) {
                Text(stringResource(R.string.notification_mark_all_read))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
    )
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

/**
 * Hàng filter chips cuộn ngang: Tất cả, Học tập & TKB, Sự kiện, Đấu giá, Hệ thống.
 */
@Composable
private fun NotificationFilterChipsRow(
    uiState: NotificationUiState,
    onSelectCategory: (NotificationCategory?) -> Unit,
) {
    val scrollState = rememberScrollState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Chip 1: Tất cả
        NotificationFilterChip(
            label = stringResource(R.string.notification_category_all, uiState.countForCategory(null)),
            isSelected = uiState.selectedCategory == null || uiState.selectedCategory == NotificationCategory.ALL,
            onClick = { onSelectCategory(null) },
        )

        // Chip 2: Học tập & TKB — hiển thị cả ACADEMIC + EXAMINATION
        NotificationFilterChip(
            label = stringResource(
                R.string.notification_category_study,
                uiState.countForCategory(NotificationCategory.ACADEMIC),
            ),
            isSelected = uiState.selectedCategory == NotificationCategory.ACADEMIC,
            onClick = { onSelectCategory(NotificationCategory.ACADEMIC) },
        )

        // Chip 3: Sự kiện
        NotificationFilterChip(
            label = stringResource(
                R.string.notification_category_event,
                uiState.countForCategory(NotificationCategory.ACTIVITIES),
            ),
            isSelected = uiState.selectedCategory == NotificationCategory.ACTIVITIES,
            onClick = { onSelectCategory(NotificationCategory.ACTIVITIES) },
        )

        // Chip 4: Hệ thống — hiển thị cả GENERAL + TUITION
        NotificationFilterChip(
            label = stringResource(
                R.string.notification_category_system,
                uiState.countForCategory(NotificationCategory.GENERAL),
            ),
            isSelected = uiState.selectedCategory == NotificationCategory.GENERAL,
            onClick = { onSelectCategory(NotificationCategory.GENERAL) },
        )
    }
}

@Composable
private fun NotificationLoadingState() {
    UthContentSkeleton(detail = false)
}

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
        IconButton(onClick = onRetry) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.notification_retry),
            )
        }
    }
}

/**
 * Filter Chip đơn lẻ chuẩn Material 3 pill shape.
 */
@Composable
private fun NotificationFilterChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        selected = isSelected,
        onClick = onClick,
        shape = UthDimens.Radius.PillShape,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        contentColor = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = androidx.compose.foundation.BorderStroke(UthDimens.Size.Stroke, MaterialTheme.colorScheme.outline),
        modifier = Modifier.height(UthDimens.Size.ChipHeight),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = UthDimens.Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier
                        .size(UthDimens.Size.IconBadge)
                        .padding(end = UthDimens.Spacing.Xs),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
    }
}

/**
 * Danh sách thông báo chia 2 nhóm: "Hôm nay" và "Hôm qua & Trước đó".
 */
@Composable
private fun NotificationFeed(
    uiState: NotificationUiState,
    onAction: (NotificationAction) -> Unit,
    onOpenAttachment: (String) -> Unit,
    onOpenSource: (String, String) -> Unit,
    focusedNotificationId: String?,
) {
    val listState = rememberLazyListState()
    val today = uiState.todayNotifications
    val previous = uiState.previousNotifications
    var didScrollToFocus by rememberSaveable(focusedNotificationId) { mutableStateOf(false) }
    LaunchedEffect(focusedNotificationId, today, previous) {
        if (focusedNotificationId != null && !didScrollToFocus) {
            val todayIndex = today.indexOfFirst { it.id == focusedNotificationId }
            val previousIndex = previous.indexOfFirst { it.id == focusedNotificationId }
            val index = when {
                todayIndex >= 0 -> todayIndex + 1
                previousIndex >= 0 -> previousIndex + 1 + if (today.isEmpty()) 0 else today.size + 1
                else -> -1
            }
            if (index >= 0) {
                listState.scrollToItem(index)
                didScrollToFocus = true
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        if (today.isNotEmpty()) {
            item(key = "header_today") {
                NotificationSectionHeader(
                    title = stringResource(R.string.notification_section_today),
                    badgeText = uiState.todayNewCount.takeIf { it > 0 }?.let {
                        stringResource(R.string.notification_new_count, it)
                    },
                )
            }
            items(items = today, key = { "today_${it.id}" }) { item ->
                NotificationFeedItem(item, uiState, onAction, onOpenAttachment, onOpenSource)
            }
        }
        if (previous.isNotEmpty()) {
            item(key = "header_previous") {
                NotificationSectionHeader(
                    title = stringResource(R.string.notification_section_previous),
                    badgeText = if (previous.all { it.id in uiState.readNotificationIds }) {
                        stringResource(R.string.notification_viewed)
                    } else {
                        null
                    },
                    isMutedBadge = true,
                )
            }
            items(items = previous, key = { "prev_${it.id}" }) { item ->
                NotificationFeedItem(item, uiState, onAction, onOpenAttachment, onOpenSource)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationFeedItem(
    item: PostNotification,
    uiState: NotificationUiState,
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
            onClick = { onAction(NotificationAction.ClickNotification(item.id)) },
            expandedContent = if (isExpanded) {
                {
                    NotificationExpandedContent(
                        item = item,
                        onOpenAttachment = onOpenAttachment,
                        onOpenSource = onOpenSource,
                        onDelete = { confirmDismiss = true },
                    )
                }
            } else {
                null
            },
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
 * Header tiêu đề nhóm ("HÔM NAY", "HÔM QUA & TRƯỚC ĐÓ") kèm badge phụ.
 */
@Composable
private fun NotificationSectionHeader(
    title: String,
    badgeText: String?,
    isMutedBadge: Boolean = false,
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
                color = if (isMutedBadge) Color.Transparent else MaterialTheme.colorScheme.primaryContainer,
                contentColor = if (isMutedBadge) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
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
    onClick: () -> Unit,
    expandedContent: (@Composable () -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val accessibilityState = stringResource(if (isUnread) R.string.notification_unread else R.string.notification_read)

    Surface(
        onClick = onClick,
        shape = UthDimens.Radius.LgShape,
        color = if (isUnread) colors.primaryContainer else colors.surface,
        border = androidx.compose.foundation.BorderStroke(
            width = UthDimens.Size.Stroke,
            color = if (isUnread) colors.primary else colors.outline,
        ),
        modifier = Modifier.fillMaxWidth().semantics { stateDescription = accessibilityState },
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
                }
                Text(
                    text = formatNotificationTime(item.publishedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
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
                if (expandedContent != null) {
                    expandedContent()
                } else if (item.summary.isNotBlank()) {
                    Text(
                        text = item.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationExpandedContent(
    item: PostNotification,
    onOpenAttachment: (String) -> Unit,
    onOpenSource: (String, String) -> Unit,
    onDelete: () -> Unit,
) {
    val body = item.content.ifBlank { item.summary }
    if (body.isNotBlank()) Text(body, style = MaterialTheme.typography.bodyMedium)
    item.imageUrl?.let { imageUrl ->
        AsyncImage(
            model = imageUrl,
            contentDescription = item.title,
            modifier = Modifier.fillMaxWidth().aspectRatio(NOTIFICATION_IMAGE_ASPECT_RATIO)
                .clip(UthDimens.Radius.LgShape),
            contentScale = ContentScale.Crop,
        )
    }
    item.attachmentUrl?.let { attachmentUrl ->
        TextButton(onClick = { onOpenAttachment(attachmentUrl) }) {
            Text(stringResource(R.string.notification_open_attachment))
        }
    }
    val targetType = item.targetType
    if (item.canOpenSource() && targetType != null) {
        TextButton(onClick = { onOpenSource(targetType, item.targetId.orEmpty()) }) {
            Text(stringResource(R.string.notification_open_source))
        }
    }
    TextButton(onClick = onDelete) {
        Text(stringResource(R.string.notification_delete), color = MaterialTheme.colorScheme.error)
    }
}

internal fun PostNotification.canOpenSource(): Boolean = when (targetType) {
    "INCIDENT" -> true
    "EVENT", "HOUSING" -> !targetId.isNullOrBlank()
    else -> false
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
private fun NotificationEmptyState(tab: NotificationTab) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Box(
                modifier = Modifier.fillParentMaxSize().padding(UthDimens.Spacing.Xl),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Notifications,
                        contentDescription = null,
                        modifier = Modifier.size(UthDimens.Size.AvatarLarge),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                    Spacer(modifier = Modifier.height(UthDimens.Spacing.Lg))
                    Text(
                        text = stringResource(R.string.notification_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
                    Text(
                        text = stringResource(
                            if (tab == NotificationTab.PERSONAL) {
                                R.string.notification_personal_empty_desc
                            } else {
                                R.string.notification_empty_desc
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Định dạng thời gian hiển thị: "08:30 hôm nay", "Hôm qua", hoặc "dd/MM/yyyy".
 */
private fun formatNotificationTime(timestampMs: Long): String = java.text.DateFormat.getDateTimeInstance(
    java.text.DateFormat.MEDIUM,
    java.text.DateFormat.SHORT,
    Locale.getDefault(),
).format(Date(timestampMs))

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
