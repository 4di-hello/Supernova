package com.supernova.launcher.ui.settings

import android.content.Context
import android.graphics.Color
import androidx.core.graphics.toColorInt
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.SwipeIndicatorDrawable

// The icon swipe marks' color row: like the labels, black or white by the
// wallpaper, black, white, or any color from the color sheet.
internal object SwipeMarkColorRow {

    private val FIXED = listOf("", SwipeIndicatorDrawable.AUTO, "#FF000000", "#FFFFFFFF")

    fun of(
        context: Context,
        viewModel: LauncherViewModel,
        actions: SettingsCatalogue.Actions
    ): SettingItem.Row = SettingItem.Row(
        R.string.icon_swipe_indicator_color,
        subtitle = { name(context, it) },
        onClick = { choose(context, viewModel, actions) },
        look = SettingItem.RowLook(swatch = { swatch(it) })
    )

    private fun name(context: Context, prefs: LauncherPrefs): String {
        val stored = prefs.iconSwipeIndicatorColor
        return when (stored) {
            "" -> context.getString(R.string.mark_color_labels)
            SwipeIndicatorDrawable.AUTO -> context.getString(R.string.mark_color_auto)
            else -> SettingsCatalogue.colorLabel(context, stored, Color.WHITE)
        }
    }

    // A dot for a color; none for the choices that are no color of their own.
    private fun swatch(prefs: LauncherPrefs): Int? =
        prefs.iconSwipeIndicatorColor.takeIf { it.isNotEmpty() }?.let { runCatching { it.toColorInt() }.getOrNull() }

    private fun choose(context: Context, viewModel: LauncherViewModel, actions: SettingsCatalogue.Actions) {
        val current = viewModel.state.value.prefs.iconSwipeIndicatorColor
        val names = listOf(
            R.string.mark_color_labels, R.string.mark_color_auto, R.string.color_black, R.string.color_white,
            R.string.mark_color_custom
        ).map(context::getString)
        val save = { value: String -> viewModel.set(Pref.iconSwipeIndicatorColor, value) }
        val title = R.string.icon_swipe_indicator_color
        actions.pickChoice(
            Choice(title, names, FIXED.indexOf(current).takeIf { it >= 0 } ?: FIXED.size, { index ->
                if (index < FIXED.size) {
                    save(FIXED[index])
                } else {
                    actions.pickColor(ColorPick(title, current, Color.WHITE), save)
                }
            })
        )
    }
}
