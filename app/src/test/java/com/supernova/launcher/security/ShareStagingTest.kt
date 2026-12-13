package com.supernova.launcher.security

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareStagingTest {

    @Test
    fun stagesRandomBackupFilesAndPrunesStaleOnes() {
        val cache = Files.createTempDirectory("share-staging-test").toFile()
        try {
            val t0 = 1_000_000L
            val first = ShareStaging.stageBackup(cache, "{\"v\":1}", nowMs = t0)
            val second = ShareStaging.stageBackup(cache, "{\"v\":2}", nowMs = t0 + 1000L)
            assertNotEquals(first.name, second.name)
            assertTrue(first.name.startsWith("backup-"))
            assertTrue(first.exists() && second.exists())

            val removed = ShareStaging.pruneStale(cache, maxAgeMs = 10_000L, nowMs = t0 + 10_500L)
            assertEquals(1, removed)
            assertFalse(first.exists())
            assertTrue(second.exists())
        } finally {
            cache.deleteRecursively()
        }
    }

    @Test
    fun clearCrashLogsRemovesBothRandomAndLegacyFilesWithoutTouchingBackups() {
        val cache = Files.createTempDirectory("share-crash-test").toFile()
        try {
            val backup = ShareStaging.stageBackup(cache, "{}", nowMs = 5_000L)
            val legacy = java.io.File(ShareStaging.shareDir(cache), "supernova-crash-log.txt").apply {
                writeText("legacy")
            }
            val crash = ShareStaging.stageCrashLog(cache, "crash-1", nowMs = 6_000L)
            assertFalse(legacy.exists())
            assertTrue(crash.exists())

            val cleared = ShareStaging.clearCrashLogs(cache)
            assertEquals(1, cleared)
            assertFalse(crash.exists())
            assertTrue(backup.exists())
        } finally {
            cache.deleteRecursively()
        }
    }
}
