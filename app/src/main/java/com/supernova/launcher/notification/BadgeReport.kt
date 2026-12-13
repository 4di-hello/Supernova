package com.supernova.launcher.notification

// The badge report the Test notification badge writes to the crash log
// (#344): per app, how many notifications the listener saw and why the ones
// that don't badge were dropped. Counts only, no content, and no app named:
// a crash log is shared, often in a public issue, and the apps on a phone
// (a bank, a health app) are its owner's business. Each app is a short
// token instead, the same in every report, so one app can be followed
// across reports; Supernova itself is named. The private space's
// notifications are left out altogether.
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

    private const val MAX_APPS = 30

    // ownPackage: the one package named. privateUsers: the private space's
    // user ids, whose notifications are left out.
    @Suppress("LongParameterList")
    fun format(
        enabled: Boolean,
        connected: Boolean,
        systemBadging: Int,
        refreshedAgoMs: Long,
        all: List<Seen>,
        ownPackage: String,
        privateUsers: Set<Int> = emptySet()
    ): String =
        buildString {
            val seen = all.filterNot { it.userId in privateUsers }
            append("access ").append(if (enabled) "on" else "off")
            append(", listener ").append(if (connected) "connected" else "not connected")
            append(", system badging ").append(
                when (systemBadging) {
                    -1 -> "unset"
                    0 -> "off"
                    else -> "on"
                }
            )
            append(", last read ").append(if (refreshedAgoMs < 0) "never" else "${refreshedAgoMs / MS_PER_S}s ago")
            append(", ").append(seen.size).append(" notifications\n")
            val byApp = seen.groupBy { "${it.userId}/${token(it.packageName, ownPackage)}" }
            byApp.entries.take(MAX_APPS).forEach { (key, list) ->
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

    // An app as the report names it: Supernova by its package, any other by
    // a token from its package's SHA-256 that can't be read back.
    internal fun token(packageName: String, ownPackage: String): String {
        if (packageName == ownPackage) return packageName
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(packageName.toByteArray())
        return "app-" + digest.take(TOKEN_BYTES).joinToString("") { "%02x".format(it) }
    }

    private const val MS_PER_S = 1000
    private const val TOKEN_BYTES = 4
}
