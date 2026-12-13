package com.supernova.launcher.ui.settings

import com.supernova.launcher.data.LabelOrder
import com.supernova.launcher.data.LauncherItem

// Every icon in the layout that a swipe starts something from, for the one
// list under Gestures: icon swipes are set one icon at a time, from its edit
// sheet, and nothing else shows which icons carry one.
object IconSwipeList {

    data class Entry(val label: String, val up: String?, val down: String?)

    // By name. A swipe stored without its label (older layouts) reads as
    // `unnamed`; a direction with nothing bound, as null.
    fun entries(items: List<LauncherItem>, unnamed: String): List<Entry> =
        items.filter { it.swipeAction != null || it.swipeActionDown != null }
            .map { item ->
                Entry(
                    label = item.label.ifBlank { item.packageName.orEmpty() },
                    up = item.swipeAction?.let { item.swipeLabel ?: unnamed },
                    down = item.swipeActionDown?.let { item.swipeLabelDown ?: unnamed }
                )
            }
            .sortedWith(LabelOrder.by { it.label })
}
