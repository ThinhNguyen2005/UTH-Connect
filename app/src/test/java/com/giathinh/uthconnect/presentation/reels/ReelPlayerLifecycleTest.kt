package com.giathinh.uthconnect.presentation.reels

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelPlayerLifecycleTest {
    @Test
    fun startsOnlyWhenReadyResumedAndNotAlreadyLoaded() {
        assertFalse(canLoadReelVideo(ready = false, resumed = true, disposed = false, alreadyLoaded = false))
        assertFalse(canLoadReelVideo(ready = true, resumed = false, disposed = false, alreadyLoaded = false))
        assertFalse(canLoadReelVideo(ready = true, resumed = true, disposed = true, alreadyLoaded = false))
        assertFalse(canLoadReelVideo(ready = true, resumed = true, disposed = false, alreadyLoaded = true))
        assertTrue(canLoadReelVideo(ready = true, resumed = true, disposed = false, alreadyLoaded = false))
    }
}
