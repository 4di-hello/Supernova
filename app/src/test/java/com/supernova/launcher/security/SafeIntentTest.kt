package com.supernova.launcher.security

import com.supernova.launcher.gesture.ActionShortcut
import com.supernova.launcher.gesture.GestureAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeIntentTest {

    @Test
    fun stripsUriGrantFlagsFromImportedIntent() {
        val raw = "intent:#Intent;action=android.intent.action.VIEW;launchFlags=0x100000c3;component=com.a/.Main;end"
        val clean = SafeIntent.sanitizeImportedUri(raw)
        assertNotNull(clean)
        assertTrue(clean!!.contains("launchFlags=0x10000000"))
        assertTrue(!clean.contains("c3"))
    }

    @Test
    fun blocksFileAndJavascriptSchemes() {
        assertNull(SafeIntent.sanitizeImportedUri("file:///data/user/0/com.supernova.launcher/files/secret"))
        assertNull(SafeIntent.sanitizeImportedUri("javascript:alert(1)"))
        assertNull(SafeIntent.sanitizeImportedUri("intent://host#Intent;scheme=file;end"))
        assertNull(SafeIntent.sanitizeImportedUri("intent://host#Intent;scheme=javascript;end"))
        assertNull(SafeIntent.sanitizeImportedUri("file:///etc/hosts#Intent;action=android.intent.action.VIEW;end"))
    }

    @Test
    fun blocksOwnFileProviderUris() {
        val prod = "content://com.supernova.launcher.fileprovider/share/backup.json" +
            "#Intent;action=android.intent.action.VIEW;launchFlags=0x1;end"
        val debug = "content://com.supernova.launcher.debug.fileprovider/share/backup.json" +
            "#Intent;action=android.intent.action.VIEW;end"
        assertNull(SafeIntent.sanitizeImportedUri(prod))
        assertNull(SafeIntent.sanitizeImportedUri(debug))
    }

    @Test
    fun blocksNestedSelectors() {
        val raw = "intent:#Intent;action=android.intent.action.VIEW;SEL;component=com.evil/.Hidden;end"
        assertNull(SafeIntent.sanitizeImportedUri(raw))
    }

    @Test
    fun blocksNonExportedOwnActivities() {
        val settings = "intent:#Intent;component=com.supernova.launcher/.SettingsActivity;end"
        val crop = "intent:#Intent;component=com.supernova.launcher/.WallpaperCropActivity;end"
        val onboarding = "intent:#Intent;component=com.supernova.launcher/.onboarding.OnboardingActivity;end"
        val debugSettings = "intent:#Intent;component=com.supernova.launcher.debug/.SettingsActivity;end"
        assertNull(SafeIntent.sanitizeImportedUri(settings))
        assertNull(SafeIntent.sanitizeImportedUri(crop))
        assertNull(SafeIntent.sanitizeImportedUri(onboarding))
        assertNull(SafeIntent.sanitizeImportedUri(debugSettings))
    }

    @Test
    fun downgradesImportedDirectCallToDial() {
        val call = "tel:5551234#Intent;action=android.intent.action.CALL;end"
        val clean = SafeIntent.sanitizeImportedUri(call)
        assertNotNull(clean)
        assertTrue(clean!!.contains("action=android.intent.action.DIAL"))
        assertTrue(!clean.contains("ACTION_CALL"))
        assertTrue(!clean.contains("action.CALL"))
    }

    @Test
    fun allowsSafePlainAndIntentUrisAndActionShortcuts() {
        assertEquals("https://example.com/maps", SafeIntent.sanitizeImportedUri("https://example.com/maps"))
        val normalAction = ActionShortcut.encode(GestureAction.OPEN_DRAWER)
        assertEquals(normalAction, SafeIntent.sanitizeImportedUri(normalAction))
        val safeIntentAction = ActionShortcut.encode(GestureAction.LAUNCH_INTENT, "https://example.com")
        assertEquals(safeIntentAction, SafeIntent.sanitizeImportedUri(safeIntentAction))
    }

    @Test
    fun sanitizesLaunchIntentNestedInActionShortcut() {
        val evilAction = ActionShortcut.encode(
            GestureAction.LAUNCH_INTENT,
            "content://com.supernova.launcher.fileprovider/share/x.json#Intent;launchFlags=0x1;end"
        )
        assertNull(SafeIntent.sanitizeImportedUri(evilAction))

        val callAction = ActionShortcut.encode(
            GestureAction.LAUNCH_INTENT,
            "tel:123#Intent;action=android.intent.action.CALL;end"
        )
        val clean = SafeIntent.sanitizeImportedUri(callAction)
        assertNotNull(clean)
        assertTrue(clean!!.contains("action=android.intent.action.DIAL"))
    }

    @Test
    fun rejectsEmptyAndOversizedUris() {
        assertNull(SafeIntent.sanitizeImportedUri(""))
        assertNull(SafeIntent.sanitizeImportedUri("   "))
        assertNull(SafeIntent.sanitizeImportedUri("https://example.com/" + "a".repeat(SafeIntent.MAX_URI_LENGTH)))
    }
}
