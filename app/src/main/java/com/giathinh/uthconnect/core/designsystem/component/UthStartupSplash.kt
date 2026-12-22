package com.giathinh.uthconnect.core.designsystem.component

import android.animation.ValueAnimator
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.util.lerp
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthBackgroundLight
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthNavy
import com.giathinh.uthconnect.core.designsystem.theme.UthNavyContainerLight
import com.giathinh.uthconnect.core.designsystem.theme.UthNavyLight
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTealBrand
import com.giathinh.uthconnect.core.designsystem.theme.White
import com.giathinh.uthconnect.core.designsystem.theme.wordmark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val STARTUP_SPLASH_TAG = "startup_splash_overlay"
internal const val STARTUP_LOGO_ASPECT_RATIO = 243f / 211f

internal enum class StartupSplashPhase { ENTERING, HOLDING, EXITING }

internal val StartupSplashPhaseKey = SemanticsPropertyKey<StartupSplashPhase>("StartupSplashPhase")
internal val StartupSplashExitProgressKey = SemanticsPropertyKey<Float>("StartupSplashExitProgress")

/** Long, gentle deceleration curve for silky lift-off and settle across splash and screens. */
internal val SplashSmoothOutEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
internal val SplashGentleInOutEasing = CubicBezierEasing(0.37f, 0f, 0.63f, 1f)

private const val GRADIENT_STOP_UPPER = 0.30f
private const val GRADIENT_STOP_MID = 0.56f
private const val GRADIENT_STOP_MIST = 0.80f
private const val GRADIENT_STOP_BOTTOM = 1f
private const val GRADIENT_START_OFFSET_FRACTION = -0.14f
private const val GRADIENT_EXIT_SHIFT_FRACTION = -0.08f
private const val GRADIENT_START_SCALE = 1.06f
private const val GRADIENT_BREATH_SCALE = 0.05f
private const val LOGO_START_SCALE = 0.86f
private const val LOGO_EXIT_SCALE = 0.96f
private const val WORDMARK_START_SCALE = 0.97f
private const val CENTER_BIAS_TOP_WEIGHT = 0.84f
private const val CENTER_BIAS_BOTTOM_WEIGHT = 1.16f
private const val ENTER_SLIDE_DIVISOR = 28
private const val EXIT_SLIDE_DIVISOR = 36
private const val SCREEN_ENTER_SCALE = 0.98f
private const val CONTENT_REVEAL_SCALE = 0.985f
private const val LOGO_EXIT_END = 0.72f
private const val BACKDROP_EXIT_START = 0.08f
private const val WHITE_EXIT_START = 0.05f
private const val WHITE_EXIT_END = 0.85f
private const val CONTENT_REVEAL_START = 0.15f

internal fun shouldExitStartupSplash(introDone: Boolean, appReady: Boolean): Boolean = introDone && appReady

internal fun calculateExitSegment(progress: Float, start: Float, end: Float): Float {
    val span = end - start
    if (span <= 0f) return if (progress >= end) 1f else 0f
    return ((progress - start) / span).coerceIn(0f, 1f)
}

internal fun calculateSplashGradientVerticalOffset(
    height: Float,
    gradientProgress: Float,
    exitProgress: Float,
): Float {
    if (height <= 0f) return 0f
    val enterOffset = lerp(height * GRADIENT_START_OFFSET_FRACTION, 0f, gradientProgress.coerceIn(0f, 1f))
    val exitOffset = lerp(0f, height * GRADIENT_EXIT_SHIFT_FRACTION, exitProgress.coerceIn(0f, 1f))
    return enterOffset + exitOffset
}

internal fun Modifier.splashContentReveal(
    active: Boolean,
    exitProgress: Animatable<Float, AnimationVector1D>,
): Modifier = if (!active) {
    this
} else {
    graphicsLayer {
        val reveal = calculateExitSegment(exitProgress.value, CONTENT_REVEAL_START, 1f)
        val eased = SplashSmoothOutEasing.transform(reveal)
        translationY = UthDimens.Size.SplashContentRevealOffset.toPx() * (1f - eased)
        val scale = lerp(CONTENT_REVEAL_SCALE, 1f, eased)
        scaleX = scale
        scaleY = scale
    }
}

