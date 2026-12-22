package com.giathinh.uthconnect.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UthStartupSplashMathTest {
    @Test
    fun shouldExitOnlyWhenBothIntroAndAppAreReady() {
        assertFalse(shouldExitStartupSplash(introDone = false, appReady = false))
        assertFalse(shouldExitStartupSplash(introDone = false, appReady = true))
        assertFalse(shouldExitStartupSplash(introDone = true, appReady = false))
        assertTrue(shouldExitStartupSplash(introDone = true, appReady = true))
    }

    @Test
    fun gradientVerticalOffsetSweepsDownThenGlidesUpAndHandlesZeroHeight() {
        val height = 1000f
        assertEquals(-140f, calculateSplashGradientVerticalOffset(height, 0f, 0f), 0.001f)
        assertEquals(0f, calculateSplashGradientVerticalOffset(height, 1f, 0f), 0.001f)
        assertEquals(-80f, calculateSplashGradientVerticalOffset(height, 1f, 1f), 0.001f)
        assertEquals(-140f, calculateSplashGradientVerticalOffset(height, -0.5f, -0.5f), 0.001f)
        assertEquals(-80f, calculateSplashGradientVerticalOffset(height, 1.5f, 1.5f), 0.001f)
        assertEquals(0f, calculateSplashGradientVerticalOffset(0f, 0.5f, 0.5f), 0.001f)
    }

    @Test
    fun exitSegmentMapsStaggeredWindowsAndGuardsZeroSpan() {
        assertEquals(0f, calculateExitSegment(0f, 0.1f, 0.6f), 0.001f)
        assertEquals(0f, calculateExitSegment(0.1f, 0.1f, 0.6f), 0.001f)
        assertEquals(0.5f, calculateExitSegment(0.35f, 0.1f, 0.6f), 0.001f)
        assertEquals(1f, calculateExitSegment(0.6f, 0.1f, 0.6f), 0.001f)
        assertEquals(1f, calculateExitSegment(0.95f, 0.1f, 0.6f), 0.001f)
        assertEquals(0f, calculateExitSegment(0.2f, 0.5f, 0.5f), 0.001f)
        assertEquals(1f, calculateExitSegment(0.5f, 0.5f, 0.5f), 0.001f)
    }
}
