package com.giathinh.uthconnect.core.designsystem.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.view.Surface
import android.view.View
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.collectLatest
import kotlin.coroutines.coroutineContext
import kotlin.math.exp

// Interaction reference: MorpheApp/morphe-manager, AnimationSpecs.kt.
// Sensor callbacks and frame sampling both run on the main thread.
internal class SnowMotion {
    val time = mutableFloatStateOf(0f)
    var offset = Offset.Zero
        private set

    suspend fun runWhileVisible(view: View) {
        val context = view.context.applicationContext
        val power = context.getSystemService(PowerManager::class.java)
        val saver = mutableStateOf(power?.isPowerSaveMode == true)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                saver.value = power?.isPowerSaveMode == true
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        try {
            saver.value = power?.isPowerSaveMode == true
            val scale = coroutineContext[MotionDurationScale]
            snapshotFlow { if (saver.value) 0f else scale?.scaleFactor ?: 1f }
                .collectLatest { speed ->
                    if (speed > 0f) animate(view, speed)
                }
        } finally {
            context.unregisterReceiver(receiver)
        }
    }

    private suspend fun animate(view: View, scale: Float) {
        val manager = view.context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val tilt = SnowTilt(view)
        val registration = manager?.takeIf {
            sensor != null && it.registerListener(tilt, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        try {
            var last = withInfiniteAnimationFrameMillis { it }
            var deadline = last + 1000.0 / 60
            while (true) {
                val now = withInfiniteAnimationFrameMillis { it }
                if (now + 1 < deadline) continue
                val dt = (now - last).coerceIn(0L, 64L)
                last = now
                deadline = maxOf(deadline + 1000.0 / 60, now.toDouble() + 1)
                offset += (tilt.target - offset) * (1f - exp(-dt / 125f))
                time.floatValue = (time.floatValue + dt / 600000f / scale) % 1f
            }
        } finally {
            registration?.unregisterListener(tilt)
        }
    }
}

private class SnowTilt(private val view: View) : SensorEventListener {
    private var orientation = -1
    private var origin = Offset.Zero
    var target = Offset.Zero
        private set

    override fun onSensorChanged(event: SensorEvent) {
        val rotation = view.display?.rotation ?: return
        val reading = Offset(event.values[0], event.values[1])
        if (orientation != rotation) {
            orientation = rotation
            origin = reading
            target = Offset.Zero
            return
        }
        val delta = reading - origin
        val x = delta.x.coerceIn(-3f, 3f) * 0.2f
        val y = delta.y.coerceIn(-3f, 3f) * 0.2f
        val next = when (rotation) {
            Surface.ROTATION_90 -> Offset(-y, -x)
            Surface.ROTATION_180 -> Offset(-x, y)
            Surface.ROTATION_270 -> Offset(y, x)
            else -> Offset(x, -y)
        }
        if ((next - target).getDistanceSquared() > 0.0004f) target = next
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
