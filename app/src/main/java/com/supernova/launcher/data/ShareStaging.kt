package com.supernova.launcher.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

// Files handed to another app through the chooser (a backup, the crash
// log), staged under cacheDir/share: the only folder the FileProvider
// serves (res/xml/file_paths.xml).
//
// Each goes into a folder of its own with a random name, so no other app can
// guess its address, and stays only as long as a share takes: staging the
// next one, or opening Settings, deletes what is older than an hour. Clearing
// the crash log deletes its staged copies at once.
object ShareStaging {

    // The content URI another app is given to read `name`, written with
    // `contents`.
    fun stage(context: Context, name: String, contents: String): Uri {
        val root = root(context)
        prune(root, System.currentTimeMillis())
        val file = write(root, name, contents)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    // Shares that are done with, off the main thread.
    fun pruneStale(context: Context) = prune(root(context), System.currentTimeMillis())

    // Every staged copy of `name`, however recent.
    fun forget(context: Context, name: String) = forget(root(context), name)

    private fun root(context: Context) = File(context.cacheDir, "share")

    internal fun write(root: File, name: String, contents: String): File {
        val folder = File(root, UUID.randomUUID().toString())
        check(folder.mkdirs()) { "couldn't create the share folder" }
        return File(folder, name).apply { writeText(contents) }
    }

    // What sits in root, older than maxAge, goes: a staged folder, or a file
    // an earlier version staged straight into root under a fixed name.
    internal fun prune(root: File, now: Long, maxAge: Long = MAX_AGE_MS) {
        root.listFiles()?.filter { now - it.lastModified() > maxAge }?.forEach { it.deleteRecursively() }
    }

    internal fun forget(root: File, name: String) {
        root.listFiles()?.forEach { entry ->
            when {
                entry.isFile && entry.name == name -> entry.delete()
                entry.isDirectory && File(entry, name).exists() -> entry.deleteRecursively()
            }
        }
    }

    private const val MAX_AGE_MS = 60 * 60 * 1000L
}
