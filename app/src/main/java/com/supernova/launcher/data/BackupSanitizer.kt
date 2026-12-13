package com.supernova.launcher.data

import com.supernova.launcher.feed.FeedCard
import com.supernova.launcher.gesture.Gesture
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureBinding
import com.supernova.launcher.gesture.GestureDefaults
import com.supernova.launcher.security.SafeBitmapDecode
import com.supernova.launcher.security.SafeIntent

// Structural and security bounds applied to every BackupPayload before it is
// written to the launcher store. Prevents corrupted or crafted JSON backups
// from inflating page counts, injecting unsafe intent URIs, or storing huge
// inline icon payloads that could cause an OOM boot loop.
object BackupSanitizer {

    const val MAX_ITEMS = 2_000
    const val MAX_FEED_CARDS = 100
    const val MAX_APP_OVERRIDES = 2_000
    const val MAX_LABEL_LENGTH = 200
    private const val MAX_SPAN = GridLimits.DESKTOP_BIG * 2
    private const val INTENT_MARKER = "#Intent;"

    fun sanitize(payload: BackupPayload, ownPackage: String = "com.supernova.launcher"): BackupPayload =
        payload.copy(
            model = sanitizeModel(payload.model, ownPackage),
            prefs = sanitizePrefs(payload.prefs, ownPackage)
        )

    fun sanitizeModel(model: LauncherModel, ownPackage: String = "com.supernova.launcher"): LauncherModel {
        val pageCount = model.pageCount.coerceIn(1, LauncherRepository.MAX_PAGES)
        val defaultPage = model.defaultPage.coerceIn(0, pageCount - 1)
        val items = model.items
            .take(MAX_ITEMS)
            .mapNotNull { sanitizeItem(it, pageCount, ownPackage) }
        val overrides = model.appOverrides.entries
            .take(MAX_APP_OVERRIDES)
            .associate { (key, value) -> key.take(MAX_LABEL_LENGTH) to sanitizeOverride(value, ownPackage) }
        val cards = model.feedCards
            .take(MAX_FEED_CARDS)
            .map { sanitizeCard(it, ownPackage) }
        return model.copy(
            items = items,
            pageCount = pageCount,
            defaultPage = defaultPage,
            appOverrides = overrides,
            feedCards = cards
        )
    }

    fun sanitizePrefs(prefs: LauncherPrefs, ownPackage: String = "com.supernova.launcher"): LauncherPrefs {
        val cleanBindings = prefs.gestureBindings.mapNotNull { entry ->
            sanitizeGestureEntry(entry, ownPackage)
        }.toSet()
        val cleanHome = if (prefs.homeButtonAction.isEmpty()) {
            ""
        } else {
            val binding = sanitizeGestureBinding(GestureDefaults.decodeBinding(prefs.homeButtonAction), ownPackage)
            GestureDefaults.encodeBinding(binding)
        }
        return prefs.copy(gestureBindings = cleanBindings, homeButtonAction = cleanHome)
    }

    private fun sanitizeGestureEntry(entry: String, ownPackage: String): String? =
        entry.split(':', limit = 2).takeIf { it.size == 2 }?.let { (gestureName, rawBinding) ->
            Gesture.fromName(gestureName)?.let { gesture ->
                GestureDefaults.encode(
                    gesture,
                    sanitizeGestureBinding(GestureDefaults.decodeBinding(rawBinding), ownPackage)
                )
            }
        }

    private fun sanitizeGestureBinding(binding: GestureBinding, ownPackage: String): GestureBinding {
        if (binding.action != GestureAction.LAUNCH_INTENT) return binding
        val clean = binding.payload?.let { SafeIntent.sanitizeImportedUri(it, ownPackage) }
        return if (clean == null) {
            GestureBinding(GestureAction.NONE)
        } else {
            binding.copy(payload = clean, label = binding.label?.take(MAX_LABEL_LENGTH))
        }
    }

