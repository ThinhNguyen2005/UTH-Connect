package com.giathinh.uthconnect.core.designsystem.background

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

internal enum class BackgroundEffect(val id: String) {
    WAVES("line_waves"),
    SNOW("snowfall"),
    PETALS("falling_petals"),
}

internal class BackgroundPreference(context: Context) {
    private val prefs = context.getSharedPreferences("visual_preferences", Context.MODE_PRIVATE)
    private val selected = mutableStateOf(readEffect())
    val effect get() = selected.value

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == KEY) refresh()
    }

    fun select(effect: BackgroundEffect) {
        prefs.edit().putString(KEY, effect.id).apply()
    }

    fun observe() {
        prefs.registerOnSharedPreferenceChangeListener(listener)
        refresh()
    }

    fun stop() = prefs.unregisterOnSharedPreferenceChangeListener(listener)

    private fun refresh() {
        selected.value = readEffect()
    }

    private fun readEffect(): BackgroundEffect {
        val id = prefs.getString(KEY, null)
        if (id == null && prefs.getBoolean("snowfall", false)) return BackgroundEffect.SNOW
        return BackgroundEffect.entries.firstOrNull { it.id == id } ?: BackgroundEffect.WAVES
    }

    private companion object {
        const val KEY = "background_effect"
    }
}

@Composable
internal fun rememberBackgroundPreference(): BackgroundPreference {
    val context = LocalContext.current.applicationContext
    val preference = remember(context) { BackgroundPreference(context) }
    DisposableEffect(preference) {
        preference.observe()
        onDispose { preference.stop() }
    }
    return preference
}
