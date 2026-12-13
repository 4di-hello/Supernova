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
        if (ownsAuthority(intent.data?.authority, own)) return false
        val resolved = runCatching { intent.resolveActivityInfo(context.packageManager, 0) }.getOrNull()
        val target = resolved?.packageName ?: intent.component?.packageName ?: intent.`package`
        return !refuses(target, resolved?.exported, own)
    }

    // One of the launcher's own activities that other apps may not start
    // (settings, wallpaper crop, onboarding): not from stored text either.
    // Its exported ones (the home screen itself) are fine.
    internal fun refuses(targetPackage: String?, exported: Boolean?, ownPackage: String): Boolean =
        targetPackage == ownPackage && exported != true

    // The launcher's own content (its FileProvider's shared files): never
    // handed out by a stored intent.
    internal fun ownsAuthority(authority: String?, ownPackage: String): Boolean =
        authority != null && (authority == ownPackage || authority.startsWith("$ownPackage."))

    // A Direct dial places the call itself once the phone permission is
    // granted. One brought in from a file opens the dialer with its number
    // instead, so a backup can't place calls the user never set up here.
    // Works on any text holding intent URIs (a backup's JSON, a gesture
    // binding), escaped or not: the action has nothing to escape.
    fun dialInsteadOfCall(text: String): String =
        if (!text.contains(CALL_ACTION)) text else CALL_FIELD.replace(text) { "${it.groupValues[1]}$DIAL_ACTION;" }

    private const val CALL_ACTION = "action=android.intent.action.CALL;"
    private const val DIAL_ACTION = "action=android.intent.action.DIAL"

    // "action=...CALL;" as a field of "#Intent;...;end": after "#Intent;" or
    // another field's ";". CALL_BUTTON and the privileged calls don't match.
    private val CALL_FIELD = Regex("""(#Intent;|;)action=android\.intent\.action\.CALL;""")

    private const val GRANT_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or
        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
}
