package com.supernova.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.data.ShareStaging
import com.supernova.launcher.ui.reason
import java.io.File

// Reporting a crash: the crash log shared as a file headed with what a report
// needs (version, Android, device), offered once after each new crash as the
// home screen comes back, and from Settings > Crash log at any time. Nothing
// leaves the phone unless the user picks where to send it.
object CrashReport {

    private const val SHARE_NAME = "super-launcher-crash-log.txt"
    private const val OFFERED_FILE = "supernova_crash.offered"

    // Asks once whether to send the report, when crashes came since the last
    // time it asked. Asking counts as offered, whatever the answer.
    fun offerIfNew(activity: Activity) {
        val count = SupernovaApp.crashCount(activity)
        val fresh = unoffered(count, offered(activity))
        if (fresh == 0) {
            // The log was cleared: start counting again from what is left.
            if (count < offered(activity)) markOffered(activity, count)
            return
        }
        markOffered(activity, count)
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.crash_report_title)
            .setMessage(activity.resources.getQuantityString(R.plurals.crash_report_message, fresh, fresh))
            .setPositiveButton(R.string.crash_report_send) { _, _ -> share(activity) }
            .setNegativeButton(R.string.crash_report_later, null)
            .show()
    }

    // The crashes not yet offered: never fewer than none.
    internal fun unoffered(count: Int, offered: Int): Int = (count - offered).coerceAtLeast(0)

    fun share(activity: Activity) {
        runLogged("share crash log") {
            val header = "${activity.getString(R.string.app_name)} ${SupernovaApp.versionLabel(activity)}\n" +
                "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}), " +
                "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n"
            val uri = ShareStaging.stage(activity, SHARE_NAME, header + SupernovaApp.crashLog(activity).readText())
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, activity.getString(R.string.crash_log_subject))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            activity.startActivity(Intent.createChooser(send, activity.getString(R.string.crash_log_share)))
        }.onFailure {
            val text = activity.getString(R.string.crash_log_share_failed, it.reason(activity))
            Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
        }
    }

    // The log and the copy staged for an earlier share, once it has been sent.
    fun clear(context: Context) {
        SupernovaApp.crashLog(context).delete()
        runLogged("clear shared crash log") { ShareStaging.forget(context, SHARE_NAME) }
        markOffered(context, 0)
    }

    private fun offeredFile(context: Context) = File(context.filesDir, OFFERED_FILE)

    private fun offered(context: Context): Int =
        runCatching { offeredFile(context).readText().trim().toInt() }.getOrDefault(0)

    private fun markOffered(context: Context, count: Int) {
        runCatching { offeredFile(context).writeText(count.toString()) }
    }
}
