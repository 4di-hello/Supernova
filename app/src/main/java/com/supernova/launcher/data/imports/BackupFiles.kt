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

// A picked backup file, told apart by what is in it: Super Launcher's own backup
// is a JSON document, another launcher's an archive of its layout database
// and preferences.
internal sealed interface PickedBackup {
    // trusted: one of this install's own automatic backups, written by it
    // rather than picked from a file anyone could have made.
    class Own(val json: String, val trusted: Boolean = false) : PickedBackup
    class Other(val layout: ForeignLayout) : PickedBackup
}

// The file is no backup this can read, or too big to be one.
internal class UnreadableBackupException(@param:StringRes val reason: Int) : Exception("unreadable backup")

internal object BackupFiles {

    fun write(context: Context, uri: Uri, payload: String) {
        // Some providers overwrite from the start without truncating in "w" mode.
        val stream = checkNotNull(context.contentResolver.openOutputStream(uri, "wt")) { "can't open the file" }
        stream.bufferedWriter().use { it.write(payload) }
    }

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
            val parts = Parts(dir)
            ZipInputStream(stream).use { zip ->
                generateSequence { zip.nextEntry }.forEachIndexed { index, entry ->
                    if (index >= ENTRY_LIMIT) throw UnreadableBackupException(R.string.import_too_many_files)
                    if (!entry.isDirectory) parts.take(entry.name.substringAfterLast('/').lowercase(), zip)
                }
            }
            val tables = LinkedHashMap<String, List<Row>>()
            // One budget for the pictures of every table read.
            val blobs = Budget(BLOB_TOTAL)
            parts.databases.forEach { file ->
                tables(file, blobs).forEach { (name, rows) -> tables.putIfAbsent(name, rows) }
            }
            return BackupContents(tables, parts.prefs, parts.info, parts.settings)
        } finally {
            dir.listFiles()?.forEach { it.delete() }
            dir.delete()
        }
    }

    // What is kept of an archive as its entries go by. Each kind has a limit
    // of its own, and all of them one between them (TOTAL_LIMIT): an archive
    // of many entries each just under its limit is still turned down.
    private class Parts(private val dir: File) {
        val databases = ArrayList<File>()
        val prefs = LinkedHashMap<String, String>()
        var info: ByteArray? = null
        var settings: ByteArray? = null
        private val total = Budget(TOTAL_LIMIT)
        private val xml = Budget(XML_TOTAL)
        private var xmlFiles = 0

        fun take(name: String, stream: InputStream) {
            when {
                // A database is named "something.db", or for one of
                // preferences kept as tables, just that.
                (name.endsWith(".db") || name == PREFS_DATABASE) && databases.size < DATABASE_COUNT -> {
                    val file = File(dir, "layout-${databases.size}.db")
                    file.outputStream().use { copy(stream, it, DATABASE_LIMIT, total) }
                    databases += file
                }
                name.endsWith(".xml") -> {
                    xmlFiles++
                    if (xmlFiles > XML_COUNT || prefs.size > PREF_LIMIT) {
                        throw UnreadableBackupException(R.string.import_too_big)
                    }
                    prefs += PrefsXml.parse(bytes(stream, SMALL_LIMIT, total, xml).toString(Charsets.UTF_8))
                }
                name == "info.pb" -> info = bytes(stream, SMALL_LIMIT, total)
                name.endsWith(".preferences_pb") -> settings = bytes(stream, SMALL_LIMIT, total)
            }
        }
    }

    // What is left to read of a limit shared by several entries.
    internal class Budget(private var left: Long) {
        // Takes count bytes; false, and none taken, when they are more than is left.
        fun take(count: Long): Boolean {
            if (count > left) return false
            left -= count
            return true
        }
    }

    // Every layout table of the database, by lowercase name; none for a
    // file that is no database. Pictures past `blobs` are left out.
    private fun tables(file: File, blobs: Budget): Map<String, List<Row>> = runCatching {
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            val names = db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { cursor ->
                generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }.toList()
            }
            names.filter { it.lowercase() in BackupLayouts.TABLES }.associate { name ->
                val quoted = name.replace("\"", "\"\"")
                val query = "SELECT * FROM \"$quoted\" LIMIT $ROW_LIMIT"
                name.lowercase() to db.rawQuery(query, null).use { rows(it, blobs) }
            }
        }
    }.getOrDefault(emptyMap())

    private fun rows(cursor: Cursor, blobs: Budget): List<Row> {
        val columns = cursor.columnNames
        val out = ArrayList<Row>(cursor.count)
        while (cursor.moveToNext()) {
            val values = HashMap<String, Any?>(columns.size)
            columns.forEachIndexed { index, column ->
                values[column] = when (cursor.getType(index)) {
                    Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
                    Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(index)
                    Cursor.FIELD_TYPE_STRING -> cursor.getString(index)
                    // An icon: one bigger than any icon, or past the budget, is
                    // read as none (the app's own icon shows).
                    Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(index)
                        ?.takeIf { it.size <= BLOB_LIMIT && blobs.take(it.size.toLong()) }
                    else -> null
                }
            }
            out += Row(values)
        }
        return out
    }

    private fun bytes(stream: InputStream, limit: Long, vararg shared: Budget): ByteArray =
        ByteArrayOutputStream().also { copy(stream, it, limit, *shared) }.toByteArray()

    // Copies up to limit bytes, and no more than each shared budget has
    // left; past either the file is too big.
    internal fun copy(from: InputStream, to: java.io.OutputStream, limit: Long, vararg shared: Budget) {
        val buffer = ByteArray(BUFFER)
        var total = 0L
        while (true) {
            val count = from.read(buffer)
            if (count < 0) return
            total += count
            if (total > limit || shared.any { !it.take(count.toLong()) }) {
                throw UnreadableBackupException(R.string.import_too_big)
            }
            to.write(buffer, 0, count)
        }
    }

    // A zip archive's first bytes.
    private val ARCHIVE_MARK = "PK\u0003\u0004".toByteArray(Charsets.ISO_8859_1)
    private const val PREFS_DATABASE = "preferences"
    private const val BUFFER = 64 * 1024
    private const val OWN_LIMIT = 64L * 1024 * 1024
    private const val DATABASE_LIMIT = 64L * 1024 * 1024
    private const val SMALL_LIMIT = 8L * 1024 * 1024
    private const val DATABASE_COUNT = 6
    private const val ENTRY_LIMIT = 20_000
    private const val ROW_LIMIT = 10_000
    // Everything kept of one archive, its preference files together, and
    // how many of those: a launcher backup has a handful.
    private const val TOTAL_LIMIT = 192L * 1024 * 1024
    private const val XML_TOTAL = 16L * 1024 * 1024
    private const val XML_COUNT = 64
    private const val PREF_LIMIT = 20_000
    // One icon, and all icons read.
    private const val BLOB_LIMIT = 512 * 1024
    private const val BLOB_TOTAL = 32L * 1024 * 1024
}
