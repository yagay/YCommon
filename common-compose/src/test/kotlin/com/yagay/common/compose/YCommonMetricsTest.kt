package com.yagay.common.compose

import com.yagay.common.YCommonAppearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YCommonMetricsTest {
    private fun metrics(density: Int, cardGap: Int = 8, rowHeight: Int = 56, iconSize: Int = 24) = YCommonMetrics(
        pagePadding = 16,
        cardGap = cardGap,
        cardPaddingH = 12,
        cardPaddingV = 12,
        rowHeight = rowHeight,
        buttonHeight = 48,
        iconSize = iconSize,
        cardRadius = 16,
        controlRadius = 10,
        fontScalePercent = 100,
        densityLevel = density
    )

    @Test fun derivedSpacingFollowsDensityAndLayoutMetrics() {
        val compact = metrics(YCommonAppearance.DENSITY_COMPACT, cardGap = 6, rowHeight = 52, iconSize = 20)
        val standard = metrics(YCommonAppearance.DENSITY_STANDARD)
        assertTrue(compact.labelGap < standard.labelGap)
        assertTrue(compact.controlGap < standard.controlGap)
        assertTrue(compact.rowVertical < standard.rowVertical)
        assertTrue(compact.chipHeight < standard.chipHeight)
        assertEquals(compact.cardGap + 4, compact.sectionGap)
        assertEquals((compact.cardGap / 2).coerceAtLeast(2), compact.sectionBottom)
        assertEquals(15, compact.smallIconSize)
        assertEquals(52, compact.touchTarget)
        assertEquals(52, metrics(YCommonAppearance.DENSITY_STANDARD, rowHeight = 52).touchTarget)
        assertEquals(60, metrics(YCommonAppearance.DENSITY_STANDARD, rowHeight = 60).touchTarget)
    }
}
