package com.supernova.launcher.ui

import com.supernova.launcher.gesture.BoundDirections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The swipe marks lie just outside the icon view's edge.
class IndicatorGeometryTest {

    private fun bars(directions: BoundDirections) =
        IndicatorGeometry.bars(50f, 50f, 100f, directions, thickness = 2f, gap = 1.5f)

    @Test fun `a mark lies clear of the edge it marks`() {
        val up = bars(BoundDirections(up = true)).single()
        // Above the top (0), a gap off, 2 thick.
        assertEquals(-1.5f, up.bottom, 0.001f)
        assertEquals(-3.5f, up.top, 0.001f)
        // Centred, and about a quarter of the side long, as in Lawnchair.
        assertEquals(50f, (up.left + up.right) / 2f, 0.001f)
        assertEquals(24f, up.right - up.left, 0.001f)
    }

    @Test fun `every direction lies outside its own edge`() {
        val all = bars(BoundDirections(up = true, down = true, left = true, right = true))
        assertEquals(4, all.size)
        assertEquals(-1.5f, all[0].bottom, 0.001f)
        assertEquals(101.5f, all[1].top, 0.001f)
        assertEquals(-1.5f, all[2].right, 0.001f)
        assertEquals(101.5f, all[3].left, 0.001f)
    }

    @Test fun `only the bound directions draw`() {
        assertEquals(2, bars(BoundDirections(left = true, down = true)).size)
        assertTrue(bars(BoundDirections()).isEmpty())
    }
}
