package com.giathinh.uthconnect.presentation.auth.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.sin

@Composable
internal fun Modifier.authDotMatrix(responsive: Boolean): Modifier {
    val tint = MaterialTheme.colorScheme.primary
    val opacity = animateFloatAsState(if (responsive) 1f else 0f, tween(650))
    val pulse = remember(responsive) { Animatable(0f) }
    val touch = if (responsive) {
        Modifier.pointerInput(Unit) {
            coroutineScope {
                awaitEachGesture {
                    // Observe only the down event. Never consume gestures or retain touch positions.
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!pulse.isRunning) {
                        launch {
                            pulse.animateTo(1f, tween(480))
                            pulse.snapTo(0f)
                        }
                    }
                }
            }
        }
    } else {
        Modifier
    }
    return then(touch).drawWithCache {
        val pitch = maxOf(UthDimens.Spacing.Sm.toPx(), size.width / 50f, size.height / 110f)
        val rows = (size.height / pitch).toInt()
        val columns = (size.width / pitch).toInt()
        val dots = buildList(rows * columns) {
            for (row in 0 until rows) {
                for (column in 0 until columns) {
                    add(Offset((column + 0.5f) * pitch, (row + 0.5f) * pitch))
                }
            }
        }
        val ink = Brush.verticalGradient(
            0f to tint.copy(alpha = 0.24f),
            0.4f to tint.copy(alpha = 0.075f),
            0.6f to tint.copy(alpha = 0.075f),
            1f to tint.copy(alpha = 0.24f),
        )
        onDrawBehind {
            if (opacity.value == 0f) return@onDrawBehind
            val swell = if (responsive) sin(pulse.value * Math.PI).toFloat() else 0f
            drawPoints(
                dots,
                PointMode.Points,
                ink,
                pitch * (0.26f + 0.09f * swell),
                StrokeCap.Round,
                alpha = opacity.value,
            )
        }
    }
}
