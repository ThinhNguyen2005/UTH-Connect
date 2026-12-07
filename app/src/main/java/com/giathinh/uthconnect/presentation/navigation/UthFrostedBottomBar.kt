package com.giathinh.uthconnect.presentation.navigation

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme

private const val TAB_SELECTED_SCALE = 1.08f
private const val TAB_DEFAULT_SCALE = 1.0f
private const val TAB_PRESSED_SCALE = 0.92f
private const val INDICATOR_TRANSITION_MS = 220
private const val SHEEN_STOP = 0.45f

/**
 * Thanh điều hướng đáy phong cách **Frosted Glass Dock** (Kiểu 4):
 * - Viên nang nổi bo tròn (`28.dp`), dùng `BlurEffect` GPU (`28.dp`) làm mờ trực tiếp
 *   nội dung cuộn phía sau từ [backdropLayer].
 * - Bề mặt kính bán trong suốt có vệt phản chiếu sáng phía trên + viền sáng `1.25.dp`.
 * - 4 tab hai bên căn giữa hoàn toàn theo cả chiều ngang lẫn dọc bên trong viên thuốc
 *   đồng tâm khi được chọn, thẳng hàng nhãn dưới với nút Quét QR squircle ở giữa.
 */
@Composable
fun UthFrostedBottomBar(
    selected: UthDestination?,
    onSelect: (UthDestination) -> Unit,
    backdropLayer: GraphicsLayer,
    isBackdropReady: Boolean,
    rootWindowOffset: () -> Offset,
    modifier: Modifier = Modifier,
) {
    val largeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
    if (largeText) {
        LargeTextBottomBar(
            selected = selected,
            onSelect = onSelect,
            modifier = modifier,
        )
    } else {
        FrostedGlassDock(
            selected = selected,
            onSelect = onSelect,
            backdropLayer = backdropLayer,
            isBackdropReady = isBackdropReady,
            rootWindowOffset = rootWindowOffset,
            modifier = modifier,
        )
    }
}

