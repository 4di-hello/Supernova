package com.supernova.launcher.data

import android.content.Context
import android.content.pm.LauncherApps
import android.os.UserHandle

// Which apps publish any shortcut, asked once per profile instead of once per
// app, for a list that marks the apps that open to theirs. Only the default
// home app may ask: none, otherwise.
object ShortcutPublishers {

    // "serial/package" for each app with a shortcut, in the profiles named.
    fun of(context: Context, profiles: Map<Long, UserHandle>): Set<String> {
        val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return emptySet()
        val query = LauncherApps.ShortcutQuery().setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
        )
        return profiles.flatMapTo(HashSet()) { (serial, user) ->
            runCatching { launcherApps.getShortcuts(query, user) }.getOrNull().orEmpty()
                .map { key(serial, it.`package`) }
        }
    }

    fun key(userSerial: Long, packageName: String): String = "$userSerial/$packageName"
}
