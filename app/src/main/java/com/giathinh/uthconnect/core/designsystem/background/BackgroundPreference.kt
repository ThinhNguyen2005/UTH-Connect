package com.giathinh.uthconnect.core.designsystem.background

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

internal class BackgroundPreference(context: Context) {
    private val prefs = context.getSharedPreferences("visual_preferences", Context.MODE_PRIVATE)
    private val selected = mutableStateOf(prefs.getBoolean(KEY, false))
    val snowfall get() = selected.value

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == KEY) refresh()
    }

    fun selectSnowfall(enabled: Boolean) {
        prefs.edit().putBoolean(KEY, enabled).apply()
    }

    fun observe() {
        prefs.registerOnSharedPreferenceChangeListener(listener)
        refresh()
    }

    fun stop() = prefs.unregisterOnSharedPreferenceChangeListener(listener)

    private fun refresh() {
        selected.value = prefs.getBoolean(KEY, false)
    }

    private companion object {
        const val KEY = "snowfall"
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
