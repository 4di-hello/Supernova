package com.supernova.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import com.supernova.launcher.runLogged

// Tasker's tasks, listed and run through Tasker's documented external API
// (tasker.joaoapps.com/invoketasks.html): its "tasks" content provider names
// them, and an ACTION_TASK broadcast runs one by name. Both need Tasker's own
// PERMISSION_RUN_TASKS, which the user grants at runtime, and Tasker's
// Preferences > Misc > Allow External Access switched on.
object TaskerTasks {

    // The Play Store build, then the one from Tasker's own site.
    private val PACKAGES = listOf("net.dinglisch.android.taskerm", "net.dinglisch.android.tasker")
    const val PERMISSION = "net.dinglisch.android.tasker.PERMISSION_RUN_TASKS"
    private const val AUTHORITY = "content://net.dinglisch.android.tasker"
    private const val ACTION_TASK = "net.dinglisch.android.tasker.ACTION_TASK"
    private const val EXTRA_VERSION = "version_number"
    private const val VERSION = "1.1"
    private const val EXTRA_TASK_NAME = "task_name"
    private const val EXTRA_PRIORITY = "task_priority"
    private const val PRIORITY = 5

    data class Task(val name: String, val project: String?)

    sealed class Listing {
        data object NoAccess : Listing()
        // Tasker answered nothing: external access is switched off there.
        data object ExternalAccessOff : Listing()
        data class Tasks(val tasks: List<Task>) : Listing()
    }

    fun isTasker(packageName: String): Boolean = packageName in PACKAGES

    // The installed Tasker, if any.
    fun installed(pm: PackageManager): String? = PACKAGES.firstOrNull { pkg ->
        runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
    }

    fun hasAccess(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun list(context: Context): Listing {
        if (!hasAccess(context)) return Listing.NoAccess
        val rows = runLogged("list Tasker tasks") {
            context.contentResolver.query("$AUTHORITY/tasks".toUri(), null, null, null, null)?.use { cursor ->
                val name = cursor.getColumnIndex("name")
                val project = cursor.getColumnIndex("project_name")
                buildList {
                    while (name >= 0 && cursor.moveToNext()) {
                        add(cursor.getString(name) to project.takeIf { it >= 0 }?.let(cursor::getString))
                    }
                }
            }
        }
        val listed = rows.getOrNull()
        return when {
            rows.exceptionOrNull() is SecurityException -> Listing.NoAccess
            listed == null -> Listing.ExternalAccessOff
            else -> Listing.Tasks(tasks(listed))
        }
    }

    // A-Z by name, one entry per name: a task runs by its name alone.
    internal fun tasks(rows: List<Pair<String?, String?>>): List<Task> = rows
        .mapNotNull { (name, project) -> name?.trim()?.takeIf { it.isNotEmpty() }?.let { Task(it, project) } }
        .distinctBy { it.name }
        .let { found -> LabelOrder.sorted(found) { it.name } }

    // Runs the task called `name`; false when there is no Tasker to send it to.
    fun run(context: Context, name: String): Boolean {
        val pkg = installed(context.packageManager) ?: return false
        return runLogged("run a Tasker task") {
            context.sendBroadcast(runIntent(pkg, name))
        }.isSuccess
    }

    private fun runIntent(pkg: String, name: String): Intent = Intent(ACTION_TASK)
        // Tasker tells calls apart by their data; a fresh one per call.
        .setData("task:${System.nanoTime()}".toUri())
        .setPackage(pkg)
        .putExtra(EXTRA_VERSION, VERSION)
        .putExtra(EXTRA_TASK_NAME, name)
        .putExtra(EXTRA_PRIORITY, PRIORITY)
}
