package com.giathinh.uthconnect.presentation.navigation

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.giathinh.uthconnect.core.designsystem.component.UthBrandMark
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthHeaderGradientEndDark
import com.giathinh.uthconnect.core.designsystem.theme.UthNavyContainerDark
import com.giathinh.uthconnect.core.designsystem.theme.UthNavyOnDark
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthSurfaceDark
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// ---- Dimension & Timing Tokens (Tránh MagicNumber) -------------------------
private const val GLYPH_SIZE_DP = 20
private const val CONTAINER_RADIUS_DP = 10
private const val BORDER_WIDTH_DP = 1

private const val IDLE_INITIAL_DELAY_MS = 400L
private const val IDLE_REST_MS = 1800L
private const val QR_HOLD_BEFORE_SLIDE_MS = 550L
private const val UTH_HOLD_MS = 1600L
private const val POST_RETURN_DELAY_MS = 220L

private const val BREATH_OUT_MS = 340
private const val BREATH_IN_MS = 440
private const val LASER_FADE_IN_MS = 110
private const val SWEEP_DOWN_MS = 480
private const val SWEEP_UP_MS = 480
private const val FADE_DURATION_MS = 180
private const val SLIDE_DAMPING_RATIO = 0.82f
private const val SLIDE_STIFFNESS = 380f
private const val BLUR_VELOCITY_FACTOR = 0.7f
private const val BLUR_LEVELS = 3

private const val ACTIVE_SCALE = 1.0f
private const val INACTIVE_SCALE = 0.94f
private const val PRESSED_SCALE = 0.90f

private const val INACTIVE_CONTAINER_ALPHA = 0.45f
private const val INACTIVE_BORDER_ALPHA = 0.50f
private const val LIGHT_SPECULAR_ALPHA = 0.38f
private const val DARK_RIM_ALPHA = 0.50f
private const val UTH_LIGHT_BORDER_ALPHA = 0.25f

private const val BREATH_OFFSET_DP = 0.65f

private const val LASER_START_Y_RATIO = 0.16f
private const val LASER_END_Y_RATIO = 0.84f

private const val CORNER_STROKE_RATIO = 0.078f
private const val CORNER_ARC_RADIUS_RATIO = 0.15f
private const val CORNER_ARM_RATIO = 0.27f

private const val CORE_INSET_RATIO = 0.21f
private const val QUAD_GAP_RATIO = 0.14f
private const val FINDER_STROKE_RATIO = 0.068f
private const val FINDER_CORNER_RATIO = 0.28f
private const val SUB_GAP_RATIO = 0.18f
private const val SUB_CORNER_RATIO = 0.30f

private const val LASER_MARGIN_RATIO = 0.10f
private const val LASER_CURTAIN_RATIO = 0.24f
private const val LASER_CURTAIN_ALPHA = 0.34f
private const val LASER_STROKE_RATIO = 0.068f

@Stable
private class QrScanAnimatables {
    val laserProgress: Animatable<Float, AnimationVector1D> = Animatable(LASER_START_Y_RATIO)
    val laserAlpha: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val cornerBreath: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val laserDirection = mutableFloatStateOf(1f)
    val slideProgress: Animatable<Float, AnimationVector1D> = Animatable(0f)
}

