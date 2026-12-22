package com.giathinh.uthconnect.core.designsystem.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.view.View
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest
import kotlin.coroutines.coroutineContext

@Composable
internal fun FallingBackground(effect: BackgroundEffect, paused: Boolean) {
    val motion = remember { SnowMotion() }
    val owner = LocalLifecycleOwner.current
    val view = LocalView.current
    val preview = LocalInspectionMode.current
    LaunchedEffect(owner, paused, preview, view) {
        if (paused || preview) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            motion.runWhileVisible(view)
        }
    }
    val enabled = !paused && motion.running.value
    val layer = Modifier.graphicsLayer {}
    when (effect) {
        BackgroundEffect.PETALS -> FallingPetals(motion.time, enabled, layer)
        BackgroundEffect.SNOW -> SnowBackground(animatedTime = motion.time, enableParallax = enabled, modifier = layer)
        BackgroundEffect.WAVES -> Unit
    }
}

private class SnowMotion {
    val time = mutableFloatStateOf(0f)
    val running = mutableStateOf(false)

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
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        try {
            saver.value = power?.isPowerSaveMode == true
            val scale = coroutineContext[MotionDurationScale]
            snapshotFlow { if (saver.value) 0f else scale?.scaleFactor ?: 1f }
                .collectLatest { speed ->
                    if (speed > 0f) animate(speed)
                }
        } finally {
            context.unregisterReceiver(receiver)
        }
    }

    private suspend fun animate(scale: Float) {
        running.value = true
        try {
            var last = withInfiniteAnimationFrameMillis { it }
            var deadline = last + FRAME_INTERVAL_MS
            while (true) {
                val now = withInfiniteAnimationFrameMillis { it }
                if (now + FRAME_TOLERANCE_MS < deadline) continue
                val dt = (now - last).coerceIn(MIN_FRAME_MS, MAX_FRAME_MS)
                last = now
                deadline = maxOf(deadline + FRAME_INTERVAL_MS, now.toDouble() + FRAME_TOLERANCE_MS)
                time.floatValue = (time.floatValue + dt / scale) % BACKGROUND_LOOP_MS
            }
        } finally {
            running.value = false
        }
    }

    private companion object {
        const val FRAME_INTERVAL_MS = 1000.0 / 60
        const val FRAME_TOLERANCE_MS = 1
        const val MIN_FRAME_MS = 0L
        const val MAX_FRAME_MS = 64L
    }
}
