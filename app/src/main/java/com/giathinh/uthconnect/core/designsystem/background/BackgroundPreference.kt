package com.giathinh.uthconnect.core.designsystem.background

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.Month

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
        return BackgroundEffect.entries.firstOrNull { it.id == id }
            ?: if (isSnowfallSeason(LocalDate.now())) BackgroundEffect.SNOW else BackgroundEffect.WAVES
    }

    private companion object {
        const val KEY = "background_effect"
    }
}

internal fun isSnowfallSeason(date: LocalDate): Boolean {
    val inDecember = date.month == Month.DECEMBER && date.dayOfMonth >= SNOWFALL_START_DAY
    val inJanuary = date.month == Month.JANUARY && date.dayOfMonth <= SNOWFALL_END_DAY
    return inDecember || inJanuary
}

private const val SNOWFALL_START_DAY = 20
private const val SNOWFALL_END_DAY = 7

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
