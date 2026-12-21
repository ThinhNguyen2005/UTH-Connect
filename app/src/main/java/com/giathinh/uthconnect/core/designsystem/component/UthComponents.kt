package com.giathinh.uthconnect.core.designsystem.component

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.view.WindowCompat
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme

/**
 * Bóng đổ mềm chuẩn Material 3 Elevated Card: không viền, đổ bóng khuếch tán nhẹ màu Teal mực
 * ở Light Mode và bóng tối dịu ở Dark Mode để tách khối tự nhiên trên nền Cool Mist / Deep Night.
 */
@Composable
fun Modifier.uthCardShadow(shape: Shape): Modifier {
    val ext = UthTheme.extendedColors
    val elevation = if (ext.isLight) UthDimens.Elevation.CardShadow else UthDimens.Elevation.CardShadowDark
    val shadowColor = if (ext.isLight) {
        ext.brandInk.copy(alpha = UthDimens.Opacity.CardShadowLight)
    } else {
        Color.Black.copy(alpha = UthDimens.Opacity.CardShadowDark)
    }
    return shadow(
        elevation = elevation,
        shape = shape,
        ambientColor = shadowColor,
        spotColor = shadowColor,
    )
}

/**
 * Card chuẩn theo `docs/Design-system.md` mục 4.2: nền `surface`, bo 16dp,
 * không viền, tách lớp bằng bóng mềm [uthCardShadow] và padding trong 16dp.
 */
@Composable
fun UthCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    contentPadding: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val cardModifier = modifier.uthCardShadow(shape)
    val elevation = CardDefaults.cardElevation(defaultElevation = UthDimens.Elevation.None)
    val colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surface,
        disabledContainerColor = UthTheme.extendedColors.surfaceSubtle,
    )
    val cardContent: @Composable ColumnScope.() -> Unit = {
        Column(
            modifier = if (contentPadding) Modifier.padding(UthDimens.Spacing.Lg) else Modifier,
            content = content,
        )
    }

    if (onClick == null) {
        Card(
            modifier = cardModifier,
            shape = shape,
            elevation = elevation,
            colors = colors,
            content = cardContent,
        )
    } else {
        Card(
            onClick = onClick,
            enabled = enabled,
            modifier = cardModifier,
            shape = shape,
            elevation = elevation,
            colors = colors,
            content = cardContent,
        )
    }
}

/** Header của một nhóm nội dung: 14sp/600 + 40dp phía trước. */
@Composable
fun UthSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = UthDimens.Spacing.Section, bottom = UthDimens.Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}

/**
 * Nút chính cao 48dp, bo 8dp — `docs/Design-system.md` mục 4.1.
 * `loading = true` giữ nhãn, thông báo trạng thái và chặn chạm (chống double-submit).
 */
@Composable
fun UthPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    respectReducedMotion: Boolean = false,
) {
    val loadingDescription = stringResource(R.string.common_loading)
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.heightIn(min = UthDimens.Size.ButtonHeight).semantics {
            if (loading) stateDescription = loadingDescription
        },
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        if (loading) {
            val progressModifier = Modifier.size(UthDimens.Size.ProgressInline).clearAndSetSemantics { }
            if (respectReducedMotion && !ValueAnimator.areAnimatorsEnabled()) {
                Box(progressModifier, contentAlignment = Alignment.Center) {
                    Text("…", style = MaterialTheme.typography.labelSmall)
                }
            } else {
                CircularProgressIndicator(
                    modifier = progressModifier,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    strokeWidth = UthDimens.Size.ProgressInlineStroke,
                )
            }
            Spacer(Modifier.width(UthDimens.Spacing.Sm))
            Text(text = text.uppercase(), style = MaterialTheme.typography.labelLarge)
        } else {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(UthDimens.Size.IconInline))
                Spacer(Modifier.width(UthDimens.Spacing.Sm))
            }
            Text(text = text.uppercase(), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * Màu chuẩn cho `FilledTonalButton` theo tông Teal (`primaryContainer` / `onPrimaryContainer`)
 * thay vì mặc định Material 3 (`secondaryContainer` vốn là màu vàng nhấn).
 */
@Composable
fun uthTonalButtonColors() = ButtonDefaults.filledTonalButtonColors(
    containerColor = MaterialTheme.colorScheme.primaryContainer,
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
)

/**
 * Trạng thái rỗng / lỗi tải. Luôn kèm đúng một CTA khi người dùng còn lối thoát
 * (không dùng toast cho lỗi chặn luồng).
 */
@Composable
fun UthEmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    actionIcon: ImageVector = Icons.Filled.Refresh,
    onAction: (() -> Unit)? = null,
) {
    val extended = UthTheme.extendedColors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(UthDimens.Spacing.Xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = extended.textTertiary,
                    modifier = Modifier.size(UthDimens.Size.AvatarLarge),
                )
            }
            Spacer(Modifier.height(UthDimens.Spacing.Lg))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = extended.textSecondary,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(UthDimens.Spacing.Xl))
            UthPrimaryButton(
                text = actionLabel,
                onClick = onAction,
                leadingIcon = actionIcon,
            )
        }
    }
}