internal fun uthScreenTransitionSpec(animationsEnabled: Boolean): ContentTransform {
    if (!animationsEnabled) {
        return ContentTransform(
            targetContentEnter = EnterTransition.None,
            initialContentExit = ExitTransition.None,
        )
    }
    val enter = fadeIn(
        animationSpec = tween(
            durationMillis = UthDimens.Motion.ScreenTransitionEnterMillis,
            easing = SplashSmoothOutEasing,
        ),
    ) + scaleIn(
        initialScale = SCREEN_ENTER_SCALE,
        animationSpec = tween(
            durationMillis = UthDimens.Motion.ScreenTransitionEnterMillis,
            easing = SplashSmoothOutEasing,
        ),
    ) + slideInVertically(
        animationSpec = tween(
            durationMillis = UthDimens.Motion.ScreenTransitionEnterMillis,
            easing = SplashSmoothOutEasing,
        ),
        initialOffsetY = { fullHeight -> fullHeight / ENTER_SLIDE_DIVISOR },
    )
    val exit = fadeOut(
        animationSpec = tween(
            durationMillis = UthDimens.Motion.ScreenTransitionExitMillis,
            easing = SplashSmoothOutEasing,
        ),
    ) + slideOutVertically(
        animationSpec = tween(
            durationMillis = UthDimens.Motion.ScreenTransitionExitMillis,
            easing = SplashSmoothOutEasing,
        ),
        targetOffsetY = { fullHeight -> -fullHeight / EXIT_SLIDE_DIVISOR },
    )
    return ContentTransform(
        targetContentEnter = enter,
        initialContentExit = exit,
        sizeTransform = SizeTransform(clip = false),
    )
}

/** Static UTH Connect vector mark reused when animations are disabled or auth retries later. */
@Composable
internal fun UthStartupBrandMark(
    modifier: Modifier = Modifier,
    tintWhite: Boolean = false,
) {
    val loadingLabel = stringResource(R.string.common_loading)
    Image(
        painter = painterResource(R.drawable.ic_uth_connect_logo),
        contentDescription = loadingLabel,
        colorFilter = if (tintWhite) ColorFilter.tint(White) else null,
        modifier = modifier
            .width(UthDimens.Size.SplashLogoWidth)
            .aspectRatio(STARTUP_LOGO_ASPECT_RATIO),
    )
}

/**
 * Full-screen atmospheric splash overlay using cached GPU gradient layers and staggered
 * cubic-bezier choreography so entrance, hold breathing, and upward exit run allocation-free.
 */
