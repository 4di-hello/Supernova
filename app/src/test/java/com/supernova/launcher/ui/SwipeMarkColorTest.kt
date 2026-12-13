package com.supernova.launcher.ui

import com.supernova.launcher.data.LauncherPrefs
import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeMarkColorTest {

    private val label = 0xFFEEEEEE.toInt()

    @Test
    fun noColorPickedDrawsTheMarkInTheLabels() {
        assertEquals(label, SwipeIndicatorDrawable.color(LauncherPrefs(), label))
        // The folder window's members may carry no prefs at all.
        assertEquals(label, SwipeIndicatorDrawable.color(null, label))
    }
}
