package com.supernova.launcher.ui.settings

import android.content.Context
import androidx.annotation.StringRes
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.SamsungBlur
import com.supernova.launcher.ui.WindowBlur
import com.supernova.launcher.ui.theme.SurfaceId

// Background blur shared between the section page (App drawer, Dock) and the
// Style picker sheet, mirroring SurfaceOpacity. Values are percents 0..100.
object SurfaceBlur {

    fun handles(id: SurfaceId): Boolean = id == SurfaceId.DRAWER || id == SurfaceId.DOCK

    fun isSupported(context: Context, id: SurfaceId): Boolean = when (id) {
        SurfaceId.DRAWER -> WindowBlur.canConfigure(context)
        SurfaceId.DOCK -> SamsungBlur.isSupported(context)
        else -> false
    }

    @StringRes
    fun labelRes(id: SurfaceId): Int =
        if (id == SurfaceId.DOCK) R.string.dock_bg_blur else R.string.drawer_bg_blur

    fun effective(prefs: LauncherPrefs, id: SurfaceId): Int = when (id) {
        SurfaceId.DRAWER -> prefs.drawerBgBlur
        SurfaceId.DOCK -> prefs.dockBgBlur
        else -> 0
    }

    fun defaultPercent(id: SurfaceId): Int = effective(LauncherPrefs(), id)

    fun set(viewModel: LauncherViewModel, id: SurfaceId, percent: Int) {
        val clamped = percent.coerceIn(0, Pref.BG_BLUR_MAX)
        when (id) {
            SurfaceId.DRAWER -> viewModel.set(Pref.drawerBgBlur, clamped)
            SurfaceId.DOCK -> viewModel.set(Pref.dockBgBlur, clamped)
            else -> Unit
        }
    }

    fun preview(prefs: LauncherPrefs, id: SurfaceId, percent: Int): LauncherPrefs {
        val clamped = percent.coerceIn(0, Pref.BG_BLUR_MAX)
        return when (id) {
            SurfaceId.DRAWER -> prefs.copy(drawerBgBlur = clamped)
            SurfaceId.DOCK -> prefs.copy(dockBgBlur = clamped)
            else -> prefs
        }
    }
}
