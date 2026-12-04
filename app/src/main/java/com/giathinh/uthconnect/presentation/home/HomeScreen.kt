package com.giathinh.uthconnect.presentation.home

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.AnnouncementCategory
import java.time.format.DateTimeFormatter

/**
 * Tab Trang chủ — cổng thông tin sinh viên: khối nhận diện nhà trường (nền `primary`),
 * carousel "Tiêu điểm chỉ đạo" và bảng tin lọc theo nhóm.
 *
 * Screen **stateless**: chỉ render [HomeUiState] và phát [HomeAction]. Không `hiltViewModel()`,
 * không repository — ràng buộc tầng `presentation` ở `docs/CODING_STANDARDS.md` mục 3.1.
 *
 * Khối header dùng `colorScheme.primary` chứ không một màu Navy cứng: ở dark mode token này
 * tự chuyển sang Navy sáng hoá `#7FB2E5` kèm `onPrimary` tối (`docs/Design-system.md` mục 1.2).
 */
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
    unreadNotificationCount: Int = 0,
) {
    val bottomBarPadding = LocalUthBottomBarPadding.current
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = bottomBarPadding),
    ) {
        item(key = HomeKey.Header) {
            HomeHeader(
                unreadCount = unreadNotificationCount,
                onOpenNotifications = { onAction(HomeAction.OpenNotifications) },
            )
        }

        when {
            uiState.isLoading &&
                uiState.announcements.isEmpty() &&
                uiState.banners.isEmpty() -> item(key = HomeKey.Loading) {
                HomeLoading()
            }

            uiState.failure != null -> item(key = HomeKey.Error) {
                HomeError(onRetry = { onAction(HomeAction.Retry) })
            }

            else -> homeFeed(
                state = uiState,
                onAction = onAction,
            )
        }
    }
}

