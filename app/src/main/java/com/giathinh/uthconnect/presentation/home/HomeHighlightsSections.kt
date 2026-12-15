package com.giathinh.uthconnect.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.AnnouncementCategory
import com.giathinh.uthconnect.domain.model.HomeBanner
import java.time.LocalDateTime
import kotlin.math.abs

/**
 * Section "Tiêu điểm chỉ đạo": tiêu đề + bộ đếm trang, carousel snap ngang và chấm trang.
 *
 * Cả ba phần **dùng chung một** `LazyListState` nên bộ đếm luôn khớp thẻ đang xem — tách
 * chúng thành hai item của `LazyColumn` sẽ không chia sẻ được state (state cuộn là state UI,
 * không thuộc [HomeUiState]).
 */
@Composable
internal fun HomeHighlightsSection(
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
internal fun HomeHighlightHeader(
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
internal fun HomeBannerCarousel(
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
internal fun HomePageIndicator(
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
internal fun HomeBannerCard(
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
internal fun HomeBannerCover(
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
internal fun HomeBannerAction(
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
