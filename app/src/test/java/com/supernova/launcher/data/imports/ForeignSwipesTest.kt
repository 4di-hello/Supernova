package com.supernova.launcher.data.imports

import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.LauncherPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForeignSwipesTest {

    private val installed: (String, String?, Long) -> String? = { _, cls, _ -> cls }

    private fun target(raw: String?, serial: Long = 0L, activityFor: (String, String?, Long) -> String? = installed) =
        ForeignSwipes.target(raw, serial, activityFor)

    @Test
    fun anAppKeepsItsLabelAndProfile() {
        assertEquals(
            ForeignSwipes.Swipe("com.cam/com.cam.Main@10", "Camera"),
            target(
                "Camera\$#Intent;action=android.intent.action.MAIN;" +
                    "category=android.intent.category.LAUNCHER;component=com.cam/.Main;end",
                serial = 10L
            )
        )
    }

    @Test
    fun anAppGoneFromThePhoneIsLeftOut() {
        val gone = target(
            "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;" +
                "component=com.x/.A;end",
            activityFor = { _, _, _ -> null }
        )
        assertNull(gone)
    }

    @Test
    fun aShortcutIsStoredAsOne() {
        assertEquals(
            ForeignSwipes.Swipe("com.chat|room@0", "Room"),
            target("Room\$#Intent;action=android.intent.action.MAIN;package=com.chat;S.shortcut_id=room;end")
        )
    }

    @Test
    fun theOtherLaunchersActionsBecomeSupernovasOrNothing() {
        assertEquals(
            "supernova://action/OPEN_DRAWER",
            target("#Intent;action=com.teslacoilsw.launcher.ACTION;S.LAUNCHER_ACTION=APP_DRAWER;end")?.action
        )
        assertNull(target("#Intent;action=com.teslacoilsw.launcher.ACTION;S.LAUNCHER_ACTION=NOVA_ONLY_THING;end"))
        assertNull(target("#Intent;component=com.teslacoilsw.launcher/.SomeScreen;end"))
    }

    @Test
    fun anyOtherIntentIsKeptAsOne() {
        assertEquals(
            ForeignSwipes.Swipe("intent:123#Intent;scheme=tel;action=android.intent.action.DIAL;end", "Mum"),
            target("Mum\$tel:123#Intent;action=android.intent.action.DIAL;end")
        )
    }

    @Test
    fun aDollarInTheIntentIsNoLabel() {
        val swipe = target(
            "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;" +
                "component=com.a/.Outer\$Inner;end"
        )
        assertEquals(ForeignSwipes.Swipe("com.a/com.a.Outer\$Inner@0", null), swipe)
    }

    @Test
    fun aDollarInTheDataIsNoLabel() {
        val view = "intent://x.com/a\$b#Intent;scheme=https;action=android.intent.action.VIEW;end"
        assertEquals(
            ForeignSwipes.Swipe(view, null),
            target("https://x.com/a\$b#Intent;action=android.intent.action.VIEW;end")
        )
        assertEquals(
            ForeignSwipes.Swipe(view, "Pay\$"),
            target("Pay\$\$https://x.com/a\$b#Intent;action=android.intent.action.VIEW;end")
        )
    }

    @Test
    fun nothingReadableIsNoSwipe() {
        listOf(null, "", "   ", "Label only", "Label\$").forEach { assertNull(it, target(it)) }
    }

    @Test
    fun theConverterPutsTheSwipesOnTheIcon() {
        val app = ForeignItem(
            1, ForeignKind.APP, ForeignPlace.DESKTOP, title = "Mail",
            intent = IntentText.parse(
                "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;" +
                    "component=com.mail/.Main;end"
            ),
            swipes = null to "Room\$#Intent;package=com.chat;S.shortcut_id=room;end"
        )
        val item = LayoutConverter.convert(ForeignLayout(listOf(app), ForeignGrid(cols = 5, rows = 5)), LauncherPrefs())
            .items.single()

        assertEquals(ContainerType.WORKSPACE, item.container)
        assertNull(item.swipeAction)
        assertEquals("com.chat|room@0", item.swipeActionDown)
        assertEquals("Room", item.swipeLabelDown)
    }
}