internal fun LazyListScope.homeFeed(
    state: HomeUiState,
    onAction: (HomeAction) -> Unit,
) {
    item(key = HomeKey.Highlights) {
        HomeHighlightsSection(
            banners = state.banners,
            onOpen = { onAction(HomeAction.OpenAnnouncement(it.id)) },
        )
    }

    if (state.selectedCategory == null || state.selectedCategory == AnnouncementCategory.YOUTH_UNION) {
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

    if (state.selectedCategory == null) {
        item(key = HomeKey.Community) {
            HomeCommunitySections(
                uiState = state,
                onAction = onAction,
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
    item(key = HomeKey.FeedHeader) {
        HomeFeedHeader(
            unreadCount = state.unreadCount,
            onOpenFilter = { onAction(HomeAction.OpenFilter) },
            modifier = Modifier.padding(
                start = UthDimens.Spacing.Xl,
                end = UthDimens.Spacing.Xl,
                top = UthDimens.Spacing.Xl,
            ),
        )
    }

    item(key = HomeKey.Categories) {
        HomeCategoryChips(
            counts = state.categoryCounts,
            total = state.announcements.size,
            selected = state.selectedCategory,
            onSelect = { onAction(HomeAction.SelectCategory(it)) },
            modifier = Modifier.padding(
                start = UthDimens.Spacing.Xl,
                end = UthDimens.Spacing.Xl,
                top = UthDimens.Spacing.Sm,
                bottom = UthDimens.Spacing.Md,
            ),
        )
    }

    if (state.visibleAnnouncements.isEmpty()) {
        item(key = HomeKey.Empty) {
            HomeEmpty(
                modifier = Modifier.padding(horizontal = UthDimens.Spacing.Xl),
            )
        }
    } else {
        item(key = HomeKey.FeedList) {
            AnnouncementList(
                announcements = state.visibleAnnouncements,
                onOpen = { onAction(HomeAction.OpenAnnouncement(it.id)) },
                modifier = Modifier.padding(horizontal = UthDimens.Spacing.Xl),
            )
        }
    }

    item(key = HomeKey.Footer) {
        HomeFooter(
            total = state.visibleAnnouncements.size,
            onOpenArchive = { onAction(HomeAction.OpenArchive) },
            modifier = Modifier.padding(
                start = UthDimens.Spacing.Xl,
                end = UthDimens.Spacing.Xl,
                top = UthDimens.Spacing.Md,
                bottom = UthDimens.Spacing.Xl,
            ),
        )
    }
}

/**
 * Khối nhận diện + lời chào trên nền `primary`, viền dưới không kẻ vì nền đậm tự tách
 * khỏi nội dung. Hai vòng tròn trang trí vẽ bằng [drawBehind] với alpha rất thấp — chỉ để khối
 * không phẳng, không mang thông tin nên không ảnh hưởng TalkBack.
 */
@Composable
internal fun HomeHeader(
    unreadCount: Int,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.primary)
            .drawBehind {
                val ringRadius = size.width * UthDimens.Layout.HomeRingRadiusFraction
                val ringStroke = size.width * UthDimens.Layout.HomeRingStrokeFraction
                drawCircle(
                    color = colors.onPrimary.copy(alpha = UthDimens.Opacity.HomeHeaderRing),
                    radius = ringRadius,
                    center = Offset(size.width + ringRadius * UthDimens.Layout.HomeRingOffsetFraction, size.height),
                    style = Stroke(width = ringStroke),
                )
                drawCircle(
                    color = colors.secondary.copy(alpha = UthDimens.Opacity.HomeHeaderAccentRing),
                    radius = ringRadius * UthDimens.Layout.HomeAccentRingRadiusFactor,
                    center = Offset(size.width * UthDimens.Layout.HomeAccentRingCenterFraction, 0f),
                    style = Stroke(width = ringStroke * UthDimens.Layout.HomeAccentRingStrokeFactor),
                )
            }
            .padding(
                start = UthDimens.Spacing.Xl,
                end = UthDimens.Spacing.Xl,
                top = UthDimens.Spacing.Lg,
                bottom = UthDimens.Spacing.Xl,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HomeBrandMark()
            Spacer(Modifier.width(UthDimens.Spacing.Md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_uni_name).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onPrimary,
                )
                Text(
                    text = stringResource(R.string.home_uni_tagline),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onPrimary.copy(alpha = UthDimens.Opacity.HeaderMetadata),
                )
            }
            Spacer(Modifier.width(UthDimens.Spacing.Sm))
            HomeNotificationButton(unreadCount = unreadCount, onClick = onOpenNotifications)
        }

        Spacer(Modifier.height(UthDimens.Spacing.Xl))

        Text(
            text = stringResource(R.string.home_greeting_hello),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onPrimary.copy(alpha = UthDimens.Opacity.HeaderMetadata),
        )
        Text(
            text = stringResource(R.string.home_greeting_name),
            style = MaterialTheme.typography.titleLarge,
            color = colors.onPrimary,
        )
        Text(
            text = stringResource(R.string.home_greeting_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onPrimary.copy(alpha = UthDimens.Opacity.HeaderMetadata),
        )
    }
}

/** Ô vuông trắng mang chữ tắt trường — dấu nhận diện, không phải nút bấm được. */
@Composable
internal fun HomeBrandMark(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(UthDimens.Size.Avatar)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.onPrimary),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.home_logo_abbr),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * Chuông thông báo: vùng chạm [UthDimens.Size.MinTouchTarget], hình nhìn thấy
 * [UthDimens.Size.Avatar]. Chấm Gold chỉ là nền (`docs/Design-system.md` mục 1.4) và luôn
 * đi kèm số chưa đọc trong `contentDescription` — trạng thái không truyền tải chỉ bằng màu.
 */
@Composable
internal fun HomeNotificationButton(
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val label = if (unreadCount > 0) {
        stringResource(R.string.home_notifications_unread, unreadCount)
    } else {
        stringResource(R.string.home_notifications)
    }

    IconButton(
        onClick = onClick,
        modifier = modifier.size(UthDimens.Size.MinTouchTarget),
    ) {
        Box(
            modifier = Modifier
                .size(UthDimens.Size.Avatar)
                .clip(MaterialTheme.shapes.small)
                .background(colors.onPrimary.copy(alpha = UthDimens.Opacity.HeaderActionFill))
                .border(
                    width = UthDimens.Size.Stroke,
                    color = colors.onPrimary.copy(alpha = UthDimens.Opacity.HeaderActionBorder),
                    shape = MaterialTheme.shapes.small,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = label,
                tint = colors.onPrimary,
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
                            width = UthDimens.Size.StrokeFocused,
                            color = colors.primary,
                            shape = CircleShape,
                        )
                        .background(UthTheme.extendedColors.danger),
                )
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
    const val Highlights = "home_highlights"
    const val Events = "home_events"
    const val Community = "home_community"
    const val FeedHeader = "home_feed_header"
    const val Categories = "home_categories"
    const val FeedList = "home_feed_list"
    const val Empty = "home_empty"
    const val Footer = "home_footer"
    const val Loading = "home_loading"
    const val Error = "home_error"
}

/** Key của chip "Tất cả" — tách khỏi key item khác của `LazyRow`. */
internal const val CATEGORY_ALL_KEY = "home_category_all"

/** Định dạng ngày theo locale trường: `dd/MM/yyyy`. */
internal val FEED_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/** Nhãn nhóm trong `strings.xml`; prefix `home_` giữ đúng quy ước mục 8. */
@StringRes
internal fun AnnouncementCategory.labelRes(): Int = when (this) {
    AnnouncementCategory.TRAINING -> R.string.home_category_training
    AnnouncementCategory.STUDENT_AFFAIRS -> R.string.home_category_student_affairs
    AnnouncementCategory.TUITION -> R.string.home_category_tuition
    AnnouncementCategory.YOUTH_UNION -> R.string.home_category_youth_union
}

/** Icon đại diện khi chưa có ảnh thật; bộ `material-icons-core` đã đóng băng (mục 7). */
internal fun AnnouncementCategory.icon(): ImageVector = when (this) {
    AnnouncementCategory.TRAINING -> Icons.Filled.DateRange
    AnnouncementCategory.STUDENT_AFFAIRS -> Icons.Filled.Person
    AnnouncementCategory.TUITION -> Icons.Filled.ShoppingCart
    AnnouncementCategory.YOUTH_UNION -> Icons.Filled.Star
}
