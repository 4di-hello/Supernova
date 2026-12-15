package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupRowsTest {
    @Test
    fun homeMenuOffersUninstallByDefault() {
        assertTrue(PopupExtraRow.UNINSTALL in PopupRows.homeChoices)
        assertEquals(setOf(PopupExtraRow.UNINSTALL), PopupRows.decode("", PopupRows.homeDefaults))
    }

    @Test
    fun savedHomeChoiceWithoutUninstallStaysWithout() {
        val saved = PopupRows.encode(setOf(PopupExtraRow.PLAY_STORE))
        assertEquals(setOf(PopupExtraRow.PLAY_STORE), PopupRows.decode(saved, PopupRows.homeDefaults))
    }

    @Test
    fun drawerListsUninstallExactlyOnce() {
        assertEquals(1, PopupRows.drawerChoices.count { it == PopupExtraRow.UNINSTALL })
        assertEquals(PopupExtraRow.HIDE, PopupRows.drawerChoices.first())
    }
}
