package com.supernova.launcher.ui

import com.supernova.launcher.gesture.BoundDirections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The swipe marks sit just outside the art's visible edge, not on the view's.
class IndicatorGeometryTest {

    private fun bars(directions: BoundDirections, visible: Float = 1f) =
        IndicatorGeometry.bars(50f, 50f, 100f, directions, thickness = 2f, gap = 1.5f, visible)

    @Test fun `a full-size icon gets its marks clear of its edge`() {
        val up = bars(BoundDirections(up = true)).single()
        // Above the art's top (0), a gap off, 2 thick.
        assertEquals(-1.5f, up.bottom, 0.001f)
        assertEquals(-3.5f, up.top, 0.001f)
        // Centred, and longer than a third of the art.
        assertEquals(50f, (up.left + up.right) / 2f, 0.001f)
        assertTrue(up.right - up.left > 100f / 3f)
    }

    @Test fun `art smaller than its view pulls every mark in to its edge`() {
        val all = bars(BoundDirections(up = true, down = true, left = true, right = true), visible = 0.8f)
        assertEquals(4, all.size)
        val up = all[0]
        val down = all[1]
        val left = all[2]
        val right = all[3]
        // 80 of 100 across, centred: the art spans 10..90, and the marks lie outside it.
        assertEquals(8.5f, up.bottom, 0.001f)
        assertEquals(91.5f, down.top, 0.001f)
        assertEquals(8.5f, left.right, 0.001f)
        assertEquals(91.5f, right.left, 0.001f)
    }

    @Test fun `only the bound directions draw`() {
        assertEquals(2, bars(BoundDirections(left = true, down = true)).size)
        assertTrue(bars(BoundDirections()).isEmpty())
    }
}
