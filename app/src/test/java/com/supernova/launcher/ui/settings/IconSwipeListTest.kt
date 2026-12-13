package com.supernova.launcher.ui.settings

import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import org.junit.Assert.assertEquals
import org.junit.Test

class IconSwipeListTest {

    @Test
    fun listsTheIconsWithASwipeByName() {
        val items = listOf(
            LauncherItem(id = "1", itemType = ItemType.APP, label = "Mail", packageName = "com.mail"),
            LauncherItem(
                id = "2", itemType = ItemType.APP, label = "maps", packageName = "com.maps",
                swipeActionDown = "com.maps|home@0", swipeLabelDown = "Home"
            ),
            LauncherItem(
                id = "3", itemType = ItemType.FOLDER, label = "Chat", container = ContainerType.WORKSPACE,
                swipeAction = "supernova://action/drawer"
            ),
            LauncherItem(id = "4", itemType = ItemType.APP, packageName = "com.cam", swipeAction = "com.cam/.Main@0")
        )

        assertEquals(
            listOf(
                IconSwipeList.Entry("Chat", up = "?", down = null),
                IconSwipeList.Entry("com.cam", up = "?", down = null),
                IconSwipeList.Entry("maps", up = null, down = "Home")
            ),
            IconSwipeList.entries(items, unnamed = "?")
        )
    }
}
