package com.supernova.launcher.search

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.ui.settings.SettingItem
import com.supernova.launcher.ui.settings.SettingsSearchIndex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SettingsSearchProviderTest {

    private fun toggle(title: Int) = SettingItem.Toggle(title, get = { false }, set = {})

    private fun entry(label: String, title: Int, row: SettingItem = toggle(title)) = SettingsSearchIndex.Entry(
        sectionTitleRes = 1, row = row, sectionLabel = "Dock", itemLabel = label,
        haystack = "${label.lowercase()} dock"
    )

    private var builds = 0

    private fun provider(vararg entries: SettingsSearchIndex.Entry) = SettingsSearchProvider(
        index = { builds++; SettingsSearchIndex(entries.toList()) },
        prefs = { LauncherPrefs() }
    )

    @Test
    fun aRowIsFoundWithItsPage() {
        val results = provider(entry("Dock pages", 2)).search("pages")
        assertEquals(listOf(SearchResult.Setting(1, 2, "Dock pages", "Dock")), results)
    }

    @Test
    fun oneLetterFindsNothingAndBuildsNothing() {
        val provider = provider(entry("Dock pages", 2))
        assertTrue(provider.search("p").isEmpty())
        assertTrue(provider.search(" d ").isEmpty())
        assertEquals(0, builds)
    }

    @Test
    fun theIndexIsBuiltOnce() {
        val provider = provider(entry("Dock pages", 2))
        provider.search("pages")
        provider.search("dock")
        assertEquals(1, builds)
    }

    @Test
    fun aRowASettingHidesIsLeftOut() {
        val hidden = toggle(3).hiddenWhen { SettingItem.HiddenBy(4, SettingItem.HiddenBy.Needs.ON) }
        val results = provider(entry("Dock labels", 3, hidden), entry("Dock pages", 2)).search("dock")
        assertEquals(listOf("Dock pages"), results.map { (it as SearchResult.Setting).label })
    }

    @Test
    fun aRowListedUnderSeveralNamesComesOnceAndAtMostThreeRows() {
        val row = toggle(2)
        val entries = arrayOf(
            entry("Dock pages", 2, row), entry("Dock page count", 2, row),
            entry("Dock a", 5), entry("Dock b", 6), entry("Dock c", 7)
        )
        val results = provider(*entries).search("dock").map { (it as SearchResult.Setting).titleRes }
        assertEquals(listOf(2, 5, 6), results)
    }
}
