package com.supernova.launcher.ui.settings

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.UserManager
import com.supernova.launcher.HomeRole
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.StoredIntents
import com.supernova.launcher.data.TaskerTasks
import com.supernova.launcher.gesture.GestureTargets
import com.supernova.launcher.gesture.GestureTargets.Target
import com.supernova.launcher.ui.LauncherViewModel

// What the gesture overview asks of the phone: whether a target is still
// there, and starting one to try it.
internal class GestureTargetChecks(
    private val context: Context,
    private val viewModel: LauncherViewModel
) : GestureTargets.Lookups {

    private val catalog get() = viewModel.appCatalog()
    private val homeHeld = HomeRole.isHeld(context)

    override fun appInstalled(packageName: String, userSerial: Long) = catalog.isInstalled(packageName, userSerial)

    override fun shortcutPresent(packageName: String, shortcutId: String, userSerial: Long): Boolean? =
        if (homeHeld) catalog.shortcutsFor(packageName, userSerial).any { it.id == shortcutId } else null

    override fun intentStarts(uri: String) = StoredIntents.launchable(context, uri) != null

    // Asked of Tasker once, as the overview opens.
    private val taskerListing by lazy { TaskerTasks.list(context) }

    override fun taskerTaskPresent(name: String): Boolean? = when {
        TaskerTasks.installed(context.packageManager) == null -> false
        else -> (taskerListing as? TaskerTasks.Listing.Tasks)?.tasks?.any { it.name == name }
    }

    // Whether this target can be tried from here: a launcher action needs
    // the home screen, and a direct dial would place a call.
    fun canTry(target: Target): Boolean = when (target) {
        is Target.App, is Target.Shortcut, is Target.TaskerTask -> true
        is Target.Intent -> StoredIntents.launchable(context, target.uri)?.action != Intent.ACTION_CALL
        else -> false
    }

    private fun startShortcut(target: Target.Shortcut): Boolean {
        val user = context.getSystemService(UserManager::class.java)?.getUserForSerialNumber(target.userSerial)
        val apps = context.getSystemService(LauncherApps::class.java)
        if (user == null || apps == null) return false
        apps.startShortcut(target.packageName, target.shortcutId, null, null, user)
        return true
    }

    // True when it started.
    fun tryOut(target: Target): Boolean = runCatching {
        when (target) {
            is Target.App -> {
                catalog.launch(LaunchableApp(target.packageName, target.className, "", target.userSerial))
                true
            }
            is Target.Shortcut -> startShortcut(target)
            is Target.TaskerTask -> TaskerTasks.run(context, target.name)
            is Target.Intent -> StoredIntents.launchable(context, target.uri)?.let { context.startActivity(it) } != null
            else -> false
        }
    }.getOrDefault(false)
}
