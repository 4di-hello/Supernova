package com.supernova.launcher.data

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareStagingTest {

    private val root: File = Files.createTempDirectory("share").toFile()

    @Test
    fun eachShareGetsAFolderNoOneCanGuess() {
        val first = ShareStaging.write(root, "supernova-crash-log.txt", "one")
        val second = ShareStaging.write(root, "supernova-crash-log.txt", "two")
        assertNotEquals(first.parentFile, second.parentFile)
        assertEquals(root, first.parentFile!!.parentFile)
        assertEquals("supernova-crash-log.txt", first.name)
        assertEquals("one", first.readText())
        assertEquals("two", second.readText())
    }

    @Test
    fun anHourOldShareGoesAndARecentOneStays() {
        val now = 10_000_000L
        val old = ShareStaging.write(root, "backup-1.json", "{}").parentFile!!
        old.setLastModified(now - 61 * 60 * 1000L)
        val recent = ShareStaging.write(root, "backup-2.json", "{}").parentFile!!
        recent.setLastModified(now - 5 * 60 * 1000L)
        // An earlier version's file, staged straight into the folder.
        val legacy = File(root, "backup-0.json").apply { writeText("{}") }
        legacy.setLastModified(now - 2 * 60 * 60 * 1000L)

        ShareStaging.prune(root, now)

        assertFalse(old.exists())
        assertFalse(legacy.exists())
        assertTrue(recent.exists())
    }

    @Test
    fun clearingTheCrashLogTakesEveryStagedCopy() {
        val staged = ShareStaging.write(root, "supernova-crash-log.txt", "trace").parentFile!!
        val legacy = File(root, "supernova-crash-log.txt").apply { writeText("trace") }
        val backup = ShareStaging.write(root, "backup-1.json", "{}")

        ShareStaging.forget(root, "supernova-crash-log.txt")

        assertFalse(staged.exists())
        assertFalse(legacy.exists())
        assertTrue(backup.exists())
    }

    @Test
    fun aMissingFolderIsNothingToDo() {
        val missing = File(root, "absent")
        ShareStaging.prune(missing, 0L)
        ShareStaging.forget(missing, "x")
        assertFalse(missing.exists())
    }
}
