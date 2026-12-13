package com.supernova.launcher.data

import android.content.Context
import android.content.pm.LauncherApps
import android.os.UserManager
import com.supernova.launcher.gesture.ActionShortcut
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureDefaults
import com.supernova.launcher.gesture.IconSwipe
import com.supernova.launcher.gesture.SwipeDirection
import com.supernova.launcher.runLogged

// Every app shortcut on the home screen is pinned to this launcher (see
// LauncherActivity.pinShortcut), and so is every one an icon swipe or a home
// gesture opens: an app takes a shortcut it offered (a chat, a route) off its
// list when it likes, and only a pinned one still starts then. A restored
// layout's pins are gone when the
// layout comes from another install - Android drops a launcher's pins with
// it - so they are asked for again. Only a shortcut the app still offers
// (dynamic or manifest) can be pinned again; a pin-only one (an app's "add
// to home screen") went with the old install and only its app can make it
// again.
internal object ShortcutPins {

    data class Owner(val packageName: String, val userSerial: Long)

    // The app shortcuts a layout and its settings open, by app and user: its
    // shortcut icons, its icons' swipes, and the home gestures' and home
    // button's targets, and the apps' default swipes. Launcher actions and
    // intents are no app shortcuts.
    fun wanted(
        items: List<LauncherItem>,
        prefs: LauncherPrefs? = null,
        appOverrides: Map<String, AppOverride> = emptyMap()
    ): Map<Owner, Set<String>> {
        val icons = items.asSequence()
            .filter { it.itemType == ItemType.SHORTCUT && it.intentUri == null }
            .mapNotNull { item ->
                val pkg = item.packageName ?: return@mapNotNull null
                val id = item.shortcutId ?: return@mapNotNull null
                Owner(pkg, item.userSerial) to id
            }
        val swipes = items.asSequence().flatMap { item ->
            SwipeDirection.entries.asSequence()
                .mapNotNull { IconSwipe.ownSwipe(item, it)?.action }
                .mapNotNull { target(it, item.userSerial) }
        }
        val appDefaults = appOverrides.asSequence().flatMap { (key, override) ->
            val serial = key.substringBefore('/').toLongOrNull() ?: 0L
            SwipeDirection.entries.asSequence()
                .mapNotNull { IconSwipe.appDefaultSwipe(override, it)?.action }
                .mapNotNull { target(it, serial) }
        }
        val gestures = prefs?.let(::gestureTargets).orEmpty().asSequence().mapNotNull { target(it, 0L) }
        return (icons + swipes + appDefaults + gestures)
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.toSet() }
    }

    // A stored launch target's shortcut, "pkg|shortcutId", with its profile
    // ("@serial"), or the swiped icon's for an older one stored without.
    // Null for anything else: an app, an action, an intent.
    internal fun target(raw: String?, fallbackSerial: Long): Pair<Owner, String>? {
        if (raw.isNullOrBlank() || raw.startsWith(ActionShortcut.PREFIX) || raw.startsWith("intent:")) return null
        val (body, serial) = LaunchTarget.parse(raw)
        val pkg = body.substringBefore('|', "")
        val id = body.substringAfter('|', "")
        return if (pkg.isEmpty() || id.isEmpty()) null else Owner(pkg, serial ?: fallbackSerial) to id
    }

    private fun gestureTargets(prefs: LauncherPrefs): List<String> {
        val bound = GestureDefaults.decode(prefs.gestureBindings).values +
            GestureDefaults.decodeBinding(prefs.homeButtonAction)
        return bound.filter { it.action == GestureAction.LAUNCH_SHORTCUT }.mapNotNull { it.payload }
    }

    // pinShortcuts sets an app's whole pinned list, so it is the list already
    // pinned plus the missing ones; ids the app no longer has are skipped by
    // the system. Needs the home role, so it is a no-op until then.
    fun repin(
        context: Context,
        items: List<LauncherItem>,
        prefs: LauncherPrefs? = null,
        appOverrides: Map<String, AppOverride> = emptyMap()
    ) = pin(context, wanted(items, prefs, appOverrides))

    // The shortcut a gesture or an icon swipe was just set to, pinned right
    // away; anything else it was set to is left alone.
    fun pinTarget(context: Context, raw: String?, fallbackSerial: Long) {
        val (owner, id) = target(raw, fallbackSerial) ?: return
        pin(context, mapOf(owner to setOf(id)))
    }

    private fun pin(context: Context, wanted: Map<Owner, Set<String>>) {
        // Only the home app may pin; until this launcher is it, nothing is.
        val launcherApps = context.getSystemService(LauncherApps::class.java)?.takeIf { apps ->
            wanted.isNotEmpty() && runCatching { apps.hasShortcutHostPermission() }.getOrDefault(false)
        } ?: return
        val users = context.getSystemService(UserManager::class.java) ?: return
        wanted.forEach { (owner, ids) ->
            val user = users.getUserForSerialNumber(owner.userSerial) ?: return@forEach
            runLogged("re-pin shortcuts") {
                val query = LauncherApps.ShortcutQuery()
                    .setPackage(owner.packageName)
                    .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
                val pinned = launcherApps.getShortcuts(query, user).orEmpty().map { it.id }
                val missing = ids - pinned.toSet()
                if (missing.isNotEmpty()) launcherApps.pinShortcuts(owner.packageName, pinned + missing, user)
            }
        }
    }
}
