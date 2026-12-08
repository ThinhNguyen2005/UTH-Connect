package com.giathinh.uthconnect.presentation.navigation

import android.os.Build
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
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
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import kotlinx.coroutines.launch

private const val TAB_DEFAULT_SCALE = 1.0f
private const val TAB_PRESSED_SCALE = 0.94f
private const val PILL_HOVER_SCALE = 1.08f
private const val SLOT_CENTER_FRACTION = 0.5f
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
    val colors = MaterialTheme.colorScheme
    val glassShape = UthDimens.Radius.BottomBarGlassShape
    val shadowColor = if (isLight) {
        colors.primary.copy(alpha = UthDimens.Opacity.GlassShadowLight)
    } else {
        Color.Black.copy(alpha = UthDimens.Opacity.GlassShadowDark)
    }
    val frostBrush = remember(isLight, colors.surface, colors.background) {
        if (isLight) {
            Brush.verticalGradient(
                colors = listOf(
                    colors.surface.copy(alpha = UthDimens.Opacity.GlassLightTop),
                    colors.surface.copy(alpha = UthDimens.Opacity.GlassLightBottom),
                ),
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    colors.surface.copy(alpha = UthDimens.Opacity.GlassDarkTop),
                    colors.background.copy(alpha = UthDimens.Opacity.GlassDarkBottom),
                ),
            )
        }
    }
    val tintColor = if (isLight) {
        colors.primary.copy(alpha = UthDimens.Opacity.GlassLightTint)
    } else {
        Color.Transparent
    }
    val sheenBrush = remember(isLight) {
        val sheenTopColor = if (isLight) {
            Color.White.copy(alpha = UthDimens.Opacity.GlassLightSheenTop)
        } else {
            Color.White.copy(alpha = UthDimens.Opacity.GlassDarkSheenTop)
        }
        Brush.verticalGradient(
            0f to sheenTopColor,
            SHEEN_STOP to Color.Transparent,
        )
    }
    val rimBrush = remember(isLight, colors.outline) {
        if (isLight) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = UthDimens.Opacity.GlassLightRimTop),
                    colors.outline.copy(alpha = UthDimens.Opacity.GlassLightRimBottom),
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
    }
    val blurRadiusPx = with(LocalDensity.current) { UthDimens.Size.BottomBarGlassBlurRadius.toPx() }
    val blurEffect = remember(blurRadiusPx, isInspection) {
        if (!isInspection && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BlurEffect(blurRadiusPx, blurRadiusPx, TileMode.Clamp)
        } else {
            null
        }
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
                            blurredGlassLayer.clip = true
                            blurredGlassLayer.renderEffect = blurEffect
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

            // Lớp 3: viên thuốc trượt hover dùng chung + hàng 5 ô điều hướng sắc nét ngoài RenderEffect blur.
            FrostedDockInteractiveTrack(
                selected = selected,
                isLight = isLight,
                onSelect = onSelect,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = UthDimens.Spacing.Xs),
            )
        }

        FloatingQrScannerButton(
            label = stringResource(UthDestination.SCANNER.labelRes),
            onClick = { onSelect(UthDestination.SCANNER) },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun FrostedDockInteractiveTrack(
    selected: UthDestination?,
    isLight: Boolean,
    onSelect: (UthDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val pillWidthPx = with(LocalDensity.current) { UthDimens.Size.NavIndicatorWidth.toPx() }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    val selectedSlot = selected?.dockSlotIndex?.toFloat()
    val pillSlot = remember { Animatable(selectedSlot ?: 0f) }
    var isScrubbing by remember { mutableStateOf(false) }
    var hoveredWhileScrubbing by remember { mutableStateOf<UthDestination?>(null) }

    LaunchedEffect(selectedSlot, isScrubbing) {
        if (!isScrubbing && selectedSlot != null) {
            pillSlot.animateTo(
                targetValue = selectedSlot,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
    }

    val pillScale by animateFloatAsState(
        targetValue = if (isScrubbing) PILL_HOVER_SCALE else TAB_DEFAULT_SCALE,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "DockHoverPillScale",
    )
    val pillAlpha by animateFloatAsState(
        targetValue = if (isScrubbing || selectedSlot != null) 1f else 0f,
        animationSpec = tween(
            durationMillis = UthDimens.Motion.NavIndicatorAlphaMillis,
            easing = FastOutSlowInEasing,
        ),
        label = "DockHoverPillAlpha",
    )
    val indicatorFillColor = if (isLight) {
        colors.primaryContainer.copy(alpha = UthDimens.Opacity.NavIndicatorFillLight)
    } else {
        colors.primary.copy(alpha = UthDimens.Opacity.GlassActivePillDark)
    }
    val indicatorRimColor = Color.White.copy(
        alpha = if (isLight) {
            UthDimens.Opacity.GlassActivePillRimLight
        } else {
            UthDimens.Opacity.GlassActivePillRimDark
        },
    )
    val visuallySelected = if (isScrubbing) hoveredWhileScrubbing ?: selected else selected

    Box(
        modifier = modifier
            .onSizeChanged { trackWidthPx = it.width.toFloat() }
            .pointerInput(isRtl) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dragX = down.position.x
                    val slopChange = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                        dragX = change.position.x
                        change.consume()
                    }
                    if (slopChange != null && trackWidthPx > 0f) {
                        var lastCommitted = currentSelected
                        isScrubbing = true
                        scope.launch { pillSlot.stop() }
                        var dragCompleted = false
                        try {
                            val startSlot = pointerXToDockSlot(dragX, trackWidthPx, isRtl = isRtl)
                            scope.launch { pillSlot.snapTo(startSlot) }
                            val startHovered = resolveHoveredSideTab(dragX, trackWidthPx, isRtl)
                            if (startHovered != null) {
                                hoveredWhileScrubbing = startHovered
                                if (startHovered != lastCommitted) {
                                    lastCommitted = startHovered
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentOnSelect(startHovered)
                                }
                            }
                            dragCompleted = horizontalDrag(slopChange.id) { change ->
                                dragX = change.position.x
                                change.consume()
                                val nextSlot = pointerXToDockSlot(dragX, trackWidthPx, isRtl = isRtl)
                                scope.launch { pillSlot.snapTo(nextSlot) }
                                val hovered = resolveHoveredSideTab(dragX, trackWidthPx, isRtl)
                                if (hovered != null) {
                                    hoveredWhileScrubbing = hovered
                                    if (hovered != lastCommitted) {
                                        lastCommitted = hovered
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        currentOnSelect(hovered)
                                    }
                                }
                            }
                        } finally {
                            isScrubbing = false
                            hoveredWhileScrubbing = null
                        }
                        val snapped = if (dragCompleted) resolveNearestSideTab(dragX, trackWidthPx, isRtl) else null
                        if (snapped != null && snapped != lastCommitted) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnSelect(snapped)
                        }
                        val targetSlot = (snapped ?: currentSelected)?.dockSlotIndex?.toFloat()
                        if (targetSlot != null) {
                            scope.launch {
                                pillSlot.animateTo(
                                    targetValue = targetSlot,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        }
                    }
                }
            },
    ) {
        // Viên thuốc chia sẻ duy nhất trượt bằng graphicsLayer trong draw phase, không relayout mỗi frame.
        Box(
            modifier = Modifier
                .align(AbsoluteAlignment.TopLeft)
                .padding(top = UthDimens.Size.BottomBarActivePillInset)
                .size(width = UthDimens.Size.NavIndicatorWidth, height = UthDimens.Size.NavIndicatorHeight)
                .graphicsLayer {
                    translationX = calculateDockPillTranslationXPx(
                        slotPosition = pillSlot.value,
                        trackWidthPx = trackWidthPx,
                        pillWidthPx = pillWidthPx,
                        isRtl = isRtl,
                    )
                    scaleX = pillScale
                    scaleY = pillScale
                    alpha = pillAlpha
                }
                .background(
                    color = indicatorFillColor,
                    shape = UthDimens.Radius.PillShape,
                )
                .border(
                    width = UthDimens.Size.Stroke,
                    color = indicatorRimColor,
                    shape = UthDimens.Radius.PillShape,
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UthDestination.entries.forEach { destination ->
                if (destination == UthDestination.SCANNER) {
                    Spacer(modifier = Modifier.weight(1f))
                } else {
                    FrostedNavTabItem(
                        destination = destination,
                        selected = destination == visuallySelected,
                        onClick = { currentOnSelect(destination) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

internal fun calculateDockPillTranslationXPx(
    slotPosition: Float,
    trackWidthPx: Float,
    pillWidthPx: Float,
    totalSlots: Int = UthDestination.entries.size,
    isRtl: Boolean = false,
): Float {
    if (trackWidthPx <= 0f || totalSlots <= 0) return 0f
    val maxSlot = (totalSlots - 1).toFloat()
    val visualSlot = if (isRtl) maxSlot - slotPosition else slotPosition
    val slotWidth = trackWidthPx / totalSlots.toFloat()
    val centerX = (visualSlot + SLOT_CENTER_FRACTION) * slotWidth
    val maxTranslation = (trackWidthPx - pillWidthPx).coerceAtLeast(0f)
    return (centerX - pillWidthPx * SLOT_CENTER_FRACTION).coerceIn(0f, maxTranslation)
}

internal fun pointerXToDockSlot(
    pointerXPx: Float,
    trackWidthPx: Float,
    totalSlots: Int = UthDestination.entries.size,
    isRtl: Boolean = false,
): Float {
    if (trackWidthPx <= 0f || totalSlots <= 0) return 0f
    val maxSlot = (totalSlots - 1).toFloat()
    val fraction = (pointerXPx / trackWidthPx).coerceIn(0f, 1f)
    val ltrSlot = (fraction * totalSlots.toFloat() - SLOT_CENTER_FRACTION).coerceIn(0f, maxSlot)
    return if (isRtl) maxSlot - ltrSlot else ltrSlot
}

internal fun resolveHoveredSideTab(
    pointerXPx: Float,
    trackWidthPx: Float,
    isRtl: Boolean = false,
): UthDestination? {
    val entries = UthDestination.entries
    val rawFraction = if (trackWidthPx > 0f) (pointerXPx / trackWidthPx).coerceIn(0f, 1f) else 0f
    val effectiveFraction = if (isRtl) 1f - rawFraction else rawFraction
    val slotIndex = (effectiveFraction * entries.size).toInt().coerceIn(0, entries.lastIndex)
    val candidate = entries[slotIndex]
    return if (trackWidthPx > 0f && candidate != UthDestination.SCANNER) candidate else null
}

internal fun resolveNearestSideTab(
    pointerXPx: Float,
    trackWidthPx: Float,
    isRtl: Boolean = false,
): UthDestination {
    val rawFraction = if (trackWidthPx > 0f) (pointerXPx / trackWidthPx).coerceIn(0f, 1f) else 0f
    val effectiveFraction = if (isRtl) 1f - rawFraction else rawFraction
    return resolveHoveredSideTab(pointerXPx, trackWidthPx, isRtl)
        ?: if (effectiveFraction < SLOT_CENTER_FRACTION) UthDestination.REELS else UthDestination.UTILITIES
}

@Composable
private fun FrostedNavTabItem(
    destination: UthDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val transition = updateTransition(targetState = selected, label = "FrostedNavTabTransition")

    val iconColor by transition.animateColor(
        transitionSpec = {
            tween(
                durationMillis = UthDimens.Motion.NavContentColorMillis,
                easing = FastOutSlowInEasing,
            )
        },
        label = "NavIconColor",
    ) { isSelected ->
        if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant
    }

    val labelColor by transition.animateColor(
        transitionSpec = {
            tween(
                durationMillis = UthDimens.Motion.NavContentColorMillis,
                easing = FastOutSlowInEasing,
            )
        },
        label = "NavLabelColor",
    ) { isSelected ->
        if (isSelected) colors.primary else colors.onSurfaceVariant
    }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) TAB_PRESSED_SCALE else TAB_DEFAULT_SCALE,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        label = "NavIconPressScale",
    )

    val iconRes = if (selected) destination.filledIconRes else destination.outlinedIconRes

    Column(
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
            )
            .padding(top = UthDimens.Size.BottomBarActivePillInset),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        // Vùng ripple 56×32dp đồng bộ kích thước với viên thuốc trượt bên dưới.
        Box(
            modifier = Modifier
                .size(width = UthDimens.Size.NavIndicatorWidth, height = UthDimens.Size.NavIndicatorHeight)
                .clip(UthDimens.Radius.PillShape)
                .indication(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = colors.primary),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null, // Hàng tab đã cung cấp nhãn văn bản và Role.Tab cho TalkBack.
                tint = iconColor,
                modifier = Modifier
                    .size(UthDimens.Size.Icon)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    },
            )
        }

        Spacer(modifier = Modifier.height(UthDimens.Spacing.Xxs))

        Text(
            text = stringResource(destination.labelRes),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = labelColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = UthDimens.Spacing.Xxs),
        )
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
        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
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
                label = {
                    Text(
                        text = stringResource(destination.labelRes),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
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
