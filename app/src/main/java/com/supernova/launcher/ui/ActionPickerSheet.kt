package com.supernova.launcher.ui

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.withStyledAttributes
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.runLogged
import com.supernova.launcher.search.AppMatcher
import com.supernova.launcher.ui.settings.EnumLabels

// What the action picker hands back. A Legacy pick still has to run the
// app's own shortcut screen (ACTION_CREATE_SHORTCUT) for the intent it makes,
// which needs an activity result, so that part is the caller's.
sealed class ActionPick {
    data object None : ActionPick()
    data class Action(val action: GestureAction, val label: String) : ActionPick()
    data class Page(val index: Int, val label: String) : ActionPick()
    // A position in the folder the swiped icon stands for; index is 0-based.
    data class FolderItem(val index: Int, val label: String) : ActionPick()
    data class App(val app: LaunchableApp) : ActionPick()
    data class Shortcut(val app: LaunchableApp, val shortcutId: String, val label: String) : ActionPick()
    data class Legacy(val component: ComponentName, val label: String) : ActionPick()
    // Any exported activity of any app, as the add sheet's Activities row
    // places one: its launch intent, as an intent URI.
    data class Activity(val intentUri: String, val label: String) : ActionPick()
    // A Tasker task, run by its name.
    data class TaskerTask(val name: String, val label: String) : ActionPick()
}

