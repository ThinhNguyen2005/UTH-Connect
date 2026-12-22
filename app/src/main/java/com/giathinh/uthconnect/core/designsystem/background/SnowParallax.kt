/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-manager
 * Adapted for UTH-Connect on 2026-12-21. See assets/licenses/morphe/NOTICE.txt.
 */

package com.giathinh.uthconnect.core.designsystem.background

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.roundToInt

private const val TILT_TARGET_THRESHOLD = 0.02f
private const val MAX_TILT_ACCELERATION = 3f
internal const val BACKGROUND_LOOP_MS = 3_600_000f

internal const val TWO_PI = 2f * PI.toFloat()

/** How many times a motion of about [periodMs] fits into [BACKGROUND_LOOP_MS], at least once. */
internal fun wholeLoops(periodMs: Float): Int = (BACKGROUND_LOOP_MS / periodMs).roundToInt().coerceAtLeast(1)

internal fun fract(value: Float) = value - floor(value)

@Composable
internal fun rememberCompletionPulse(
    patchingCompleted: Boolean,
    riseMillis: Int,
    fallMillis: Int,
    peak: Float = 1f,
    riseEasing: Easing = FastOutSlowInEasing,
): State<Float> {
    val pulse = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(patchingCompleted) {
        if (!patchingCompleted) return@LaunchedEffect
        scope.launch {
            pulse.snapTo(0f)
            pulse.animateTo(peak, tween(riseMillis, easing = riseEasing))
            pulse.animateTo(0f, tween(fallMillis, easing = FastOutSlowInEasing))
        }
    }
    return pulse.asState()
}

/**
 * Parallax sensor state holder. [tiltX] and [tiltY] follow the screen's own axes and never leave
 * the range of plus or minus [maxTilt].
 */
internal data class ParallaxState(
    val tiltX: State<Float>,
    val tiltY: State<Float>,
    val maxTilt: Float,
)

/**
 * Reusable parallax effect using device accelerometer
 * Returns ParallaxState with current tilt values as State objects
 *
 * @param enableParallax Whether parallax effect is enabled
 * @param sensitivity Multiplier for tilt sensitivity (default 0.3f)
 */
@Composable
internal fun rememberParallaxState(
    enableParallax: Boolean,
    sensitivity: Float = 0.3f,
): ParallaxState {
    val smoothTiltX = remember { Animatable(0f) }
    val smoothTiltY = remember { Animatable(0f) }
    val tiltTarget = remember { MutableStateFlow(Offset.Zero) }

    // A single pair of springs chases the latest target. Starting a fresh pair per sensor event
    // meant a hundred coroutines a second, each cancelling the spring the one before had just begun
    LaunchedEffect(enableParallax) {
        if (!enableParallax) {
            tiltTarget.value = Offset.Zero
            smoothTiltX.snapTo(0f)
            smoothTiltY.snapTo(0f)
            return@LaunchedEffect
        }

        tiltTarget.collectLatest { target ->
            coroutineScope {
                launch {
                    smoothTiltX.animateTo(
                        targetValue = target.x,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessLow,
                        ),
                    )
                }
                launch {
                    smoothTiltY.animateTo(
                        targetValue = target.y,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessLow,
                        ),
                    )
                }
            }
        }
    }

    // Registered only while resumed: the background outlives a stopped activity, and a listener
    // left running would keep the accelerometer awake for an app nobody is looking at
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val view = LocalView.current
    LaunchedEffect(enableParallax, lifecycleOwner, view) {
        if (!enableParallax) return@LaunchedEffect

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        // No accelerometer available
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return@LaunchedEffect

        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Calibration belongs to one registration, so the baseline resets with the listener itself
            var baselineX = 0f
            var baselineY = 0f
            var calibratedRotation = -1
            val display = view.display ?: return@repeatOnLifecycle

            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val rotation = display.rotation
                    val (screenX, screenY) = event.toScreenAxes(rotation)

                    // The activity handles rotation itself, so the listener survives it. A pose
                    // calibrated for the old orientation would read as a steep tilt in the new one
                    if (rotation != calibratedRotation) {
                        baselineX = screenX
                        baselineY = screenY
                        calibratedRotation = rotation
                    }

                    val rawTiltX = (screenX - baselineX)
                        .coerceIn(-MAX_TILT_ACCELERATION, MAX_TILT_ACCELERATION)
                    val rawTiltY = -(screenY - baselineY)
                        .coerceIn(-MAX_TILT_ACCELERATION, MAX_TILT_ACCELERATION)
                    val target = Offset(rawTiltX * sensitivity, rawTiltY * sensitivity)

                    // Sensor noise alone would retarget the springs forever, keeping the frame clock
                    // awake even with the device flat on a table
                    if ((target - tiltTarget.value).getDistance() > TILT_TARGET_THRESHOLD) {
                        tiltTarget.value = target
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                    // Ignored: accuracy updates do not affect the spring parallax baseline.
                }
            }

            // The spring does the smoothing, so a faster stream only produces targets it never reaches
            sensorManager.registerListener(
                listener,
                accelerometer,
                SensorManager.SENSOR_DELAY_UI,
            )
            try {
                awaitCancellation()
            } finally {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    // Return State objects directly
    return ParallaxState(
        tiltX = smoothTiltX.asState(),
        tiltY = smoothTiltY.asState(),
        maxTilt = MAX_TILT_ACCELERATION * sensitivity,
    )
}

/**
 * The accelerometer reading along the screen's x and y axes for a display at [rotation]. The sensor
 * reports in the device's natural orientation, whichever way the screen is turned.
 */
private fun SensorEvent.toScreenAxes(rotation: Int): Pair<Float, Float> {
    val x = values[0]
    val y = values[1]
    return when (rotation) {
        Surface.ROTATION_90 -> -y to x
        Surface.ROTATION_180 -> -x to -y
        Surface.ROTATION_270 -> y to -x
        else -> x to y
    }
}
