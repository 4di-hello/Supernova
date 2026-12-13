package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FocusProfilesTest {

    private val work = FocusProfile("work", "Work", setOf("0/com.game/Main", "0/com.social/Main"), preferredPage = 1)
    private val study = FocusProfile("study", "Study", setOf("0/com.video/Main"), preferredPage = 5)

    @Test
    fun `effectiveHiddenKeys merges active profile hidden apps without mutating base`() {
        val base = setOf("0/com.secret/Main")
        val merged = FocusProfiles.effectiveHiddenKeys(base, listOf(work, study), "work")
        assertEquals(setOf("0/com.secret/Main", "0/com.game/Main", "0/com.social/Main"), merged)
        assertEquals(base, FocusProfiles.effectiveHiddenKeys(base, listOf(work, study), ""))
        assertEquals(base, FocusProfiles.effectiveHiddenKeys(base, listOf(work, study), "missing"))
    }

    @Test
    fun `nextActiveId cycles through profiles and wraps back to normal mode`() {
        val list = listOf(work, study)
        assertEquals("work", FocusProfiles.nextActiveId(list, ""))
        assertEquals("study", FocusProfiles.nextActiveId(list, "work"))
        assertEquals("", FocusProfiles.nextActiveId(list, "study"))
        assertEquals("work", FocusProfiles.nextActiveId(list, "unknown"))
        assertEquals("", FocusProfiles.nextActiveId(emptyList(), ""))
    }

    @Test
    fun `upsert updates existing profile trims name and enforces MAX_PROFILES`() {
        val updated = FocusProfiles.upsert(listOf(work), work.copy(name = "  Deep Work  ", preferredPage = -2))
        assertEquals(1, updated.size)
        assertEquals("Deep Work", updated.single().name)
        assertNull(updated.single().preferredPage)

        val rejectedBlank = FocusProfiles.upsert(listOf(work), FocusProfile("id2", "   "))
        assertEquals(1, rejectedBlank.size)

        var many = emptyList<FocusProfile>()
        for (i in 1..(FocusProfiles.MAX_PROFILES + 3)) {
            many = FocusProfiles.upsert(many, FocusProfile("p$i", "Profile $i"))
        }
        assertEquals(FocusProfiles.MAX_PROFILES, many.size)
    }

    @Test
    fun `remove drops target profile and resolvedPreferredPage clamps to workspace pages`() {
        assertEquals(listOf(study), FocusProfiles.remove(listOf(work, study), "work"))
        assertEquals(1, FocusProfiles.resolvedPreferredPage(work, pageCount = 3))
        assertEquals(2, FocusProfiles.resolvedPreferredPage(study, pageCount = 3))
        assertNull(FocusProfiles.resolvedPreferredPage(work.copy(preferredPage = null), pageCount = 3))
        assertNull(FocusProfiles.resolvedPreferredPage(work, pageCount = 0))
    }
}
