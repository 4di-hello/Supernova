package com.supernova.launcher.ui.settings

import android.content.Context
import com.supernova.launcher.R
import com.supernova.launcher.gesture.ActionShortcut
import com.supernova.launcher.gesture.Gesture
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureBinding
import com.supernova.launcher.ui.LauncherViewModel

// The gesture overview's home-screen part: every gesture of the home screen
// that does something, in the gesture settings' own order, each with what it
// runs in the stored-target form the overview checks and tries. Pure, so a
// test can check it (all but overview, which reads resources).
object HomeGestureEntries {

    class Words(
        val gesture: (Gesture) -> String,
        val action: (GestureAction) -> String,
        // The line under each: where it is done.
        val where: String
    )

    // Everything the overview lists: the home screen's gestures, then the
    // icon swipes by name.
    fun overview(context: Context, viewModel: LauncherViewModel): List<GestureOverviewSheet.Entry> {
        val homeWords = Words(
            gesture = { context.getString(EnumLabels.of(it)) },
            action = { context.getString(EnumLabels.of(it)) },
            where = context.getString(R.string.gesture_overview_home)
        )
        val iconWords = GestureOverviewSheet.Words(
            dock = context.getString(R.string.settings_section_dock),
            folder = context.getString(R.string.folder),
            page = { context.getString(R.string.page_number, it) },
            appDefault = context.getString(R.string.icon_swipes_app_default),
            unnamed = context.getString(R.string.icon_swipe_unnamed)
        )
        val state = viewModel.state.value
        return of(viewModel.gestureBindings(), homeWords) +
            GestureOverviewSheet.entries(state.model, state.apps, iconWords)
    }

    fun of(bindings: Map<Gesture, GestureBinding>, words: Words): List<GestureOverviewSheet.Entry> =
        Gesture.entries.mapNotNull { gesture ->
            val binding = bindings[gesture]?.takeIf { it.action != GestureAction.NONE } ?: return@mapNotNull null
            val runs = binding.label?.ifBlank { null } ?: words.action(binding.action)
            GestureOverviewSheet.Entry(
                title = "${words.gesture(gesture)} · $runs",
                subtitle = words.where,
                gesture = gesture,
                target = stored(binding)
            )
        }

    // A binding as an icon swipe would store it: an app, a shortcut or an
    // intent by its payload, anything else as a launcher action.
    internal fun stored(binding: GestureBinding): String {
        val opensSomething = binding.action == GestureAction.LAUNCH_APP ||
            binding.action == GestureAction.LAUNCH_SHORTCUT || binding.action == GestureAction.LAUNCH_INTENT
        return binding.payload?.takeIf { opensSomething } ?: ActionShortcut.encode(binding.action, binding.payload)
    }
}
