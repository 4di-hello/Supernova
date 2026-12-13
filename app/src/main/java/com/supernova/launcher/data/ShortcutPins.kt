package com.supernova.launcher.data

import android.content.Context
import android.content.pm.LauncherApps
import android.os.UserManager
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureDefaults
import com.supernova.launcher.runLogged

// Every app shortcut on the home screen, on an icon swipe, or on a home gesture
// is pinned to this launcher so startShortcut keeps working even if the owning
// app rotates its dynamic shortcuts. On backup restore, Android drops the old
// install's pins, so every shortcut target across items, swipes, app defaults,
// and gestures is re-pinned here.
internal object ShortcutPins {

    data class Owner(val packageName: String, val userSerial: Long)

    // Collects every app shortcut (owner -> shortcut ids) referenced by home
    // items, 4-way icon swipes, app-wide default swipes, and home gestures.
    fun wanted(
        items: List<LauncherItem>,
        appOverrides: Map<String, AppOverride> = emptyMap(),
        gestureBindings: Set<String> = emptySet(),
        homeButtonAction: String = ""
    ): Map<Owner, Set<String>> {
        val pairs = ArrayList<Pair<Owner, String>>()
        collectFromItems(items, pairs)
        collectFromOverrides(appOverrides, pairs)
        collectFromGestures(gestureBindings, homeButtonAction, pairs)
        return pairs.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }
    }

    private fun collectFromItems(items: List<LauncherItem>, out: MutableList<Pair<Owner, String>>) {
        items.forEach { item ->
            if (item.itemType == ItemType.SHORTCUT && item.intentUri == null) {
                val pkg = item.packageName
                val id = item.shortcutId
                if (pkg != null && id != null) out += Owner(pkg, item.userSerial) to id
            }
            listOf(item.swipeAction, item.swipeActionDown, item.swipeActionLeft, item.swipeActionRight)
                .mapNotNull { parseShortcutTarget(it, item.userSerial) }
                .forEach(out::add)
        }
    }

    private fun collectFromOverrides(
        appOverrides: Map<String, AppOverride>,
        out: MutableList<Pair<Owner, String>>
    ) {
        appOverrides.forEach { (key, override) ->
            val defaultSerial = key.substringBefore('/').toLongOrNull() ?: 0L
            listOf(override.swipeUp, override.swipeDown, override.swipeLeft, override.swipeRight)
                .mapNotNull { parseShortcutTarget(it, defaultSerial) }
                .forEach(out::add)
        }
    }

    private fun collectFromGestures(
        gestureBindings: Set<String>,
        homeButtonAction: String,
        out: MutableList<Pair<Owner, String>>
    ) {
        val bindings = GestureDefaults.decode(gestureBindings).values +
            listOfNotNull(homeButtonAction.takeIf { it.isNotEmpty() }?.let(GestureDefaults::decodeBinding))
        bindings
            .filter { it.action == GestureAction.LAUNCH_SHORTCUT }
            .mapNotNull { parseShortcutTarget(it.payload, 0L) }
            .forEach(out::add)
    }

    // Parses "pkg|shortcutId[@serial]" into (Owner, shortcutId); null for non-shortcuts.
    internal fun parseShortcutTarget(raw: String?, fallbackSerial: Long): Pair<Owner, String>? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() && '|' in it && "://" !in it && !it.startsWith("intent:") }
            ?: return null
        val (target, serial) = LaunchTarget.parse(trimmed)
        val pkg = target.substringBefore('|')
        val id = target.substringAfter('|', "")
        return if (pkg.isNotEmpty() && id.isNotEmpty()) Owner(pkg, serial ?: fallbackSerial) to id else null
    }

    // Immediately pins a single picked shortcut when assigned to a swipe or gesture.
    fun pinOne(context: Context, packageName: String, shortcutId: String, userSerial: Long) {
        pinAll(context, mapOf(Owner(packageName, userSerial) to setOf(shortcutId)))
    }

    fun repin(
        context: Context,
        items: List<LauncherItem>,
        appOverrides: Map<String, AppOverride> = emptyMap(),
        gestureBindings: Set<String> = emptySet(),
        homeButtonAction: String = ""
    ) {
        pinAll(context, wanted(items, appOverrides, gestureBindings, homeButtonAction))
    }

    private fun pinAll(context: Context, targets: Map<Owner, Set<String>>) {
        val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return
        val users = context.getSystemService(UserManager::class.java)
        val isHome = runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)
        if (users == null || !isHome) return
        targets.forEach { (owner, ids) ->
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
