package com.giathinh.uthconnect.presentation.navigation

import android.provider.Settings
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---- Dimension & Timing Tokens (Tránh MagicNumber) -------------------------
private const val GLYPH_SIZE_DP = 20
private const val CONTAINER_RADIUS_DP = 10
private const val BORDER_WIDTH_DP = 1

private const val IDLE_INITIAL_DELAY_MS = 400L
private const val IDLE_REST_MS = 1800L
private const val QR_HOLD_BEFORE_FLIP_MS = 550L
private const val UTH_HOLD_MS = 1600L
private const val POST_RETURN_DELAY_MS = 220L

private const val PULSE_DURATION_MS = 900
private const val BREATH_OUT_MS = 340
private const val BREATH_IN_MS = 440
private const val LASER_FADE_IN_MS = 110
private const val SWEEP_DOWN_MS = 480
private const val SWEEP_UP_MS = 480
private const val FADE_DURATION_MS = 180
private const val HOP_UP_MS = 220
private const val FLIP_DURATION_MS = 520
private const val SHEEN_DURATION_MS = 580

private const val QUARTER_ROTATION_DEG = 90f
private const val HALF_ROTATION_DEG = 180f
private const val THREE_QUARTER_ROTATION_DEG = 270f
private const val FULL_ROTATION_DEG = 360f
private const val FLIP_CAMERA_DISTANCE = 12f
private const val HOP_HEIGHT_DP = 6.0f
private const val HOP_SCALE_BOOST = 0.06f

private const val ACTIVE_SCALE = 1.0f
private const val INACTIVE_SCALE = 0.94f
private const val PRESSED_SCALE = 0.90f

private const val INACTIVE_CONTAINER_ALPHA = 0.45f
private const val INACTIVE_BORDER_ALPHA = 0.50f
private const val LIGHT_SPECULAR_ALPHA = 0.38f
private const val DARK_RIM_ALPHA = 0.50f
private const val UTH_LIGHT_BORDER_ALPHA = 0.25f

private const val HALO_EXPAND_DP = 16.0f
private const val HALO_MAX_ALPHA = 0.24f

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

private const val UTH_WORDMARK_SP = 14
private const val UTH_WORDMARK_LINE_SP = 16
private const val UTH_WORDMARK_TRACKING_SP = 0.5f
private const val UTH_ACCENT_WIDTH_DP = 22
private const val UTH_ACCENT_HEIGHT_DP = 2.5f

private const val SHEEN_BAND_WIDTH_RATIO = 0.55f
private const val SHEEN_MAX_ALPHA = 0.45f

@Stable
private class QrScanAnimatables {
    val laserProgress: Animatable<Float, AnimationVector1D> = Animatable(LASER_START_Y_RATIO)
    val laserAlpha: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val cornerBreath: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val pulseProgress: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val laserDirection = mutableFloatStateOf(1f)
    val flipAngle: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val hopProgress: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val sheenProgress: Animatable<Float, AnimationVector1D> = Animatable(0f)
}

@Composable
private fun rememberQrScanAnimatables(
    reduceMotion: Boolean,
    enableFlip: Boolean,
): QrScanAnimatables {
    val lifecycleOwner = LocalLifecycleOwner.current
    val anims = remember { QrScanAnimatables() }

    LaunchedEffect(lifecycleOwner, reduceMotion, enableFlip) {
        if (reduceMotion) {
            anims.flipAngle.snapTo(0f)
            anims.hopProgress.snapTo(0f)
            anims.sheenProgress.snapTo(0f)
            anims.laserAlpha.snapTo(0f)
            anims.cornerBreath.snapTo(0f)
            anims.pulseProgress.snapTo(0f)
            anims.laserProgress.snapTo(LASER_START_Y_RATIO)
            anims.laserDirection.floatValue = 1f
            return@LaunchedEffect
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(IDLE_INITIAL_DELAY_MS)
            while (true) {
                coroutineScope {
                    launch {
                        anims.pulseProgress.snapTo(0f)
                        anims.pulseProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(PULSE_DURATION_MS, easing = FastOutSlowInEasing),
                        )
                        anims.pulseProgress.snapTo(0f)
                    }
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
                if (!enableFlip) {
                    delay(IDLE_REST_MS)
                    continue
                }
                delay(QR_HOLD_BEFORE_FLIP_MS)
                runHopAndFlip(anims, targetAngle = HALF_ROTATION_DEG)
                anims.sheenProgress.snapTo(0f)
                anims.sheenProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(SHEEN_DURATION_MS, easing = FastOutSlowInEasing),
                )
                anims.sheenProgress.snapTo(0f)
                delay(UTH_HOLD_MS)
                runHopAndFlip(anims, targetAngle = FULL_ROTATION_DEG)
                anims.flipAngle.snapTo(0f)
                delay(POST_RETURN_DELAY_MS)
            }
        }
    }

    return anims
}

private suspend fun runHopAndFlip(
    anims: QrScanAnimatables,
    targetAngle: Float,
) {
    coroutineScope {
        launch {
            anims.hopProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(HOP_UP_MS, easing = FastOutSlowInEasing),
            )
            anims.hopProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
        anims.flipAngle.animateTo(
            targetValue = targetAngle,
            animationSpec = tween(FLIP_DURATION_MS, easing = FastOutSlowInEasing),
        )
    }
}

/**
 * Nút quét QR nổi giữa thanh điều hướng đáy theo phong cách MoMo + Shopee:
 * dáng squircle đồng tâm nhô lên trên mép bar, luân phiên nhịp quét QR laser
 * và lật 3D nhảy nhẹ sang huy hiệu UTH có vệt sáng lướt qua.
 */
