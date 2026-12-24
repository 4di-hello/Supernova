package com.supernova.launcher.ui.settings

import com.supernova.launcher.gesture.ActionShortcut
import com.supernova.launcher.gesture.Gesture
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureBinding
import com.supernova.launcher.gesture.GestureTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeGestureEntriesTest {
    private val words = HomeGestureEntries.Words(gesture = { it.name }, action = { it.name }, where = "Home")

    @Test fun `only gestures that do something are listed, in settings order`() {
        val entries = HomeGestureEntries.of(
            mapOf(
                Gesture.DOUBLE_TAP to GestureBinding(GestureAction.LOCK_SCREEN),
                Gesture.SWIPE_UP to GestureBinding(GestureAction.OPEN_DRAWER),
                Gesture.PINCH_IN to GestureBinding(GestureAction.NONE)
            ),
            words
        )
        assertEquals(listOf(Gesture.SWIPE_UP, Gesture.DOUBLE_TAP), entries.map { it.gesture })
        assertEquals("SWIPE_UP · OPEN_DRAWER", entries[0].title)
        assertNull(entries[0].direction)
    }

    @Test fun `an app or shortcut is checked as what it opens`() {
        val app = GestureBinding(GestureAction.LAUNCH_APP, "com.a/com.a.Main@0", "A")
        val shortcut = GestureBinding(GestureAction.LAUNCH_SHORTCUT, "com.a|chat@10", "A: Chat")
        assertEquals(
            GestureTargets.Target.App("com.a", "com.a.Main", 0),
            GestureTargets.parse(HomeGestureEntries.stored(app), 0)
        )
        assertEquals(
            GestureTargets.Target.Shortcut("com.a", "chat", 10),
            GestureTargets.parse(HomeGestureEntries.stored(shortcut), 0)
        )
        val title = HomeGestureEntries.of(mapOf(Gesture.DOUBLE_TAP to app), words).single().title
        assertEquals("DOUBLE_TAP · A", title)
    }

    @Test fun `a Tasker task is checked as the task, any other action as a launcher action`() {
        val task = GestureBinding(GestureAction.RUN_TASKER_TASK, "Licht")
        assertEquals(ActionShortcut.encode(GestureAction.RUN_TASKER_TASK, "Licht"), HomeGestureEntries.stored(task))
        assertEquals(
            GestureTargets.Target.TaskerTask("Licht"),
            GestureTargets.parse(HomeGestureEntries.stored(task), 0)
        )
        val drawer = GestureBinding(GestureAction.OPEN_DRAWER)
        assertEquals(GestureTargets.Target.Launcher, GestureTargets.parse(HomeGestureEntries.stored(drawer), 0))
    }
}
