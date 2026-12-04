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
import androidx.compose.material.icons.filled.Menu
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
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthEventCard
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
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
 * Section "Tiêu điểm chỉ đạo": tiêu đề + bộ đếm trang, carousel snap ngang và chấm trang.
 *
 * Cả ba phần **dùng chung một** `LazyListState` nên bộ đếm luôn khớp thẻ đang xem — tách
 * chúng thành hai item của `LazyColumn` sẽ không chia sẻ được state (state cuộn là state UI,
 * không thuộc [HomeUiState]).
 */
@Composable
private fun HomeHighlightsSection(
    banners: List<HomeBanner>,
    onOpen: (HomeBanner) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (banners.isEmpty()) return

    val listState = rememberLazyListState()

    // Thẻ đang xem là thẻ gần **giữa khung nhìn**, không phải `firstVisibleItemIndex`: carousel
    // snap giữa và mỗi thẻ chỉ rộng [UthDimens.Layout.HomeBannerWidthFraction], nên sau khi lướt sang thẻ kế tiếp thẻ
    // cũ vẫn còn "ló" ở mép trái — `firstVisibleItemIndex` không tăng và bộ đếm đứng yên ở 1.
    val position by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo
                .minByOrNull { item -> abs(item.offset + item.size / 2 - center) }
                ?.index ?: 0
        }
    }
    val page = (position + 1).coerceAtMost(banners.size)

    Column(modifier = modifier.fillMaxWidth()) {
        HomeHighlightHeader(
            position = page,
            total = banners.size,
            modifier = Modifier.padding(
                start = UthDimens.Spacing.Xl,
                end = UthDimens.Spacing.Xl,
                top = UthDimens.Spacing.Xl,
                bottom = UthDimens.Spacing.Md,
            ),
        )
        HomeBannerCarousel(
            banners = banners,
            listState = listState,
            selectedIndex = position,
            onOpen = onOpen,
        )
    }
}

/** Tên section "Tiêu điểm chỉ đạo" + bộ đếm trang của carousel ngay bên phải. */
@Composable
private fun HomeHighlightHeader(
    position: Int,
    total: Int,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(UthDimens.Spacing.Sm)
                .height(UthDimens.Size.IconBadge)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(colors.primary),
        )
        Spacer(Modifier.width(UthDimens.Spacing.Sm))
        Text(
            text = stringResource(R.string.home_highlights).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = colors.primary,
            modifier = Modifier.weight(1f),
        )
        if (total > 0) {
            Text(
                text = stringResource(R.string.home_banner_counter, position, total),
                style = MaterialTheme.typography.labelSmall,
                color = UthTheme.extendedColors.textSecondary,
            )
        }
    }
}

/**
 * Carousel snap ngang: mỗi thẻ chiếm [UthDimens.Layout.HomeBannerWidthFraction] bề rộng để thẻ kế tiếp "ló" ra,
 * gợi ý còn nội dung. `key` theo id để state cuộn không nhảy khi dữ liệu đổi.
 */
@Composable
private fun HomeBannerCarousel(
    banners: List<HomeBanner>,
    listState: LazyListState,
    selectedIndex: Int,
    onOpen: (HomeBanner) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        state = listState,
        contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Xl),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
    ) {
        items(items = banners, key = { it.id }) { banner ->
            HomeBannerCard(
                banner = banner,
                onClick = { onOpen(banner) },
                // Thẻ chiếm phần lớn bề rộng để thẻ kế tiếp "ló" ra,
                // gợi ý còn nội dung.
                modifier = Modifier.fillParentMaxWidth(UthDimens.Layout.HomeBannerWidthFraction),
            )
        }
    }
    HomePageIndicator(
        count = banners.size,
        selectedIndex = selectedIndex,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = UthDimens.Spacing.Md, bottom = UthDimens.Spacing.Sm),
    )
}

/** Chấm trang: mục đang chọn là thanh dài `IndicatorBar`, các mục còn lại là chấm tròn. */
@Composable
private fun HomePageIndicator(
    count: Int,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
) {
    if (count <= 1) return

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val isSelected = index == selectedIndex
            if (index > 0) Spacer(Modifier.width(UthDimens.Spacing.Sm))
            Box(
                modifier = Modifier
                    .width(if (isSelected) UthDimens.Size.IndicatorBar else UthDimens.Size.IndicatorDot)
                    .height(UthDimens.Size.IndicatorDot)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                    ),
            )
        }
    }
}

