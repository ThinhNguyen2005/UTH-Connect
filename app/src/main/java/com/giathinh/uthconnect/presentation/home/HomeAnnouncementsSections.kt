package com.giathinh.uthconnect.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.Announcement
import com.giathinh.uthconnect.domain.model.AnnouncementCategory

/** Tiêu đề bảng tin + badge số mới + nút "Bộ lọc" (chạm 48dp, hình 32dp theo mục 4.4). */
@Composable
internal fun HomeFeedHeader(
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
internal fun HomeFilterButton(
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
internal fun HomeCategoryChips(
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
internal fun HomeCategoryChip(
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
internal fun AnnouncementList(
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
internal fun AnnouncementRow(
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
internal fun AnnouncementCategoryTag(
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
internal fun AnnouncementThumbnail(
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
internal fun AnnouncementMeta(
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
internal fun HomeFooter(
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
