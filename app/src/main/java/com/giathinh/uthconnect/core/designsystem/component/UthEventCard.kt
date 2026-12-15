package com.giathinh.uthconnect.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens

/**
 * Thẻ sự kiện dùng chung cho Trang chủ và tab Sự kiện.
 *
 * Chỉ nhận dữ liệu nguyên thuỷ (chuỗi đã dịch) để `core` không phụ thuộc `domain`;
 * nút hành động theo vai trò được truyền qua slot [footer].
 */
@Composable
fun UthEventCard(
    title: String,
    orgName: String,
    dateText: String,
    locationText: String,
    coverUrl: String?,
    dayOfMonth: String,
    monthLabel: String,
    statusText: String,
    statusTone: BadgeTone,
    pointsText: String?,
    footer: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    UthCard(
        onClick = onClick,
        contentPadding = false,
        modifier = modifier.semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = title
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(UthDimens.Size.EventCover)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.primaryContainer,
                            ),
                        ),
                    ),
            ) {
                if (!coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = UthDimens.Elevation.Card,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(UthDimens.Spacing.Md),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(
                            horizontal = UthDimens.Spacing.Sm,
                            vertical = UthDimens.Spacing.Xs,
                        ),
                    ) {
                        Text(
                            text = monthLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = dayOfMonth,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(UthDimens.Spacing.Md),
                ) {
                    UthStatusBadge(text = statusText, tone = statusTone, icon = null)
                    if (!pointsText.isNullOrBlank()) {
                        UthStatusBadge(text = pointsText, tone = BadgeTone.Warning, icon = null)
                    }
                }
            }

            UthEventCardBody {
                if (orgName.isNotBlank()) {
                    Text(
                        text = orgName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    minLines = 2,
                )

                Spacer(Modifier.height(UthDimens.Spacing.Xs))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                ) {
                    Icon(
                        imageVector = Icons.Default.DateRange,
                        contentDescription = null,
                        modifier = Modifier.size(UthDimens.Size.IconBadge),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }

                if (locationText.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(UthDimens.Size.IconBadge),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = locationText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = UthDimens.Spacing.Xs),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )

                footer()
            }
        }
    }
}

@Composable
private fun UthEventCardBody(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(UthDimens.Spacing.Md),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        content = content,
    )
}

@Composable
internal fun UthEventCardSkeleton(progress: State<Float>?) {
    val typography = MaterialTheme.typography
    UthCard(modifier = Modifier.fillMaxWidth(), contentPadding = false) {
        UthSkeletonBlock(progress, Modifier.fillMaxWidth().height(UthDimens.Size.EventCover))
        UthEventCardBody {
            UthSkeletonText(progress, typography.labelSmall, Modifier.fillMaxWidth(0.45f))
            UthSkeletonText(progress, typography.titleSmall, Modifier.fillMaxWidth(), lines = 2)
            Spacer(Modifier.height(UthDimens.Spacing.Xs))
            UthSkeletonText(progress, typography.bodySmall, Modifier.fillMaxWidth(0.65f))
            UthSkeletonText(progress, typography.bodySmall, Modifier.fillMaxWidth(0.55f))
        }
    }
}
