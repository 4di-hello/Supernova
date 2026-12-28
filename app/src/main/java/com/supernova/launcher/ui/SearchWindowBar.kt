package com.supernova.launcher.ui

import android.view.View

// The search window's bar, drawn from the home bar's settings.

private const val OPAQUE = 255
private const val BAR_SHADOW_DP = 4f
private const val STROKE_DP = 2f
private const val ALPHA_SHIFT = 24
private const val RGB = 0xFFFFFF

// The home bar's shadow, as SearchBarView draws it: none on glass, which
// would show it through (#324: the window took the bar's shape but not
// its shadow).
internal fun windowBarElevation(root: View, prefs: com.supernova.launcher.data.LauncherPrefs): Float {
    val config = SearchBarConfig.decode(prefs.searchBarConfig).desktop
    val shadow = config.shadow && config.pane == null
    return if (shadow) root.dp(BAR_SHADOW_DP) else 0f
}

// The window's bar is the home bar opened up: the same glass or fill,
// radius, opacity, outline and shadow.
internal fun windowBarBackground(
    root: View,
    prefs: com.supernova.launcher.data.LauncherPrefs,
    bar: com.supernova.launcher.ui.theme.ResolvedSurface
): android.graphics.drawable.Drawable {
    val config = SearchBarConfig.decode(prefs.searchBarConfig).desktop
    val radius = root.dp(config.radius.coerceIn(0, DesktopSearchBarConfig.MAX_RADIUS).toFloat())
    val alpha = (config.alpha.coerceIn(0f, 1f) * OPAQUE).toInt()
    config.pane?.let { glass -> return GlassPillDrawable(glass, radius).also { it.alpha = alpha } }
    return android.graphics.drawable.GradientDrawable().apply {
        cornerRadius = radius
        if (config.wireframe) {
            setStroke(root.dp(STROKE_DP).toInt(), (alpha shl ALPHA_SHIFT) or (bar.text and RGB))
        } else {
            setColor((alpha shl ALPHA_SHIFT) or (bar.surface and RGB))
        }
    }
}