/** Thẻ banner: ảnh bìa 16:9 (mục 3.3) + badge nhóm + nút mở tròn + hàng văn bản. */
@Composable
private fun HomeBannerCard(
    banner: HomeBanner,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val categoryLabel = stringResource(banner.announcement.category.labelRes())

    UthCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = false,
    ) {
        HomeBannerCover(
            categoryLabel = categoryLabel,
            category = banner.announcement.category,
            documentCode = banner.documentCode,
            publishedAt = banner.announcement.publishedAt,
        )
        Column(modifier = Modifier.padding(UthDimens.Spacing.Lg)) {
            Text(
                text = banner.announcement.title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
            )
            Spacer(Modifier.height(UthDimens.Spacing.Md))
            HorizontalDivider(
                thickness = UthDimens.Size.Stroke,
                color = colors.outlineVariant,
            )
            Spacer(Modifier.height(UthDimens.Spacing.Md))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = banner.announcement.publisher,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = banner.announcement.source
                            ?: FEED_DATE_FORMATTER.format(banner.announcement.publishedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = UthTheme.extendedColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(UthDimens.Spacing.Sm))
                HomeBannerAction(isMandatory = banner.isMandatory)
            }
        }
    }
}

/**
 * Ảnh bìa: chưa có ảnh thật nên dùng gradient `PrimaryContainer → SurfaceSubtle` + icon nhóm
 * chìm, đúng tinh thần "mặc định `SurfaceSubtle` khi chưa tải xong" (mục 3.3). Mọi chữ trên
 * ảnh nằm trong chip nền `surface` (alpha cao) để tương phản không phụ thuộc ảnh.
 */
@Composable
private fun HomeBannerCover(
    categoryLabel: String,
    category: AnnouncementCategory,
    documentCode: String?,
    publishedAt: LocalDateTime,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(UthDimens.Layout.CoverAspectRatio)
            .background(
                Brush.linearGradient(
                    listOf(colors.primaryContainer, UthTheme.extendedColors.surfaceSubtle),
                ),
            ),
    ) {
        Icon(
            imageVector = category.icon(),
            contentDescription = null,
            tint = colors.primary.copy(alpha = UthDimens.Opacity.CoverPlaceholder),
            modifier = Modifier
                .align(Alignment.Center)
                .size(UthDimens.Size.AvatarLarge),
        )

        UthStatusBadge(
            text = categoryLabel.uppercase(),
            tone = BadgeTone.Accent,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(UthDimens.Spacing.Md),
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(UthDimens.Spacing.Md)
                .size(UthDimens.Size.ChipHeight)
                .clip(CircleShape)
                .background(colors.surface.copy(alpha = UthDimens.Opacity.CoverLabelSurface)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = stringResource(R.string.home_open_banner),
                tint = colors.primary,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(UthDimens.Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (documentCode != null) {
                Text(
                    text = stringResource(R.string.home_banner_document_code, documentCode),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(colors.surface.copy(alpha = UthDimens.Opacity.CoverLabelSurface))
                        .padding(horizontal = UthDimens.Spacing.Sm, vertical = UthDimens.Spacing.Xxs),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Sm))
            }
            Text(
                text = FEED_DATE_FORMATTER.format(publishedAt),
                style = MaterialTheme.typography.labelSmall,
                color = colors.primary,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(colors.surface.copy(alpha = UthDimens.Opacity.CoverLabelSurface))
                    .padding(horizontal = UthDimens.Spacing.Sm, vertical = UthDimens.Spacing.Xxs),
            )
        }
    }
}

/**
 * Hành động của banner. Chữ "Bắt buộc" dùng `UthGoldText` (đậm, 7.2:1 trên trắng) —
 * **không** dùng Gold làm chữ vì chỉ đạt 2.0:1 (`docs/Design-system.md` mục 1.4).
 */
