package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ShortcutPinsTest {

    private fun shortcut(id: String, pkg: String?, shortcutId: String?, serial: Long = 0L, intentUri: String? = null) =
        LauncherItem(
            id = id, itemType = ItemType.SHORTCUT, packageName = pkg, shortcutId = shortcutId,
            userSerial = serial, intentUri = intentUri, container = ContainerType.FOLDER
        )

    @Test
    fun groupsAppShortcutsByAppAndUser() {
        val items = listOf(
            shortcut("a", "com.a", "one"),
            shortcut("b", "com.a", "two"),
            shortcut("c", "com.a", "one", serial = 10L),
            shortcut("d", "com.b", "x")
        )

        assertEquals(
            mapOf(
                ShortcutPins.Owner("com.a", 0L) to setOf("one", "two"),
                ShortcutPins.Owner("com.a", 10L) to setOf("one"),
                ShortcutPins.Owner("com.b", 0L) to setOf("x")
            ),
            ShortcutPins.wanted(items)
        )
    }

    @Test
    fun leavesOutAppsLauncherActionsAndIntentItems() {
        val items = listOf(
            LauncherItem(id = "app", itemType = ItemType.APP, packageName = "com.a", className = "com.a.Main"),
            shortcut("action", null, null, intentUri = "supernova://action/drawer"),
            shortcut("intent", "com.a", null, intentUri = "intent:#Intent;component=com.a/.Main;end"),
            shortcut("noId", "com.a", null)
        )

        assertEquals(emptyMap<ShortcutPins.Owner, Set<String>>(), ShortcutPins.wanted(items))
    }

    @Test
    fun collectsShortcutsFromFourWaySwipesAppDefaultsAndGestures() {
        val items = listOf(
            LauncherItem(
                id = "app-1",
                itemType = ItemType.APP,
                packageName = "com.a",
                className = "com.a.Main",
                swipeAction = "com.chat|new_msg@0",
                swipeActionLeft = "com.notes|quick_note@10",
                swipeActionRight = "com.other/com.other.Main@0"
            )
        )
        val overrides = mapOf(
            "0/com.a/com.a.Main" to AppOverride(swipeDown = "com.maps|home@0")
        )
        val gestures = setOf("SWIPE_DOWN:LAUNCH_SHORTCUT:com.mail|compose@0:Compose")
        val homeBtn = "LAUNCH_SHORTCUT:com.cal|today@0:Today"

        assertEquals(
            mapOf(
                ShortcutPins.Owner("com.chat", 0L) to setOf("new_msg"),
                ShortcutPins.Owner("com.notes", 10L) to setOf("quick_note"),
                ShortcutPins.Owner("com.maps", 0L) to setOf("home"),
                ShortcutPins.Owner("com.mail", 0L) to setOf("compose"),
                ShortcutPins.Owner("com.cal", 0L) to setOf("today")
            ),
            ShortcutPins.wanted(items, overrides, gestures, homeBtn)
        )
    }
}
