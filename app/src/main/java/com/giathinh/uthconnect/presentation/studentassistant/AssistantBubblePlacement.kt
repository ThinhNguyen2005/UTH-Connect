package com.giathinh.uthconnect.presentation.studentassistant

private const val MIDPOINT = 0.5f

/** The last completed drag, independent of density, font scale and available space. */
internal data class AssistantBubblePlacement(
    val dockOnLeft: Boolean = false,
    val heightFraction: Float = 1f,
)

/** Travel available to the top-left corner of the bubble, in current layout pixels. */
internal data class AssistantBubbleArea(val width: Float, val height: Float) {
    fun xFor(placement: AssistantBubblePlacement): Float = if (placement.dockOnLeft) 0f else width

    fun yFor(placement: AssistantBubblePlacement): Float = height * placement.heightFraction

    fun dock(x: Float, y: Float, previous: AssistantBubblePlacement): AssistantBubblePlacement {
        return AssistantBubblePlacement(
            dockOnLeft = if (width > 0f) x < width * MIDPOINT else previous.dockOnLeft,
            heightFraction = if (height > 0f) (y / height).coerceIn(0f, 1f) else previous.heightFraction,
        )
    }
}
