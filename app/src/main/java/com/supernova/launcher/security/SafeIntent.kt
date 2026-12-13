package com.supernova.launcher.security

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.supernova.launcher.gesture.ActionShortcut
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureBinding
import com.supernova.launcher.runLogged

// Defense-in-depth sanitizer for untrusted intent URIs (imported backups,
// legacy shortcuts, and runtime intent launches). Strips URI permission grants,
// clipData, and nested selectors, blocks own FileProvider URIs and non-exported
// own activities, and downgrades ACTION_CALL to ACTION_DIAL on imported files.
object SafeIntent {

    const val MAX_URI_LENGTH = 4096
    internal const val DEFAULT_OWN_PACKAGE = "com.supernova.launcher"
    internal const val FILE_PROVIDER_SUFFIX = ".fileprovider"
    internal val BLOCKED_SCHEMES = setOf("file", "javascript")

    // FLAG_GRANT_READ (0x1) | WRITE (0x2) | PERSISTABLE (0x40) | PREFIX (0x80)
    private const val GRANT_FLAGS =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION

    // Pure-Kotlin sanitizer for URIs arriving from external backup files.
    // Returns null when the URI is malformed or targets a forbidden destination.
    fun sanitizeImportedUri(rawUri: String, ownPackage: String = DEFAULT_OWN_PACKAGE): String? =
        UriSanitizer.sanitize(rawUri, ownPackage)

    // Parses and sanitizes a stored intent URI immediately before launching.
    fun parseForLaunch(context: Context, rawUri: String): Intent? {
        val trimmed = rawUri.trim().takeIf { it.isNotEmpty() && it.length <= MAX_URI_LENGTH } ?: return null
        val parsed = runLogged("read intent item") {
            Intent.parseUri(trimmed, Intent.URI_INTENT_SCHEME)
        }.getOrNull()
        return parsed?.let { sanitizeIntent(context, it, allowCall = true) }
    }

    // Sanitizes a legacy shortcut Intent received from another app.
    fun sanitizeLegacyShortcut(context: Context, intent: Intent): Intent? =
        sanitizeIntent(context, intent, allowCall = true)

    // Strips dangerous fields/flags and enforces component & URI boundaries.
    fun sanitizeIntent(context: Context, intent: Intent, allowCall: Boolean = true): Intent? {
        val clean = Intent(intent).apply {
            selector = null
            clipData = null
            flags = (flags and GRANT_FLAGS.inv()) or Intent.FLAG_ACTIVITY_NEW_TASK
            if (!allowCall && action == Intent.ACTION_CALL) action = Intent.ACTION_DIAL
        }
        val blocked = hasBlockedUri(context, clean) || targetsPrivateOwnActivity(context, clean)
        return if (blocked) null else clean
    }

    @Suppress("DEPRECATION")
    private fun hasBlockedUri(context: Context, intent: Intent): Boolean {
        val dataBlocked = intent.data?.let { isBlockedUri(context, it) } == true
        val stream = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
        }.getOrNull()
        return dataBlocked || (stream != null && isBlockedUri(context, stream))
    }

    private fun isBlockedUri(context: Context, uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase().orEmpty()
        val authority = uri.authority?.lowercase().orEmpty()
        val own = context.packageName.lowercase()
        val ownProvider = scheme == "content" &&
            (authority == "$own$FILE_PROVIDER_SUFFIX" || authority.startsWith("$own."))
        return scheme in BLOCKED_SCHEMES || ownProvider
    }

    private fun targetsPrivateOwnActivity(context: Context, intent: Intent): Boolean {
        val own = context.packageName
        val explicit = intent.component
        if (explicit != null && explicit.packageName == own) {
            return !isExportedActivity(context, explicit)
        }
        val resolved = runCatching { context.packageManager.resolveActivity(intent, 0)?.activityInfo }.getOrNull()
        return resolved != null && resolved.packageName == own && !resolved.exported
    }

    private fun isExportedActivity(context: Context, component: ComponentName): Boolean =
        runCatching { context.packageManager.getActivityInfo(component, 0).exported }.getOrDefault(false)
}

// Pure-Kotlin string sanitizer for intent: and plain URIs imported from backups.
private object UriSanitizer {

    private const val ACTION_CALL = "android.intent.action.CALL"
    private const val ACTION_DIAL = "android.intent.action.DIAL"
    private const val INTENT_MARKER = "#Intent;"
    private const val INTENT_END = "end"
    private const val HEX_RADIX = 16
    private const val GRANT_FLAGS_MASK = 0xC3L

