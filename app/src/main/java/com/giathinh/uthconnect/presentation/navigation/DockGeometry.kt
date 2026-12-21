package com.giathinh.uthconnect.presentation.navigation

private const val SLOT_CENTER_FRACTION = 0.5f

internal fun calculateDockPillWidthPx(
    trackWidthPx: Float,
    insetPx: Float,
    totalSlots: Int = UthDestination.entries.size,
): Float = if (trackWidthPx > 0f && totalSlots > 0) {
    (trackWidthPx / totalSlots - insetPx * 2f).coerceAtLeast(0f)
} else {
    0f
}

internal fun calculateDockPillTranslationXPx(
    slotPosition: Float,
    trackWidthPx: Float,
    pillWidthPx: Float,
    totalSlots: Int = UthDestination.entries.size,
    isRtl: Boolean = false,
): Float {
    if (trackWidthPx <= 0f || totalSlots <= 0) return 0f
    val maxSlot = (totalSlots - 1).toFloat()
    val visualSlot = if (isRtl) maxSlot - slotPosition else slotPosition
    val slotWidth = trackWidthPx / totalSlots.toFloat()
    val centerX = (visualSlot + SLOT_CENTER_FRACTION) * slotWidth
    val maxTranslation = (trackWidthPx - pillWidthPx).coerceAtLeast(0f)
    return (centerX - pillWidthPx * SLOT_CENTER_FRACTION).coerceIn(0f, maxTranslation)
}

internal fun pointerXToDockSlot(
    pointerXPx: Float,
    trackWidthPx: Float,
    totalSlots: Int = UthDestination.entries.size,
    isRtl: Boolean = false,
): Float {
    if (trackWidthPx <= 0f || totalSlots <= 0) return 0f
    val maxSlot = (totalSlots - 1).toFloat()
    val fraction = (pointerXPx / trackWidthPx).coerceIn(0f, 1f)
    val ltrSlot = (fraction * totalSlots.toFloat() - SLOT_CENTER_FRACTION).coerceIn(0f, maxSlot)
    return if (isRtl) maxSlot - ltrSlot else ltrSlot
}

internal fun resolveHoveredSideTab(
    pointerXPx: Float,
    trackWidthPx: Float,
    isRtl: Boolean = false,
): UthDestination? {
    val entries = UthDestination.entries
    val rawFraction = if (trackWidthPx > 0f) (pointerXPx / trackWidthPx).coerceIn(0f, 1f) else 0f
    val effectiveFraction = if (isRtl) 1f - rawFraction else rawFraction
    val slotIndex = (effectiveFraction * entries.size).toInt().coerceIn(0, entries.lastIndex)
    val candidate = entries[slotIndex]
    return if (trackWidthPx > 0f && candidate != UthDestination.SCANNER) candidate else null
}

internal fun resolveNearestSideTab(
    pointerXPx: Float,
    trackWidthPx: Float,
    isRtl: Boolean = false,
): UthDestination {
    val rawFraction = if (trackWidthPx > 0f) (pointerXPx / trackWidthPx).coerceIn(0f, 1f) else 0f
    val effectiveFraction = if (isRtl) 1f - rawFraction else rawFraction
    return resolveHoveredSideTab(pointerXPx, trackWidthPx, isRtl)
        ?: if (effectiveFraction < SLOT_CENTER_FRACTION) UthDestination.REELS else UthDestination.UTILITIES
}
