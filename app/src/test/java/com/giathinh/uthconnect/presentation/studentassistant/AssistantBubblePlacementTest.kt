package com.giathinh.uthconnect.presentation.studentassistant

import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantBubblePlacementTest {
    @Test
    fun defaultsToBottomRight() {
        val area = AssistantBubbleArea(width = 300f, height = 500f)
        val placement = AssistantBubblePlacement()

        assertEquals(300f, area.xFor(placement), 0f)
        assertEquals(500f, area.yFor(placement), 0f)
    }

    @Test
    fun dockSnapsToNearestEdgeAndPreservesRelativeHeightOnResize() {
        val portrait = AssistantBubbleArea(width = 300f, height = 500f)
        val left = portrait.dock(x = 100f, y = 100f, previous = AssistantBubblePlacement())
        val right = portrait.dock(x = 200f, y = 400f, previous = left)
        val landscape = AssistantBubbleArea(width = 650f, height = 200f)

        assertEquals(0f, landscape.xFor(left), 0f)
        assertEquals(40f, landscape.yFor(left), 0f)
        assertEquals(650f, landscape.xFor(right), 0f)
        assertEquals(160f, landscape.yFor(right), 0f)
    }

    @Test
    fun dockClampsHeightAndPreservesPlacementWhenNoTravelIsAvailable() {
        val previous = AssistantBubblePlacement(dockOnLeft = true, heightFraction = 0.4f)
        val area = AssistantBubbleArea(width = 300f, height = 500f)

        assertEquals(0f, area.dock(x = 0f, y = -50f, previous = previous).heightFraction, 0f)
        assertEquals(1f, area.dock(x = 0f, y = 550f, previous = previous).heightFraction, 0f)
        assertEquals(previous, AssistantBubbleArea(0f, 0f).dock(x = 0f, y = 0f, previous = previous))
    }
}
