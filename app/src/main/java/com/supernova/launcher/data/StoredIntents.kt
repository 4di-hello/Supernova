package com.supernova.launcher.data

import android.content.Context
import android.content.Intent
import com.supernova.launcher.runLogged

// An intent kept as text on an item, a gesture or an icon swipe (an activity
// picked from the list, a legacy shortcut an app's shortcut screen handed
// over, or one brought in from a backup) and how it is started.
//
// The text can come from a file someone else wrote, so it is started as a
// plain activity start under the launcher's own identity and nothing more:
// no URI grants, no ClipData or selector riding along, none of the
// launcher's private activities or files, and a call placed only by an
// intent made on this phone (see dialInsteadOfCall).
object StoredIntents {

    // The intent to start, or null when the text isn't an intent or asks for
    // something it may not have.
    fun launchable(context: Context, uri: String): Intent? {
        val intent = runLogged("read intent item") { Intent.parseUri(uri, Intent.URI_INTENT_SCHEME) }
            .getOrNull() ?: return null
        intent.selector = null
        intent.clipData = null
        intent.removeFlags(GRANT_FLAGS)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return intent.takeIf { allowed(context, it) }
    }

    private fun allowed(context: Context, intent: Intent): Boolean {
        val own = context.packageName
        if (ownsAuthority(intent.data?.authority, own) ||
            namesCallPlacer(intent.component?.packageName, intent.`package`)
        ) {
            return false
        }
        val resolved = runCatching { intent.resolveActivityInfo(context.packageManager, 0) }.getOrNull()
        val target = resolved?.packageName ?: intent.component?.packageName ?: intent.`package`
        return !refuses(target, resolved?.exported, own)
    }

    // One of the launcher's own activities that other apps may not start
    // (settings, wallpaper crop, onboarding): not from stored text either.
    // Its exported ones (the home screen itself) are fine.
    internal fun refuses(targetPackage: String?, exported: Boolean?, ownPackage: String): Boolean =
        targetPackage == ownPackage && exported != true

    // The system's own call placer, named outright: started by its class, it
    // places the call whatever action the intent carries, so a DIAL made of
    // an imported CALL would still ring. Only a component or package set on
    // the intent counts; a Direct dial made on this phone is resolved by its
    // action alone and never names one.
    internal fun namesCallPlacer(componentPackage: String?, packageHint: String?): Boolean =
        componentPackage == TELECOM_PACKAGE || packageHint == TELECOM_PACKAGE

    // The launcher's own content (its FileProvider's shared files): never
    // handed out by a stored intent.
    internal fun ownsAuthority(authority: String?, ownPackage: String): Boolean =
        authority != null && (authority == ownPackage || authority.startsWith("$ownPackage."))

    // A Direct dial places the call itself once the phone permission is
    // granted. One brought in from a file opens the dialer with its number
    // instead, so a backup can't place calls the user never set up here.
    // Works on any text holding intent URIs (a gesture binding, an item's
    // fields, a backup's JSON once decoded and written out again, so no JSON
    // escape hides the action). The action is read as Intent.parseUri reads
    // it, its %-escapes decoded - over and over, as a gesture binding
    // escapes the '%' once more.
    fun dialInsteadOfCall(text: String): String =
        if (!text.contains(ACTION)) {
            text
        } else {
            ACTION_FIELD.replace(text) { field ->
                if (decoded(field.groupValues[1]) == Intent.ACTION_CALL) DIAL_ACTION else field.value
            }
        }

    // The same for a layout item's intents: its own, and its swipes'.
    fun dialInsteadOfCall(item: LauncherItem): LauncherItem = item.copy(
        intentUri = item.intentUri?.let(::dialInsteadOfCall),
        swipeAction = item.swipeAction?.let(::dialInsteadOfCall),
        swipeActionDown = item.swipeActionDown?.let(::dialInsteadOfCall),
        swipeActionLeft = item.swipeActionLeft?.let(::dialInsteadOfCall),
        swipeActionRight = item.swipeActionRight?.let(::dialInsteadOfCall)
    )

    // The same for a whole backup, as it is restored: written out again
    // from what was read, so no JSON escape in the file hides an action.
    fun dialInsteadOfCall(payload: BackupPayload, json: kotlinx.serialization.json.Json): BackupPayload {
        val text = json.encodeToString(BackupPayload.serializer(), payload)
        return json.decodeFromString(BackupPayload.serializer(), dialInsteadOfCall(text))
    }

    private fun decoded(value: String): String {
        var current = value
        repeat(MAX_DECODES) {
            val next = com.supernova.launcher.data.imports.IntentText.unescape(current)
            if (next == current) return current
            current = next
        }
        return current
    }

    private const val TELECOM_PACKAGE = "com.android.server.telecom"
    private const val ACTION = "action="
    private const val DIAL_ACTION = "action=android.intent.action.DIAL"
    private const val MAX_DECODES = 8

    // An action field of "#Intent;...;end": after "#Intent;" or another
    // field's ";", up to its own ";", neither of them taken, so a second
    // action field right after is read too (the last one is the intent's).
    // CALL_BUTTON and the privileged calls aren't ACTION_CALL.
    private val ACTION_FIELD = Regex("""(?<=#Intent;|;)action=([^;"\\]*)(?=;)""")

    private const val GRANT_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or
        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
}
