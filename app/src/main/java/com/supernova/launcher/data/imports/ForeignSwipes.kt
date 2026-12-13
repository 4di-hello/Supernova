package com.supernova.launcher.data.imports

// The swipes another launcher kept on an icon (Nova's flingUpIntent and
// flingDownIntent: "Label$intent"), as Supernova stores an icon swipe: a
// launcher action, "pkg|shortcutId@serial", "pkg/cls@serial" or an intent.
// Every intent runs through StoredIntents when it launches.
internal object ForeignSwipes {

    data class Swipe(val action: String, val label: String?)

    fun target(
        raw: String?,
        userSerial: Long,
        activityFor: (packageName: String, className: String?, userSerial: Long) -> String?
    ): Swipe? {
        val text = raw?.trim().orEmpty()
        val marker = text.indexOf(MARKER)
        // The label ends at the last '$' before the intent: a class name in
        // the intent may hold one too.
        val split = if (marker > 0) text.lastIndexOf('$', marker - 1) else -1
        val label = text.substring(0, split.coerceAtLeast(0)).takeIf { split > 0 && it.isNotBlank() }
        val intent = IntentText.parse(text.substring(split + 1)) ?: return null
        val pkg = intent.targetPackage
        val ownAction = intent.extras[OWN_ACTION]
        val shortcutId = intent.extras[SHORTCUT_ID]?.takeIf { it.isNotEmpty() }
        val component = intent.component
        val action = when {
            ownAction != null -> LayoutConverter.ownAction(ownAction, intent.extras[PAGE_NUMBER])
            // The other launcher's own screens, which it alone opens.
            pkg != null && pkg in LAUNCHERS -> null
            pkg != null && shortcutId != null -> "$pkg|$shortcutId@$userSerial"
            component != null && LAUNCHER_CATEGORY in intent.categories ->
                activityFor(component.first, component.second, userSerial)?.let { "${component.first}/$it@$userSerial" }
            else -> intent.uri
        }
        return action?.let { Swipe(it, label) }
    }

    private const val MARKER = "#Intent;"
    private const val OWN_ACTION = "LAUNCHER_ACTION"
    private const val PAGE_NUMBER = "PAGE_NUMBER"
    private const val SHORTCUT_ID = "shortcut_id"
    private const val LAUNCHER_CATEGORY = "android.intent.category.LAUNCHER"
    private val LAUNCHERS = setOf("com.teslacoilsw.launcher", "com.teslacoilsw.launcher.prime")
}
