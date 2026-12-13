package com.supernova.launcher.ui.settings

import com.supernova.launcher.data.AppOverride
import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.data.LauncherModel
import com.supernova.launcher.gesture.SwipeDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureOverviewSheetTest {

    private val words = GestureOverviewSheet.Words(
        dock = "Dock", folder = "Folder", page = { "Page $it" }, appDefault = "App default", unnamed = "Set"
    )

    @Test
    fun sortsByNameAndNamesASwipeStoredWithoutItsLabel() {
        val model = LauncherModel(
            items = listOf(
                LauncherItem(id = "1", itemType = ItemType.APP, label = "maps", swipeActionDown = "a/b"),
                LauncherItem(
                    id = "2", itemType = ItemType.APP, label = "Chat", swipeAction = "c/d", swipeLabel = "Open"
                )
            )
        )

        val titles = GestureOverviewSheet.entries(model, emptyList(), words).map { it.title }

        assertEquals(listOf("Chat · ↑ Open", "maps · ↓ Set"), titles)
    }

    @Test
    fun listsItemAndAppDefaultSwipesAndCountsThemAccurately() {
        val model = LauncherModel(
            items = listOf(
                LauncherItem(
                    id = "dock-1",
                    itemType = ItemType.APP,
                    container = ContainerType.DOCK,
                    label = "Phone",
                    swipeAction = "com.dial/Main",
                    swipeLabel = "Dialer",
                    swipeActionRight = "com.sms/Main",
                    swipeLabelRight = "Messages"
                ),
                LauncherItem(
                    id = "folder-1",
                    itemType = ItemType.FOLDER,
                    container = ContainerType.WORKSPACE,
                    page = 1,
                    label = "Work",
                    swipeActionLeft = "supernova://action/OPEN_SEARCH",
                    swipeLabelLeft = "Search"
                )
            ),
            appOverrides = mapOf(
                "0/com.cam/com.cam.Main" to AppOverride(
                    swipeDown = "com.gallery/Main",
                    swipeDownLabel = "Gallery"
                )
            )
        )
        val apps = listOf(LaunchableApp("com.cam", "com.cam.Main", "Camera", 0L))

        assertEquals(4, GestureOverviewSheet.count(model))
        val entries = GestureOverviewSheet.entries(model, apps, words)
        assertEquals(4, entries.size)
        assertTrue(
            entries.any { it.itemId == "dock-1" && it.direction == SwipeDirection.UP && it.subtitle == "Dock" }
        )
        assertTrue(entries.any { it.itemId == "dock-1" && it.direction == SwipeDirection.RIGHT })
        assertTrue(
            entries.any { it.itemId == "folder-1" && it.direction == SwipeDirection.LEFT && it.subtitle == "Page 2" }
        )
        assertTrue(
            entries.any {
                it.appKey == "0/com.cam/com.cam.Main" &&
                    it.direction == SwipeDirection.DOWN &&
                    it.subtitle == "App default" &&
                    it.title.contains("Camera")
            }
        )
    }
}