@Composable
private fun HomeBannerAction(
    isMandatory: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(
                if (isMandatory) R.string.home_banner_mandatory else R.string.home_banner_detail,
            ),
            style = MaterialTheme.typography.labelMedium,
            color = if (isMandatory) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.primary
            },
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = if (isMandatory) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.primary
            },
            modifier = Modifier.size(UthDimens.Size.IconBadge),
        )
    }
}

private val CAMPUS_OPTIONS = listOf(null, "Cơ sở 1", "Cơ sở 2", "Cơ sở 3")
private val EVENT_CARD_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm").withZone(ZoneId.of("Asia/Ho_Chi_Minh"))

/**
 * Khối hiển thị các sự kiện sắp diễn ra trên trang chủ.
 * Hỗ trợ bộ lọc cơ sở nhanh và dẫn sang màn hình Sự kiện chi tiết.
 */
@Composable
private fun HomeEventsSection(
    events: List<Event>,
    registeredIds: Set<String>,
    selectedCampus: String?,
    onSelectCampus: (String?) -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenAllEvents: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = UthDimens.Spacing.Xl),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                Icon(
                    imageVector = Icons.Default.DateRange,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(UthDimens.Size.IconBadge),
                )
                Text(
                    text = stringResource(R.string.home_section_upcoming),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            TextButton(
                onClick = onOpenAllEvents,
                contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Sm),
                modifier = Modifier.defaultMinSize(minHeight = UthDimens.Size.MinTouchTarget, minWidth = 0.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_see_all),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        // Campus Filter Chips (bộ lọc cơ sở chuẩn SQL)
        LazyRow(
            contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Xl),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = UthDimens.Spacing.Sm),
        ) {
            items(CAMPUS_OPTIONS, key = { it ?: "all_campus" }) { campus ->
                val isSelected = (campus == null && selectedCampus == null) || (campus == selectedCampus)
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectCampus(campus) },
                    label = {
                        Text(
                            text = when (campus) {
                                null -> stringResource(R.string.home_campus_all)
                                "Cơ sở 1" -> stringResource(R.string.home_campus_1)
                                "Cơ sở 2" -> stringResource(R.string.home_campus_2)
                                "Cơ sở 3" -> stringResource(R.string.home_campus_3)
                                else -> campus
                            },
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                )
            }
        }

        if (events.isEmpty()) {
            HomeEventsEmpty(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = UthDimens.Spacing.Xl, vertical = UthDimens.Spacing.Sm),
            )
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Xl),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = UthDimens.Spacing.Sm),
            ) {
                items(events, key = { it.id }) { event ->
                    HomeEventCard(
                        event = event,
                        isRegistered = event.id in registeredIds,
                        onOpen = { onOpenEvent(event.id) },
                        modifier = Modifier.width(280.dp),
                    )
                }
            }
        }
    }
}

/** Thẻ sự kiện nổi bật trong carousel ngang trang chủ. */
@Composable
private fun HomeEventCard(
    event: Event,
    isRegistered: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val eventInstant = Instant.ofEpochMilli(event.startAt)
    val zonedDateTime = eventInstant.atZone(ZoneId.of("Asia/Ho_Chi_Minh"))
    val isHappening = event.status == EventStatus.HAPPENING
    val locationDisplay = listOfNotNull(
        event.campus.takeIf { it.isNotBlank() },
        event.location.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    UthEventCard(
        title = event.title,
        orgName = event.orgName,
        dateText = EVENT_CARD_DATE_FORMATTER.format(eventInstant),
        locationText = locationDisplay,
        coverUrl = event.coverUrl,
        dayOfMonth = zonedDateTime.dayOfMonth.toString(),
        monthLabel = "T${zonedDateTime.monthValue}",
        statusText = stringResource(
            if (isHappening) R.string.home_event_happening else R.string.home_event_upcoming,
        ),
        statusTone = if (isHappening) BadgeTone.Danger else BadgeTone.Info,
        pointsText = if (event.points > 0) stringResource(R.string.home_event_points, event.points) else null,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isRegistered) {
                    UthStatusBadge(
                        text = stringResource(R.string.home_event_registered),
                        tone = BadgeTone.Success,
                    )
                } else {
                    val slotText = if (event.capacity > 0) {
                        val remaining = (event.capacity - event.registeredCount).coerceAtLeast(0)
                        stringResource(R.string.home_event_slots, remaining, event.capacity)
                    } else {
                        stringResource(R.string.home_event_unlimited)
                    }
                    Text(
                        text = slotText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        },
        onClick = onOpen,
        modifier = modifier,
    )
}

/** Trạng thái rỗng nhỏ gọn khi chưa có sự kiện theo bộ lọc. */
@Composable
private fun HomeEventsEmpty(modifier: Modifier = Modifier) {
    UthCard(
        modifier = modifier,
        contentPadding = true,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(UthDimens.Size.Avatar),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_events_empty_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.home_events_empty_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Tiêu đề bảng tin + badge số mới + nút "Bộ lọc" (chạm 48dp, hình 32dp theo mục 4.4). */
@Composable
private fun HomeFeedHeader(
    unreadCount: Int,
    onOpenFilter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.home_feed_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.primary,
                )
                if (unreadCount > 0) {
                    Spacer(Modifier.width(UthDimens.Spacing.Sm))
                    UthStatusBadge(
                        text = stringResource(R.string.home_new_count, unreadCount),
                        tone = BadgeTone.Accent,
                        icon = null,
                    )
                }
            }
            Text(
                text = stringResource(R.string.home_feed_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = UthTheme.extendedColors.textSecondary,
            )
        }
        Spacer(Modifier.width(UthDimens.Spacing.Sm))
        HomeFilterButton(onClick = onOpenFilter)
    }
}

