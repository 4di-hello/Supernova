package com.supernova.launcher.data.imports

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.annotation.StringRes
import com.supernova.launcher.R
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

// A picked backup file, told apart by what is in it: Supernova's own backup
// is a JSON document, another launcher's an archive of its layout database
// and preferences.
internal sealed interface PickedBackup {
    class Own(val json: String) : PickedBackup
    class Other(val layout: ForeignLayout) : PickedBackup
}

// The file is no backup this can read, or too big to be one.
internal class UnreadableBackupException(@param:StringRes val reason: Int) : Exception("unreadable backup")

internal object BackupFiles {

    fun read(context: Context, uri: Uri): PickedBackup {
        // The picker's own provider can refuse a file it listed (one outside
        // the folders it may read): said plainly, with what gets around it.
        val raw = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
            ?: throw UnreadableBackupException(R.string.import_cant_open)
        BufferedInputStream(raw).use { stream ->
            stream.mark(ARCHIVE_MARK.size)
            val head = ByteArray(ARCHIVE_MARK.size)
            val read = stream.read(head)
            stream.reset()
            if (read == head.size && head.contentEquals(ARCHIVE_MARK)) {
                val layout = BackupLayouts.layout(archive(context, stream))
                    ?: throw UnreadableBackupException(R.string.import_no_layout)
                return PickedBackup.Other(layout)
            }
            return PickedBackup.Own(bytes(stream, OWN_LIMIT).toString(Charsets.UTF_8))
        }
    }

    // The archive's layout tables, preferences and details. Only those are
    // read: a wallpaper or a screenshot is passed over, and nothing is
    // written under a name the archive chose.
    private fun archive(context: Context, stream: InputStream): BackupContents {
        val dir = File(context.cacheDir, "backup-import-${System.nanoTime()}")
        try {
            check(dir.mkdirs()) { "can't make room to read the file" }
            val budget = ArchiveBudget(TOTAL_UNCOMPRESSED_LIMIT)
            val parts = Parts(dir, budget)
            ZipInputStream(stream).use { zip ->
                generateSequence { zip.nextEntry }.forEachIndexed { index, entry ->
                    if (index >= ENTRY_LIMIT) throw UnreadableBackupException(R.string.import_too_many_files)
                    if (!entry.isDirectory) parts.take(entry.name.substringAfterLast('/').lowercase(), zip)
                }
            }
            val tables = LinkedHashMap<String, List<Row>>()
            val blobBudget = ArchiveBudget(TOTAL_BLOB_LIMIT)
            parts.databases.forEach { file ->
                tables(file, blobBudget).forEach { (name, rows) -> tables.putIfAbsent(name, rows) }
            }
            return BackupContents(tables, parts.prefs, parts.info, parts.settings)
        } finally {
            dir.listFiles()?.forEach { it.delete() }
            dir.delete()
        }
    }

    // What is kept of an archive as its entries go by.
    private class Parts(private val dir: File, private val budget: ArchiveBudget) {
        val databases = ArrayList<File>()
        val prefs = LinkedHashMap<String, String>()
        var info: ByteArray? = null
        var settings: ByteArray? = null
        private var xmlFiles = 0
        private var xmlBytes = 0L

        fun take(name: String, stream: InputStream) {
            when {
                // A database is named "something.db", or for one of
                // preferences kept as tables, just that.
                (name.endsWith(".db") || name == PREFS_DATABASE) && databases.size < DATABASE_COUNT -> {
                    val file = File(dir, "layout-${databases.size}.db")
                    file.outputStream().use { copy(stream, it, DATABASE_LIMIT, budget) }
                    databases += file
                }
                name.endsWith(".xml") && xmlFiles < XML_COUNT_LIMIT -> takeXml(stream)
                name == "info.pb" -> info = bytes(stream, SMALL_LIMIT, budget)
                name.endsWith(".preferences_pb") -> settings = bytes(stream, SMALL_LIMIT, budget)
            }
        }

