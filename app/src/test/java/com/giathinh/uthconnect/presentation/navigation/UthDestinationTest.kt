package com.giathinh.uthconnect.presentation.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class UthDestinationTest {

    @Test
    fun `entries keep expected 5-tab order with scanner centered`() {
        assertEquals(
            listOf(
                UthDestination.HOME,
                UthDestination.SCHEDULE,
                UthDestination.SCANNER,
                UthDestination.UTILITIES,
                UthDestination.PROFILE,
            ),
            UthDestination.entries,
        )
        assertEquals(UthDestination.SCANNER, UthDestination.entries[2])
    }

    @Test
    fun `all tabs have distinct labels and two-state icons`() {
        val entries = UthDestination.entries
        assertEquals(entries.size, entries.map { it.labelRes }.distinct().size)

        val sideTabs = entries.filter { it != UthDestination.SCANNER }
        assertEquals(sideTabs.size, sideTabs.map { it.outlinedIconRes }.distinct().size)
        assertEquals(sideTabs.size, sideTabs.map { it.filledIconRes }.distinct().size)
        sideTabs.forEach { tab ->
            assertNotEquals(
                "Tab $tab must switch between outlined and filled drawables",
                tab.outlinedIconRes,
                tab.filledIconRes,
            )
        }
    }
}
