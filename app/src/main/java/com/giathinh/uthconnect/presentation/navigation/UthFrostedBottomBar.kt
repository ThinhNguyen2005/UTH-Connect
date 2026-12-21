package com.giathinh.uthconnect.presentation.navigation

import android.os.Build
import androidx.compose.animation.animateColor
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import com.giathinh.uthconnect.core.designsystem.theme.UthBackgroundDark
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthNavyOnDark
import com.giathinh.uthconnect.core.designsystem.theme.UthOnNavyContainerDark
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthSurfaceDark
import com.giathinh.uthconnect.core.designsystem.theme.UthTextSecondaryDark
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import kotlinx.coroutines.launch

private const val TAB_DEFAULT_SCALE = 1.0f
private const val TAB_PRESSED_SCALE = 0.94f
private const val PILL_HOVER_SCALE = 1.03f
private const val SHEEN_STOP = 0.45f

/**
 * Thanh điều hướng đáy phong cách **Frosted Glass Dock** (Kiểu 4):
 * - Chỉ khúc xạ lớp nền. Nút QR nổi và các tab giữ nguyên vùng chạm.
 * - Bề mặt kính bán trong suốt có vệt phản chiếu sáng phía trên + viền sáng `1.25.dp`.
 * - Capsule đang chọn bao cả icon và nhãn trong ô tab, giữ nút Quét QR độc lập ở giữa.
 */
@Composable
fun UthFrostedBottomBar(
    selected: UthDestination?,
    onSelect: (UthDestination) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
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
            backdrop = backdrop,
            modifier = modifier,
        )
    }
}

