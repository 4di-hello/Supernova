package com.supernova.launcher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import com.supernova.launcher.runLogged
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val DAY_MS = 24L * 60L * 60L * 1000L
private const val THREE_DAYS_MS = DAY_MS * 3L
private const val SEVEN_DAYS_MS = DAY_MS * 7L

@Serializable(with = ExternalBackupInterval.Names::class)
enum class ExternalBackupInterval(val intervalMs: Long) {
    OFF(0L),
    DAILY(DAY_MS),
    EVERY_3_DAYS(THREE_DAYS_MS),
    WEEKLY(SEVEN_DAYS_MS);

    object Names : SettingEnumSerializer<ExternalBackupInterval>("ExternalBackupInterval", entries, OFF)
}

// Scheduled automatic backups into a user-picked SAF folder (e.g. Nextcloud,
// Syncthing, local Documents/Backups). Only writes and prunes files matching
// Supernova's strict auto-backup filename pattern so unrelated user files in
// the chosen directory are never touched.
object ExternalAutoBackup {

    private const val MIME_JSON = "application/json"
    private const val FILE_PREFIX = "supernova-auto-"
    private const val FILE_SUFFIX = ".json"
    private val MANAGED_FILE_REGEX = Regex("""^supernova-auto-\d{4}-\d{2}-\d{2}_\d{2}-\d{2}-\d{2}\.json$""")

    data class DocEntry(
        val documentId: String,
        val name: String,
        val lastModified: Long
    )

    fun isDue(nowMs: Long, lastRunMs: Long, interval: ExternalBackupInterval): Boolean =
        interval != ExternalBackupInterval.OFF && (lastRunMs <= 0L || nowMs - lastRunMs >= interval.intervalMs)

    fun formatFileName(nowMs: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val format = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).apply { timeZone = zone }
        return "$FILE_PREFIX${format.format(Date(nowMs))}$FILE_SUFFIX"
    }

    fun isManagedBackupFile(name: String): Boolean = MANAGED_FILE_REGEX.matches(name)

    fun selectToPrune(entries: List<DocEntry>, keepCount: Int): List<DocEntry> {
        val keep = keepCount.coerceAtLeast(1)
        return entries
            .filter { isManagedBackupFile(it.name) }
            .sortedWith(
                compareByDescending<DocEntry> { it.lastModified }
                    .thenByDescending { it.name }
            )
            .drop(keep)
    }

    fun folderDisplayName(rawTreeUri: String): String {
        if (rawTreeUri.isBlank()) return ""
        return runCatching { formatTreeDocumentId(DocumentsContract.getTreeDocumentId(rawTreeUri.toUri())) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: rawTreeUri.substringAfterLast('/')
    }

    internal fun formatTreeDocumentId(docId: String): String {
        val cleaned = docId.trim()
        if (cleaned.isEmpty()) return ""
        val afterColon = cleaned.substringAfter(':', cleaned)
        return afterColon.ifBlank { cleaned.substringBefore(':') }
    }

    fun takePersistableAccess(context: Context, treeUri: Uri): Boolean = runLogged("persist backup folder access") {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(treeUri, flags)
    }.isSuccess

    fun hasPersistedWriteAccess(context: Context, treeUri: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any {
            it.uri == treeUri && it.isReadPermission && it.isWritePermission
        }

    fun writeAndPrune(
        context: Context,
        treeUri: Uri,
        payload: String,
        keepCount: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Result<String> = runLogged("external auto backup") {
        check(hasPersistedWriteAccess(context, treeUri)) { "backup folder permission revoked" }
        val resolver = context.contentResolver
        val treeId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId)
        val fileName = formatFileName(nowMs)
        val created = checkNotNull(
            DocumentsContract.createDocument(resolver, parentUri, MIME_JSON, fileName)
        ) { "could not create backup file in selected folder" }
        val stream = checkNotNull(resolver.openOutputStream(created)) { "could not open backup file for writing" }
        stream.bufferedWriter().use { it.write(payload) }
        pruneManagedFiles(context, treeUri, treeId, keepCount)
        fileName
    }

    private fun pruneManagedFiles(context: Context, treeUri: Uri, treeId: String, keepCount: Int) {
        val resolver = context.contentResolver
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val entries = mutableListOf<DocEntry>()
        runLogged("list external auto backups") {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val name = cursor.getString(1)
                    if (id != null && name != null) {
                        val modified = if (cursor.isNull(2)) 0L else cursor.getLong(2)
                        entries.add(DocEntry(id, name, modified))
                    }
                }
            }
        }
        selectToPrune(entries, keepCount).forEach { stale ->
            runLogged("prune external auto backup") {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, stale.documentId)
                DocumentsContract.deleteDocument(resolver, docUri)
            }
        }
    }
}