@Composable
internal fun UthStartupSplashOverlay(
    appReady: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    exitProgress: Animatable<Float, AnimationVector1D> = remember { Animatable(0f) },
    animationsEnabled: Boolean = ValueAnimator.areAnimatorsEnabled(),
) {
    val loadingLabel = stringResource(R.string.common_loading)
    if (!animationsEnabled) {
        LaunchedEffect(appReady) {
            if (appReady) onFinished()
        }
        Box(
            modifier = modifier
                .fillMaxSize()
                .testTag(STARTUP_SPLASH_TAG)
                .clearAndSetSemantics {
                    contentDescription = loadingLabel
                    this[StartupSplashPhaseKey] = StartupSplashPhase.HOLDING
                    this[StartupSplashExitProgressKey] = 0f
                },
            contentAlignment = Alignment.Center,
        ) {
            UthStartupBrandMark(tintWhite = false)
        }
        return
    }

    val gradientProgress = remember { Animatable(0f) }
    val logoProgress = remember { Animatable(0f) }
    val wordmarkProgress = remember { Animatable(0f) }
    var introDone by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf(StartupSplashPhase.ENTERING) }
    val appName = stringResource(R.string.app_name)

    LaunchedEffect(Unit) {
        launch {
            gradientProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = UthDimens.Motion.SplashGradientMillis,
                    easing = SplashSmoothOutEasing,
                ),
            )
        }
        launch {
            delay(UthDimens.Motion.SplashLogoDelayMillis.toLong())
            logoProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = UthDimens.Motion.SplashLogoMillis,
                    easing = SplashSmoothOutEasing,
                ),
            )
        }
        launch {
            delay(UthDimens.Motion.SplashWordmarkDelayMillis.toLong())
            wordmarkProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = UthDimens.Motion.SplashWordmarkMillis,
                    easing = SplashSmoothOutEasing,
                ),
            )
        }
        delay(UthDimens.Motion.SplashMinIntroMillis.toLong())
        introDone = true
        if (!appReady) {
            phase = StartupSplashPhase.HOLDING
        }
    }

    LaunchedEffect(introDone, appReady) {
        if (!shouldExitStartupSplash(introDone = introDone, appReady = appReady)) return@LaunchedEffect
        if (phase == StartupSplashPhase.EXITING) return@LaunchedEffect
        phase = StartupSplashPhase.EXITING
        exitProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = UthDimens.Motion.SplashExitMillis,
                easing = SplashSmoothOutEasing,
            ),
        )
        onFinished()
    }

    val infiniteTransition = rememberInfiniteTransition(label = "startupSplashBreath")
    val breathProgress = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = UthDimens.Motion.SplashBreathCycleMillis,
                easing = SplashGentleInOutEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "startupSplashBreathProgress",
    )

    val touchGuard = if (phase != StartupSplashPhase.EXITING) {
        Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent()
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(touchGuard)
            .testTag(STARTUP_SPLASH_TAG)
            .clearAndSetSemantics {
                contentDescription = loadingLabel
                this[StartupSplashPhaseKey] = phase
                this[StartupSplashExitProgressKey] = exitProgress.value
            },
    ) {
        // Base white matches the Android light window so frame 0 never flashes dark.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = 1f - calculateExitSegment(exitProgress.value, WHITE_EXIT_START, WHITE_EXIT_END)
                }
                .drawBehind {
                    drawRect(color = White)
                },
        )
        // Cached GPU gradient wash: zero per-frame Brush allocations during breathing and exit.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val g = gradientProgress.value
                    val e = calculateExitSegment(exitProgress.value, BACKDROP_EXIT_START, 1f)
                    val enterScale = lerp(GRADIENT_START_SCALE, 1f, g)
                    val breathScale = breathProgress.value * GRADIENT_BREATH_SCALE
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    scaleY = enterScale + breathScale
                    alpha = g * (1f - e)
                    translationY = calculateSplashGradientVerticalOffset(size.height, g, e)
                }
                .drawWithCache {
                    val brush = Brush.linearGradient(
                        0f to UthNavy,
                        GRADIENT_STOP_UPPER to UthNavyLight,
                        GRADIENT_STOP_MID to UthTealBrand,
                        GRADIENT_STOP_MIST to UthNavyContainerLight,
                        GRADIENT_STOP_BOTTOM to UthBackgroundLight,
                        start = Offset.Zero,
                        end = Offset(0f, size.height),
                    )
                    onDrawBehind {
                        drawRect(brush = brush)
                    }
                },
        )
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.weight(CENTER_BIAS_TOP_WEIGHT))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.graphicsLayer {
                    val exitLogo = calculateExitSegment(exitProgress.value, 0f, LOGO_EXIT_END)
                    val holdFloat = lerp(-1f, 1f, breathProgress.value) *
                        UthDimens.Size.SplashHoldFloatOffset.toPx() * (1f - exitLogo)
                    translationY = holdFloat - UthDimens.Size.SplashExitTravel.toPx() * exitLogo
                    alpha = 1f - exitLogo
                    val exitScale = lerp(1f, LOGO_EXIT_SCALE, exitLogo)
                    scaleX = exitScale
                    scaleY = exitScale
                },
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_uth_connect_logo),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(White),
                    modifier = Modifier
                        .width(UthDimens.Size.SplashLogoWidth)
                        .aspectRatio(STARTUP_LOGO_ASPECT_RATIO)
                        .graphicsLayer {
                            val p = logoProgress.value
                            alpha = p
                            translationY = UthDimens.Size.SplashLogoRevealOffset.toPx() * (1f - p)
                            val s = lerp(LOGO_START_SCALE, 1f, p)
                            scaleX = s
                            scaleY = s
                        },
                )
                Spacer(modifier = Modifier.height(UthDimens.Spacing.Lg))
                Text(
                    text = appName,
                    style = MaterialTheme.typography.headlineMedium.wordmark(),
                    color = White,
                    modifier = Modifier.graphicsLayer {
                        val p = wordmarkProgress.value
                        alpha = p
                        translationY = UthDimens.Size.SplashWordmarkRevealOffset.toPx() * (1f - p)
                        val s = lerp(WORDMARK_START_SCALE, 1f, p)
                        scaleX = s
                        scaleY = s
                    },
                )
            }
            Spacer(modifier = Modifier.weight(CENTER_BIAS_BOTTOM_WEIGHT))
        }
    }
}

@Preview(showBackground = true)
@Composable
internal fun UthStartupSplashOverlayPreview() {
    UthPreview(darkTheme = false) {
        UthStartupSplashOverlay(
            appReady = false,
            onFinished = {},
            animationsEnabled = true,
        )
    }
}
