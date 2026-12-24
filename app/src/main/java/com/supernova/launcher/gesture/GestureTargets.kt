package com.supernova.launcher.gesture

import com.supernova.launcher.data.LaunchTarget

// What a stored gesture or icon-swipe target points at, and whether it still
// does. Pure, so a test can check it: what is installed is asked through
// Lookups.
object GestureTargets {

    sealed interface Target {
        // A launcher action (Open drawer, Wallpapers ...): nothing outside it can go missing.
        data object Launcher : Target
        data class App(val packageName: String, val className: String, val userSerial: Long) : Target
        data class Shortcut(val packageName: String, val shortcutId: String, val userSerial: Long) : Target
        data class Intent(val uri: String) : Target
        // A Tasker task, by the name it runs by.
        data class TaskerTask(val name: String) : Target
        data object Unreadable : Target
    }

    interface Lookups {
        fun appInstalled(packageName: String, userSerial: Long): Boolean

        // Null where Android won't say: it lists an app's shortcuts to the
        // default home app only.
        fun shortcutPresent(packageName: String, shortcutId: String, userSerial: Long): Boolean?
        fun intentStarts(uri: String): Boolean

        // Whether Tasker has a task of that name: false with no Tasker, null
        // where Tasker won't say (no access, external access off).
        fun taskerTaskPresent(name: String): Boolean? = null
    }

    enum class Health { OK, BROKEN, UNKNOWN }

    // `fallbackSerial`: the profile of a target stored without one (older
    // swipes were) - the swiped icon's.
    fun parse(stored: String, fallbackSerial: Long): Target {
        val (target, serial) = LaunchTarget.parse(stored)
        val action = ActionShortcut.decode(stored)
        return when {
            action?.action == GestureAction.RUN_TASKER_TASK -> Target.TaskerTask(action.payload.orEmpty())
            action != null -> Target.Launcher
            stored.startsWith(INTENT_SCHEME) -> Target.Intent(stored)
            target.contains('|') ->
                Target.Shortcut(target.substringBefore('|'), target.substringAfter('|'), serial ?: fallbackSerial)
            target.contains('/') ->
                Target.App(target.substringBefore('/'), target.substringAfter('/'), serial ?: fallbackSerial)
            else -> Target.Unreadable
        }
    }

    fun health(target: Target, lookups: Lookups): Health = when (target) {
        Target.Launcher -> Health.OK
        Target.Unreadable -> Health.BROKEN
        is Target.App -> if (lookups.appInstalled(target.packageName, target.userSerial)) Health.OK else Health.BROKEN
        is Target.Intent -> if (lookups.intentStarts(target.uri)) Health.OK else Health.BROKEN
        is Target.TaskerTask -> said(lookups.taskerTaskPresent(target.name))
        is Target.Shortcut -> when {
            !lookups.appInstalled(target.packageName, target.userSerial) -> Health.BROKEN
            else -> said(lookups.shortcutPresent(target.packageName, target.shortcutId, target.userSerial))
        }
    }

    // What a lookup that may not know answered.
    private fun said(present: Boolean?): Health = when (present) {
        true -> Health.OK
        false -> Health.BROKEN
        null -> Health.UNKNOWN
    }

    private const val INTENT_SCHEME = "intent:"
}
