package com.giathinh.uthconnect.presentation.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val DELTA = 0.01f

class UthDestinationTest {

    @Test
    fun `entries keep expected 5-tab order with scanner centered`() {
        assertEquals(
            listOf(
                UthDestination.HOME,
                UthDestination.REELS,
                UthDestination.SCANNER,
                UthDestination.UTILITIES,
                UthDestination.PROFILE,
            ),
            UthDestination.entries,
        )
        assertEquals(UthDestination.SCANNER, UthDestination.entries[2])
    }

    @Test
    fun `dockSlotIndex exposes side slots and excludes center scanner button`() {
        assertEquals(0, UthDestination.HOME.dockSlotIndex)
        assertEquals(1, UthDestination.REELS.dockSlotIndex)
        assertNull(UthDestination.SCANNER.dockSlotIndex)
        assertEquals(3, UthDestination.UTILITIES.dockSlotIndex)
        assertEquals(4, UthDestination.PROFILE.dockSlotIndex)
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

    @Test
    fun `classifyNavTransition selects horizontal direction for tabs and hierarchical depth`() {
        assertEquals(
            NavTransitionKind.REELS_FADE,
            classifyNavTransition(UthDestination.HOME, UthDestination.REELS, isPop = false),
        )
        assertEquals(
            NavTransitionKind.REELS_FADE,
            classifyNavTransition(UthDestination.REELS, UthDestination.UTILITIES, isPop = false),
        )
        assertEquals(
            NavTransitionKind.TAB_BACKWARD,
            classifyNavTransition(UthDestination.PROFILE, UthDestination.UTILITIES, isPop = false),
        )
        assertEquals(
            NavTransitionKind.REELS_FADE,
            classifyNavTransition(UthDestination.REELS, UthDestination.HOME, isPop = true),
        )
        assertEquals(
            NavTransitionKind.REELS_FADE,
            classifyNavTransition(UthDestination.HOME, UthDestination.REELS, isPop = true),
        )
        assertEquals(
            NavTransitionKind.REELS_FADE,
            classifyNavTransition(null, UthDestination.REELS, isPop = false),
        )
        assertEquals(
            NavTransitionKind.HIERARCHICAL_PUSH,
            classifyNavTransition(UthDestination.HOME, null, isPop = false),
        )
        assertEquals(
            NavTransitionKind.HIERARCHICAL_PUSH,
            classifyNavTransition(null, null, isPop = false),
        )
        assertEquals(
            NavTransitionKind.HIERARCHICAL_POP,
            classifyNavTransition(null, UthDestination.HOME, isPop = true),
        )
        assertEquals(
            NavTransitionKind.HIERARCHICAL_POP,
            classifyNavTransition(null, null, isPop = true),
        )
    }

    @Test
    fun `calculateDockPillTranslationXPx centers pill per slot in LTR and RTL`() {
        val trackWidth = 500f
        val pillWidth = 56f
        assertEquals(22f, calculateDockPillTranslationXPx(0f, trackWidth, pillWidth, isRtl = false), DELTA)
        assertEquals(122f, calculateDockPillTranslationXPx(1f, trackWidth, pillWidth, isRtl = false), DELTA)
        assertEquals(322f, calculateDockPillTranslationXPx(3f, trackWidth, pillWidth, isRtl = false), DELTA)
        assertEquals(422f, calculateDockPillTranslationXPx(4f, trackWidth, pillWidth, isRtl = false), DELTA)

        assertEquals(422f, calculateDockPillTranslationXPx(0f, trackWidth, pillWidth, isRtl = true), DELTA)
        assertEquals(22f, calculateDockPillTranslationXPx(4f, trackWidth, pillWidth, isRtl = true), DELTA)
    }

    @Test
    fun `dock capsule fits its slot on narrow screens`() {
        val insetPx = 1f
        val narrowWidth = 280f
        val pillWidth = calculateDockPillWidthPx(narrowWidth, insetPx)
        assertEquals(54f, pillWidth, DELTA)
        assertEquals(1f, calculateDockPillTranslationXPx(0f, narrowWidth, pillWidth), DELTA)
        assertEquals(225f, calculateDockPillTranslationXPx(4f, narrowWidth, pillWidth), DELTA)
        assertEquals(113f, calculateDockPillTranslationXPx(2f, narrowWidth, pillWidth), DELTA)
        assertEquals(0f, calculateDockPillWidthPx(0f, insetPx), DELTA)
    }

    @Test
    fun `pointerXToDockSlot clamps smoothly across 5 dock slots`() {
        val trackWidth = 500f
        assertEquals(0f, pointerXToDockSlot(-40f, trackWidth), DELTA)
        assertEquals(0f, pointerXToDockSlot(50f, trackWidth), DELTA)
        assertEquals(1f, pointerXToDockSlot(150f, trackWidth), DELTA)
        assertEquals(2.5f, pointerXToDockSlot(300f, trackWidth), DELTA)
        assertEquals(4f, pointerXToDockSlot(450f, trackWidth), DELTA)
        assertEquals(4f, pointerXToDockSlot(560f, trackWidth), DELTA)
    }

    @Test
    fun `resolveHoveredSideTab skips center scanner and resolves nearest release tab`() {
        val trackWidth = 500f
        assertEquals(UthDestination.HOME, resolveHoveredSideTab(50f, trackWidth))
        assertEquals(UthDestination.REELS, resolveHoveredSideTab(150f, trackWidth))
        assertNull(resolveHoveredSideTab(240f, trackWidth))
        assertEquals(UthDestination.UTILITIES, resolveHoveredSideTab(350f, trackWidth))
        assertEquals(UthDestination.PROFILE, resolveHoveredSideTab(450f, trackWidth))

        assertEquals(UthDestination.REELS, resolveNearestSideTab(230f, trackWidth))
        assertEquals(UthDestination.UTILITIES, resolveNearestSideTab(260f, trackWidth))
        assertEquals(UthDestination.UTILITIES, resolveNearestSideTab(220f, trackWidth, isRtl = true))
        assertEquals(UthDestination.REELS, resolveNearestSideTab(270f, trackWidth, isRtl = true))
    }

    @Test
    fun `drag across scanner never selects camera in either direction`() {
        for (rtl in listOf(false, true)) {
            for (pixel in 0..500) {
                val x = pixel.toFloat()
                assertNotEquals(UthDestination.SCANNER, resolveHoveredSideTab(x, 500f, rtl))
                assertNotEquals(UthDestination.SCANNER, resolveNearestSideTab(x, 500f, rtl))
                if (pixel in 201..299) assertNull(resolveHoveredSideTab(x, 500f, rtl))
            }
        }
    }
}
