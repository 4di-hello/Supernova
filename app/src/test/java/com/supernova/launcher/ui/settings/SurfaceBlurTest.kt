package com.supernova.launcher.ui.settings

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.theme.SurfaceId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfaceBlurTest {

    @Test
    fun handlesOnlyDrawerAndDock() {
        assertTrue(SurfaceBlur.handles(SurfaceId.DRAWER))
        assertTrue(SurfaceBlur.handles(SurfaceId.DOCK))
        assertFalse(SurfaceBlur.handles(SurfaceId.HOME))
        assertFalse(SurfaceBlur.handles(SurfaceId.FOLDER))
        assertFalse(SurfaceBlur.handles(SurfaceId.POPUP))
    }

    @Test
    fun effectiveReadsMatchingBlurPref() {
        val prefs = LauncherPrefs(drawerBgBlur = 45, dockBgBlur = 30)
        assertEquals(45, SurfaceBlur.effective(prefs, SurfaceId.DRAWER))
        assertEquals(30, SurfaceBlur.effective(prefs, SurfaceId.DOCK))
        assertEquals(0, SurfaceBlur.effective(prefs, SurfaceId.HOME))
    }

    @Test
    fun previewUpdatesAndClampsMatchingPref() {
        val base = LauncherPrefs(drawerBgBlur = 10, dockBgBlur = 20)
        assertEquals(65, SurfaceBlur.preview(base, SurfaceId.DRAWER, 65).drawerBgBlur)
        assertEquals(20, SurfaceBlur.preview(base, SurfaceId.DRAWER, 65).dockBgBlur)
        assertEquals(100, SurfaceBlur.preview(base, SurfaceId.DOCK, 150).dockBgBlur)
        assertEquals(0, SurfaceBlur.preview(base, SurfaceId.DRAWER, -10).drawerBgBlur)
        assertEquals(base, SurfaceBlur.preview(base, SurfaceId.FOLDER, 50))
    }

    @Test
    fun defaultPercentMatchesDefaultPrefs() {
        assertEquals(0, SurfaceBlur.defaultPercent(SurfaceId.DRAWER))
        assertEquals(0, SurfaceBlur.defaultPercent(SurfaceId.DOCK))
    }

    @Test
    fun stylePickerMapsRealPreviewKinds() {
        assertEquals(PreviewKind.HOME, StylePickerSheet.previewKind(SurfaceId.HOME))
        assertEquals(PreviewKind.DRAWER, StylePickerSheet.previewKind(SurfaceId.DRAWER))
        assertEquals(PreviewKind.DOCK, StylePickerSheet.previewKind(SurfaceId.DOCK))
        assertEquals(PreviewKind.FOLDER, StylePickerSheet.previewKind(SurfaceId.FOLDER))
        assertEquals(PreviewKind.SEARCH_BAR, StylePickerSheet.previewKind(SurfaceId.SEARCH_BAR))
        assertEquals(PreviewKind.DRAWER_SEARCH_BAR, StylePickerSheet.previewKind(SurfaceId.DRAWER_SEARCH_BAR))
        assertEquals(PreviewKind.POPUP, StylePickerSheet.previewKind(SurfaceId.POPUP))
        assertEquals(PreviewKind.CARDS, StylePickerSheet.previewKind(SurfaceId.CARDS))
        assertEquals(PreviewKind.SETTINGS, StylePickerSheet.previewKind(SurfaceId.SETTINGS))
    }
}