    private val ALLOWED_PLAIN_SCHEMES = setOf("http", "https", "tel", "mailto", "geo", "sms", "smsto")
    private val NON_EXPORTED_OWN_ACTIVITIES = setOf(
        "SettingsActivity",
        "SettingsLauncherAlias",
        "WallpaperCropActivity",
        "OnboardingActivity"
    )

    fun sanitize(rawUri: String, ownPackage: String): String? {
        val trimmed = rawUri.trim().takeIf { it.isNotEmpty() && it.length <= SafeIntent.MAX_URI_LENGTH }
            ?: return null
        val shortcut = ActionShortcut.decode(trimmed)
        return if (shortcut != null) {
            sanitizeActionShortcut(trimmed, shortcut, ownPackage)
        } else {
            sanitizeRawUri(trimmed, ownPackage)
        }
    }

    private fun sanitizeActionShortcut(raw: String, binding: GestureBinding, ownPackage: String): String? {
        if (binding.action != GestureAction.LAUNCH_INTENT) return raw
        val payload = binding.payload?.trim()?.takeUnless { it.startsWith(ActionShortcut.PREFIX) }
        return payload?.let { sanitizeRawUri(it, ownPackage) }
            ?.let { ActionShortcut.encode(GestureAction.LAUNCH_INTENT, it) }
    }

    private fun sanitizeRawUri(trimmed: String, ownPackage: String): String? {
        if (containsOwnFileProvider(trimmed, ownPackage)) return null
        val markerIndex = trimmed.indexOf(INTENT_MARKER)
        return if (markerIndex >= 0) {
            sanitizeIntentSchemeUri(trimmed, markerIndex, ownPackage)
        } else {
            val scheme = trimmed.substringBefore(':', "").lowercase()
            trimmed.takeIf { scheme in ALLOWED_PLAIN_SCHEMES }
        }
    }

    private fun sanitizeIntentSchemeUri(uri: String, markerIndex: Int, ownPackage: String): String? {
        val head = uri.substring(0, markerIndex)
        if (hasBlockedHeadScheme(head)) return null
        val cleaned = uri.substring(markerIndex + INTENT_MARKER.length)
            .split(';')
            .takeWhile { it != INTENT_END }
            .map { segment ->
                if (segment.equals("SEL", ignoreCase = true)) null else sanitizeSegment(segment, ownPackage)
            }
        return if (cleaned.any { it == null }) {
            null
        } else {
            "$head$INTENT_MARKER${cleaned.filterNotNull().filter { it.isNotEmpty() }.joinToString(";")};$INTENT_END"
        }
    }

    private fun hasBlockedHeadScheme(head: String): Boolean {
        val lower = head.lowercase()
        val colon = lower.indexOf(':')
        return !lower.startsWith("intent:") && colon > 0 && lower.substring(0, colon) in SafeIntent.BLOCKED_SCHEMES
    }

    private fun sanitizeSegment(segment: String, ownPackage: String): String? {
        val eq = segment.indexOf('=')
        if (eq <= 0) return segment
        val key = segment.substring(0, eq)
        val value = segment.substring(eq + 1)
        return when (key) {
            "scheme" -> if (value.lowercase() in SafeIntent.BLOCKED_SCHEMES) null else segment
            "action" -> if (value == ACTION_CALL) "action=$ACTION_DIAL" else segment
            "component" -> if (isPrivateOwnComponent(value, ownPackage)) null else segment
            "launchFlags" -> sanitizeLaunchFlags(value)
            else -> segment
        }
    }

    private fun sanitizeLaunchFlags(rawValue: String): String {
        val parsed = if (rawValue.startsWith("0x", ignoreCase = true)) {
            rawValue.substring(2).toLongOrNull(HEX_RADIX)
        } else {
            rawValue.toLongOrNull()
        } ?: return ""
        val safe = parsed and GRANT_FLAGS_MASK.inv()
        return "launchFlags=0x${safe.toString(HEX_RADIX)}"
    }

    private fun isPrivateOwnComponent(flat: String, ownPackage: String): Boolean {
        val pkg = flat.substringBefore('/', "")
        val cls = flat.substringAfter('/', "")
        val ownMatch = pkg == ownPackage || pkg == "$ownPackage.debug"
        val simpleName = cls.substringAfterLast('.').substringAfterLast('/')
        return ownMatch && simpleName in NON_EXPORTED_OWN_ACTIVITIES
    }

    private fun containsOwnFileProvider(uri: String, ownPackage: String): Boolean {
        val lower = uri.lowercase()
        val prod = "${ownPackage.lowercase()}${SafeIntent.FILE_PROVIDER_SUFFIX}"
        val debug = "${ownPackage.lowercase()}.debug${SafeIntent.FILE_PROVIDER_SUFFIX}"
        return prod in lower || debug in lower
    }
}
