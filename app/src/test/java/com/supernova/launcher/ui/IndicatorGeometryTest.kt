package com.supernova.launcher.ui

import com.supernova.launcher.gesture.BoundDirections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The swipe marks sit on the art's visible edge, not the view's.
class IndicatorGeometryTest {

    private fun bars(
        directions: BoundDirections,
        visible: Float = 1f,
        round: Boolean = false
    ) = IndicatorGeometry.bars(50f, 50f, 100f, directions, thickness = 2f, inset = 1f, visible, round)

    @Test fun `a full-size icon keeps the marks at its view's edge`() {
        val bar = bars(BoundDirections(up = true)).single()
        assertEquals(1f, bar.top - 0f, 0.001f)
        assertEquals(3f, bar.bottom - 0f, 0.001f)
        // A third of the side, centred.
        assertEquals(100f / 3f, bar.right - bar.left, 0.001f)
        assertEquals(50f, (bar.left + bar.right) / 2f, 0.001f)
    }

    @Test fun `art smaller than its view pulls every mark in to its edge`() {
        val all = bars(BoundDirections(up = true, down = true, left = true, right = true), visible = 0.8f)
        assertEquals(4, all.size)
        val up = all[0]
        val down = all[1]
        val left = all[2]
        val right = all[3]
        // 80 of 100 across, centred: it spans 10..90, and the marks sit just inside.
        assertEquals(11f, up.top, 0.001f)
        assertEquals(89f, down.bottom, 0.001f)
        assertEquals(11f, left.left, 0.001f)
        assertEquals(89f, right.right, 0.001f)
    }

    @Test fun `round art sits the marks further in than a square one`() {
        val square = bars(BoundDirections(up = true), visible = 0.8f).single()
        val round = bars(BoundDirections(up = true), visible = 0.8f, round = true).single()
        assertTrue(round.top > square.top)
        // The bar's ends stay inside the circle: span 80/3, radius 40.
        val half = 80f / 3f / 2f
        val circleTop = 50f - kotlin.math.sqrt(40f * 40f - half * half)
        assertTrue(round.top >= circleTop)
    }

    @Test fun `only the bound directions draw`() {
        assertEquals(2, bars(BoundDirections(left = true, down = true)).size)
        assertTrue(bars(BoundDirections()).isEmpty())
    }
}
