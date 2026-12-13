package com.supernova.launcher.gesture

import com.supernova.launcher.data.AppOverride
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconSwipeTest {

    @Test
    fun classifiesAllFourDirectionsByDominantAxis() {
        val all = BoundDirections(up = true, down = true, left = true, right = true)
        assertEquals(SwipeDirection.UP, IconSwipe.classify(dx = 10f, dy = -60f, minDistance = 50f, bound = all))
        assertEquals(SwipeDirection.DOWN, IconSwipe.classify(dx = -10f, dy = 60f, minDistance = 50f, bound = all))
        assertEquals(SwipeDirection.LEFT, IconSwipe.classify(dx = -60f, dy = 10f, minDistance = 50f, bound = all))
        assertEquals(SwipeDirection.RIGHT, IconSwipe.classify(dx = 60f, dy = -10f, minDistance = 50f, bound = all))
        assertNull(IconSwipe.classify(dx = 20f, dy = -20f, minDistance = 50f, bound = all))
    }

    @Test
    fun ignoresUnboundDirections() {
        val onlyLeft = BoundDirections(left = true)
        assertNull(IconSwipe.classify(dx = 80f, dy = 0f, minDistance = 50f, bound = onlyLeft))
        assertNull(IconSwipe.classify(dx = 0f, dy = -80f, minDistance = 50f, bound = onlyLeft))
        assertEquals(SwipeDirection.LEFT, IconSwipe.classify(dx = -80f, dy = 5f, minDistance = 50f, bound = onlyLeft))
    }

    @Test
    fun itemSpecificSwipeOverridesAppDefaultWhileUnsetDirectionsInherit() {
        val item = LauncherItem(
            id = "a1",
            itemType = ItemType.APP,
            packageName = "com.chat",
            className = "com.chat.Main",
            swipeAction = "com.item/Up",
            swipeLabel = "Item Up"
        )
        val overrides = mapOf(
            "0/com.chat/com.chat.Main" to AppOverride(
                swipeUp = "com.default/Up",
                swipeUpLabel = "Default Up",
                swipeLeft = "com.default/Left",
                swipeLeftLabel = "Default Left"
            )
        )

        val up = IconSwipe.resolve(item, SwipeDirection.UP, overrides)!!
        assertEquals("com.item/Up", up.action)
        assertFalse(up.fromAppDefault)

        val left = IconSwipe.resolve(item, SwipeDirection.LEFT, overrides)!!
        assertEquals("com.default/Left", left.action)
        assertEquals("Default Left", left.label)
        assertTrue(left.fromAppDefault)

        assertNull(IconSwipe.resolve(item, SwipeDirection.RIGHT, overrides))
        val bound = IconSwipe.boundDirections(item, overrides)
        assertTrue(bound.up && bound.left && !bound.down && !bound.right)
    }

    @Test
    fun swipeToOpenFolderClaimsUpEvenWithoutSwipeAction() {
        val folder = LauncherItem(id = "f1", itemType = ItemType.FOLDER, swipeToOpen = true)
        val bound = IconSwipe.boundDirections(folder)
        assertTrue(bound.up)
        assertFalse(bound.down || bound.left || bound.right)
    }

    @Test
    fun signatureChangesWhenAppDefaultSwipeChanges() {
        val item = LauncherItem(
            id = "a1",
            itemType = ItemType.APP,
            packageName = "com.chat",
            className = "com.chat.Main"
        )
        val before = IconSwipe.signature(item, emptyMap())
        val after = IconSwipe.signature(
            item,
            mapOf("0/com.chat/com.chat.Main" to AppOverride(swipeRight = "com.a/B"))
        )
        assertNotEquals(before, after)
    }
}
