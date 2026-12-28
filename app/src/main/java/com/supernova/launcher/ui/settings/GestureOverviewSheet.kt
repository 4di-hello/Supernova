package com.supernova.launcher.ui.settings

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.withStyledAttributes
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.R
import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.LabelOrder
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherModel
import com.supernova.launcher.gesture.GestureTargets
import com.supernova.launcher.gesture.IconSwipe
import com.supernova.launcher.gesture.SwipeDirection
import com.supernova.launcher.ui.FadingButton
import com.supernova.launcher.ui.FadingTextView
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.Sheets
import com.supernova.launcher.ui.dp

// Bottom sheet listing every home-screen gesture that does something, then
// every configured 4-way icon, folder, dock, and app-wide default swipe, so
// power users can inspect, try, and change or clear bindings in one place.
object GestureOverviewSheet {

    data class Entry(
        val title: String,
        val subtitle: String,
        // An icon swipe's direction; null for a home-screen gesture.
        val direction: SwipeDirection? = null,
        // A home-screen gesture, which a tap edits instead of clearing.
        val gesture: com.supernova.launcher.gesture.Gesture? = null,
        val itemId: String? = null,
        val appKey: String? = null,
        // What it runs, as stored, and for which profile.
        val target: String? = null,
        val userSerial: Long = 0L
    )

    // The words around an entry, which the caller resolves from resources so
    // the builder stays pure Kotlin and testable on the JVM.
    class Words(
        val dock: String,
        val folder: String,
        val page: (Int) -> String,
        val appDefault: String,
        // A swipe stored without its label (older layouts).
        val unnamed: String
    )

    // By name, then direction.
    fun entries(model: LauncherModel, apps: List<LaunchableApp>, words: Words): List<Entry> {
        val appsByKey = apps.associateBy { "${it.userSerial}/${it.packageName}/${it.className}" }
        val out = ArrayList<Entry>()
        collectItemEntries(model, words, out)
        collectAppDefaultEntries(model, appsByKey, words, out)
        return out.sortedWith(LabelOrder.by { it.title })
    }

    private fun collectItemEntries(model: LauncherModel, words: Words, out: MutableList<Entry>) {
        model.items.forEach { item ->
            val containerTag = when (item.container) {
                ContainerType.DOCK -> words.dock
                ContainerType.FOLDER -> words.folder
                ContainerType.WORKSPACE -> words.page(item.page + 1)
            }
            SwipeDirection.entries.forEach { direction ->
                val bound = IconSwipe.ownSwipe(item, direction) ?: return@forEach
                val name = item.label.ifBlank { item.packageName ?: item.id }
                val actionLabel = bound.label?.ifBlank { null } ?: words.unnamed
                out += Entry(
                    title = "$name · ${ARROWS[direction]} $actionLabel",
                    subtitle = containerTag,
                    direction = direction,
                    itemId = item.id,
                    target = bound.action,
                    userSerial = item.userSerial
                )
            }
        }
    }

    private fun collectAppDefaultEntries(
        model: LauncherModel,
        appsByKey: Map<String, LaunchableApp>,
        words: Words,
        out: MutableList<Entry>
    ) {
        model.appOverrides.forEach { (key, override) ->
            SwipeDirection.entries.forEach { direction ->
                val bound = IconSwipe.appDefaultSwipe(override, direction) ?: return@forEach
                val appLabel = override.customLabel ?: appsByKey[key]?.label ?: key
                val actionLabel = bound.label?.ifBlank { null } ?: words.unnamed
                out += Entry(
                    title = "$appLabel · ${ARROWS[direction]} $actionLabel",
                    subtitle = words.appDefault,
                    direction = direction,
                    appKey = key,
                    target = bound.action,
                    userSerial = key.substringBefore('/').toLongOrNull() ?: 0L
                )
            }
        }
    }

    fun count(model: LauncherModel): Int {
        val itemCount = model.items.sumOf { item ->
            SwipeDirection.entries.count { IconSwipe.ownSwipe(item, it) != null }
        }
        val appCount = model.appOverrides.values.sumOf { override ->
            SwipeDirection.entries.count { IconSwipe.appDefaultSwipe(override, it) != null }
        }
        return itemCount + appCount
    }