/**
 * TopBar thương hiệu UTH dùng chung cho các màn chi tiết và chợ cộng đồng:
 * nền Navy (`primary`), vòng tròn ambient bị cắt gọn trong khung (`.clipToBounds()`),
 * tự padding thanh trạng thái và đảm bảo icon status bar sáng trên nền tối.
 */
@Composable
fun UthBrandTopBar(
    title: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleStyle: TextStyle = MaterialTheme.typography.labelSmall,
    leadingBrand: @Composable () -> Unit = { UthBrandMark() },
    trailingAction: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(view) {
            val window = view.context.findActivity()?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            val previousLightStatusBars = controller?.isAppearanceLightStatusBars
            controller?.isAppearanceLightStatusBars = false
            onDispose {
                if (previousLightStatusBars != null) {
                    controller.isAppearanceLightStatusBars = previousLightStatusBars
                }
            }
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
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
            .statusBarsPadding()
            .padding(
                start = UthDimens.Spacing.Sm,
                end = UthDimens.Spacing.Lg,
                top = UthDimens.Spacing.Sm,
                bottom = UthDimens.Spacing.Sm,
            ),
    ) {
        IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.nav_back),
                tint = colors.onPrimary,
            )
        }
        Spacer(Modifier.width(UthDimens.Spacing.Sm))
        leadingBrand()
        Spacer(Modifier.width(UthDimens.Spacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = subtitleStyle,
                    color = colors.onPrimary.copy(alpha = UthDimens.Opacity.HeaderMetadata),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingAction != null) {
            trailingAction()
        }
    }
}

/**
 * Top bar tối giản theo Material 3 Expressive: nền `background` đồng màu với màn hình,
 * nút quay lại chuẩn >= 48dp, tiêu đề `titleLarge` và status bar icons tự đồng bộ sáng/tối.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UthMinimalTopBar(
    title: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigationEnabled: Boolean = true,
    trailingAction: (@Composable RowScope.() -> Unit)? = null,
) {
    val isLight = UthTheme.extendedColors.isLight
    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(view, isLight) {
            val window = view.context.findActivity()?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            val previousAppearance = controller?.isAppearanceLightStatusBars
            controller?.isAppearanceLightStatusBars = isLight
            onDispose {
                if (previousAppearance != null) {
                    controller.isAppearanceLightStatusBars = previousAppearance
                }
            }
        }
    }

    TopAppBar(
        modifier = modifier,
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        navigationIcon = {
            IconButton(
                onClick = onNavigateBack,
                enabled = navigationEnabled,
                modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.nav_back),
                    tint = if (navigationEnabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        UthTheme.extendedColors.textTertiary
                    },
                )
            }
        },
        actions = {
            if (trailingAction != null) {
                trailingAction()
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

/**
 * Hàng trong nhóm danh sách phân đoạn kiểu Material 3 Expressive trên nền `surface`:
 * đầu/cuối bo lớn (`Radius.Lg`), góc trong bo nhẹ (`Radius.Sm`), xếp cách nhau `Spacing.Xxs` (`2.dp`).
 */
// shortcut: Material 3 1.4.0 hides SegmentedListItem; migrate when Compose BOM ships stable 1.5+.
@Composable
fun UthSegmentedListItem(
    index: Int,
    count: Int,
    headlineContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    supportingContent: (@Composable () -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val outer = UthDimens.Radius.Lg
    val inner = UthDimens.Radius.Sm
    val shape = when {
        count <= 1 -> RoundedCornerShape(outer)

        index == 0 -> RoundedCornerShape(
            topStart = outer,
            topEnd = outer,
            bottomStart = inner,
            bottomEnd = inner,
        )

        index == count - 1 -> RoundedCornerShape(
            topStart = inner,
            topEnd = inner,
            bottomStart = outer,
            bottomEnd = outer,
        )

        else -> RoundedCornerShape(inner)
    }
    val itemBody: @Composable () -> Unit = {
        ListItem(
            headlineContent = headlineContent,
            supportingContent = supportingContent,
            leadingContent = leadingContent,
            trailingContent = trailingContent,
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
            content = itemBody,
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
            content = itemBody,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
