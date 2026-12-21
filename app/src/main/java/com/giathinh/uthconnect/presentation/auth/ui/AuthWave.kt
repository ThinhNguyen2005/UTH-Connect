package com.giathinh.uthconnect.presentation.auth.ui

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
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

private const val PASSWORD_PHASE = 0.48f

internal fun authDirection(from: AuthScreenStep, to: AuthScreenStep): Int {
    if (from.isRecovery() || to.isRecovery()) return 0
    return to.wavePosition().compareTo(from.wavePosition())
}

private fun AuthScreenStep.isRecovery(): Boolean {
    return this == AuthScreenStep.ResetPassword || this == AuthScreenStep.VerifyEmail
}

internal fun AuthScreenStep.wavePosition(): Float = when (this) {
    AuthScreenStep.FirstTimeSetup -> 1f
    AuthScreenStep.Password -> PASSWORD_PHASE
    else -> 0f
}

/** Decorative only. Shares scroll with the header, never installs a pointer handler. */
@Composable
internal fun AuthWave(step: AuthScreenStep) {
    if (step.isRecovery()) return
    val owner = LocalLifecycleOwner.current
    val preview = LocalInspectionMode.current || !LocalView.current.isHardwareAccelerated
    val field = remember(preview) {
        if (!preview && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) createAuthField() else null
    }
    val phase = remember { Animatable(-0.6f) }
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(step) { phase.animateTo(step.wavePosition(), tween(740)) }
    LaunchedEffect(owner, step, field) {
        seconds.floatValue = 0f
        if (field == null) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = withFrameNanos { it }
            // A finite pulse avoids an idle render loop. Discard background time.
            while (seconds.floatValue < 5.2f) {
                val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
                if (scale == 0f) {
                    seconds.floatValue = 0f
                    break
                }
                val now = withFrameNanos { it }
                if (now - last >= 30_000_000L) {
                    seconds.floatValue += (now - last) / 1_000_000_000f / scale
                    last = now
                }
            }
        }
    }
    val scheme = MaterialTheme.colorScheme
    val colors = remember(scheme) {
        listOf(scheme.tertiaryContainer, scheme.tertiary, scheme.secondary, scheme.primary)
    }
    val path = remember { Path() }
    Canvas(Modifier.fillMaxWidth().height(UthDimens.Layout.AuthWaveHeight).clipToBounds()) {
        val w = size.width
        val h = size.height
        val p = phase.value
        colors.forEachIndexed { index, color ->
            val k = (p * 1.6f - index * 0.08f).coerceIn(-1f, 1f)
            val y = h * (0.14f + index * 0.115f)
            path.reset()
            path.moveTo(0f, y + h * 0.16f * k)
            path.cubicTo(
                w * 0.32f,
                y + h * (0.68f - k),
                w * 0.64f,
                y + h * (k - 0.58f),
                w,
                y - h * 0.12f * k,
            )
            path.lineTo(w, h * (0.92f - k * 0.09f))
            path.cubicTo(w * 0.65f, h * 0.65f, w * 0.38f, h * 1.13f, 0f, h * 0.88f)
            path.close()
            drawPath(path, color)
        }
        clipPath(path) {
            if (field != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                field.draw(this, seconds.floatValue)
            } else {
                val pitch = maxOf(UthDimens.Spacing.Sm.toPx(), w / 56f)
                for (x in 0..(w / pitch).toInt()) {
                    for (y in 0..(h / pitch).toInt()) {
                        val start = Offset(x * pitch, y * pitch)
                        drawLine(
                            scheme.onPrimary.copy(alpha = 0.38f),
                            start,
                            start + Offset(pitch * 0.38f, pitch * 0.22f * sin(x * 0.25f)),
                            UthDimens.Size.Stroke.toPx(),
                        )
                    }
                }
            }
        }
    }
}