// The action picker for gestures and icon swipes: three tabs, each a list
// with icons - the launcher's own actions, every app (hidden ones too; an app
// kept out of the drawer is exactly the one a gesture should reach), and the
// apps' shortcut screens (a direct dial, a Maps route, a Gmail label).
@Suppress("LongParameterList")
class ActionPickerSheet private constructor(
    private val context: Context,
    private val viewModel: LauncherViewModel,
    private val actions: List<GestureAction>,
    private val lists: Lists,
    private val preferredApp: LaunchableApp?,
    private val onPick: (ActionPick) -> Unit
) {

    enum class Lists {
        ALL,
        // Only the Apps list, with no tabs: a feed card's apps and shortcuts.
        APPS,
        // Only the given actions, with no tabs, no Nothing and no
        // Activities: the shortcut screen other apps open (#591).
        ACTIONS
    }

    // keys: what a search matches - the label, plus the app's name for a
    // shortcut screen.
    // The app whose shortcuts show under it in the Apps list, by the app's
    // user/package/class key.
    private var opened: String? = null
    private var activitiesOpened: String? = null
    private val appRowBuilder = PickerAppRows(context, viewModel, offerTasks = lists != Lists.APPS)
    private var rebuildApps: (focus: String?) -> Unit = {}

    // The apps that open in the list (an arrow at the end): those with
    // shortcuts and, where its tasks are offered, Tasker. Asked once.
    private val publishers: Set<String> by lazy {
        val catalog = viewModel.appCatalog()
        val profiles = viewModel.appsForPicking().map { it.userSerial }.distinct()
            .mapNotNull { serial -> catalog.userForSerial(serial)?.let { serial to it } }.toMap()
        com.supernova.launcher.data.ShortcutPublishers.of(context, profiles)
    }

    private val sheet = Sheets.open(context)
    private val adapter =
        RowAdapter(context.getColor(R.color.textPrimary), context.getColor(R.color.textSecondary))

    private fun picked(pick: ActionPick) {
        sheet.dismiss()
        onPick(pick)
    }

    private fun show(title: CharSequence): android.app.Dialog {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, context.dp(BOTTOM_PADDING_DP))
        }
        val inflater = LayoutInflater.from(context)
        inflater.inflate(R.layout.sheet_handle, root, true)
        val heading = inflater.inflate(R.layout.sheet_title, root, false) as TextView
        heading.text = title
        root.addView(heading)
        val list = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = this@ActionPickerSheet.adapter
        }
        val search = inflater.inflate(R.layout.sheet_picker_search, root, false) as EditText
        root.addView(search)
        if (lists != Lists.APPS) search.setHint(R.string.search_hint)
        if (lists != Lists.ALL) {
            val refilter = showSearchable(root, search, list) {
                if (lists == Lists.APPS) appRows() else launcherRows()
            }
            rebuildApps = { focus -> refilter(false, focus) }
            return sheet
        }
        // The search sits over the tabs and narrows whichever one is showing;
        // a tab switch keeps the query. Each tab's rows are built once.
        val tabs = TabLayout(context).apply {
            tabMode = TabLayout.MODE_FIXED
            tabGravity = TabLayout.GRAVITY_FILL
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setTabTextColors(context.getColor(R.color.textSecondary), context.getColor(R.color.textPrimary))
            setSelectedTabIndicatorColor(com.supernova.launcher.ui.theme.CustomAccent.of(this))
            addTab(newTab().setText(R.string.app_name))
            addTab(newTab().setText(R.string.picker_tab_apps))
            addTab(newTab().setText(R.string.picker_tab_shortcuts))
        }
        root.addView(tabs)
        val built = arrayOfNulls<List<PickerRow>>(TAB_COUNT)
        val refilter = showSearchable(root, search, list) {
            val tab = tabs.selectedTabPosition.coerceAtLeast(0)
            built[tab] ?: rowsFor(tab).also { built[tab] = it }
        }
        // Opening an app changes the Apps tab's rows only.
        rebuildApps = { focus ->
            built[APPS_TAB] = null
            refilter(false, focus)
        }
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = refilter(true, null)

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        return sheet
    }

    // Rows under a search field, as Select apps has: typing narrows the list
    // with the drawer's matching, clearing brings every row back. The
    // keyboard waits for a tap on the field, and the window shrinks over it
    // with the list, as the Activities picker's does. Returns the re-filter,
    // for when the rows themselves change (a tab switch, an app opened): it
    // goes back to the top unless told not to, or to the row tagged `focus`.
    private fun showSearchable(
        root: LinearLayout,
        search: EditText,
        list: RecyclerView,
        rows: () -> List<PickerRow>
    ): (toTop: Boolean, focus: String?) -> Unit {
        val empty = FadingTextView(context).apply {
            setTextColor(context.getColor(R.color.textSecondary))
            textSize = LABEL_SP
            gravity = Gravity.CENTER
            val gutter = context.dp(ROW_GUTTER_DP)
            setPadding(gutter, 0, gutter, 0)
            visibility = View.GONE
        }
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val frame = FrameLayout(context).apply {
            addView(list, FrameLayout.LayoutParams(match, match))
            addView(empty, FrameLayout.LayoutParams(match, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }
        val listHeight = context.dp(LIST_HEIGHT_DP)
        root.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, listHeight))
        val refilter = { toTop: Boolean, focus: String? ->
            val query = search.text?.toString()?.trim().orEmpty()
            val all = rows()
            adapter.rows = if (query.isEmpty()) all else AppMatcher.filterAny(all, query) { it.keys }
            val at = if (focus == null) -1 else adapter.rows.indexOfFirst { it.opens?.tag == focus }
            if (at >= 0) {
                (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(at, 0)
            } else if (toTop) {
                list.scrollToPosition(0)
            }
            empty.text = context.getString(R.string.widget_search_no_matches, query)
            empty.visibility = if (adapter.rows.isEmpty()) View.VISIBLE else View.GONE
        }
        search.doAfterTextChanged { refilter(true, null) }
        // The keyboard's Search key just puts it away: the list is the answer.
        search.setOnEditorActionListener { view, _, _ ->
            view.hideKeyboardForWindow()
            true
        }
        refilter(true, null)
        sheet.setContentView(root)
        fitAboveKeyboard(root, frame, listHeight)
        sheet.show()
        return refilter
    }

    private fun fitAboveKeyboard(root: View, frame: View, listHeight: Int) {
        sheet.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val parent = sheet.findViewById<View>(com.google.android.material.R.id.coordinator) ?: return
        parent.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top == oldBottom - oldTop) return@addOnLayoutChangeListener
            val chrome = root.height - frame.height
            val fits = (bottom - top - chrome - context.dp(KEYBOARD_GAP_DP))
                .coerceIn(context.dp(MIN_TYPING_LIST_DP), listHeight)
            if (frame.layoutParams.height != fits) frame.post { frame.updateLayoutParams { height = fits } }
        }
    }

    private fun rowsFor(tab: Int): List<PickerRow> = when (tab) {
        0 -> launcherRows()
        1 -> appRows()
        else -> shortcutRows()
    }

    private fun launcherRows(): List<PickerRow> {
        val none = PickerRow({ null }, context.getString(R.string.swipe_none)) { picked(ActionPick.None) }
            .takeIf { lists == Lists.ALL }
        val offered = com.supernova.launcher.gesture.ActionShortcut.offered(
            actions, viewModel.appCatalog().hasPrivateSpace()
        )
        val actionRows = offered.map { action ->
            // A folder's own swipe picks a position inside it (the first
            // app); the payload leaves room for others.
            val folderItem = action == GestureAction.LAUNCH_FOLDER_ITEM
            val label = context.getString(EnumLabels.of(action))
            // The same shaped tile the action gets as a home icon.
            val tile = AppCompatResources.getDrawable(context, ActionIcons.of(action))
                ?.let { viewModel.appCatalog().renderActionTile(it) }
            PickerRow({ tile }, label) {
                when {
                    folderItem -> picked(ActionPick.FolderItem(0, label))
                    action == GestureAction.JUMP_TO_PAGE ->
                        PagePicker.show(context, viewModel.state.value.model.pageCount) { index, pageLabel ->
                            picked(ActionPick.Page(index, pageLabel))
                        }
                    else -> picked(ActionPick.Action(action, label))
                }
            }
        }
        // Last, as in the add sheet's launcher group: any app's exported
        // activity, picked from the same Activities list.
        val activities = (context as? ComponentActivity)?.takeIf { lists == Lists.ALL }?.let { host ->
            val tile = AppCompatResources.getDrawable(context, ActionIcons.of(GestureAction.LAUNCH_INTENT))
                ?.let { viewModel.appCatalog().renderActionTile(it) }
            PickerRow({ tile }, context.getString(R.string.add_category_activities)) {
                ActivitiesPickerSheet.show(host, WidgetPickerIcons.of(viewModel.appCatalog())) { pick ->
                    val intent = Intent().setComponent(pick.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    picked(ActionPick.Activity(intent.toUri(Intent.URI_INTENT_SCHEME), pick.label))
                }
            }
        }
        return listOfNotNull(none) + actionRows + listOfNotNull(activities)
    }

    private val preferredShortcuts: () -> List<PickerRow> = {
        val app = preferredApp
        if (app == null) {
            emptyList()
        } else {
            viewModel.appCatalog().appShortcuts(app.packageName, app.userSerial).map { info ->
                val shortName = (info.shortLabel ?: info.longLabel ?: info.id).toString()
                val label = "${app.label}: $shortName"
                val icon = { viewModel.appCatalog().shortcutIcon(info) ?: viewModel.appCatalog().iconFor(app) }
                PickerRow(icon, label, listOf(label, shortName, app.label)) {
                    picked(ActionPick.Shortcut(app, info.id, label))
                }
            }
        }
    }

    private fun appRows(): List<PickerRow> = preferredShortcuts() +
        com.supernova.launcher.data.LabelOrder.sorted(viewModel.appsForPicking()) { it.label }.flatMap { app ->
            val key = viewModel.hiddenKey(app)
            val isOpen = key == opened
            val opens = isOpen ||
                com.supernova.launcher.data.ShortcutPublishers.key(app.userSerial, app.packageName) in publishers ||
                (lists != Lists.APPS && com.supernova.launcher.data.TaskerTasks.isTasker(app.packageName))
            val head = PickerRow(
                { viewModel.appCatalog().iconFor(app) }, app.label,
                look = if (isOpen) RowLook.OPENED else RowLook.PLAIN,
                opens = if (opens) Opening(key, isOpen) else null
            ) { pickAppOrShortcut(app) }
            if (isOpen) listOf(head) + under(app, key) else listOf(head)
        }

    // An app with shortcuts opens under its name instead of leaving: the app
    // itself, then each shortcut its long press offers (a voice mode, a
    // compose screen), each of which a gesture can run. An app with none is
    // picked at once; a tap on an open app closes it again.
    private fun pickAppOrShortcut(app: LaunchableApp) {
        val key = viewModel.hiddenKey(app)
        when {
            opened == key -> {
                opened = null
                activitiesOpened = null
                rebuildApps(null)
            }
            // Tasker opens for its tasks even with no shortcuts.
            viewModel.appCatalog().appShortcuts(app.packageName, app.userSerial).isEmpty() &&
                (lists == Lists.APPS || !com.supernova.launcher.data.TaskerTasks.isTasker(app.packageName)) ->
                picked(ActionPick.App(app))
            else -> {
                opened = key
                activitiesOpened = null
                rebuildApps(key)
            }
        }
    }

    // What an app offers must never take the picker down with it: where it
    // can't be read, the app shows without it.
    private fun under(app: LaunchableApp, key: String): List<PickerRow> = runLogged("list what an app offers") {
        appRowBuilder.under(
            app, activitiesOpen = activitiesOpened == key,
            toggleActivities = {
                activitiesOpened = if (activitiesOpened == key) null else key
                rebuildApps(key)
            },
            refresh = { rebuildApps(key) },
            pick = ::picked
        )
    }.getOrDefault(emptyList())

    private fun shortcutRows(): List<PickerRow> {
        val pm = context.packageManager
        val screens = runCatching { pm.queryIntentActivities(Intent(Intent.ACTION_CREATE_SHORTCUT), 0) }
            .getOrDefault(emptyList())
            .filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }
        val legacyRows = screens
            .map { info -> info to runCatching { info.loadLabel(pm).toString() }.getOrDefault(info.activityInfo.name) }
            .let { labelled -> com.supernova.launcher.data.LabelOrder.sorted(labelled) { (_, label) -> label } }
            .map { (info, label) ->
                val component = ComponentName(info.activityInfo.packageName, info.activityInfo.name)
                val appName = runCatching { info.activityInfo.applicationInfo.loadLabel(pm).toString() }.getOrNull()
                PickerRow({ runCatching { info.loadIcon(pm) }.getOrNull() }, label, listOfNotNull(label, appName)) {
                    picked(ActionPick.Legacy(component, label))
                }
            }
        return preferredShortcuts() + legacyRows
    }

    private class RowAdapter(private val textColor: Int, private val secondaryColor: Int) :
        RecyclerView.Adapter<RowAdapter.Holder>() {

        // A tab switch replaces every row at once.
        @SuppressLint("NotifyDataSetChanged")
        var rows: List<PickerRow> = emptyList()
            set(value) {
                field = value
                notifyDataSetChanged()
            }

        class Holder(val root: LinearLayout, val icon: ImageView, val label: TextView, val arrow: ImageView) :
            RecyclerView.ViewHolder(root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val context = parent.context
            val icon = ImageView(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
            val label = FadingTextView(context).apply {
                textSize = LABEL_SP
                setTextColor(textColor)
                maxLines = 1
            }
            val arrow = ImageView(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setImageResource(R.drawable.ic_chevron_down)
                imageTintList = android.content.res.ColorStateList.valueOf(context.getColor(R.color.textSecondary))
            }
            val root = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                // An app icon's shadow falls outside it.
                clipChildren = false
                clipToPadding = false
                minimumHeight = context.dp(ROW_MIN_HEIGHT_DP)
                val gutter = context.dp(ROW_GUTTER_DP)
                val inset = context.dp(ROW_INSET_DP)
                setPadding(gutter, inset, gutter, inset)
                context.withStyledAttributes(attrs = intArrayOf(android.R.attr.selectableItemBackground)) {
                    background = getDrawable(0)
                }
                val side = context.dp(ICON_DP)
                addView(icon, LinearLayout.LayoutParams(side, side))
                addView(
                    label,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = context.dp(LABEL_GAP_DP)
                    }
                )
                addView(arrow, LinearLayout.LayoutParams(context.dp(ARROW_DP), context.dp(ARROW_DP)))
            }
            root.layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            return Holder(root, icon, label, arrow)
        }

        override fun getItemCount(): Int = rows.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val row = rows[position]
            holder.label.text = row.label
            val bold = row.look == RowLook.OPENED || row.look == RowLook.HEADER
            holder.label.setTypeface(null, if (bold) Typeface.BOLD else Typeface.NORMAL)
            holder.label.textSize = if (row.look == RowLook.HEADER) HEADER_SP else LABEL_SP
            holder.label.setTextColor(if (row.look == RowLook.HEADER) secondaryColor else textColor)
            val context = holder.root.context
            val gutter = context.dp(ROW_GUTTER_DP)
            holder.root.setPaddingRelative(
                gutter + if (row.look == RowLook.UNDER || row.look == RowLook.HEADER) context.dp(ROW_INDENT_DP) else 0,
                holder.root.paddingTop, gutter, holder.root.paddingBottom
            )
            holder.arrow.visibility = if (row.opens == null) View.GONE else View.VISIBLE
            holder.arrow.rotation = if (row.opens?.isOpen == true) ARROW_UP_DEGREES else 0f
            holder.icon.setImageDrawable(row.icon())
            holder.root.isClickable = row.look != RowLook.HEADER
            val choice = row.look != RowLook.HEADER
            // A row's failure is noted for the crash log and the picker stays up.
            holder.root.setOnClickListener(
                if (choice) View.OnClickListener { runLogged("run a picker row") { row.onClick() } } else null
            )
        }
    }

    companion object {
        private const val LIST_HEIGHT_DP = 440
        private const val BOTTOM_PADDING_DP = 8
        private const val ROW_MIN_HEIGHT_DP = 56
        private const val ROW_GUTTER_DP = 24
        private const val ROW_INSET_DP = 6
        private const val ICON_DP = 40
        private const val LABEL_GAP_DP = 20
        private const val LABEL_SP = 16f
        private const val KEYBOARD_GAP_DP = 24
        private const val MIN_TYPING_LIST_DP = 120
        private const val TAB_COUNT = 3
        private const val APPS_TAB = 1
        private const val ROW_INDENT_DP = 32
        private const val ARROW_DP = 24
        private const val HEADER_SP = 13f
        private const val ARROW_UP_DEGREES = 180f

        @Suppress("LongParameterList")
        fun show(
            context: Context,
            viewModel: LauncherViewModel,
            title: CharSequence,
            actions: List<GestureAction>,
            preferredApp: LaunchableApp? = null,
            onPick: (ActionPick) -> Unit
        ) = ActionPickerSheet(context, viewModel, actions, Lists.ALL, preferredApp, onPick).show(title)

        // Apps alone, with icons: tapping one offers it or one of its own
        // shortcuts, as the gesture picker's Apps tab does.
        fun showApps(
            context: Context,
            viewModel: LauncherViewModel,
            title: CharSequence,
            onPick: (ActionPick) -> Unit
        ) = ActionPickerSheet(context, viewModel, emptyList(), Lists.APPS, preferredApp = null, onPick).show(title)

        // The given actions alone. Returns the sheet, so the caller can
        // tell a pick from the sheet just being closed.
        fun showActions(
            context: Context,
            viewModel: LauncherViewModel,
            title: CharSequence,
            actions: List<GestureAction>,
            onPick: (ActionPick) -> Unit
        ): android.app.Dialog =
            ActionPickerSheet(context, viewModel, actions, Lists.ACTIONS, preferredApp = null, onPick).show(title)
    }
}