@Composable
private fun rememberQrScanAnimatables(
    reduceMotion: Boolean,
    enableBrandSlide: Boolean,
): QrScanAnimatables {
    val lifecycleOwner = LocalLifecycleOwner.current
    val anims = remember { QrScanAnimatables() }

    LaunchedEffect(lifecycleOwner, reduceMotion, enableBrandSlide) {
        if (reduceMotion) {
            anims.slideProgress.snapTo(0f)
            anims.laserAlpha.snapTo(0f)
            anims.cornerBreath.snapTo(0f)
            anims.laserProgress.snapTo(LASER_START_Y_RATIO)
            anims.laserDirection.floatValue = 1f
            return@LaunchedEffect
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            anims.slideProgress.snapTo(0f)
            delay(IDLE_INITIAL_DELAY_MS)
            while (true) {
                coroutineScope {
                    launch {
                        anims.cornerBreath.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(BREATH_OUT_MS, easing = FastOutSlowInEasing),
                        )
                        anims.cornerBreath.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(BREATH_IN_MS, easing = LinearOutSlowInEasing),
                        )
                    }
                    anims.laserDirection.floatValue = 1f
                    anims.laserProgress.snapTo(LASER_START_Y_RATIO)
                    anims.laserAlpha.animateTo(1f, tween(LASER_FADE_IN_MS))
                    anims.laserProgress.animateTo(
                        targetValue = LASER_END_Y_RATIO,
                        animationSpec = tween(SWEEP_DOWN_MS, easing = FastOutSlowInEasing),
                    )
                    anims.laserDirection.floatValue = -1f
                    anims.laserProgress.animateTo(
                        targetValue = LASER_START_Y_RATIO,
                        animationSpec = tween(SWEEP_UP_MS, easing = FastOutSlowInEasing),
                    )
                    anims.laserAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(FADE_DURATION_MS, easing = LinearOutSlowInEasing),
                    )
                }
                if (!enableBrandSlide) {
                    delay(IDLE_REST_MS)
                    continue
                }
                delay(QR_HOLD_BEFORE_SLIDE_MS)
                anims.slideProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = SLIDE_DAMPING_RATIO, stiffness = SLIDE_STIFFNESS),
                )
                delay(UTH_HOLD_MS)
                anims.slideProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = SLIDE_DAMPING_RATIO, stiffness = SLIDE_STIFFNESS),
                )
                delay(POST_RETURN_DELAY_MS)
            }
        }
    }

    return anims
}

/**
 * Nút quét QR nổi giữa thanh điều hướng đáy theo phong cách MoMo + Shopee:
 * dáng squircle đồng tâm nhô lên trên mép bar, luân phiên nhịp quét QR laser
 * và trượt sang huy hiệu UTH.
 */
@Composable
fun FloatingQrScannerButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    darkDock: Boolean = !UthTheme.extendedColors.isLight,
) {
    val reduceMotion = rememberReduceMotion()
    val anims = rememberQrScanAnimatables(reduceMotion = reduceMotion, enableBrandSlide = true)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isFocused = remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) PRESSED_SCALE else ACTIVE_SCALE,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "QrFabPressScale",
    )

    val extended = UthTheme.extendedColors
    val shadowColor = extended.brandVibrant
    val surfaceRingColor by animateColorAsState(
        targetValue = if (darkDock) UthSurfaceDark else MaterialTheme.colorScheme.surface,
        animationSpec = tween(UthDimens.Motion.DockTintMillis),
        label = "QrDockRingColor",
    )
    val labelColor by animateColorAsState(
        targetValue = if (darkDock) UthNavyOnDark else MaterialTheme.colorScheme.primary,
        animationSpec = tween(UthDimens.Motion.DockTintMillis),
        label = "QrDockLabelColor",
    )
    val outerShape = remember { RoundedCornerShape(UthDimens.Size.QrFabOuterRadius) }
    val innerShape = remember { RoundedCornerShape(UthDimens.Size.QrFabInnerRadius) }
    val density = LocalDensity.current
    val blurEffects = remember(density) {
        List<RenderEffect?>(BLUR_LEVELS + 1) { level ->
            if (level == 0) null else BlurEffect(level * density.density, 0.4f * density.density)
        }
    }

    Column(
        modifier = modifier
            .onFocusChanged { isFocused.value = it.isFocused }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(UthDimens.Size.QrFabButton)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .shadow(
                    elevation = UthDimens.Elevation.QrFab,
                    shape = outerShape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor,
                )
                .clip(outerShape)
                .background(surfaceRingColor)
                .then(
                    if (isFocused.value) {
                        Modifier.border(UthDimens.Size.Stroke, labelColor, outerShape)
                    } else {
                        Modifier
                    },
                )
                .padding(UthDimens.Size.QrFabRingBorder)
                .clip(innerShape),
            contentAlignment = Alignment.Center,
        ) {
            val glyphColor = extended.brandInk
            val rimTopColor = Color.White.copy(alpha = LIGHT_SPECULAR_ALPHA)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = -anims.slideProgress.value * size.width
                        val level = (abs(anims.slideProgress.velocity) * BLUR_VELOCITY_FACTOR)
                            .roundToInt().coerceIn(0, BLUR_LEVELS)
                        renderEffect = blurEffects[level]
                    }
                    .background(extended.brandVibrant)
                    .border(
                        width = UthDimens.Size.Stroke,
                        brush = Brush.verticalGradient(colors = listOf(rimTopColor, Color.Transparent)),
                        shape = innerShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(UthDimens.Size.QrFabGlyph)) {
                    drawQrCorners(color = glyphColor, breathProgress = anims.cornerBreath.value)
                    drawQrMatrix(color = glyphColor)
                    drawQrLaser(
                        beamColor = glyphColor,
                        progress = anims.laserProgress.value,
                        alpha = anims.laserAlpha.value,
                        direction = anims.laserDirection.floatValue,
                    )
                }
            }
            UthEmblemFace(
                modifier = Modifier.graphicsLayer {
                    translationX = (1f - anims.slideProgress.value) * size.width
                    val level = (abs(anims.slideProgress.velocity) * BLUR_VELOCITY_FACTOR)
                        .roundToInt().coerceIn(0, BLUR_LEVELS)
                    renderEffect = blurEffects[level]
                },
                innerShape = innerShape,
                darkDock = darkDock,
            )
        }

        Spacer(modifier = Modifier.height(UthDimens.Spacing.Xs))

        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = labelColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun UthEmblemFace(
    modifier: Modifier,
    innerShape: RoundedCornerShape,
    darkDock: Boolean,
) {
    val faceBrush = if (!darkDock) {
        Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surface,
                MaterialTheme.colorScheme.primaryContainer,
            ),
            start = Offset.Zero,
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                UthNavyContainerDark,
                UthHeaderGradientEndDark,
            ),
            start = Offset.Zero,
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
        )
    }
    val borderColor = if (!darkDock) {
        MaterialTheme.colorScheme.primary.copy(alpha = UTH_LIGHT_BORDER_ALPHA)
    } else {
        UthNavyOnDark.copy(alpha = DARK_RIM_ALPHA)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(faceBrush)
            .border(width = UthDimens.Size.Stroke, color = borderColor, shape = innerShape),
        contentAlignment = Alignment.Center,
    ) {
        UthBrandMark(showBackground = false)
    }
}

