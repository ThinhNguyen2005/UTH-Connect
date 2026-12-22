package com.giathinh.uthconnect.core.designsystem.background

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import com.giathinh.uthconnect.core.designsystem.theme.PetalHighlightDark
import com.giathinh.uthconnect.core.designsystem.theme.PetalHighlightLight
import com.giathinh.uthconnect.core.designsystem.theme.PetalShadowDark
import com.giathinh.uthconnect.core.designsystem.theme.PetalShadowLight
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class Petal(random: Random, val layer: Int) {
    val phase = random.nextFloat()
    val column = random.nextFloat()
    val falls = wholeLoops(32000f - layer * 7000f + random.nextFloat() * 4500f)
    val sway = random.nextInt(330, 560)
    val flutter = random.nextInt(450, 810)
    val spin = random.nextInt(95, 210) * if (random.nextBoolean()) 1 else -1
    val radius = (4f + layer * 2f) * (0.8f + random.nextFloat() * 0.4f)
    val fadeAt = 0.64f + random.nextFloat() * 0.36f
}

@Composable
internal fun FallingPetals(animatedTime: State<Float>, enableParallax: Boolean, modifier: Modifier) {
    val tilt = rememberParallaxState(enableParallax, sensitivity = 0.2f)
    val petals = remember {
        val random = Random(2027)
        List(36) { Petal(random, it / 12) }
    }
    val outline = remember {
        Path().apply {
            moveTo(0f, 1f)
            cubicTo(-0.9f, 0.24f, -0.85f, -1.2f, -0.16f, -0.96f)
            lineTo(0f, -0.71f)
            lineTo(0.16f, -0.96f)
            cubicTo(0.98f, -1.1f, 0.58f, 0.54f, 0f, 1f)
            close()
        }
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val tint = remember(dark) {
        Brush.linearGradient(
            colors = if (dark) {
                listOf(PetalHighlightDark, PetalShadowDark)
            } else {
                listOf(PetalHighlightLight, PetalShadowLight)
            },
            start = Offset(-0.5f, -1f),
            end = Offset(0.4f, 1f),
        )
    }
    Canvas(modifier.fillMaxSize()) {
        val cycle = animatedTime.value / BACKGROUND_LOOP_MS
        val angle = TWO_PI * cycle
        val wind = sin(angle * 150) + 0.35f * sin(angle * 360)
        val tiltX = tilt.tiltX.value * density
        val tiltY = tilt.tiltY.value * density
        for (petal in petals) {
            val progress = fract(cycle * petal.falls + petal.phase)
            val fade = minOf(progress / 0.08f, (petal.fadeAt - progress) / 0.18f, 1f)
            if (fade <= 0f) continue
            val depth = 0.4f + petal.layer * 0.3f
            val sway = sin(angle * petal.sway + TWO_PI * petal.phase)
            val flutter = cos(angle * petal.flutter + TWO_PI * petal.column)
            val x = size.width * (petal.column + depth * (0.08f * sway + 0.06f * wind))
            val y = size.height * progress + 5f * density * flutter
            val radius = petal.radius * density
            val alpha = fade * fade * (3f - 2f * fade) * depth * 0.62f
            withTransform({
                translate(x + tiltX * depth * 18f, y + tiltY * depth * 18f)
                rotate(360f * (cycle * petal.spin + petal.phase) + 38f * sway, Offset.Zero)
                scale(radius * (0.16f + 0.84f * abs(flutter)), radius, Offset.Zero)
            }) {
                drawPath(outline, tint, alpha)
            }
        }
    }
}
