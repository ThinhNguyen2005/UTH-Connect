package com.giathinh.uthconnect.presentation.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.uthCardShadow
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.core.designsystem.theme.tabularFigures
import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.UserRole
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tab Trang chủ — bố cục 4 vùng tối giản theo `docs/Design-system.md` mục 4.15:
 * 1. Light Minimal Top Bar (lời chào + pill vai trò RBAC + chuông thông báo)
 * 2. Priority Hero Card duy nhất (1 CTA chính theo vai trò / sự kiện sắp diễn ra)
 * 3. Hàng 4 Quick Actions (Sự kiện · Tìm trọ · Chợ sách · Đồ thất lạc)
 * 4. Bảng tin rút gọn kèm chip lọc nhanh
 *
 * Screen **stateless**: chỉ render [HomeUiState] và phát [HomeAction].
 */
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
    unreadNotificationCount: Int = 0,
    currentTrips: @Composable () -> Unit = {},
) {
    val bottomBarPadding = LocalUthBottomBarPadding.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomBarPadding),
    ) {
        item(key = HomeKey.Header) {
            HomeHeader(
                displayName = uiState.userDisplayName,
                role = uiState.userRole,
                isVerified = uiState.isVerified,
                unreadCount = unreadNotificationCount,
                onOpenNotifications = { onAction(HomeAction.OpenNotifications) },
            )
        }

        item(key = "current_trips") { currentTrips() }
        homeFeed(state = uiState, onAction = onAction)
    }
}

internal fun LazyListScope.homeFeed(
    state: HomeUiState,
    onAction: (HomeAction) -> Unit,
) {
    val inset = Modifier.padding(horizontal = UthDimens.Spacing.Xl)
    item(key = HomeKey.Hero) {
        HomePriorityHeroCard(
            role = state.userRole,
            priorityEvent = state.priorityEvent,
            isRegistered = state.priorityEvent?.id in state.registeredEventIds,
            onAction = onAction,
            modifier = inset,
        )
    }

    item(key = HomeKey.QuickActions) {
        HomeQuickActionsSection(
            onAction = onAction,
            modifier = Modifier.padding(top = UthDimens.Spacing.Xl),
        )
    }

    if (state.visibleEvents.isNotEmpty()) {
        item(key = HomeKey.Events) {
            HomeEventsSection(
                events = state.visibleEvents,
                registeredIds = state.registeredEventIds,
                selectedCampus = state.selectedCampus,
                onSelectCampus = { onAction(HomeAction.SelectCampus(it)) },
                onOpenEvent = { onAction(HomeAction.OpenEvent(it)) },
                onOpenAllEvents = { onAction(HomeAction.OpenAllEvents) },
                modifier = Modifier.padding(top = UthDimens.Spacing.Xl),
            )
        }
    }

    homeAnnouncements(state = state, onAction = onAction)
}

internal fun LazyListScope.homeAnnouncements(
    state: HomeUiState,
    onAction: (HomeAction) -> Unit,
) {
    val inset = Modifier.padding(horizontal = UthDimens.Spacing.Xl)
    item(key = HomeKey.FeedHeader) {
        HomeFeedHeader(
            unreadCount = state.unreadCount,
            onOpenArchive = { onAction(HomeAction.OpenArchive) },
            modifier = inset.padding(top = UthDimens.Spacing.Xl),
        )
    }
    item(key = HomeKey.Categories) {
        HomeCategoryChips(
            selected = state.selectedCategory,
            onSelect = { onAction(HomeAction.SelectCategory(it)) },
            modifier = Modifier.padding(top = UthDimens.Spacing.Sm, bottom = UthDimens.Spacing.Md),
        )
    }

    if (state.failure != null) {
        item(key = HomeKey.Error) {
            HomeError(
                onRetry = { onAction(HomeAction.Retry) },
                modifier = inset.padding(bottom = UthDimens.Spacing.Sm),
            )
        }
    }
    homeAnnouncementPreview(state, onAction, inset)
}

private fun LazyListScope.homeAnnouncementPreview(
    state: HomeUiState,
    onAction: (HomeAction) -> Unit,
    inset: Modifier,
) {
    val latest = state.visibleAnnouncements.take(HOME_PREVIEW_SIZE)
    when {
        latest.isNotEmpty() -> item(key = HomeKey.FeedList) {
            AnnouncementList(
                announcements = latest,
                onOpen = { onAction(HomeAction.OpenAnnouncement(it.id)) },
                modifier = inset,
            )
        }

        state.isLoading -> item(key = HomeKey.Loading) { HomeLoading(modifier = inset) }

        state.failure == null -> item(key = HomeKey.Empty) {
            HomeEmpty(
                filtered = state.selectedCategory != null,
                onClearFilter = { onAction(HomeAction.SelectCategory(null)) },
                modifier = inset,
            )
        }
    }
}