/**
 * Biểu tượng QR gọn dùng cho chế độ chữ phóng lớn (`largeText`) khi thanh bar cuộn ngang.
 */
@Composable
fun AnimatedQrScannerIcon(
    interactionSource: InteractionSource,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReduceMotion()
    val anims = rememberQrScanAnimatables(reduceMotion = reduceMotion, enableBrandSlide = false)
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) ACTIVE_SCALE else INACTIVE_SCALE,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "QrScannerScale",
    )

    val containerColor = if (isPressed) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = INACTIVE_CONTAINER_ALPHA)
    }

    val borderColor = if (isPressed) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = INACTIVE_BORDER_ALPHA)
    }

    val glyphColor = if (isPressed) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val laserColor = if (isPressed) {
        glyphColor
    } else {
        MaterialTheme.colorScheme.primary
    }

    val containerShape = remember { RoundedCornerShape(CONTAINER_RADIUS_DP.dp) }

    Box(
        modifier = modifier
            .size(UthDimens.Size.Icon)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(containerShape)
            .background(containerColor)
            .border(BORDER_WIDTH_DP.dp, borderColor, containerShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(GLYPH_SIZE_DP.dp)) {
            drawQrCorners(color = glyphColor, breathProgress = anims.cornerBreath.value)
            drawQrMatrix(color = glyphColor)
            drawQrLaser(
                beamColor = laserColor,
                progress = anims.laserProgress.value,
                alpha = anims.laserAlpha.value,
                direction = anims.laserDirection.floatValue,
            )
        }
    }
}