@Composable
private fun FrostedGlassDock(
    selected: UthDestination?,
    onSelect: (UthDestination) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
) {
    val isLight = UthTheme.extendedColors.isLight
    val darkDock = !isLight || selected == UthDestination.REELS
    val darkProgress = remember { Animatable(if (darkDock) 1f else 0f) }
    LaunchedEffect(darkDock) {
        darkProgress.animateTo(if (darkDock) 1f else 0f, tween(UthDimens.Motion.DockTintMillis))
    }
    val colors = MaterialTheme.colorScheme
    val glassShape = UthDimens.Radius.BottomBarGlassShape
    val shadowColor = if (!darkDock) {
        colors.primary.copy(alpha = UthDimens.Opacity.GlassShadowLight)
    } else {
        Color.Black.copy(alpha = UthDimens.Opacity.GlassShadowDark)
    }
    val lightFrost = Brush.verticalGradient(
        listOf(
            colors.surface.copy(
                alpha = if (backdrop == null) {
                    UthDimens.Opacity.GlassFallbackLightTop
                } else {
                    UthDimens.Opacity.GlassLightTop
                },
            ),
            colors.surface.copy(
                alpha = if (backdrop == null) {
                    UthDimens.Opacity.GlassFallbackLightBottom
                } else {
                    UthDimens.Opacity.GlassLightBottom
                },
            ),
        ),
    )
    val darkFrost = Brush.verticalGradient(
        listOf(
            UthSurfaceDark.copy(
                alpha = if (backdrop == null) {
                    UthDimens.Opacity.GlassFallbackDarkTop
                } else {
                    UthDimens.Opacity.GlassDarkTop
                },
            ),
            UthBackgroundDark.copy(
                alpha = if (backdrop == null) {
                    UthDimens.Opacity.GlassFallbackDarkBottom
                } else {
                    UthDimens.Opacity.GlassDarkBottom
                },
            ),
        ),
    )
    val lightSheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = UthDimens.Opacity.GlassLightSheenTop),
        SHEEN_STOP to Color.Transparent,
    )
    val darkSheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = UthDimens.Opacity.GlassDarkSheenTop),
        SHEEN_STOP to Color.Transparent,
    )
    val lightRim = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = UthDimens.Opacity.GlassLightRimTop),
            colors.outline.copy(alpha = UthDimens.Opacity.GlassLightRimBottom),
        ),
    )
    val darkRim = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = UthDimens.Opacity.GlassDarkRimTop),
            Color.White.copy(alpha = UthDimens.Opacity.GlassDarkRimBottom),
        ),
    )
    val glass = if (backdrop == null) {
        Modifier
    } else {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { glassShape },
            effects = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    vibrancy()
                    blur(UthDimens.Size.DockLensBlur.toPx())
                    lens(UthDimens.Size.DockLensEdge.toPx(), UthDimens.Size.DockLensDepth.toPx())
                } else {
                    blur(UthDimens.Size.BottomBarGlassBlurRadius.toPx())
                }
            },
        )
    }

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
                .shadow(
                    elevation = UthDimens.Elevation.BottomBarGlass,
                    shape = glassShape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor,
                )
                .clip(glassShape),
        ) {
            // Keep backdrop effects off the gesture track and the independent QR overlay.
            if (backdrop != null) {
                Box(modifier = Modifier.matchParentSize().then(glass))
            }

            // Crossfade in the draw layer so route changes do not rebuild the backdrop each frame.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = 1f - darkProgress.value }
                    .background(lightFrost)
                    .background(colors.primary.copy(alpha = UthDimens.Opacity.GlassLightTint))
                    .background(lightSheen)
                    .border(
                        width = UthDimens.Size.BottomBarGlassBorder,
                        brush = lightRim,
                        shape = glassShape,
                    ),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = darkProgress.value }
                    .background(darkFrost)
                    .background(darkSheen)
                    .border(
                        width = UthDimens.Size.BottomBarGlassBorder,
                        brush = darkRim,
                        shape = glassShape,
                    ),
            )

            // Lớp 3: viên thuốc trượt hover dùng chung + hàng 5 ô điều hướng sắc nét ngoài RenderEffect blur.
            FrostedDockInteractiveTrack(
                selected = selected,
                darkDock = darkDock,
                darkFraction = { darkProgress.value },
                backdrop = backdrop,
                onSelect = onSelect,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = UthDimens.Spacing.Xs),
            )
        }

        FloatingQrScannerButton(
            label = stringResource(UthDestination.SCANNER.labelRes),
            onClick = { onSelect(UthDestination.SCANNER) },
            darkDock = darkDock,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun FrostedDockInteractiveTrack(
    selected: UthDestination?,
    darkDock: Boolean,
    darkFraction: () -> Float,
    backdrop: Backdrop?,
    onSelect: (UthDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val pillInsetPx = with(density) { UthDimens.Size.Stroke.toPx() }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    val pillWidthPx = if (trackWidthPx > 0f) {
        calculateDockPillWidthPx(trackWidthPx, pillInsetPx)
    } else {
        with(density) { UthDimens.Size.BottomBarPillInitialWidth.toPx() }
    }
    val pillWidth = with(density) { pillWidthPx.toDp() }
    val pillHeight = UthDimens.Size.BottomBarGlassHeight - UthDimens.Size.BottomBarActivePillInset * 2
    val selectedSlot = selected?.dockSlotIndex?.toFloat()
    val pillSlot = remember { Animatable(selectedSlot ?: 0f) }
    var isScrubbing by remember { mutableStateOf(false) }
    var hoveredWhileScrubbing by remember { mutableStateOf<UthDestination?>(null) }

    LaunchedEffect(selectedSlot, isScrubbing) {
        if (!isScrubbing && selectedSlot != null) {
            pillSlot.animateTo(
                targetValue = selectedSlot,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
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
    val lightIndicatorFill = colors.primaryContainer.copy(alpha = UthDimens.Opacity.NavIndicatorFillLight)
    val darkIndicatorFill = UthNavyOnDark.copy(alpha = UthDimens.Opacity.GlassActivePillDark)
    val pillSheen = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = UthDimens.Opacity.GlassActivePillSheenTop),
            SHEEN_STOP to Color.Transparent,
        )
    }
    val drawIndicator: DrawScope.() -> Unit = {
        val fraction = darkFraction()
        val corner = CornerRadius(size.height / 2f)
        drawRoundRect(lerp(lightIndicatorFill, darkIndicatorFill, fraction), cornerRadius = corner)
        drawRoundRect(
            brush = pillSheen,
            cornerRadius = corner,
        )
        drawRoundRect(
            color = Color.White.copy(
                alpha = UthDimens.Opacity.GlassActivePillRimLight +
                    (UthDimens.Opacity.GlassActivePillRimDark - UthDimens.Opacity.GlassActivePillRimLight) * fraction,
            ),
            cornerRadius = corner,
            style = Stroke(width = UthDimens.Size.Stroke.toPx()),
        )
    }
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
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        }
                    }
                }
            },
    ) {
        // layerBlock moves the sampled glass without moving its source backdrop.
        Box(
            modifier = Modifier
                .align(AbsoluteAlignment.TopLeft)
                .padding(top = UthDimens.Size.BottomBarActivePillInset)
                .size(width = pillWidth, height = pillHeight)
                .then(
                    if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { UthDimens.Radius.PillShape },
                            effects = {
                                vibrancy()
                                blur(UthDimens.Size.DockLensBlur.toPx())
                                lens(UthDimens.Size.DockLensEdge.toPx(), UthDimens.Size.DockLensDepth.toPx())
                            },
                            layerBlock = {
                                translationX = calculateDockPillTranslationXPx(
                                    pillSlot.value,
                                    trackWidthPx,
                                    pillWidthPx,
                                    isRtl = isRtl,
                                )
                                scaleX = pillScale
                                scaleY = TAB_DEFAULT_SCALE / pillScale
                                alpha = pillAlpha
                            },
                            onDrawSurface = drawIndicator,
                        )
                    } else {
                        Modifier.graphicsLayer {
                            translationX = calculateDockPillTranslationXPx(
                                pillSlot.value,
                                trackWidthPx,
                                pillWidthPx,
                                isRtl = isRtl,
                            )
                            scaleX = pillScale
                            scaleY = TAB_DEFAULT_SCALE / pillScale
                            alpha = pillAlpha
                        }
                            .drawBehind(drawIndicator)
                    },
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
                        darkDock = darkDock,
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

@Composable
private fun FrostedNavTabItem(
    destination: UthDestination,
    selected: Boolean,
    darkDock: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    var isFocused by remember { mutableStateOf(false) }
    val transition = updateTransition(targetState = selected to darkDock, label = "FrostedNavTabTransition")

    val iconColor by transition.animateColor(
        transitionSpec = {
            tween(
                durationMillis = UthDimens.Motion.NavContentColorMillis,
                easing = FastOutSlowInEasing,
            )
        },
        label = "NavIconColor",
    ) { (isSelected, isDark) ->
        when {
            isDark && isSelected -> UthOnNavyContainerDark
            isDark -> UthTextSecondaryDark
            isSelected -> colors.onPrimaryContainer
            else -> colors.onSurfaceVariant
        }
    }

    val labelColor by transition.animateColor(
        transitionSpec = {
            tween(
                durationMillis = UthDimens.Motion.NavContentColorMillis,
                easing = FastOutSlowInEasing,
            )
        },
        label = "NavLabelColor",
    ) { (isSelected, isDark) ->
        when {
            isDark && isSelected -> UthNavyOnDark
            isDark -> UthTextSecondaryDark
            isSelected -> colors.primary
            else -> colors.onSurfaceVariant
        }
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
            .onFocusChanged { isFocused = it.isFocused }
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
            .then(
                if (isFocused) {
                    Modifier.border(
                        UthDimens.Size.Stroke,
                        if (darkDock) UthNavyOnDark else colors.primary,
                        UthDimens.Radius.PillShape,
                    )
                } else {
                    Modifier
                },
            )
            .padding(top = UthDimens.Spacing.Md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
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

        Spacer(modifier = Modifier.height(UthDimens.Spacing.Xs))

        Text(
            text = stringResource(destination.labelRes),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = labelColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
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
    val colors = MaterialTheme.colorScheme
    val darkDock = !UthTheme.extendedColors.isLight || selected == UthDestination.REELS
    val containerColor by animateColorAsState(
        targetValue = if (darkDock) UthSurfaceDark else colors.surface,
        animationSpec = tween(UthDimens.Motion.DockTintMillis),
        label = "LargeTextDockSurface",
    )
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = if (darkDock) UthOnNavyContainerDark else colors.onPrimaryContainer,
        selectedTextColor = if (darkDock) UthNavyOnDark else colors.primary,
        indicatorColor = if (darkDock) UthBackgroundDark else colors.primaryContainer,
        unselectedIconColor = if (darkDock) UthTextSecondaryDark else colors.onSurfaceVariant,
        unselectedTextColor = if (darkDock) UthTextSecondaryDark else colors.onSurfaceVariant,
    )
    val scrollState = rememberScrollState()

    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        NavigationBar(
            modifier = modifier
                .horizontalScroll(scrollState)
                .width(UthDimens.Layout.LargeTextNavigationItemWidth * destinations.size),
            containerColor = containerColor,
            tonalElevation = UthDimens.Elevation.BottomBar,
        ) {
            destinations.forEach { destination ->
                val isSelected = destination == selected
                val isScanner = destination == UthDestination.SCANNER
                val interactionSource = remember { MutableInteractionSource() }
                var isFocused by remember { mutableStateOf(false) }
                NavigationBarItem(
                    modifier = Modifier
                        .onFocusChanged { isFocused = it.isFocused }
                        .then(
                            if (isFocused) {
                                Modifier.border(
                                    UthDimens.Size.Stroke,
                                    if (darkDock) UthNavyOnDark else colors.primary,
                                    UthDimens.Radius.PillShape,
                                )
                            } else {
                                Modifier
                            },
                        ),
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
                )
            }
        }
    }
}
