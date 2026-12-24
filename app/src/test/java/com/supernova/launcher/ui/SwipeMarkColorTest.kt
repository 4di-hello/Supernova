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

    @Test
    fun autoIsBlackOnALightWallpaperAndWhiteOnADarkOne() {
        val auto = SwipeIndicatorDrawable.AUTO
        assertEquals(0xFF000000.toInt(), SwipeIndicatorDrawable.resolve(auto, label) { true })
        assertEquals(0xFFFFFFFF.toInt(), SwipeIndicatorDrawable.resolve(auto, label) { false })
    }

    // The wallpaper is only asked about when the color is automatic.
    @Test
    fun otherChoicesNeverReadTheWallpaper() {
        val fail = { error("no wallpaper read") }
        assertEquals(label, SwipeIndicatorDrawable.resolve("", label, fail))
    }
}