private const val HOME_PREVIEW_SIZE = 5

/**
 * Light Minimal Top Bar: lời chào + pill vai trò RBAC + nút Chuông thông báo,
 * đặt trực tiếp trên nền `Background` (không phủ header màu đậm tràn đỉnh).
 */
@Composable
internal fun HomeHeader(
    displayName: String?,
    role: UserRole,
    isVerified: Boolean,
    unreadCount: Int,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val greeting = displayName?.trim()?.takeIf { it.isNotEmpty() }
        ?.let { stringResource(R.string.home_greeting_user, it) }
        ?: stringResource(R.string.home_greeting_name)
    val roleLabel = when (role) {
        UserRole.STUDENT -> stringResource(
            if (isVerified) R.string.home_role_student_verified else R.string.home_role_student,
        )

        UserRole.ORGANIZER -> stringResource(R.string.home_role_organizer)

        UserRole.ADMIN -> stringResource(R.string.home_role_admin)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = UthDimens.Spacing.Xl,
                end = UthDimens.Spacing.Xl,
                top = UthDimens.Spacing.Lg,
                bottom = UthDimens.Spacing.Lg,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = greeting,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(UthDimens.Spacing.Xs))
            Surface(
                shape = UthDimens.Radius.PillShape,
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ) {
                Text(
                    text = roleLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(
                        horizontal = UthDimens.Spacing.Md,
                        vertical = UthDimens.Spacing.Xs,
                    ),
                )
            }
        }
        Spacer(Modifier.width(UthDimens.Spacing.Sm))
        HomeNotificationButton(unreadCount = unreadCount, onClick = onOpenNotifications)
    }
}

/**
 * Priority Hero Card duy nhất: hiển thị việc quan trọng nhất theo vai trò / sự kiện sắp diễn ra
 * kèm 1 nút CTA chính dùng nền `brandVibrant` (`#15BEC3`) + chữ tối `brandInk` (`#062426`).
 */
