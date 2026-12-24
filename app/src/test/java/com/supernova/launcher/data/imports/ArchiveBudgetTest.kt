package com.supernova.launcher.data.imports

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveBudgetTest {

    @Test
    fun aBudgetIsSharedUntilItRunsOut() {
        val budget = BackupFiles.Budget(10)
        assertTrue(budget.take(4))
        assertTrue(budget.take(6))
        assertFalse(budget.take(1))
    }

    @Test
    fun aRefusedTakeTakesNothing() {
        val budget = BackupFiles.Budget(10)
        assertFalse(budget.take(11))
        assertTrue(budget.take(10))
    }

    @Test
    fun aFileWithinItsLimitAndTheBudgetIsCopied() {
        val bytes = ByteArray(1000) { it.toByte() }
        val out = ByteArrayOutputStream()
        BackupFiles.copy(ByteArrayInputStream(bytes), out, 1000, BackupFiles.Budget(1000))
        assertArrayEquals(bytes, out.toByteArray())
    }

    @Test
    fun manyFilesEachUnderTheirLimitStillRunOutTheBudget() {
        // The zip bomb that the limit of one file alone let through.
        val budget = BackupFiles.Budget(2500)
        repeat(2) { BackupFiles.copy(ByteArrayInputStream(ByteArray(1000)), ByteArrayOutputStream(), 1000, budget) }
        val third = runCatching {
            BackupFiles.copy(ByteArrayInputStream(ByteArray(1000)), ByteArrayOutputStream(), 1000, budget)
        }
        assertTrue(third.exceptionOrNull() is UnreadableBackupException)
    }

    @Test
    fun aFileOverItsOwnLimitIsTooBig() {
        val result = runCatching {
            BackupFiles.copy(ByteArrayInputStream(ByteArray(1001)), ByteArrayOutputStream(), 1000)
        }
        assertTrue(result.exceptionOrNull() is UnreadableBackupException)
    }
}
