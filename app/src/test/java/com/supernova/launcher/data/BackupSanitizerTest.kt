package com.supernova.launcher.data

import com.supernova.launcher.feed.CardAction
import com.supernova.launcher.feed.FeedCard
import com.supernova.launcher.gesture.Gesture
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureBinding
import com.supernova.launcher.gesture.GestureDefaults
import com.supernova.launcher.security.SafeBitmapDecode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSanitizerTest {

    @Test
    fun clampsPageCountDefaultPageItemCoordinatesAndCounts() {
        val hugeItems = (1..(BackupSanitizer.MAX_ITEMS + 25)).map { idx ->
            LauncherItem(
                id = "item-$idx",
                itemType = ItemType.APP,
                container = ContainerType.WORKSPACE,
                page = 999,
                cellX = -5,
                cellY = -2,
                spanX = 999,
                spanY = 0,
                label = "x".repeat(BackupSanitizer.MAX_LABEL_LENGTH + 50),
                packageName = "com.example.app",
                className = "com.example.Main"
            )
        }
        val payload = BackupPayload(
            exportedAtEpochMs = 1L,
            model = LauncherModel(items = hugeItems, pageCount = 9_999, defaultPage = 500),
            prefs = LauncherPrefs()
        )
        val clean = BackupSanitizer.sanitize(payload)
        assertEquals(LauncherRepository.MAX_PAGES, clean.model.pageCount)
        assertEquals(LauncherRepository.MAX_PAGES - 1, clean.model.defaultPage)
        assertEquals(BackupSanitizer.MAX_ITEMS, clean.model.items.size)
        val first = clean.model.items.first()
        assertEquals(LauncherRepository.MAX_PAGES - 1, first.page)
        assertEquals(0, first.cellX)
        assertEquals(0, first.cellY)
        assertEquals(1, first.spanY)
        assertEquals(BackupSanitizer.MAX_LABEL_LENGTH, first.label.length)
    }

    @Test
    fun dropsMaliciousItemIntentsAndStripsOversizedBase64Icons() {
        val evilIntent = LauncherItem(
            id = "evil-1",
            itemType = ItemType.SHORTCUT,
            container = ContainerType.WORKSPACE,
            intentUri = "file:///data/local/tmp/x#Intent;action=android.intent.action.VIEW;end"
        )
        val safeApp = LauncherItem(
            id = "safe-2",
            itemType = ItemType.APP,
            container = ContainerType.WORKSPACE,
            packageName = "com.example.a",
            className = "com.example.Main",
            swipeAction = "content://com.supernova.launcher.fileprovider/share/backup.json#Intent;launchFlags=0x1;end",
            swipeActionDown = "com.example.b/com.example.BMain",
            iconBase64 = "A".repeat(SafeBitmapDecode.MAX_BASE64_CHARS + 10)
        )
        val payload = BackupPayload(
            exportedAtEpochMs = 1L,
            model = LauncherModel(
                items = listOf(evilIntent, safeApp),
                appOverrides = mapOf(
                    "0/com.a/A" to AppOverride(iconBase64 = "B".repeat(SafeBitmapDecode.MAX_BASE64_CHARS + 1))
                )
            ),
            prefs = LauncherPrefs()
        )

        val clean = BackupSanitizer.sanitize(payload)
        assertEquals(1, clean.model.items.size)
        val kept = clean.model.items.single()
        assertEquals("safe-2", kept.id)
        assertNull(kept.swipeAction)
        assertEquals("com.example.b/com.example.BMain", kept.swipeActionDown)
        assertNull(kept.iconBase64)
        assertNull(clean.model.appOverrides["0/com.a/A"]?.iconBase64)
    }

    @Test
    fun sanitizesFeedCardsAndGesturePrefs() {
        val card = FeedCard(
            id = "c1",
            name = "Card",
            featuredTarget = "javascript:alert(1)",
            actions = listOf(
                CardAction(type = "SHORTCUT", target = "file:///etc/passwd", label = "Evil"),
                CardAction(type = "APP", target = "com.example.a/com.example.Main", label = "Good")
            )
        )
        val badGesture = GestureDefaults.encode(
            Gesture.SWIPE_UP,
            GestureBinding(GestureAction.LAUNCH_INTENT, "file:///etc/passwd", "Bad")
        )
        val badHome = GestureDefaults.encodeBinding(
            GestureBinding(GestureAction.LAUNCH_INTENT, "tel:555#Intent;action=android.intent.action.CALL;end", "Call")
        )
        val payload = BackupPayload(
            exportedAtEpochMs = 1L,
            model = LauncherModel(feedCards = listOf(card)),
            prefs = LauncherPrefs(gestureBindings = setOf(badGesture), homeButtonAction = badHome)
        )

        val clean = BackupSanitizer.sanitize(payload)
        val cleanCard = clean.model.feedCards.single()
        assertNull(cleanCard.featuredTarget)
        assertEquals(1, cleanCard.actions.size)
        assertEquals("Good", cleanCard.actions.single().label)
        assertEquals(GestureAction.NONE, GestureDefaults.decode(clean.prefs.gestureBindings)[Gesture.SWIPE_UP]?.action)
        val cleanHome = GestureDefaults.decodeBinding(clean.prefs.homeButtonAction)
        assertTrue(cleanHome.payload?.contains("action=android.intent.action.DIAL") == true)
    }
}
