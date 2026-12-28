package com.supernova.launcher.ui

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.TaskerTasks
import com.supernova.launcher.runLogged

// The Tasks group the picker lists under Tasker when it is opened: each of
// Tasker's tasks, run by name; or, until Tasker lets Supernova see them, the
// one step that is missing (the permission, Tasker's external access).
internal class PickerTaskerRows(private val context: Context) {

    fun under(
        app: LaunchableApp,
        appIcon: Drawable?,
        refresh: () -> Unit,
        pick: (ActionPick) -> Unit
    ): List<PickerRow> {
        if (!TaskerTasks.isTasker(app.packageName)) return emptyList()
        val title = context.getString(R.string.picker_group_tasker_tasks)
        val header = PickerRow({ null }, title, look = RowLook.HEADER) {}
        val rows = when (val listing = TaskerTasks.list(context)) {
            TaskerTasks.Listing.NoAccess -> listOf(
                step(R.string.picker_tasker_allow) { requestAccess(refresh) }
            )
            TaskerTasks.Listing.ExternalAccessOff -> listOf(
                step(R.string.picker_tasker_external) { openTasker(app.packageName) }
            )
            is TaskerTasks.Listing.Tasks -> if (listing.tasks.isEmpty()) {
                listOf(PickerRow({ null }, context.getString(R.string.picker_tasker_none), look = RowLook.HEADER) {})
            } else {
                listing.tasks.map { task ->
                    val label = "${app.label}: ${task.name}"
                    PickerRow(
                        { appIcon }, task.name, listOfNotNull(task.name, task.project, app.label), look = RowLook.UNDER
                    ) { pick(ActionPick.TaskerTask(task.name, label)) }
                }
            }
        }
        return listOf(header) + rows
    }

    private fun step(text: Int, onClick: () -> Unit) =
        PickerRow({ null }, context.getString(text), look = RowLook.UNDER, onClick = onClick)

    // Asks for Tasker's permission and lists again with the answer. A
    // permission refused for good no longer asks: its app info is where it
    // can still be given.
    private fun requestAccess(refresh: () -> Unit) {
        val host = context as? ComponentActivity ?: return
        var launcher: ActivityResultLauncher<String>? = null
        launcher = host.activityResultRegistry.register(
            "tasker-access-${System.nanoTime()}",
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            launcher?.unregister()
            if (!granted && !host.shouldShowRequestPermissionRationale(TaskerTasks.PERMISSION)) openOwnAppInfo()
            refresh()
        }
        launcher.launch(TaskerTasks.PERMISSION)
    }

    private fun openOwnAppInfo() = runLogged("open app info for Tasker access") {
        context.startActivity(
            Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(android.net.Uri.fromParts("package", context.packageName, null))
        )
    }

    private fun openTasker(packageName: String) = runLogged("open Tasker") {
        context.packageManager.getLaunchIntentForPackage(packageName)?.let(context::startActivity)
    }
}