@Composable
private fun FrostedGlassDock(
    selected: UthDestination?,
    onSelect: (UthDestination) -> Unit,
    backdropLayer: GraphicsLayer,
    isBackdropReady: Boolean,
    rootWindowOffset: () -> Offset,
    modifier: Modifier = Modifier,
) {
    val isLight = UthTheme.extendedColors.isLight
    val isInspection = LocalInspectionMode.current
    val glassShape = UthDimens.Radius.BottomBarGlassShape
    val shadowColor = if (isLight) {
        MaterialTheme.colorScheme.primary.copy(alpha = UthDimens.Opacity.GlassShadowLight)
    } else {
        Color.Black.copy(alpha = UthDimens.Opacity.GlassShadowDark)
    }
    val frostBrush = if (isLight) {
        Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surface.copy(alpha = UthDimens.Opacity.GlassLightTop),
                MaterialTheme.colorScheme.surface.copy(alpha = UthDimens.Opacity.GlassLightBottom),
            ),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surface.copy(alpha = UthDimens.Opacity.GlassDarkTop),
                MaterialTheme.colorScheme.background.copy(alpha = UthDimens.Opacity.GlassDarkBottom),
            ),
        )
    }
    val tintColor = if (isLight) {
        MaterialTheme.colorScheme.primary.copy(alpha = UthDimens.Opacity.GlassLightTint)
    } else {
        Color.Transparent
    }
    val sheenTopColor = if (isLight) {
        Color.White.copy(alpha = UthDimens.Opacity.GlassLightSheenTop)
    } else {
        Color.White.copy(alpha = UthDimens.Opacity.GlassDarkSheenTop)
    }
    val sheenBrush = Brush.verticalGradient(
        0f to sheenTopColor,
        SHEEN_STOP to Color.Transparent,
    )
    val rimBrush = if (isLight) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = UthDimens.Opacity.GlassLightRimTop),
                MaterialTheme.colorScheme.outline.copy(alpha = UthDimens.Opacity.GlassLightRimBottom),
            ),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = UthDimens.Opacity.GlassDarkRimTop),
                Color.White.copy(alpha = UthDimens.Opacity.GlassDarkRimBottom),
            ),
        )
    }

    var glassOffsetInRoot by remember { mutableStateOf(Offset.Zero) }
    val blurredGlassLayer = rememberGraphicsLayer()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = UthDimens.Size.BottomBarGlassBottomMargin),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = UthDimens.Size.BottomBarGlassQrProtrusion,
                    start = UthDimens.Spacing.Md,
                    end = UthDimens.Spacing.Md,
                )
                .height(UthDimens.Size.BottomBarGlassHeight)
                .onGloballyPositioned { coords ->
                    glassOffsetInRoot = coords.positionInWindow() - rootWindowOffset()
                }
                .shadow(
                    elevation = UthDimens.Elevation.BottomBarGlass,
                    shape = glassShape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor,
                )
                .clip(glassShape),
        ) {
            // Lớp 1: làm mờ GPU trực tiếp nội dung cuộn phía sau viên nang kính.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        if (isBackdropReady && backdropLayer.size.width > 0 && backdropLayer.size.height > 0) {
                            val blurPx = UthDimens.Size.BottomBarGlassBlurRadius.toPx()
                            blurredGlassLayer.clip = true
                            blurredGlassLayer.renderEffect =
                                if (!isInspection && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    BlurEffect(blurPx, blurPx, TileMode.Clamp)
                                } else {
                                    null
                                }
                            blurredGlassLayer.record {
                                translate(
                                    left = -glassOffsetInRoot.x,
                                    top = -glassOffsetInRoot.y,
                                ) {
                                    drawLayer(backdropLayer)
                                }
                            }
                            drawLayer(blurredGlassLayer)
                        }
                    },
            )

            // Lớp 2: nền kính sương bán trong suốt, vệt phản quang đỉnh và viền sáng kính.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(frostBrush)
                    .background(tintColor)
                    .background(sheenBrush)
                    .border(
                        width = UthDimens.Size.BottomBarGlassBorder,
                        brush = rimBrush,
                        shape = glassShape,
                    ),
            )

            // Lớp 3: hàng 5 ô điều hướng sắc nét nằm hoàn toàn ngoài RenderEffect blur.
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = UthDimens.Spacing.Xs)
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UthDestination.entries.forEach { destination ->
                    if (destination == UthDestination.SCANNER) {
                        Spacer(modifier = Modifier.weight(1f))
                    } else {
                        FrostedNavTabItem(
                            destination = destination,
                            selected = destination == selected,
                            isLight = isLight,
                            onClick = { onSelect(destination) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }

        FloatingQrScannerButton(
            label = stringResource(UthDestination.SCANNER.labelRes),
            onClick = { onSelect(UthDestination.SCANNER) },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun FrostedNavTabItem(
    destination: UthDestination,
    selected: Boolean,
    isLight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    val iconScale by animateFloatAsState(
        targetValue = when {
            isPressed -> TAB_PRESSED_SCALE
            selected -> TAB_SELECTED_SCALE
            else -> TAB_DEFAULT_SCALE
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "FrostedNavIconScale",
    )

    val activeFraction by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = INDICATOR_TRANSITION_MS),
        label = "FrostedNavActiveFraction",
    )

    val activePillAlpha = if (isLight) {
        UthDimens.Opacity.GlassActivePillLight
    } else {
        UthDimens.Opacity.GlassActivePillDark
    }
    val activePillRimAlpha = if (isLight) {
        UthDimens.Opacity.GlassActivePillRimLight
    } else {
        UthDimens.Opacity.GlassActivePillRimDark
    }
    val pillColor = MaterialTheme.colorScheme.primary.copy(alpha = activePillAlpha * activeFraction)
    val pillBorderColor = Color.White.copy(alpha = activePillRimAlpha * activeFraction)
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val iconRes = if (selected) destination.filledIconRes else destination.outlinedIconRes

    Box(
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Thấu kính thủy tinh đồng tâm (28dp - 6dp = 22dp) bao gọn tab đang chọn.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(UthDimens.Size.BottomBarActivePillInset)
                .clip(UthDimens.Radius.BottomBarActivePillShape)
                .background(pillColor)
                .border(
                    width = UthDimens.Size.Stroke,
                    color = pillBorderColor,
                    shape = UthDimens.Radius.BottomBarActivePillShape,
                ),
        )

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null, // Hàng tab đã cung cấp nhãn văn bản và Role.Tab cho TalkBack.
                tint = contentColor,
                modifier = Modifier
                    .size(UthDimens.Size.Icon)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
            )
            Spacer(modifier = Modifier.height(UthDimens.Spacing.Xs))
            Text(
                text = stringResource(destination.labelRes),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LargeTextBottomBar(
    selected: UthDestination?,
    onSelect: (UthDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val destinations = UthDestination.entries
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
    )
    val scrollState = rememberScrollState()

    NavigationBar(
        modifier = modifier
            .horizontalScroll(scrollState)
            .width(UthDimens.Layout.LargeTextNavigationItemWidth * destinations.size),
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = UthDimens.Opacity.GlassLightBottom),
        tonalElevation = UthDimens.Elevation.BottomBar,
    ) {
        destinations.forEach { destination ->
            val isSelected = destination == selected
            val isScanner = destination == UthDestination.SCANNER
            val interactionSource = remember { MutableInteractionSource() }
            NavigationBarItem(
                selected = isSelected,
                onClick = { onSelect(destination) },
                interactionSource = interactionSource,
                icon = {
                    if (isScanner) {
                        AnimatedQrScannerIcon(interactionSource = interactionSource)
                    } else {
                        Icon(
                            painter = painterResource(
                                if (isSelected) destination.filledIconRes else destination.outlinedIconRes,
                            ),
                            contentDescription = null, // NavigationBarItem đã có label cho TalkBack.
                        )
                    }
                },
                label = { Text(stringResource(destination.labelRes)) },
                colors = itemColors,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
internal fun UthFrostedBottomBarPreview() {
    Column {
        UthPreview(darkTheme = false) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.primary.copy(
                            alpha = UthDimens.Opacity.AuthInfoBannerBorder,
                        ),
                    ),
            ) {
                UthFrostedBottomBar(
                    selected = UthDestination.HOME,
                    onSelect = {},
                    backdropLayer = rememberGraphicsLayer(),
                    isBackdropReady = false,
                    rootWindowOffset = { Offset.Zero },
                )
            }
        }
        UthPreview(darkTheme = true) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                UthFrostedBottomBar(
                    selected = UthDestination.UTILITIES,
                    onSelect = {},
                    backdropLayer = rememberGraphicsLayer(),
                    isBackdropReady = false,
                    rootWindowOffset = { Offset.Zero },
                )
            }
        }
    }
}
