package com.yagay.common

import kotlin.math.roundToInt

/** Pure panel geometry. Window, insets, gestures and preference policy remain with callers. */
object PanelGeometry {
    @JvmStatic fun height(available: Int, percent: Int, minHeight: Int, full: Boolean): Int {
        if (available <= 0) return 0
        if (full) return available
        return (available * (percent.coerceIn(0, 100) / 100f)).roundToInt()
            .coerceIn(minHeight.coerceIn(0, available), available)
    }

    @JvmStatic fun dragPercent(available: Int, startHeight: Int, delta: Float, centered: Boolean,
                               minimum: Int, maximum: Int, fallback: Int): Int {
        require(minimum in 0..100 && maximum in minimum..100)
        if (available <= 0 || !delta.isFinite()) return fallback.coerceIn(minimum, maximum)
        val target = startHeight + delta * if (centered) 2 else 1
        return (target * 100f / available).roundToInt().coerceIn(minimum, maximum)
    }
}