@Composable
internal fun HomePriorityHeroCard(
    role: UserRole,
    priorityEvent: Event?,
    isRegistered: Boolean,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = UthTheme.extendedColors
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val eyebrow = when (role) {
        UserRole.ORGANIZER -> stringResource(R.string.home_hero_eyebrow_organizer)
        UserRole.ADMIN -> stringResource(R.string.home_hero_eyebrow_admin)
        UserRole.STUDENT -> stringResource(R.string.home_hero_eyebrow_today)
    }

    val title = when (role) {
        UserRole.ADMIN -> stringResource(R.string.home_hero_admin_title)

        UserRole.STUDENT, UserRole.ORGANIZER ->
            priorityEvent?.title ?: stringResource(R.string.home_hero_empty_title)
    }

    val subtitle = when (role) {
        UserRole.ADMIN -> stringResource(R.string.home_hero_empty_subtitle)

        UserRole.STUDENT, UserRole.ORGANIZER -> if (priorityEvent != null) {
            listOf(
                timeFormatter.format(Date(priorityEvent.startAt)),
                priorityEvent.location,
                priorityEvent.campus,
            ).filter { it.isNotBlank() }.joinToString(" · ")
        } else {
            stringResource(R.string.home_hero_empty_subtitle)
        }
    }

    val ctaLabel = when {
        role == UserRole.ORGANIZER -> stringResource(R.string.home_hero_cta_scanner)
        role == UserRole.ORGANIZER -> stringResource(R.string.home_hero_cta_scanner)
        priorityEvent != null && isRegistered -> stringResource(R.string.home_hero_cta_ticket)
        priorityEvent != null -> stringResource(R.string.home_hero_cta_event_detail)
        else -> stringResource(R.string.home_hero_cta_explore_events)
    }

    val onCtaClick: () -> Unit = {
        when {
            role == UserRole.ORGANIZER -> onAction(HomeAction.OpenScanner)
            priorityEvent != null && isRegistered -> onAction(HomeAction.OpenTickets)
            priorityEvent != null -> onAction(HomeAction.OpenEvent(priorityEvent.id))
            else -> onAction(HomeAction.OpenAllEvents)
        }
    }

    val heroShape = MaterialTheme.shapes.medium
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .uthCardShadow(heroShape),
        shape = heroShape,
        color = ext.headerGradientStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(ext.headerGradientStart, ext.headerGradientEnd),
                    ),
                )
                .drawBehind {
                    drawCircle(
                        color = Color.White.copy(alpha = UthDimens.Opacity.HomeHeaderAccentRing),
                        radius = size.width * UthDimens.Layout.HomeRingRadiusFraction,
                        center = Offset(size.width * UthDimens.Layout.HomeAccentRingCenterFraction, 0f),
                    )
                }
                .padding(UthDimens.Spacing.Lg),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(UthDimens.Spacing.Xs + UthDimens.Spacing.Xxs)
                            .clip(CircleShape)
                            .background(ext.brandVibrant),
                    )
                    Spacer(Modifier.width(UthDimens.Spacing.Sm))
                    Text(
                        text = eyebrow.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.headerOnGradient.copy(alpha = UthDimens.Opacity.HeaderMetadata),
                    )
                }

                Spacer(Modifier.height(UthDimens.Spacing.Sm))

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ext.headerOnGradient,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(UthDimens.Spacing.Xs))

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.tabularFigures,
                    color = ext.headerOnGradient.copy(alpha = UthDimens.Opacity.HeaderMetadata),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(UthDimens.Spacing.Lg))

                Button(
                    onClick = onCtaClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = UthDimens.Size.ButtonHeight),
                    shape = UthDimens.Radius.HeroCtaShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.brandVibrant,
                        contentColor = ext.brandInk,
                    ),
                ) {
                    Text(
                        text = ctaLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Hàng 4 Quick Actions thay thế khối Cộng đồng xếp chồng cũ. */
@Composable
internal fun HomeQuickActionsSection(
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Xl),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.home_quick_actions_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
            )
            TextButton(
                onClick = { onAction(HomeAction.OpenAllUtilities) },
                modifier = Modifier.defaultMinSize(minHeight = UthDimens.Size.MinTouchTarget),
            ) {
                Text(
                    text = stringResource(R.string.home_quick_actions_all),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                )
            }
        }

        Spacer(Modifier.height(UthDimens.Spacing.Xs))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            QuickActionTile(
                iconRes = R.drawable.ic_utilities_events,
                label = stringResource(R.string.home_quick_events),
                onClick = { onAction(HomeAction.OpenAllEvents) },
                modifier = Modifier.weight(1f),
            )
            QuickActionTile(
                iconRes = R.drawable.ic_utilities_housing,
                label = stringResource(R.string.home_quick_housing),
                onClick = { onAction(HomeAction.OpenAllHousing) },
                modifier = Modifier.weight(1f),
            )
            QuickActionTile(
                iconRes = R.drawable.ic_utilities_books,
                label = stringResource(R.string.home_quick_books),
                onClick = { onAction(HomeAction.OpenAllBooks) },
                modifier = Modifier.weight(1f),
            )
            QuickActionTile(
                iconRes = R.drawable.ic_utilities_lost_found,
                label = stringResource(R.string.home_quick_lost_found),
                onClick = { onAction(HomeAction.OpenAllLostFound) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    @DrawableRes iconRes: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = UthDimens.Size.MinTouchTarget)
            .padding(vertical = UthDimens.Spacing.Xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(UthDimens.Size.QuickActionIconContainer)
                .clip(MaterialTheme.shapes.medium)
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = colors.onPrimaryContainer,
                modifier = Modifier.size(UthDimens.Size.Icon),
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = UthTheme.extendedColors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The bell keeps a full touch target and exposes its unread count to TalkBack. */
@Composable
internal fun HomeNotificationButton(
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val ext = UthTheme.extendedColors
    val label = if (unreadCount > 0) {
        stringResource(R.string.home_notifications_unread, unreadCount)
    } else {
        stringResource(R.string.home_notifications)
    }

    val buttonShape = MaterialTheme.shapes.medium
    IconButton(
        onClick = onClick,
        modifier = modifier.size(UthDimens.Size.MinTouchTarget),
    ) {
        Surface(
            modifier = Modifier
                .size(UthDimens.Size.NotificationButton)
                .uthCardShadow(buttonShape),
            shape = buttonShape,
            color = colors.surface,
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Notifications,
                    contentDescription = label,
                    tint = colors.onSurface,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(UthDimens.Spacing.Sm)
                            .size(UthDimens.Size.IndicatorDot)
                            .clip(CircleShape)
                            .border(
                                width = UthDimens.Size.Stroke,
                                color = colors.surface,
                                shape = CircleShape,
                            )
                            .background(ext.brandVibrant),
                    )
                }
            }
        }
    }
}

/**
 * Khoá của các item trong `LazyColumn` — không dùng chuỗi rải rác trong code.
 *
 * Suppress `property-naming`: hằng nằm trong object private nhóm theo vai trò, không phải
 * hằng cấp file cần SCREAMING_SNAKE.
 */
@Suppress("ktlint:standard:property-naming")
internal object HomeKey {
    const val Header = "home_header"
    const val Hero = "home_hero"
    const val QuickActions = "home_quick_actions"
    const val Events = "home_events"
    const val FeedHeader = "home_feed_header"
    const val Categories = "home_categories"
    const val FeedList = "home_feed_list"
    const val Empty = "home_empty"
    const val Loading = "home_loading"
    const val Error = "home_error"
}
