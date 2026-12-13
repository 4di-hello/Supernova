package com.supernova.launcher.search

import com.supernova.launcher.data.AppOverride
import com.supernova.launcher.data.LaunchableApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchTagsTest {

    private fun app(pkg: String, label: String) = LaunchableApp(
        packageName = pkg,
        className = "$pkg.Main",
        label = label,
        userSerial = 0L
    )

    @Test
    fun `parsedSearchTags splits commas semicolons newlines and trims blanks`() {
        val override = AppOverride(searchTags = " bank,  money ; finance \n\n  , transfer ")
        assertEquals(listOf("bank", "money", "finance", "transfer"), override.parsedSearchTags())
        assertFalse(override.isEmpty())
    }

    @Test
    fun `blank searchTags keeps AppOverride empty`() {
        assertTrue(AppOverride(searchTags = "   ").isEmpty())
        assertEquals(emptyList<String>(), AppOverride(searchTags = " , ; ").parsedSearchTags())
    }

    @Test
    fun `AppSearchProvider matches apps by custom tags with empty label highlights`() {
        val wallet = app("com.wallet", "Sparkasse")
        val camera = app("com.cam", "Camera")
        val provider = AppSearchProvider(
            apps = { listOf(wallet, camera) },
            searchTags = { if (it == wallet) listOf("bank", "money", "finanzen") else emptyList() }
        )

        val hits = provider.search("finanz").filterIsInstance<SearchResult.App>()
        assertEquals(listOf(wallet), hits.map { it.app })
        assertTrue(hits.single().highlight.isEmpty())
    }

    @Test
    fun `direct name matches always rank ahead of tag-only hits`() {
        val bankDirect = app("com.direct", "Bankly")
        val tagged = app("com.tagged", "N26")
        val provider = AppSearchProvider(
            apps = { listOf(tagged, bankDirect) },
            launchCounts = { mapOf(AppSearchProvider.countKey(tagged) to 99) },
            searchTags = { if (it == tagged) listOf("bank") else emptyList() }
        )

        val hits = provider.search("bank").filterIsInstance<SearchResult.App>()
        assertEquals(listOf(bankDirect, tagged), hits.map { it.app })
        assertFalse(hits[0].highlight.isEmpty())
        assertTrue(hits[1].highlight.isEmpty())
    }

    @Test
    fun `launch count breaks ties between equally matched tag hits`() {
        val rare = app("com.rare", "Alpha")
        val frequent = app("com.freq", "Zeta")
        val provider = AppSearchProvider(
            apps = { listOf(rare, frequent) },
            launchCounts = { mapOf(AppSearchProvider.countKey(frequent) to 12) },
            searchTags = { listOf("travel") }
        )

        val hits = provider.search("trav").filterIsInstance<SearchResult.App>()
        assertEquals(listOf(frequent, rare), hits.map { it.app })
    }

    @Test
    fun `drawer filterAny finds apps by custom tags alongside names`() {
        val notes = app("com.notes", "Obsidian")
        val music = app("com.music", "Spotify")
        val tags = mapOf(notes to listOf("wiki", "markdown", "notizen"))

        val filtered = AppMatcher.filterAny(listOf(notes, music), "notiz") {
            listOf(it.label.lowercase()) + (tags[it].orEmpty())
        }
        assertEquals(listOf(notes), filtered)
    }
}
