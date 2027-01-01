package com.giathinh.uthconnect.presentation.common.map

import android.content.Context
import androidx.annotation.VisibleForTesting
import org.osmdroid.config.Configuration
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

object UthOsmConfig {
    private const val PREFS_NAME = "osmdroid"
    private const val BASE_DIR_NAME = "osmdroid"
    private const val TILE_CACHE_DIR_NAME = "osmdroid/tiles"

    private val initialized = AtomicBoolean(false)

    fun ensure(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val appContext = context.applicationContext ?: context
        Configuration.getInstance().apply {
            load(appContext, appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
            userAgentValue = appContext.packageName
            osmdroidBasePath = File(appContext.cacheDir, BASE_DIR_NAME)
            osmdroidTileCache = File(appContext.cacheDir, TILE_CACHE_DIR_NAME)
        }
    }

    @VisibleForTesting
    internal fun resetForTest() {
        initialized.set(false)
    }
}