    private fun sanitizeItem(item: LauncherItem, pageCount: Int, ownPackage: String): LauncherItem? {
        val cleanIntent = item.intentUri?.let { uri ->
            SafeIntent.sanitizeImportedUri(uri, ownPackage) ?: return null
        }
        val cleanPage = if (item.container == ContainerType.WORKSPACE) {
            item.page.coerceIn(0, pageCount - 1)
        } else {
            item.page.coerceAtLeast(0)
        }
        return item.copy(
            page = cleanPage,
            cellX = item.cellX.coerceAtLeast(0),
            cellY = item.cellY.coerceAtLeast(0),
            spanX = item.spanX.coerceIn(1, MAX_SPAN),
            spanY = item.spanY.coerceIn(1, MAX_SPAN),
            rank = item.rank.coerceAtLeast(0),
            label = item.label.take(MAX_LABEL_LENGTH),
            userSerial = item.userSerial.coerceAtLeast(0L),
            intentUri = cleanIntent,
            swipeAction = sanitizeSwipeTarget(item.swipeAction, ownPackage),
            swipeLabel = item.swipeLabel?.take(MAX_LABEL_LENGTH),
            swipeActionDown = sanitizeSwipeTarget(item.swipeActionDown, ownPackage),
            swipeLabelDown = item.swipeLabelDown?.take(MAX_LABEL_LENGTH),
            swipeActionLeft = sanitizeSwipeTarget(item.swipeActionLeft, ownPackage),
            swipeLabelLeft = item.swipeLabelLeft?.take(MAX_LABEL_LENGTH),
            swipeActionRight = sanitizeSwipeTarget(item.swipeActionRight, ownPackage),
            swipeLabelRight = item.swipeLabelRight?.take(MAX_LABEL_LENGTH),
            iconBase64 = boundBase64(item.iconBase64),
            shortcutEdit = item.shortcutEdit?.let { sanitizeOverride(it, ownPackage) },
            appEdit = item.appEdit?.let { sanitizeOverride(it, ownPackage) }
        )
    }

    private fun sanitizeSwipeTarget(target: String?, ownPackage: String): String? {
        if (target == null) return null
        return if (':' in target || INTENT_MARKER in target) {
            SafeIntent.sanitizeImportedUri(target, ownPackage)
        } else {
            target.take(SafeIntent.MAX_URI_LENGTH)
        }
    }

    private fun sanitizeOverride(override: AppOverride, ownPackage: String): AppOverride = override.copy(
        customLabel = override.customLabel?.take(MAX_LABEL_LENGTH),
        iconBase64 = boundBase64(override.iconBase64),
        swipeUp = sanitizeSwipeTarget(override.swipeUp, ownPackage),
        swipeUpLabel = override.swipeUpLabel?.take(MAX_LABEL_LENGTH),
        swipeDown = sanitizeSwipeTarget(override.swipeDown, ownPackage),
        swipeDownLabel = override.swipeDownLabel?.take(MAX_LABEL_LENGTH),
        swipeLeft = sanitizeSwipeTarget(override.swipeLeft, ownPackage),
        swipeLeftLabel = override.swipeLeftLabel?.take(MAX_LABEL_LENGTH),
        swipeRight = sanitizeSwipeTarget(override.swipeRight, ownPackage),
        swipeRightLabel = override.swipeRightLabel?.take(MAX_LABEL_LENGTH)
    )

    private fun sanitizeCard(card: FeedCard, ownPackage: String): FeedCard = card.copy(
        name = card.name.take(MAX_LABEL_LENGTH),
        featuredTarget = sanitizeSwipeTarget(card.featuredTarget, ownPackage),
        actions = card.actions.take(FeedCard.MAX_ACTIONS).mapNotNull { action ->
            val cleanTarget = sanitizeSwipeTarget(action.target, ownPackage) ?: return@mapNotNull null
            action.copy(
                label = action.label.take(MAX_LABEL_LENGTH),
                target = cleanTarget
            )
        }
    )

    private fun boundBase64(value: String?): String? =
        value?.takeIf { it.length <= SafeBitmapDecode.MAX_BASE64_CHARS }
}