        private fun takeXml(stream: InputStream) {
            val remaining = (XML_TOTAL_LIMIT - xmlBytes).coerceAtLeast(0L)
            val data = bytes(stream, minOf(SMALL_LIMIT, remaining), budget)
            xmlFiles++
            xmlBytes += data.size
            for ((k, v) in PrefsXml.parse(data.toString(Charsets.UTF_8))) {
                if (prefs.size >= PREF_KEY_LIMIT) break
                prefs[k] = v
            }
        }
    }

    // Every layout table of the database, by lowercase name; none for a
    // file that is no database.
    private fun tables(file: File, blobBudget: ArchiveBudget): Map<String, List<Row>> = runCatching {
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            val names = db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { cursor ->
                generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }.toList()
            }
            names.filter { it.lowercase() in BackupLayouts.TABLES }.associate { name ->
                val quoted = name.replace("\"", "\"\"")
                name.lowercase() to db.rawQuery("SELECT * FROM \"$quoted\" LIMIT $ROW_LIMIT", null).use { cursor ->
                    rows(cursor, blobBudget)
                }
            }
        }
    }.getOrDefault(emptyMap())

    private fun rows(cursor: Cursor, blobBudget: ArchiveBudget): List<Row> {
        val columns = cursor.columnNames
        val out = ArrayList<Row>(cursor.count)
        while (cursor.moveToNext()) {
            val values = HashMap<String, Any?>(columns.size)
            columns.forEachIndexed { index, column ->
                values[column] = readCell(cursor, index, blobBudget)
            }
            out += Row(values)
        }
        return out
    }

    private fun readCell(cursor: Cursor, index: Int, blobBudget: ArchiveBudget): Any? = when (cursor.getType(index)) {
        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
        Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(index)
        Cursor.FIELD_TYPE_STRING -> cursor.getString(index)
        Cursor.FIELD_TYPE_BLOB -> boundedBlob(cursor.getBlob(index), blobBudget)
        else -> null
    }

    private fun boundedBlob(raw: ByteArray?, blobBudget: ArchiveBudget): ByteArray? {
        if (raw == null || raw.size > ROW_BLOB_LIMIT) return null
        return if (blobBudget.tryConsume(raw.size.toLong())) raw else null
    }

    private fun bytes(stream: InputStream, limit: Long, budget: ArchiveBudget? = null): ByteArray =
        ByteArrayOutputStream().also { copy(stream, it, limit, budget) }.toByteArray()

    internal fun copy(
        from: InputStream,
        to: java.io.OutputStream,
        limit: Long,
        budget: ArchiveBudget? = null
    ) {
        val buffer = ByteArray(BUFFER)
        var total = 0L
        while (true) {
            val count = from.read(buffer)
            if (count < 0) return
            total += count
            val exceeded = total > limit || (budget != null && !budget.tryConsume(count.toLong()))
            if (exceeded) throw UnreadableBackupException(R.string.import_too_big)
            to.write(buffer, 0, count)
        }
    }

    // Cumulative byte tracker shared across entries or BLOB columns to stop
    // multi-entry zip bombs and database BLOB memory exhaustion.
    internal class ArchiveBudget(val limit: Long) {
        var used: Long = 0L
            private set

        fun tryConsume(bytes: Long): Boolean {
            if (bytes < 0L || used + bytes > limit) return false
            used += bytes
            return true
        }
    }

    // A zip archive's first bytes.
    private val ARCHIVE_MARK = "PK\u0003\u0004".toByteArray(Charsets.ISO_8859_1)
    private const val PREFS_DATABASE = "preferences"
    private const val BUFFER = 64 * 1024
    private const val OWN_LIMIT = 64L * 1024 * 1024
    private const val TOTAL_UNCOMPRESSED_LIMIT = 64L * 1024 * 1024
    private const val DATABASE_LIMIT = 64L * 1024 * 1024
    private const val SMALL_LIMIT = 4L * 1024 * 1024
    private const val XML_TOTAL_LIMIT = 4L * 1024 * 1024
    private const val XML_COUNT_LIMIT = 32
    private const val PREF_KEY_LIMIT = 20_000
    private const val ROW_BLOB_LIMIT = 512 * 1024
    private const val TOTAL_BLOB_LIMIT = 16L * 1024 * 1024
    private const val DATABASE_COUNT = 6
    private const val ENTRY_LIMIT = 20_000
    private const val ROW_LIMIT = 10_000
}
