package com.supernova.launcher.notification

// The badge report the Test notification badge writes to the crash log
// (#344): per app, how many notifications the listener saw and why the ones
// that don't badge were dropped. Third-party package names are hashed so a
// shared crash log never reveals which apps a user has installed.
object BadgeReport {

    data class Seen(
        val packageName: String,
        val userId: Int,
        val candidate: BadgeCounting.Candidate,
        val counted: Boolean,
        // Whether the system's ranking knew the notification at all.
        val ranked: Boolean,
        // Do Not Disturb set to hide badges, and this one was caught by it.
        val dndHidesBadge: Boolean
    )

    data class Snapshot(
        val enabled: Boolean,
        val connected: Boolean,
        val systemBadging: Int,
        val refreshedAgoMs: Long,
        val seen: List<Seen>,
        val ownPackageName: String = DEFAULT_OWN_PACKAGE
    )

    private const val MAX_APPS = 30

    fun format(snapshot: Snapshot): String =
        buildString {
            append("access ").append(if (snapshot.enabled) "on" else "off")
            append(", listener ").append(if (snapshot.connected) "connected" else "not connected")
            append(", system badging ").append(
                when (snapshot.systemBadging) {
                    -1 -> "unset"
                    0 -> "off"
                    else -> "on"
                }
            )
            append(", last read ").append(
                if (snapshot.refreshedAgoMs < 0) "never" else "${snapshot.refreshedAgoMs / MS_PER_S}s ago"
            )
            append(", ").append(snapshot.seen.size).append(" notifications\n")
            snapshot.seen.groupBy { "${it.userId}/${anonymizePackage(it.packageName, snapshot.ownPackageName)}" }
                .entries.take(MAX_APPS).forEach { (key, list) ->
                    append("  ").append(key).append(": ").append(list.size).append(" seen, ")
                    append(list.count { it.counted }).append(" badged")
                    val reasons = list.filterNot { it.counted }.flatMap(::reasons)
                    if (reasons.isNotEmpty()) {
                        append(" (")
                        append(reasons.groupingBy { it }.eachCount().entries.joinToString { "${it.key} ${it.value}" })
                        append(")")
                    }
                    append('\n')
                }
        }

    // Third-party packages are hashed so a shared crash log never reveals
    // which apps a user has installed; Supernova's own test badge stays readable.
    internal fun anonymizePackage(packageName: String, ownPackageName: String = DEFAULT_OWN_PACKAGE): String {
        if (packageName == ownPackageName) return packageName
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(packageName.toByteArray(Charsets.UTF_8))
        val hex = digest.take(HASH_BYTES).joinToString("") { "%02x".format(it) }
        return "app#$hex"
    }

    // Every rule a dropped notification failed; a group summary with
    // children is the one left when none did.
    internal fun reasons(seen: Seen): List<String> {
        val c = seen.candidate
        val out = mutableListOf<String>()
        if (!c.canShowBadge) out += if (seen.dndHidesBadge) "dnd hides badge" else "system says no badge"
        if (c.ongoing && c.defaultChannel) out += "ongoing, no channel"
        if (!c.hasContent) out += "no title/text"
        if (out.isEmpty()) out += if (c.isGroupSummary) "group summary" else "other"
        if (!seen.ranked) out += "unranked"
        return out
    }

    private const val MS_PER_S = 1000
    private const val HASH_BYTES = 4
    private const val DEFAULT_OWN_PACKAGE = "com.supernova.launcher"
}
