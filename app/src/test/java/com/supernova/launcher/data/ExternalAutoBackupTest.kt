package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class ExternalAutoBackupTest {

    private val dayMs = 24L * 60L * 60L * 1000L

    @Test
    fun `isDue respects OFF never-run and interval boundaries`() {
        val now = 1_750_000_000_000L
        assertFalse(ExternalAutoBackup.isDue(now, 0L, ExternalBackupInterval.OFF))
        assertTrue(ExternalAutoBackup.isDue(now, 0L, ExternalBackupInterval.DAILY))
        assertFalse(ExternalAutoBackup.isDue(now, now - dayMs + 1_000L, ExternalBackupInterval.DAILY))
        assertTrue(ExternalAutoBackup.isDue(now, now - dayMs, ExternalBackupInterval.DAILY))
        assertFalse(ExternalAutoBackup.isDue(now, now - 2 * dayMs, ExternalBackupInterval.EVERY_3_DAYS))
        assertTrue(ExternalAutoBackup.isDue(now, now - 3 * dayMs, ExternalBackupInterval.EVERY_3_DAYS))
        assertFalse(ExternalAutoBackup.isDue(now, now - 6 * dayMs, ExternalBackupInterval.WEEKLY))
        assertTrue(ExternalAutoBackup.isDue(now, now - 7 * dayMs, ExternalBackupInterval.WEEKLY))
    }

    @Test
    fun `formatFileName produces strict managed auto-backup filename`() {
        val name = ExternalAutoBackup.formatFileName(1_750_000_000_000L, TimeZone.getTimeZone("UTC"))
        assertTrue("Unexpected filename: $name", ExternalAutoBackup.isManagedBackupFile(name))
        assertEquals("supernova-auto-2025-06-15_15-06-40.json", name)
    }

    @Test
    fun `isManagedBackupFile rejects unrelated user files and malformed names`() {
        assertTrue(ExternalAutoBackup.isManagedBackupFile("supernova-auto-2026-12-13_08-30-00.json"))
        assertFalse(ExternalAutoBackup.isManagedBackupFile("Supernova_v0.2.5_2026-12-13_08-30-00.json"))
        assertFalse(ExternalAutoBackup.isManagedBackupFile("notes.json"))
        assertFalse(ExternalAutoBackup.isManagedBackupFile("supernova-auto-2026-12-13_08-30-00.json.bak"))
        assertFalse(ExternalAutoBackup.isManagedBackupFile("../supernova-auto-2026-12-13_08-30-00.json"))
        assertFalse(ExternalAutoBackup.isManagedBackupFile("supernova-auto-2026-12-13.json"))
    }

    @Test
    fun `selectToPrune deletes only oldest managed backups and never touches user files`() {
        val entries = listOf(
            ExternalAutoBackup.DocEntry("u1", "family-photos.zip", 10L),
            ExternalAutoBackup.DocEntry("u2", "important.json", 20L),
            ExternalAutoBackup.DocEntry("m1", "supernova-auto-2026-01-01_10-00-00.json", 100L),
            ExternalAutoBackup.DocEntry("m2", "supernova-auto-2026-01-02_10-00-00.json", 200L),
            ExternalAutoBackup.DocEntry("m3", "supernova-auto-2026-01-03_10-00-00.json", 300L),
            ExternalAutoBackup.DocEntry("m4", "supernova-auto-2026-01-04_10-00-00.json", 400L)
        )

        val pruned = ExternalAutoBackup.selectToPrune(entries, keepCount = 2)
        assertEquals(listOf("m2", "m1"), pruned.map { it.documentId })
    }

    @Test
    fun `selectToPrune clamps keepCount below one to keep newest managed backup`() {
        val entries = listOf(
            ExternalAutoBackup.DocEntry("m1", "supernova-auto-2026-01-01_10-00-00.json", 100L),
            ExternalAutoBackup.DocEntry("m2", "supernova-auto-2026-01-02_10-00-00.json", 200L)
        )
        assertEquals(listOf("m1"), ExternalAutoBackup.selectToPrune(entries, keepCount = 0).map { it.documentId })
    }

    @Test
    fun `formatTreeDocumentId extracts readable path across storage volumes`() {
        assertEquals("Backups/Supernova", ExternalAutoBackup.formatTreeDocumentId("primary:Backups/Supernova"))
        assertEquals("primary", ExternalAutoBackup.formatTreeDocumentId("primary:"))
        assertEquals("Sync/Launcher", ExternalAutoBackup.formatTreeDocumentId("1234-5678:Sync/Launcher"))
        assertEquals("", ExternalAutoBackup.formatTreeDocumentId("   "))
    }
}
