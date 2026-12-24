package com.supernova.launcher.gesture

import com.supernova.launcher.gesture.GestureTargets.Health
import com.supernova.launcher.gesture.GestureTargets.Target
import org.junit.Assert.assertEquals
import org.junit.Test

class GestureTargetsTest {

    private class Fake(
        val installed: Set<String> = emptySet(),
        val shortcuts: Boolean? = null,
        val intents: Boolean = true
    ) : GestureTargets.Lookups {
        override fun appInstalled(packageName: String, userSerial: Long) = packageName in installed
        override fun shortcutPresent(packageName: String, shortcutId: String, userSerial: Long) = shortcuts
        override fun intentStarts(uri: String) = intents
    }

    @Test fun readsEachKindOfStoredTarget() {
        assertEquals(Target.Launcher, GestureTargets.parse(ActionShortcut.encode(GestureAction.OPEN_DRAWER), 0))
        assertEquals(Target.App("a.b", "a.b.Main", 10), GestureTargets.parse("a.b/a.b.Main@10", 0))
        // Stored without a profile: the icon's.
        assertEquals(Target.App("a.b", "a.b.Main", 7), GestureTargets.parse("a.b/a.b.Main", 7))
        // A chat shortcut's id holds an '@' of its own.
        assertEquals(
            Target.Shortcut("a.b", "x@s.whatsapp.net", 0),
            GestureTargets.parse("a.b|x@s.whatsapp.net@0", 5)
        )
        assertEquals(Target.Intent("intent:#Intent;end"), GestureTargets.parse("intent:#Intent;end", 0))
        assertEquals(Target.Unreadable, GestureTargets.parse("nonsense", 0))
    }

    @Test fun anUninstalledAppIsBroken() {
        assertEquals(Health.OK, GestureTargets.health(Target.App("a.b", "c", 0), Fake(installed = setOf("a.b"))))
        assertEquals(Health.BROKEN, GestureTargets.health(Target.App("a.b", "c", 0), Fake()))
    }

    @Test fun aShortcutIsOnlyJudgedWhereAndroidSaysWhatExists() {
        val target = Target.Shortcut("a.b", "id", 0)
        val has = setOf("a.b")
        assertEquals(Health.OK, GestureTargets.health(target, Fake(has, shortcuts = true)))
        assertEquals(Health.BROKEN, GestureTargets.health(target, Fake(has, shortcuts = false)))
        // Not the home app: it can't list them, so it can't call one gone.
        assertEquals(Health.UNKNOWN, GestureTargets.health(target, Fake(has, shortcuts = null)))
        // Its app gone, the shortcut is gone whatever else.
        assertEquals(Health.BROKEN, GestureTargets.health(target, Fake(shortcuts = null)))
    }

    @Test fun launcherActionsAndIntentsAreJudgedOnTheirOwn() {
        assertEquals(Health.OK, GestureTargets.health(Target.Launcher, Fake()))
        assertEquals(Health.BROKEN, GestureTargets.health(Target.Intent("intent:#"), Fake(intents = false)))
        assertEquals(Health.BROKEN, GestureTargets.health(Target.Unreadable, Fake()))
    }

    private class TaskerFake(val present: Boolean?) : GestureTargets.Lookups {
        override fun appInstalled(packageName: String, userSerial: Long) = true
        override fun shortcutPresent(packageName: String, shortcutId: String, userSerial: Long) = true
        override fun intentStarts(uri: String) = true
        override fun taskerTaskPresent(name: String) = present
    }

    @Test fun aTaskerTaskIsCheckedByItsName() {
        val target = GestureTargets.parse(ActionShortcut.encode(GestureAction.RUN_TASKER_TASK, "Licht"), 0)
        assertEquals(Target.TaskerTask("Licht"), target)
        assertEquals(Health.OK, GestureTargets.health(target, TaskerFake(true)))
        assertEquals(Health.BROKEN, GestureTargets.health(target, TaskerFake(false)))
        assertEquals(Health.UNKNOWN, GestureTargets.health(target, TaskerFake(null)))
        // A fake that knows nothing of Tasker can't tell.
        assertEquals(Health.UNKNOWN, GestureTargets.health(target, Fake()))
    }
}
