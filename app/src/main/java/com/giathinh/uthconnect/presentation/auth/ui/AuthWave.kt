package com.giathinh.uthconnect.presentation.auth.ui

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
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

/** Decorative only. Shares scroll with the header, never installs a pointer handler. */
@Composable
internal fun AuthWave(step: AuthScreenStep) {
    AnimatedVisibility(
        visible = !step.isRecovery(),
        enter = fadeIn(tween(260)) + expandVertically(tween(260)),
        exit = fadeOut(tween(160)) + shrinkVertically(tween(220)),
    ) {
        AuthWaveSurface(step)
    }
}

@Composable
private fun AuthWaveSurface(step: AuthScreenStep) {
    val owner = LocalLifecycleOwner.current
    val preview = LocalInspectionMode.current || !LocalView.current.isHardwareAccelerated
    val field = remember(preview) {
        if (!preview && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) createAuthField() else null
    }
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val typing = remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    val target = step.wavePosition()
    val phase = remember { Animatable(-0.5f) }
    LaunchedEffect(owner, step, typing.value) {
        if (step.isRecovery()) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (typing.value) {
                phase.animateTo(target, tween(150))
            } else if (phase.value != target) {
                phase.animateTo(target, tween(940))
            }
        }
    }

    val scheme = MaterialTheme.colorScheme
    val feather = remember(scheme) {
        val paper = scheme.background
        val clear = paper.copy(alpha = 0f)
        Brush.horizontalGradient(
            0f to paper,
            0.055f to paper.copy(alpha = 0.72f),
            0.13f to paper.copy(alpha = 0.18f),
            0.21f to clear,
            0.79f to clear,
            0.87f to paper.copy(alpha = 0.18f),
            0.945f to paper.copy(alpha = 0.72f),
            1f to paper,
        )
    }
    val brushes = remember(scheme) {
        val ink = scheme.primary
        val glow = lerp(ink, scheme.onPrimary, 0.24f)
        val deep = lerp(ink, scheme.onBackground, 0.32f)
        val gold = scheme.secondary
        listOf(
            Brush.horizontalGradient(listOf(ink.copy(alpha = 0.07f), glow.copy(alpha = 0.48f), ink.copy(alpha = 0.1f))),
            Brush.horizontalGradient(listOf(glow, scheme.tertiary, ink, glow)),
            Brush.horizontalGradient(listOf(ink, gold, gold, glow)),
            Brush.horizontalGradient(listOf(deep, ink, deep, ink)),
        )
    }
    val path = remember { Path() }
    Canvas(Modifier.fillMaxWidth().height(UthDimens.Layout.AuthWaveHeight).clipToBounds()) {
        val w = size.width
        val h = size.height
        val p = phase.value
        brushes.forEachIndexed { index, brush ->
            // Two smooth crests shift independently. The gold seam tracks the front ribbon.
            val layer = minOf(index, 2)
            val angle = p * 4.2f - layer * 0.52f
            val left = w * (0.25f + 0.11f * sin(angle))
            val right = w * (0.73f + 0.1f * sin(angle + 1.2f))
            val drift = 0.095f * sin(angle - 0.7f)
            val seam = if (index == 3) 0.021f else 0f
            val level = layer * 0.125f + seam
            val trough = h * (0.34f + level + drift)
            val crest = h * (0.15f + level - drift)
            val edge = h * (0.39f + level * 0.42f)
            val span = (right - left) * 0.42f
            path.reset()
            path.moveTo(0f, edge)
            path.cubicTo(left * 0.4f, edge, left * 0.6f, trough, left, trough)
            path.cubicTo(left + span, trough, right - span, crest, right, crest)
            path.cubicTo(right + (w - right) * 0.5f, crest, w * 0.92f, edge, w, edge)
            path.cubicTo(w * 0.75f, h * 0.82f, w * 0.7f, h * 0.7f, w * 0.5f, h * 0.81f)
            path.cubicTo(w * 0.3f, h * 0.92f, w * 0.15f, h * 0.92f, 0f, edge)
            path.close()
            drawPath(path, brush, alpha = if (index == 2) 0.68f else 0.92f)
        }
        clipPath(path) {
            if (field != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                field.draw(this, p)
            } else {
                val pitch = maxOf(UthDimens.Spacing.Sm.toPx(), w / 56f)
                for (x in 0..(w / pitch).toInt()) {
                    for (y in 0..(h / pitch).toInt()) {
                        val start = Offset(x * pitch, y * pitch)
                        drawLine(
                            scheme.onPrimary.copy(alpha = 0.18f),
                            start,
                            start + Offset(pitch * 0.38f, pitch * 0.22f * sin(x * 0.25f)),
                            UthDimens.Size.Stroke.toPx(),
                        )
                    }
                }
            }
        }
        // Feather the entire composite, including the fallback grid, into the scaffold.
        drawRect(feather)
    }
}
