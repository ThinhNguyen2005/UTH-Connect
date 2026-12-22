package com.giathinh.uthconnect.core.designsystem.background

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackgroundPreferenceTest {
    @Test
    fun snowfallSeasonMatchesMorpheDateBoundaries() {
        assertFalse(isSnowfallSeason(LocalDate.of(2026, 12, 19)))
        assertTrue(isSnowfallSeason(LocalDate.of(2026, 12, 20)))
        assertTrue(isSnowfallSeason(LocalDate.of(2027, 1, 7)))
        assertFalse(isSnowfallSeason(LocalDate.of(2027, 1, 8)))
    }
}
