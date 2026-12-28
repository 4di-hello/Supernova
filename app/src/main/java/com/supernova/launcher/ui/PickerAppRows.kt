package com.supernova.launcher.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.graphics.drawable.Drawable
import com.supernova.launcher.R
import com.supernova.launcher.data.ActivityCatalog
import com.supernova.launcher.data.LaunchableApp

// One row of the action picker's lists. look: a plain row, an app opened to
// what it offers (bold), what it offers under it (indented), or a group's
// name there (not a choice). opens: an app (or its Activities group) that
// opens, null for any other row; tag is what the list scrolls to when it does.
internal enum class RowLook { PLAIN, OPENED, UNDER, HEADER }

internal class Opening(val tag: String?, val isOpen: Boolean)

internal class PickerRow(
    val icon: () -> Drawable?,
    val label: CharSequence,
    val keys: List<String> = listOf(label.toString()),
    val look: RowLook = RowLook.PLAIN,
    val opens: Opening? = null,
    val onClick: () -> Unit
)

// What the picker lists under an app that is opened: the app itself, then its
// shortcuts in groups - fixed ones, recent ones (chats, routes: what the app
// published as it was used), and ones pinned here (an installed web app is
// one) - and a closed group of the activities it lets others start.
internal class PickerAppRows(
    private val context: Context,
    private val viewModel: LauncherViewModel,
    // Tasker's tasks under Tasker: only where a pick of one is taken up.
    private val offerTasks: Boolean
) {
    private val taskerRows = PickerTaskerRows(context)

    // Which group a shortcut is listed in. A pinned one that the app also
    // publishes stays with the app's own.
    enum class Group { FIXED, RECENT, PINNED }

    fun under(
        app: LaunchableApp,
        activitiesOpen: Boolean,
        toggleActivities: () -> Unit,
        refresh: () -> Unit,
        pick: (ActionPick) -> Unit
    ): List<PickerRow> {
        val catalog = viewModel.appCatalog()
        val appIcon = catalog.iconFor(app)
        val openApp = PickerRow(
            { appIcon }, context.getString(R.string.picker_open_app), listOf(app.label), look = RowLook.UNDER
        ) { pick(ActionPick.App(app)) }
        val published = catalog.appShortcuts(app.packageName, app.userSerial)
        val publishedIds = published.mapTo(HashSet()) { it.id }
        val pinnedHere = catalog.shortcutsFor(app.packageName, app.userSerial)
            .filter { it.id !in publishedIds && it.isPinned }
        val byGroup = (published + pinnedHere).groupBy { groupOf(it.isDeclaredInManifest, it.isDynamic) }
        val shortcutRows = listOf(
            Group.FIXED to R.string.picker_group_shortcuts,
            Group.RECENT to R.string.picker_group_recent,
            Group.PINNED to R.string.picker_group_pinned
        ).flatMap { (group, title) ->
            val infos = byGroup[group].orEmpty()
            if (infos.isEmpty()) {
                emptyList()
            } else {
                listOf(header(title)) + infos.map { shortcutRow(app, it, appIcon, pick) }
            }
        }
        val tasks = if (offerTasks) taskerRows.under(app, appIcon, refresh, pick) else emptyList()
        return listOf(openApp) + shortcutRows + tasks +
            activityRows(app, appIcon, activitiesOpen, toggleActivities, pick)
    }

    private fun header(title: Int) = PickerRow({ null }, context.getString(title), look = RowLook.HEADER) {}

    private fun shortcutRow(
        app: LaunchableApp,
        info: ShortcutInfo,
        appIcon: Drawable?,
        pick: (ActionPick) -> Unit
    ): PickerRow {
        val shortName = (info.shortLabel ?: info.longLabel ?: info.id).toString()
        val label = "${app.label}: $shortName"
        val icon = viewModel.appCatalog().shortcutIcon(info) ?: appIcon
        return PickerRow({ icon }, shortName, listOf(label, shortName, app.label), look = RowLook.UNDER) {
            pick(ActionPick.Shortcut(app, info.id, label))
        }
    }

    // The app's activities, closed until asked for: a long, technical list.
    private fun activityRows(
        app: LaunchableApp,
        appIcon: Drawable?,
        isOpen: Boolean,
        toggle: () -> Unit,
        pick: (ActionPick) -> Unit
    ): List<PickerRow> {
        val activities = ActivityCatalog.of(context.packageManager, app.packageName)?.activities.orEmpty()
            .take(MAX_ACTIVITIES)
        val title = context.getString(R.string.picker_group_activities, activities.size)
        val head = PickerRow(
            { null }, title, listOf(title, app.label),
            look = RowLook.UNDER, opens = Opening(null, isOpen), onClick = toggle
        )
        val listed = if (isOpen) activities else emptyList()
        return if (activities.isEmpty()) emptyList() else listOf(head) + listed.map { choice ->
            val keys = listOf(choice.label, choice.className, app.label)
            PickerRow({ appIcon }, choice.label, keys, look = RowLook.UNDER) {
                val intent = Intent().setComponent(ComponentName(app.packageName, choice.className))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                pick(ActionPick.Activity(intent.toUri(Intent.URI_INTENT_SCHEME), "${app.label}: ${choice.label}"))
            }
        }
    }

    companion object {
        // Some apps declare hundreds; a list that long is no choice.
        private const val MAX_ACTIVITIES = 150

        fun groupOf(declaredInManifest: Boolean, dynamic: Boolean): Group = when {
            declaredInManifest -> Group.FIXED
            dynamic -> Group.RECENT
            else -> Group.PINNED
        }
    }
}
