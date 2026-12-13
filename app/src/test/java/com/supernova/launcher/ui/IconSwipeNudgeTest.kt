package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class IconSwipeNudgeTest {
    @Test
    fun swipeUpNudgesTheIconUp() {
        assertEquals(-21f, IconSwipeNudge.offsetPx(density = 2.625f, up = true), 0.001f)
    }

    @Test
    fun swipeDownNudgesTheIconDown() {
        assertEquals(21f, IconSwipeNudge.offsetPx(density = 2.625f, up = false), 0.001f)
    }

    @Test
    fun swipeLeftAndRightNudgeHorizontally() {
        assertEquals(
            -21f,
            IconSwipeNudge.offsetPx(density = 2.625f, direction = com.supernova.launcher.gesture.SwipeDirection.LEFT),
            0.001f
        )
        assertEquals(
            21f,
            IconSwipeNudge.offsetPx(density = 2.625f, direction = com.supernova.launcher.gesture.SwipeDirection.RIGHT),
            0.001f
        )
    }
}