    private val ARROWS = mapOf(
        SwipeDirection.UP to "↑", SwipeDirection.DOWN to "↓", SwipeDirection.LEFT to "←", SwipeDirection.RIGHT to "→"
    )

    // editGesture: opens a home-screen gesture's picker, as its own settings row does.
    fun show(
        context: Context,
        viewModel: LauncherViewModel,
        editGesture: (com.supernova.launcher.gesture.Gesture) -> Unit
    ) {
        val sheet = Sheets.open(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, context.dp(BOTTOM_PADDING_DP))
        }
        LayoutInflater.from(context).inflate(R.layout.sheet_handle, root, true)
        val heading = LayoutInflater.from(context).inflate(R.layout.sheet_title, root, false) as TextView
        heading.setText(R.string.gesture_overview_title)
        root.addView(heading)
        val hint = makeHint(context).also(root::addView)
        val currentEntries = HomeGestureEntries.overview(context, viewModel).toMutableList()
        val emptyView = makeEmptyView(context)
        val clearAllBtn = FadingButton(context, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            setText(R.string.icon_swipes_clear_all)
        }
        lateinit var adapter: RowAdapter
        fun syncVisibility() {
            val hasAny = currentEntries.isNotEmpty()
            emptyView.visibility = if (hasAny) View.GONE else View.VISIBLE
            hint.visibility = if (hasAny) View.VISIBLE else View.GONE
            clearAllBtn.visibility = if (currentEntries.any { it.gesture == null }) View.VISIBLE else View.GONE
        }
        adapter = rowAdapter(context, viewModel, currentEntries) { entry ->
            entry.gesture?.let { gesture ->
                sheet.dismiss()
                editGesture(gesture)
                return@rowAdapter
            }
            clearEntry(viewModel, entry)
            currentEntries.remove(entry)
            adapter.submit(currentEntries)
            syncVisibility()
            Toast.makeText(context, R.string.icon_swipes_cleared, Toast.LENGTH_SHORT).show()
        }
        adapter.submit(currentEntries)
        root.addView(emptyView)
        root.addView(
            RecyclerView(context).apply {
                layoutManager = LinearLayoutManager(context)
                this.adapter = adapter
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(LIST_HEIGHT_DP))
        )
        clearAllBtn.setOnClickListener { confirmClearAll(context, viewModel, sheet) }
        root.addView(clearAllBtn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.END
            marginEnd = context.dp(GUTTER_DP)
        })
        syncVisibility()
        sheet.setContentView(root)
        sheet.show()
    }

    // The list's rows: each knows whether its target is gone, and can try it.
    private fun rowAdapter(
        context: Context,
        viewModel: LauncherViewModel,
        entries: List<Entry>,
        onClear: (Entry) -> Unit
    ): RowAdapter {
        val checks = GestureTargetChecks(context, viewModel)
        // What each entry points at, and whether it still is there, worked
        // out once as the sheet opens.
        val targets = entries.associateWith { entry ->
            entry.target?.let { GestureTargets.parse(it, entry.userSerial) }
        }
        val health = targets.mapValues { (_, target) ->
            target?.let { GestureTargets.health(it, checks) } ?: GestureTargets.Health.OK
        }
        return RowAdapter(
            context,
            broken = { health[it] == GestureTargets.Health.BROKEN },
            canTry = { entry -> targets[entry]?.let(checks::canTry) == true },
            onTry = { entry ->
                val started = targets[entry]?.let(checks::tryOut) == true
                if (!started) Toast.makeText(context, R.string.gesture_try_failed, Toast.LENGTH_SHORT).show()
            },
            onClick = onClear
        )
    }

    private fun clearEntry(viewModel: LauncherViewModel, entry: Entry) {
        val direction = entry.direction ?: return
        if (entry.itemId != null) {
            viewModel.setSwipeAction(entry.itemId, direction, null, null)
        } else if (entry.appKey != null) {
            viewModel.setAppDefaultSwipe(entry.appKey, direction, null, null)
        }
    }

    private fun confirmClearAll(context: Context, viewModel: LauncherViewModel, sheet: android.app.Dialog) {
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.icon_swipes_clear_all)
            .setMessage(R.string.icon_swipes_clear_all_confirm)
            .setPositiveButton(R.string.icon_swipes_clear_all) { _, _ ->
                viewModel.clearAllIconSwipes()
                sheet.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun makeHint(context: Context): TextView = FadingTextView(context).apply {
        setText(R.string.gesture_overview_hint)
        setTextColor(context.getColor(R.color.textSecondary))
        textSize = SUBTITLE_SP
        setPadding(context.dp(GUTTER_DP), 0, context.dp(GUTTER_DP), context.dp(GAP_DP))
    }

    private fun makeEmptyView(context: Context): TextView = FadingTextView(context).apply {
        setText(R.string.icon_swipes_overview_empty)
        setTextColor(context.getColor(R.color.textSecondary))
        textSize = TITLE_SP
        gravity = Gravity.CENTER
        setPadding(context.dp(GUTTER_DP), context.dp(EMPTY_PAD_DP), context.dp(GUTTER_DP), context.dp(EMPTY_PAD_DP))
    }

    private class RowAdapter(
        private val context: Context,
        private val broken: (Entry) -> Boolean,
        private val canTry: (Entry) -> Boolean,
        private val onTry: (Entry) -> Unit,
        private val onClick: (Entry) -> Unit
    ) : RecyclerView.Adapter<RowAdapter.Holder>() {

        private var items: List<Entry> = emptyList()

        @SuppressLint("NotifyDataSetChanged")
        fun submit(next: List<Entry>) {
            items = next.toList()
            notifyDataSetChanged()
        }

        class Holder(val root: LinearLayout, val title: TextView, val subtitle: TextView, val tryOut: Button) :
            RecyclerView.ViewHolder(root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val title = FadingTextView(context).apply {
                textSize = TITLE_SP
                setTextColor(context.getColor(R.color.textPrimary))
            }
            val subtitle = FadingTextView(context).apply {
                textSize = SUBTITLE_SP
                setTextColor(context.getColor(R.color.textSecondary))
            }
            val texts = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                addView(title)
                addView(subtitle)
            }
            val tryOut = FadingButton(context, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
                setText(R.string.gesture_try)
            }
            val root = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                minimumHeight = context.dp(ROW_MIN_HEIGHT_DP)
                gravity = Gravity.CENTER_VERTICAL
                val gutter = context.dp(GUTTER_DP)
                val vPad = context.dp(ROW_VPAD_DP)
                setPadding(gutter, vPad, gutter, vPad)
                context.withStyledAttributes(attrs = intArrayOf(android.R.attr.selectableItemBackground)) {
                    background = getDrawable(0)
                }
                addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(tryOut)
            }
            root.layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            return Holder(root, title, subtitle, tryOut)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val entry = items[position]
            holder.title.text = entry.title
            val gone = broken(entry)
            val missing = context.getString(R.string.gesture_target_missing)
            holder.subtitle.text = if (gone) "$missing · ${entry.subtitle}" else entry.subtitle
            holder.subtitle.setTextColor(context.getColor(if (gone) R.color.accentRed else R.color.textSecondary))
            holder.tryOut.visibility = if (canTry(entry)) View.VISIBLE else View.GONE
            holder.tryOut.setOnClickListener { onTry(entry) }
            holder.root.setOnClickListener { onClick(entry) }
        }
    }

    private const val LIST_HEIGHT_DP = 360
    private const val BOTTOM_PADDING_DP = 12
    private const val GUTTER_DP = 24
    private const val GAP_DP = 8
    private const val EMPTY_PAD_DP = 32
    private const val ROW_MIN_HEIGHT_DP = 56
    private const val ROW_VPAD_DP = 8
    private const val TITLE_SP = 15f
    private const val SUBTITLE_SP = 13f
}
