package com.giathinh.uthconnect.presentation.home

import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthPillTab
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.Announcement
import com.giathinh.uthconnect.domain.model.AnnouncementCategory
import java.time.format.DateTimeFormatter

/** Tiêu đề bảng tin và lối vào danh sách thông báo chung. */
@Composable
internal fun HomeFeedHeader(
    unreadCount: Int,
    onOpenArchive: () -> Unit,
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
        TextButton(onClick = onOpenArchive) {
            Text(stringResource(R.string.home_archive))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/**
 * Dải Pill Tab lọc nhóm tràn mép (edge-to-edge scrolling qua `contentPadding`).
 * Dùng [UthPillTab] chuẩn `36.dp` hiển thị + `48.dp` vùng chạm (`docs/Design-system.md` mục 4.4).
 */
@Composable
internal fun HomeCategoryChips(
    selected: AnnouncementCategory?,
    onSelect: (AnnouncementCategory?) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Xl),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        item(key = CATEGORY_ALL_KEY) {
            UthPillTab(
                label = stringResource(R.string.home_category_all),
                selected = selected == null,
                onClick = { onSelect(null) },
            )
        }
        items(items = AnnouncementCategory.entries, key = { it.name }) { category ->
            UthPillTab(
                label = stringResource(category.labelRes()),
                selected = selected == category,
                onClick = { onSelect(category) },
            )
        }
    }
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
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(UthDimens.Size.Thumbnail).clip(MaterialTheme.shapes.small),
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
                maxLines = 2,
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
        if (announcement.isPinned) {
            Spacer(Modifier.width(UthDimens.Spacing.Sm))
            AnnouncementPinBadge()
        }
    }
}

@Composable
private fun AnnouncementPinBadge() {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        shape = CircleShape,
        shadowElevation = UthDimens.Elevation.CardShadow,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_announcement_pin),
            contentDescription = stringResource(R.string.announcement_pinned),
            modifier = Modifier.padding(UthDimens.Spacing.Xs).size(UthDimens.Size.IconInline).rotate(30f),
        )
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