private fun DrawScope.drawQrCorners(
    color: Color,
    breathProgress: Float,
) {
    val minDim = size.minDimension
    val strokeWidth = minDim * CORNER_STROKE_RATIO
    val maxBreath = BREATH_OFFSET_DP.dp.toPx()
    val inset = (strokeWidth / 2f) + maxBreath * (1f - breathProgress)
    val left = inset
    val top = inset
    val right = size.width - inset
    val bottom = size.height - inset
    val r = minDim * CORNER_ARC_RADIUS_RATIO
    val arm = minDim * CORNER_ARM_RATIO

    val path = Path().apply {
        moveTo(left, top + arm)
        lineTo(left, top + r)
        quadraticTo(left, top, left + r, top)
        lineTo(left + arm, top)

        moveTo(right - arm, top)
        lineTo(right - r, top)
        quadraticTo(right, top, right, top + r)
        lineTo(right, top + arm)

        moveTo(right, bottom - arm)
        lineTo(right, bottom - r)
        quadraticTo(right, bottom, right - r, bottom)
        lineTo(right - arm, bottom)

        moveTo(left + arm, bottom)
        lineTo(left + r, bottom)
        quadraticTo(left, bottom, left, bottom - r)
        lineTo(left, bottom - arm)
    }

    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawQrMatrix(color: Color) {
    val w = size.width
    val coreInset = w * CORE_INSET_RATIO
    val coreSize = w - (coreInset * 2f)
    val quadGap = coreSize * QUAD_GAP_RATIO
    val quad = (coreSize - quadGap) / 2f
    val strokeWidth = w * FINDER_STROKE_RATIO
    val quadRadius = CornerRadius(quad * FINDER_CORNER_RATIO)
    val finderStroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)

    val finders = listOf(
        Offset(coreInset, coreInset),
        Offset(coreInset + quad + quadGap, coreInset),
        Offset(coreInset, coreInset + quad + quadGap),
    )
    for (origin in finders) {
        drawRoundRect(
            color = color,
            topLeft = origin,
            size = Size(quad, quad),
            cornerRadius = quadRadius,
            style = finderStroke,
        )
    }

    val brX = coreInset + quad + quadGap
    val brY = coreInset + quad + quadGap
    val subGap = quad * SUB_GAP_RATIO
    val sub = (quad - subGap) / 2f
    val subRadius = CornerRadius(sub * SUB_CORNER_RATIO)
    val dataModules = listOf(
        Offset(brX, brY),
        Offset(brX + sub + subGap, brY),
        Offset(brX + sub + subGap, brY + sub + subGap),
    )
    for (origin in dataModules) {
        drawRoundRect(
            color = color,
            topLeft = origin,
            size = Size(sub, sub),
            cornerRadius = subRadius,
        )
    }
}

private fun DrawScope.drawQrLaser(
    beamColor: Color,
    progress: Float,
    alpha: Float,
    direction: Float,
) {
    if (alpha <= 0f) return
    val w = size.width
    val h = size.height
    val laserY = h * progress
    val margin = w * LASER_MARGIN_RATIO
    val beamWidth = w - (margin * 2f)
    val curtainHeight = h * LASER_CURTAIN_RATIO
    val curtainPeak = beamColor.copy(alpha = LASER_CURTAIN_ALPHA * alpha)

    val curtainTop = if (direction >= 0f) laserY - curtainHeight else laserY
    val curtainColors = if (direction >= 0f) {
        listOf(Color.Transparent, curtainPeak)
    } else {
        listOf(curtainPeak, Color.Transparent)
    }

    drawRect(
        brush = Brush.verticalGradient(
            colors = curtainColors,
            startY = curtainTop,
            endY = curtainTop + curtainHeight,
        ),
        topLeft = Offset(margin, curtainTop),
        size = Size(beamWidth, curtainHeight),
    )

    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                beamColor.copy(alpha = alpha),
                beamColor.copy(alpha = alpha),
                Color.Transparent,
            ),
            startX = margin,
            endX = w - margin,
        ),
        start = Offset(margin, laserY),
        end = Offset(w - margin, laserY),
        strokeWidth = w * LASER_STROKE_RATIO,
        cap = StrokeCap.Round,
    )
}

/**
 * Kiểm tra thiết lập hệ thống về giảm chuyển động (animator duration scale = 0).
 */
@Composable
private fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val resolver = context.contentResolver
        Settings.Global.getFloat(
            resolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}

@Preview(showBackground = true)
@Composable
internal fun FloatingQrScannerButtonPreview() {
    Row {
        UthPreview(darkTheme = false) {
            Surface {
                FloatingQrScannerButton(
                    label = "Quét QR",
                    onClick = {},
                    modifier = Modifier.padding(UthDimens.Spacing.Lg),
                )
            }
        }
        UthPreview(darkTheme = true) {
            Surface {
                FloatingQrScannerButton(
                    label = "Quét QR",
                    onClick = {},
                    modifier = Modifier.padding(UthDimens.Spacing.Lg),
                )
            }
        }
    }
}
