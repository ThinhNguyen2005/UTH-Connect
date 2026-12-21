package com.giathinh.uthconnect.presentation.auth.ui

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import kotlin.math.sin

/** One entrance per composed slot. Only the graphics layer reads the animated value. */
@Composable
internal fun Modifier.authEntrance(delay: Int, distance: Float = 12f): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(340, delayMillis = delay)) }
    return graphicsLayer {
        alpha = progress.value
        translationY = distance.dp.toPx() * (1f - progress.value)
    }
}

private const val PASSWORD_PHASE = 0.5f

internal fun authDirection(from: AuthScreenStep, to: AuthScreenStep): Int {
    if (from.isRecovery() || to.isRecovery()) return 0
    return to.wavePosition().compareTo(from.wavePosition())
}

private fun AuthScreenStep.isRecovery() = this == AuthScreenStep.ResetPassword || this == AuthScreenStep.VerifyEmail

internal fun AuthScreenStep.wavePosition(): Float = when (this) {
    AuthScreenStep.FirstTimeSetup -> 1f
    AuthScreenStep.Password -> PASSWORD_PHASE
    else -> 0f
}

/** The inset-aware content scrolls independently over this non-interactive background. */
@Composable
internal fun AuthWave(step: AuthScreenStep, paused: Boolean) {
    val owner = LocalLifecycleOwner.current
    val scheme = MaterialTheme.colorScheme
    val preview = LocalInspectionMode.current || !LocalView.current.isHardwareAccelerated
    val field = remember(preview, scheme) {
        if (!preview && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            createAuthField(scheme.primary.toArgb(), scheme.secondary.toArgb())
        } else {
            null
        }
    }
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val typing = remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    val quiet = paused || typing.value || step.isRecovery()
    val phase = remember { Animatable(-0.5f) }
    val drift = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(owner, step, quiet) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val target = step.wavePosition()
            if (phase.value != target) phase.animateTo(target, tween(if (quiet) 180 else 940))
        }
    }
    LaunchedEffect(owner, quiet, field) {
        if (quiet || field == null) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var previous = withInfiniteAnimationFrameMillis { it }
            while (true) {
                val now = withInfiniteAnimationFrameMillis { it }
                val speed = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
                if (speed <= 0f) break
                val elapsed = now - previous
                if (elapsed >= 40L) {
                    drift.floatValue = (drift.floatValue + elapsed.coerceAtMost(100L) / 16000f / speed) % 1f
                    previous = now
                }
            }
        }
    }

    val fallback = remember(scheme) {
        Brush.verticalGradient(listOf(scheme.primary.copy(alpha = 0.045f), scheme.primary.copy(alpha = 0f)))
    }
    Canvas(Modifier.fillMaxSize()) {
        val band = Size(size.width, minOf(size.height * 0.3f, size.width * 0.67f))
        if (band.minDimension <= 0f) return@Canvas
        if (field != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            field.draw(this, band, phase.value, drift.floatValue)
            rotate(180f) {
                field.draw(this, band, phase.value, drift.floatValue)
            }
        } else {
            // One static wash plus a sparse wave of dots. No clock or off-screen layer.
            repeat(2) { side ->
                rotate(side * 180f) {
                    drawRect(fallback, size = band)
                    val pitch = maxOf(UthDimens.Spacing.Sm.toPx(), band.width / 44f)
                    for (column in 0..(band.width / pitch).toInt()) {
                        val x = column * pitch
                        val y = band.height * (0.42f + 0.18f * sin(x / band.width * 6.28f))
                        for (row in 0..4) {
                            drawCircle(
                                scheme.primary.copy(alpha = 0.035f - row * 0.006f),
                                UthDimens.Size.Stroke.toPx(),
                                Offset(x, y + row * band.height * 0.045f),
                            )
                        }
                    }
                }
            }
        }
    }
}