@Composable
fun FloatingQrScannerButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReduceMotion()
    val anims = rememberQrScanAnimatables(reduceMotion = reduceMotion, enableFlip = true)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) PRESSED_SCALE else ACTIVE_SCALE,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "QrFabPressScale",
    )

    val showUthFace by remember(anims) {
        derivedStateOf {
            val normalized = anims.flipAngle.value % FULL_ROTATION_DEG
            normalized > QUARTER_ROTATION_DEG && normalized < THREE_QUARTER_ROTATION_DEG
        }
    }

    val haloColor = MaterialTheme.colorScheme.primary
    val surfaceRingColor = MaterialTheme.colorScheme.surface
    val outerShape = remember { RoundedCornerShape(UthDimens.Size.QrFabOuterRadius) }
    val innerShape = remember { RoundedCornerShape(UthDimens.Size.QrFabInnerRadius) }

    Column(
        modifier = modifier.clickable(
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
            modifier = Modifier.size(UthDimens.Size.QrFabButton),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.requiredSize(UthDimens.Size.QrFabHaloCanvas)) {
                val p = anims.pulseProgress.value
                if (p > 0f) {
                    val baseSize = UthDimens.Size.QrFabButton.toPx()
                    val expand = p * HALO_EXPAND_DP.dp.toPx()
                    val rectSize = baseSize + expand
                    val offset = (size.minDimension - rectSize) / 2f
                    val corner = UthDimens.Size.QrFabOuterRadius.toPx() + (expand / 2f)
                    drawRoundRect(
                        color = haloColor.copy(alpha = (1f - p) * HALO_MAX_ALPHA),
                        topLeft = Offset(offset, offset),
                        size = Size(rectSize, rectSize),
                        cornerRadius = CornerRadius(corner),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(UthDimens.Size.QrFabButton)
                    .graphicsLayer {
                        val hop = anims.hopProgress.value
                        val totalScale = pressScale * (1f + hop * HOP_SCALE_BOOST)
                        scaleX = totalScale
                        scaleY = totalScale
                        translationY = -hop * HOP_HEIGHT_DP.dp.toPx()
                        rotationY = anims.flipAngle.value
                        cameraDistance = FLIP_CAMERA_DISTANCE * density
                    }
                    .shadow(
                        elevation = UthDimens.Elevation.QrFab,
                        shape = outerShape,
                        ambientColor = haloColor,
                        spotColor = haloColor,
                    )
                    .clip(outerShape)
                    .background(surfaceRingColor)
                    .padding(UthDimens.Size.QrFabRingBorder)
                    .clip(innerShape),
                contentAlignment = Alignment.Center,
            ) {
                if (showUthFace) {
                    UthEmblemFace(
                        innerShape = innerShape,
                        sheenProgress = { anims.sheenProgress.value },
                    )
                } else {
                    val extended = UthTheme.extendedColors
                    val glyphColor = extended.headerOnGradient
                    val rimTopColor = if (extended.isLight) {
                        glyphColor.copy(alpha = LIGHT_SPECULAR_ALPHA)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = DARK_RIM_ALPHA)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(extended.headerGradientStart, extended.headerGradientEnd),
                                    start = Offset.Zero,
                                    end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
                                ),
                            )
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
                }
            }
        }

        Spacer(modifier = Modifier.height(UthDimens.Spacing.Xs))

        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

@Composable
private fun UthEmblemFace(
    innerShape: RoundedCornerShape,
    sheenProgress: () -> Float,
) {
    val extended = UthTheme.extendedColors
    val faceBrush = if (extended.isLight) {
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
                MaterialTheme.colorScheme.primaryContainer,
                extended.headerGradientEnd,
            ),
            start = Offset.Zero,
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
        )
    }
    val borderColor = if (extended.isLight) {
        MaterialTheme.colorScheme.primary.copy(alpha = UTH_LIGHT_BORDER_ALPHA)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = DARK_RIM_ALPHA)
    }
    val uthTextColor = if (extended.isLight) {
        MaterialTheme.colorScheme.primary
    } else {
        extended.headerOnGradient
    }
    val sheenColor = extended.headerOnGradient

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { rotationY = HALF_ROTATION_DEG }
            .background(faceBrush)
            .border(width = UthDimens.Size.Stroke, color = borderColor, shape = innerShape),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.tickets_logo_abbr),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Black,
                fontSize = UTH_WORDMARK_SP.sp,
                lineHeight = UTH_WORDMARK_LINE_SP.sp,
                letterSpacing = UTH_WORDMARK_TRACKING_SP.sp,
                color = uthTextColor,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(modifier = Modifier.height(UthDimens.Spacing.Xxs))
            Box(
                modifier = Modifier
                    .width(UTH_ACCENT_WIDTH_DP.dp)
                    .height(UTH_ACCENT_HEIGHT_DP.dp)
                    .clip(UthDimens.Radius.PillShape)
                    .background(MaterialTheme.colorScheme.secondary),
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val progress = sheenProgress()
            if (progress > 0f && progress < 1f) {
                val w = size.width
                val h = size.height
                val bandWidth = w * SHEEN_BAND_WIDTH_RATIO
                val lead = (w + h + bandWidth) * progress
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            sheenColor.copy(alpha = SHEEN_MAX_ALPHA),
                            Color.Transparent,
                        ),
                        start = Offset(lead - bandWidth, 0f),
                        end = Offset(lead, bandWidth),
                    ),
                    size = size,
                )
            }
        }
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
    val anims = rememberQrScanAnimatables(reduceMotion = reduceMotion, enableFlip = false)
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
