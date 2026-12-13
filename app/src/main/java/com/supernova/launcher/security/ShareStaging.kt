package com.supernova.launcher.security

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

// Manages temporary files staged under cacheDir/share/ for Android's FileProvider.
// Uses unguessable random filenames, prunes stale staged files automatically,
// and deletes staged crash logs immediately when the user clears the crash log.
object ShareStaging {

    private const val DIR_NAME = "share"
    private const val BACKUP_PREFIX = "backup-"
    private const val CRASH_PREFIX = "crash-log-"
    private const val LEGACY_CRASH_FILE = "supernova-crash-log.txt"
    const val DEFAULT_MAX_AGE_MS = 60L * 60L * 1000L

    fun shareDir(cacheDir: File): File = File(cacheDir, DIR_NAME)

    fun stageBackup(
        cacheDir: File,
        payload: String,
        nowMs: Long = System.currentTimeMillis()
    ): File {
        pruneStale(cacheDir, nowMs = nowMs)
        return writeStaged(cacheDir, "$BACKUP_PREFIX${UUID.randomUUID()}.json", payload, nowMs)
    }

    fun stageCrashLog(
        cacheDir: File,
        content: String,
        nowMs: Long = System.currentTimeMillis()
    ): File {
        clearCrashLogs(cacheDir)
        pruneStale(cacheDir, nowMs = nowMs)
        return writeStaged(cacheDir, "$CRASH_PREFIX${UUID.randomUUID()}.txt", content, nowMs)
    }

    // Deletes staged files older than maxAgeMs. Returns the number deleted.
    fun pruneStale(
        cacheDir: File,
        maxAgeMs: Long = DEFAULT_MAX_AGE_MS,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        val dir = shareDir(cacheDir)
        if (!dir.isDirectory) return 0
        var removed = 0
        dir.listFiles()?.forEach { file ->
            if (file.isFile && nowMs - file.lastModified() >= maxAgeMs && file.delete()) {
                removed++
            }
        }
        return removed
    }

    // Removes any staged crash logs (including legacy fixed-name exports).
    fun clearCrashLogs(cacheDir: File): Int {
        val dir = shareDir(cacheDir)
        if (!dir.isDirectory) return 0
        var removed = 0
        dir.listFiles()?.forEach { file ->
            val isCrash = file.name == LEGACY_CRASH_FILE || file.name.startsWith(CRASH_PREFIX)
            if (file.isFile && isCrash && file.delete()) {
                removed++
            }
        }
        return removed
    }

    fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    private fun writeStaged(cacheDir: File, name: String, content: String, nowMs: Long): File {
        val dir = shareDir(cacheDir).apply { mkdirs() }
        val file = File(dir, name)
        file.writeText(content)
        file.setLastModified(nowMs)
        return file
    }
}
