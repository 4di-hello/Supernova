package com.supernova.launcher.ui

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import androidx.core.graphics.ColorUtils

// Whether the home wallpaper is a light one, so what is drawn on it can go
// dark. From Android 12 the system says so itself (its own call for dark
// status-bar text); before that, how bright the wallpaper's main color is.
object WallpaperTone {

    fun isLight(context: Context): Boolean = runCatching {
        val colors = context.getSystemService(WallpaperManager::class.java)
            ?.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
        colors != null && isLight(colors)
    }.getOrDefault(false)

    private fun isLight(colors: WallpaperColors): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
        } else {
            ColorUtils.calculateLuminance(colors.primaryColor.toArgb()) > LIGHT_LUMINANCE
        }

    private const val LIGHT_LUMINANCE = 0.5
}
