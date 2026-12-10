package com.giathinh.uthconnect.core.designsystem.component

import android.content.Context
import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

enum class UthHapticEvent {
    SUCCESS,
    ERROR,
}

interface UthHapticPerformer {
    fun perform(event: UthHapticEvent): Boolean
}

internal fun isDeviceHapticAllowed(
    hasVibrator: Boolean,
    systemHapticEnabled: Boolean,
): Boolean = hasVibrator && systemHapticEnabled

private fun Context.hasHardwareVibrator(): Boolean {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    return vibrator?.hasVibrator() == true
}

private fun Context.isSystemHapticEnabled(): Boolean = runCatching {
    Settings.System.getInt(contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0
}.getOrDefault(false)

/**
 * Phản hồi rung nhẹ tuân thủ cài đặt hệ thống (không dùng cờ cưỡng bức).
 * Luôn đi kèm thông báo chữ (snackbar/banner).
 */
@Composable
fun rememberUthHapticPerformer(): UthHapticPerformer {
    val view = LocalView.current
    return remember(view) { AndroidViewHapticPerformer(view) }
}

private class AndroidViewHapticPerformer(
    private val view: View,
) : UthHapticPerformer {
    override fun perform(event: UthHapticEvent): Boolean {
        val context = view.context
        if (!isDeviceHapticAllowed(context.hasHardwareVibrator(), context.isSystemHapticEnabled())) {
            return false
        }
        val constant = when (event) {
            UthHapticEvent.SUCCESS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }

            UthHapticEvent.ERROR -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
        }
        return view.performHapticFeedback(constant)
    }
}
