package com.supernova.launcher.ui

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.R
import com.supernova.launcher.data.imports.PickedBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Backup export and import through the system file picker, for every screen
// that offers them (Settings, the first-run wizard). A field of the activity,
// so both pickers are registered before it starts.
// An import takes Super Launcher's own backup or another launcher's backup file,
// told apart by what is inside.
//
// Export and a confirmed restore finish across recreation. Preview belongs to
// the screen that shows it. All file access takes place off the main thread,
// since opening a file in a cloud provider can start a download.
class BackupTransfer(
    private val activity: ComponentActivity,
    private val viewModel: () -> LauncherViewModel,
    // After a backup has been restored, with the activity still alive.
    private val onImported: () -> Unit = {},
    // Whether a restore offers to undo itself: Settings does, the first run
    // (whose layout before is the planted one) doesn't.
    private val offersUndo: Boolean = false
) {
    private var pendingExportPassword: CharArray? = null

    private val exportLauncher =
        activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            val password = pendingExportPassword
            pendingExportPassword = null
            if (uri != null) {
                export(uri, password)
            } else {
                password?.fill('\u0000')
            }
        }

    private val importLauncher =
        activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) import(uri)
        }

    fun pickExportFile() {
        pendingExportPassword?.fill('\u0000')
        pendingExportPassword = null
        exportLauncher.launch(buildExportFileName(activity, encrypted = false))
    }

    fun pickEncryptedExportFile() {
        BackupPasswordDialogs.promptForExport(activity) { password ->
            pendingExportPassword?.fill('\u0000')
            pendingExportPassword = password
            exportLauncher.launch(buildExportFileName(activity, encrypted = true))
        }
    }

    // Any file: another launcher's backup has an extension of its own, which
    // the picker knows no type for.
    fun pickImportFile() = importLauncher.launch(arrayOf("*/*"))

    private fun export(uri: Uri, password: CharArray?) {
        val app = activity.applicationContext
        activity.lifecycleScope.launch {
            val outcome = withContext(NonCancellable) {
                try {
                    runCatching {
                        val raw = viewModel().exportBackup()
                        val payload = if (password != null) {
                            withContext(Dispatchers.Default) {
                                com.supernova.launcher.security.BackupCrypto.encrypt(raw, password)
                            }
                        } else {
                            raw
                        }
                        withContext(Dispatchers.IO) {
                            val stream = checkNotNull(app.contentResolver.openOutputStream(uri)) {
                                "can't open the file"
                            }
                            stream.bufferedWriter().use { it.write(payload) }
                        }
                    }
                } finally {
                    password?.fill('\u0000')
                }
            }
            outcome.onSuccess {
                Toast.makeText(app, R.string.backup_exported, Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(
                    app, app.getString(R.string.backup_export_failed, it.reason(app)), Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // The file is read before anything changes, so an unreadable one fails
    // here; a readable one is confirmed, since it replaces the layout (and,
    // for Super Launcher's own, every setting).
    private fun import(uri: Uri) = preview {
        viewModel().readBackupFile(uri) to queryDisplayName(activity, uri)
    }

    fun pickAutomaticBackup(file: File, name: String) = preview {
        PickedBackup.Own(file.readText(), trusted = true) to name
    }

    private fun preview(read: suspend () -> Pair<PickedBackup, String?>) {
        val app = activity.applicationContext
        activity.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                com.supernova.launcher.runLogged("read backup") { read() }
            }
            loaded.onFailure {
                Toast.makeText(
                    app, app.getString(R.string.backup_import_failed, it.reason(app)), Toast.LENGTH_LONG
                ).show()
            }
            val (picked, name) = loaded.getOrNull() ?: return@launch
            if (picked is PickedBackup.Own &&
                com.supernova.launcher.security.BackupCrypto.isEncryptedPayload(picked.json)
            ) {
                if (activity.isFinishing || activity.isDestroyed) return@launch
                BackupPasswordDialogs.promptForImport(activity, name) { password ->
                    activity.lifecycleScope.launch {
                        val decrypted = withContext(Dispatchers.Default) {
                            runCatching { com.supernova.launcher.security.BackupCrypto.decrypt(picked.json, password) }
                        }
                        decrypted.onSuccess { plain ->
                            confirmPreview(PickedBackup.Own(plain, trusted = picked.trusted), name)
                        }.onFailure {
                            Toast.makeText(app, R.string.backup_wrong_password, Toast.LENGTH_LONG).show()
                        }
                    }
                }
                return@launch
            }
            confirmPreview(picked, name)
        }
    }

    private fun confirmPreview(picked: PickedBackup, name: String?) {
        val app = activity.applicationContext
        activity.lifecycleScope.launch {
            val summary = withContext(Dispatchers.IO) {
                com.supernova.launcher.runLogged("preview backup") {
                    viewModel().importPicked(picked, preview = true).summary(app.resources, preview = true)
                }
            }
            summary.onFailure {
                Toast.makeText(
                    app, app.getString(R.string.backup_import_failed, it.reason(app)), Toast.LENGTH_LONG
                ).show()
            }
            val summaryText = summary.getOrNull() ?: return@launch
            if (activity.isFinishing || activity.isDestroyed) return@launch
            val effect = activity.getString(
                if (picked is PickedBackup.Own) R.string.import_confirm_own else R.string.import_confirm_other_look
            )
            val message = listOfNotNull(name, effect, summaryText).joinToString("\n\n")
            MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.restore_backup_q)
                .setMessage(message)
                .setPositiveButton(R.string.restore) { _, _ -> restore { picked } }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    // The layout and settings from before, back from the automatic backup
    // the restore took first. A restore that recolours Settings rebuilds the
    // screen and takes this along; Automatic backups still lists it.
    private fun offerUndo(snapshot: File) {
        if (activity.isFinishing || activity.isDestroyed) return
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.backup_restored)
            .setMessage(R.string.undo_restore_message)
            .setPositiveButton(R.string.ok, null)
            .setNegativeButton(R.string.undo) { _, _ ->
                restore { PickedBackup.Own(snapshot.readText(), trusted = true) }
            }
            .show()
    }

    // The backup is read off the main thread, like every file here.
    private fun restore(read: suspend () -> PickedBackup) {
        val app = activity.applicationContext
        activity.lifecycleScope.launch {
            val outcome = withContext(NonCancellable) {
                runCatching {
                    viewModel().importPicked(withContext(Dispatchers.IO) { read() })
                }
            }
            outcome.onSuccess { result ->
                Toast.makeText(app, result.summary(app.resources), Toast.LENGTH_LONG).show()
                if (!activity.isDestroyed) onImported()
                result.undo?.takeIf { offersUndo }?.let(::offerUndo)
            }.onFailure {
                Toast.makeText(
                    app, app.getString(R.string.backup_import_failed, it.reason(app)), Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}

// Supernova_v0.2.5_2026-11-20_19-05-42.json (or .enc.json): the version that
// wrote it and a readable local time. No colons: some file providers refuse them.
private fun buildExportFileName(activity: ComponentActivity, encrypted: Boolean): String {
    val version = runCatching {
        activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
    }.getOrNull().orEmpty()
    val stamp = java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", java.util.Locale.ROOT)
        .format(java.util.Date())
    val suffix = if (encrypted) ".enc.json" else ".json"
    return if (version.isEmpty()) "SuperLauncher_$stamp$suffix" else "SuperLauncher_${version}_$stamp$suffix"
}

private fun queryDisplayName(activity: ComponentActivity, uri: Uri): String? = runCatching {
    activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()?.takeIf { it.isNotBlank() }
