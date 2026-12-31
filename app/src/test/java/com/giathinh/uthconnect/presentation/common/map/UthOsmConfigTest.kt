package com.giathinh.uthconnect.presentation.common.map

import android.app.Application
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.config.Configuration
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], manifest = Config.NONE, application = Application::class)
class UthOsmConfigTest {

    @Before
    fun setUp() {
        UthOsmConfig.resetForTest()
    }

    @After
    fun tearDown() {
        UthOsmConfig.resetForTest()
    }

    @Test
    fun `ensure configures tile cache and user agent once across repeated calls`() {
        val context = RuntimeEnvironment.getApplication()
        val expectedBasePath = File(context.cacheDir, "osmdroid")
        val expectedTileCache = File(context.cacheDir, "osmdroid/tiles")

        UthOsmConfig.ensure(context)

        val config = Configuration.getInstance()
        assertEquals(context.packageName, config.userAgentValue)
        assertEquals(expectedBasePath.absolutePath, config.osmdroidBasePath.absolutePath)
        assertEquals(expectedTileCache.absolutePath, config.osmdroidTileCache.absolutePath)

        val sentinelUserAgent = "sentinel-already-initialized"
        config.userAgentValue = sentinelUserAgent

        UthOsmConfig.ensure(context)

        assertEquals(sentinelUserAgent, config.userAgentValue)
        assertEquals(expectedTileCache.absolutePath, config.osmdroidTileCache.absolutePath)
    }
}