/** Nút lọc dùng OutlinedButton Material 3 với nhãn rõ ràng và kích thước từ Design System. */
@Composable
private fun HomeFilterButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
        contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Sm),
    ) {
        Icon(Icons.Filled.Menu, contentDescription = null, modifier = Modifier.size(UthDimens.Size.IconBadge))
        Spacer(Modifier.width(UthDimens.Spacing.Xs))
        Text(stringResource(R.string.home_filter), style = MaterialTheme.typography.labelMedium)
    }
}

/**
 * Dải chip lọc kèm số lượng mỗi nhóm. Chip đang chọn theo mục 4.4: nền `PrimaryContainer`,
 * chữ `primary` và **icon ✓ bắt buộc** để trạng thái không chỉ dựa vào màu.
 *
 * Bo góc `shapes.small` (8dp) theo mockup thiết kế; mục 4.4 ghi `Sm` (4dp) — lệch này do
 * yêu cầu thị giác, đã ghi lại để review đối chiếu.
 */
@Composable
private fun HomeCategoryChips(
    counts: Map<AnnouncementCategory, Int>,
    total: Int,
    selected: AnnouncementCategory?,
    onSelect: (AnnouncementCategory?) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        item(key = CATEGORY_ALL_KEY) {
            HomeCategoryChip(
                label = stringResource(R.string.home_category_all),
                count = total,
                selected = selected == null,
                onClick = { onSelect(null) },
            )
        }
        items(items = AnnouncementCategory.entries, key = { it.name }) { category ->
            HomeCategoryChip(
                label = stringResource(category.labelRes()),
                count = counts[category] ?: 0,
                selected = selected == category,
                onClick = { onSelect(category) },
            )
        }
    }
}

@Composable
private fun HomeCategoryChip(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
        shape = MaterialTheme.shapes.small,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.primaryContainer,
            selectedLabelColor = colors.primary,
            selectedLeadingIconColor = colors.primary,
        ),
        label = {
            Text(
                text = stringResource(R.string.home_chip_count, label, count),
                style = MaterialTheme.typography.labelMedium,
            )
        },
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconBadge),
                )
            }
        } else {
            null
        },
    )
}

/**
 * Bảng tin trong **một** card, phân tách bằng divider `UthDimens.Size.Stroke`
 * màu `outlineVariant` (mục 3.3). Divider thụt vào bằng mép trái của chữ
 * để mắt đọc theo một đường thẳng.
 */
