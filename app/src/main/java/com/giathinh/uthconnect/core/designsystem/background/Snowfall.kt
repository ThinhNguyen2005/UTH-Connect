package com.giathinh.uthconnect.core.designsystem.background

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = 6.2831855f

private class Flake(val layer: Int, random: Random) {
    val x = random.nextFloat()
    val phase = random.nextFloat()
    val end = 0.48f + random.nextFloat() * 0.52f
    val cycles = random.nextInt(16, 21) + layer * layer * 4
    val sway = random.nextInt(34, 72)
    val turns = random.nextInt(-5, 6)
}

@Composable
internal fun Snowfall(paused: Boolean) {
    val owner = LocalLifecycleOwner.current
    val time = remember { mutableFloatStateOf(0f) }
    val preview = LocalInspectionMode.current
    LaunchedEffect(owner, paused, preview) {
        if (paused || preview) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = withInfiniteAnimationFrameMillis { it }
            while (true) {
                val now = withInfiniteAnimationFrameMillis { it }
                val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
                if (scale <= 0f) break
                // Ten-minute seamless cycle. Clamp stalls after a busy frame.
                time.floatValue = (time.floatValue + (now - last).coerceIn(0L, 64L) / 600000f / scale) % 1f
                last = now
            }
        }
    }
    val density = LocalDensity.current.density
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val ink = if (dark) Color.White else Color(0xFF425E80)
    val flakes = remember {
        val random = Random(2026)
        List(56) { Flake(it * 3 / 56, random) }
    }
    val shapes = remember(density) { List(3) { snowPath((3f + it * 1.6f) * density) } }
    val stroke = remember(density) { Stroke(width = density * 0.72f) }
    val blur = remember(ink, density) {
        Brush.radialGradient(listOf(ink, ink.copy(alpha = 0f)), Offset.Zero, 4f * density)
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer {}) {
        val t = time.floatValue
        val wind = sin(TAU * 39 * t) + 0.4f * sin(TAU * 71 * t)
        for (flake in flakes) {
            val y = (flake.phase + t * flake.cycles) % 1f
            if (y >= flake.end) continue
            val fade = minOf(y / 0.07f, (flake.end - y) / 0.16f, 1f)
            val alpha = fade * fade * (3f - 2f * fade) * (0.16f + flake.layer * 0.09f)
            val drift = wind + sin(TAU * (t * flake.sway + flake.phase))
            val x = flake.x + drift * (0.014f + flake.layer * 0.012f)
            translate(x * size.width, y * size.height) {
                if (flake.layer == 0) {
                    drawCircle(blur, 4f * density, Offset.Zero, alpha)
                } else {
                    rotate(360f * (flake.phase + t * flake.turns), Offset.Zero) {
                        drawPath(shapes[flake.layer], ink, alpha, stroke)
                    }
                }
            }
        }
    }
}

private fun snowPath(radius: Float) = Path().apply {
    repeat(6) { arm ->
        val angle = arm * PI / 3
        val x = radius * cos(angle).toFloat()
        val y = radius * sin(angle).toFloat()
        moveTo(0f, 0f)
        lineTo(x, y)
        moveTo(x * 0.8f - y * 0.22f, y * 0.8f + x * 0.22f)
        lineTo(x * 0.55f, y * 0.55f)
        lineTo(x * 0.8f + y * 0.22f, y * 0.8f - x * 0.22f)
    }
}
