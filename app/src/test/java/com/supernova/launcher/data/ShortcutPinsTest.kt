package com.supernova.launcher.data

import com.supernova.launcher.gesture.Gesture
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureBinding
import com.supernova.launcher.gesture.GestureDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun readsAShortcutTargetWithItsProfileOrTheFallback() {
        assertEquals(ShortcutPins.Owner("com.a", 10L) to "chat", ShortcutPins.target("com.a|chat@10", 0L))
        assertEquals(ShortcutPins.Owner("com.a", 7L) to "chat", ShortcutPins.target("com.a|chat", 7L))
        // A chat id holds '@' itself; only a numeric last part is a profile.
        assertEquals(
            ShortcutPins.Owner("com.w", 0L) to "123@s.whatsapp.net",
            ShortcutPins.target("com.w|123@s.whatsapp.net@0", 5L)
        )
    }

    @Test
    fun noShortcutTargetInAppsActionsIntentsOrHalves() {
        listOf(
            null, "", "com.a/com.a.Main@0", "supernova://action/drawer",
            "intent:#Intent;action=android.intent.action.VIEW;end", "|id@0", "com.a|@0", "com.a|"
        ).forEach { assertNull(it, ShortcutPins.target(it, 0L)) }
    }

    @Test
    fun alsoWantsTheShortcutsSwipesGesturesAndTheHomeButtonOpen() {
        val items = listOf(
            LauncherItem(
                id = "app", itemType = ItemType.APP, packageName = "com.a", className = "com.a.Main",
                userSerial = 10L, swipeAction = "com.b|up", swipeActionDown = "com.c/com.c.Main@10"
            )
        )
        val prefs = LauncherPrefs(
            gestureBindings = setOf(
                GestureDefaults.encode(Gesture.SWIPE_UP, GestureBinding(GestureAction.LAUNCH_SHORTCUT, "com.d|g@0")),
                GestureDefaults.encode(Gesture.TWO_FINGER_SWIPE_UP, GestureBinding(GestureAction.OPEN_DRAWER))
            ),
            homeButtonAction = GestureDefaults.encodeBinding(
                GestureBinding(GestureAction.LAUNCH_SHORTCUT, "com.e|h@11")
            )
        )

        assertEquals(
            mapOf(
                ShortcutPins.Owner("com.b", 10L) to setOf("up"),
                ShortcutPins.Owner("com.d", 0L) to setOf("g"),
                ShortcutPins.Owner("com.e", 11L) to setOf("h")
            ),
            ShortcutPins.wanted(items, prefs)
        )
    }

    @Test
    fun includesSidewaysAndAppDefaultSwipes() {
        val items = listOf(
            LauncherItem(
                id = "i", itemType = ItemType.APP, packageName = "com.a", userSerial = 10L,
                swipeActionLeft = "com.a|left", swipeActionRight = "com.a|right@11"
            )
        )
        val overrides = mapOf(
            "12/com.b/com.b.Main" to AppOverride(swipeLeft = "com.b|l", swipeDown = "com.c|d@0")
        )

        assertEquals(
            mapOf(
                ShortcutPins.Owner("com.a", 10L) to setOf("left"),
                ShortcutPins.Owner("com.a", 11L) to setOf("right"),
                ShortcutPins.Owner("com.b", 12L) to setOf("l"),
                ShortcutPins.Owner("com.c", 0L) to setOf("d")
            ),
            ShortcutPins.wanted(items, appOverrides = overrides)
        )
    }
}