@Composable
private fun AnnouncementList(
    announcements: List<Announcement>,
    onOpen: (Announcement) -> Unit,
    modifier: Modifier = Modifier,
) {
    UthCard(modifier = modifier, contentPadding = false) {
        announcements.forEachIndexed { index, announcement ->
            AnnouncementRow(announcement = announcement, onClick = { onOpen(announcement) })
            if (index != announcements.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(
                        start = UthDimens.Spacing.Lg + UthDimens.Size.Thumbnail + UthDimens.Spacing.Md,
                        end = UthDimens.Spacing.Lg,
                    ),
                    thickness = UthDimens.Size.Stroke,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
        }
    }
}

/**
 * Một dòng bảng tin: ảnh nhỏ + tag nhóm + tiêu đề + tóm tắt + nguồn.
 *
 * Nhãn nhóm là **tag chữ** (nền `PrimaryContainer`, bo `extraSmall` — mục 4.3) chứ không
 * phải badge trạng thái: nhóm là phân loại, không phải trạng thái.
 */
@Composable
private fun AnnouncementRow(
    announcement: Announcement,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val secondary = UthTheme.extendedColors.textSecondary

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(UthDimens.Spacing.Lg),
    ) {
        if (announcement.imageUrl.isNullOrBlank()) {
            AnnouncementThumbnail(category = announcement.category)
        } else {
            AsyncImage(
                model = announcement.imageUrl,
                contentDescription = announcement.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(UthDimens.Size.AvatarLarge).clip(MaterialTheme.shapes.small),
            )
        }
        Spacer(Modifier.width(UthDimens.Spacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnnouncementCategoryTag(
                    category = announcement.category,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (announcement.isUnread) {
                    Spacer(Modifier.width(UthDimens.Spacing.Sm))
                    UthStatusBadge(
                        text = stringResource(R.string.home_badge_new),
                        tone = BadgeTone.Accent,
                        icon = null,
                    )
                }
            }
            Spacer(Modifier.height(UthDimens.Spacing.Xs))
            Text(
                text = announcement.title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (announcement.summary != null) {
                Text(
                    text = announcement.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(UthDimens.Spacing.Xs))
            AnnouncementMeta(
                publisher = announcement.publisher,
                trailing = announcement.source
                    ?: FEED_DATE_FORMATTER.format(announcement.publishedAt),
            )
        }
    }
}

/** Tag phân loại: chữ in hoa, nền `PrimaryContainer` — cặp màu đạt tương phản ở mục 1.4. */
@Composable
private fun AnnouncementCategoryTag(
    category: AnnouncementCategory,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Text(
        text = stringResource(category.labelRes()).uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = if (category == AnnouncementCategory.YOUTH_UNION) {
            colors.onSecondaryContainer
        } else {
            colors.primary
        },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(
                if (category == AnnouncementCategory.YOUTH_UNION) {
                    colors.secondaryContainer
                } else {
                    colors.primaryContainer
                },
            )
            .padding(horizontal = UthDimens.Spacing.Sm, vertical = UthDimens.Spacing.Xxs),
    )
}

/**
 * Ảnh thu nhỏ cỡ `UthDimens.Size.Thumbnail`; chưa có ảnh thật nên dùng nền tint
 * và icon nhóm (mục 3.3).
 */
@Composable
private fun AnnouncementThumbnail(
    category: AnnouncementCategory,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = modifier
            .size(UthDimens.Size.Thumbnail)
            .clip(MaterialTheme.shapes.small)
            .background(
                if (category == AnnouncementCategory.YOUTH_UNION) {
                    colors.secondaryContainer
                } else {
                    colors.primaryContainer
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = category.icon(),
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(UthDimens.Size.Icon),
        )
    }
}

/**
 * Dòng nguồn: đơn vị (nhấn) • nơi đăng hoặc ngày đăng.
 * Một màu phụ duy nhất để không nhiễu.
 */
@Composable
private fun AnnouncementMeta(
    publisher: String,
    trailing: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val secondary = UthTheme.extendedColors.textSecondary

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = publisher,
            style = MaterialTheme.typography.labelSmall,
            color = colors.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Text(
            text = stringResource(R.string.common_meta_separator),
            style = MaterialTheme.typography.labelSmall,
            color = secondary,
            modifier = Modifier.padding(horizontal = UthDimens.Spacing.Xs),
        )
        Text(
            text = trailing,
            style = MaterialTheme.typography.labelSmall,
            color = secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Chân bảng tin: số thông báo đang hiện + lối vào kho lưu trữ (một CTA duy nhất). */
@Composable
private fun HomeFooter(
    total: Int,
    onOpenArchive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    UthCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = pluralStringResource(R.plurals.home_feed_count, total, total),
                style = MaterialTheme.typography.bodySmall,
                color = UthTheme.extendedColors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier
                    .height(UthDimens.Size.MinTouchTarget)
                    .clickable(role = Role.Button, onClick = onOpenArchive)
                    .padding(start = UthDimens.Spacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.home_archive),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(UthDimens.Size.IconBadge),
                )
            }
        }
    }
}

/**
 * Skeleton theo mục 4.2: khối `SurfaceSubtle` đúng kích thước nội dung thật (ảnh bìa +
 * 3 dòng tin) để layout không nhảy khi dữ liệu về, cộng shimmer `Motion.ShimmerMillis`.
 * Nhịp shimmer do cha giữ để mọi khối sáng cùng lúc thay vì lệch pha. Nhãn cho TalkBack
 * để cả khối không thành một vùng vô nghĩa.
 */
@Composable
private fun HomeLoading(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.home_loading)
    val shimmerProgress = rememberUthSkeletonProgress()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = label }
            .padding(
                start = UthDimens.Spacing.Xl,
                end = UthDimens.Spacing.Xl,
                top = UthDimens.Spacing.Xl,
                bottom = UthDimens.Spacing.Xl,
            ),
    ) {
        UthSkeletonBlock(
            progress = shimmerProgress,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(UthDimens.Layout.CoverAspectRatio),
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xl))
        // Shimmer cho Khối Sự kiện
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UthSkeletonBlock(
                progress = shimmerProgress,
                modifier = Modifier
                    .fillMaxWidth(UthDimens.Layout.HomeSkeletonMetadataFraction)
                    .height(UthDimens.Spacing.Lg),
            )
            UthSkeletonBlock(
                progress = shimmerProgress,
                modifier = Modifier
                    .fillMaxWidth(UthDimens.Layout.HomeSkeletonMetadataFraction)
                    .height(UthDimens.Spacing.Md),
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            repeat(2) {
                UthSkeletonBlock(
                    progress = shimmerProgress,
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(UthDimens.Layout.CoverAspectRatio),
                )
            }
        }
        Spacer(Modifier.height(UthDimens.Spacing.Xl))
        repeat(UthDimens.Layout.HomeSkeletonRowCount) { index ->
            if (index > 0) Spacer(Modifier.height(UthDimens.Spacing.Lg))
            Row(modifier = Modifier.fillMaxWidth()) {
                UthSkeletonBlock(
                    progress = shimmerProgress,
                    modifier = Modifier.size(UthDimens.Size.Thumbnail),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Md))
                Column(modifier = Modifier.weight(1f)) {
                    UthSkeletonBlock(
                        progress = shimmerProgress,
                        modifier = Modifier
                            .fillMaxWidth(UthDimens.Layout.HomeSkeletonTitleFraction)
                            .height(UthDimens.Spacing.Md),
                    )
                    Spacer(Modifier.height(UthDimens.Spacing.Sm))
                    UthSkeletonBlock(
                        progress = shimmerProgress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(UthDimens.Spacing.Md),
                    )
                    Spacer(Modifier.height(UthDimens.Spacing.Sm))
                    UthSkeletonBlock(
                        progress = shimmerProgress,
                        modifier = Modifier
                            .fillMaxWidth(UthDimens.Layout.HomeSkeletonMetadataFraction)
                            .height(UthDimens.Spacing.Sm),
                    )
                }
            }
        }
    }
}

/** enum → chuỗi đặt ở UI: ViewModel không được cầm `@StringRes`. */
@Composable
private fun HomeError(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    UthEmptyState(
        title = stringResource(R.string.home_error_title),
        body = stringResource(R.string.home_error_body),
        icon = Icons.Filled.Warning,
        actionLabel = stringResource(R.string.common_retry),
        onAction = onRetry,
        modifier = modifier,
    )
}

@Composable
private fun HomeEmpty(modifier: Modifier = Modifier) {
    UthEmptyState(
        title = stringResource(R.string.home_empty_title),
        body = stringResource(R.string.home_empty_body),
        icon = Icons.Filled.Notifications,
        modifier = modifier,
    )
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
