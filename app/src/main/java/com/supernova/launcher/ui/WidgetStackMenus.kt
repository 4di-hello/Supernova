package com.supernova.launcher.ui

import android.content.Context
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.R
import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.widget.WidgetStacks

// Widget stack actions for a workspace widget's long-press popup menu: cycle to
// the next stacked widget, stack another widget onto this slot, pick an active
// schedule window, or unstack.
internal object WidgetStackMenus {

    private val SCHEDULE_PRESETS = listOf(
        null to R.string.mode_off,
        "06:00-12:00" to R.string.widget_schedule_morning,
        "09:00-17:00" to R.string.widget_schedule_work,
        "18:00-23:00" to R.string.widget_schedule_evening,
        "22:00-06:00" to R.string.widget_schedule_night
    )

    @Suppress("LongParameterList")
    fun addRows(
        context: Context,
        menu: SupernovaPopupMenu,
        item: LauncherItem,
        locked: Boolean,
        viewModel: LauncherViewModel,
        labelOf: (LauncherItem) -> String,
        onCycled: () -> Unit
    ) {
        val allItems = viewModel.state.value.model.items
        val members = item.stackId?.let { WidgetStacks.membersOf(allItems, it) }.orEmpty()
        if (members.size > 1) {
            val pos = (members.indexOfFirst { it.id == item.id }.coerceAtLeast(0)) + 1
            menu.addRow(
                context.getString(R.string.widget_stack_next, pos, members.size),
                R.drawable.ic_menu_to_front
            ) {
                viewModel.cycleWidgetStack(item)
                onCycled()
            }
        }
        if (locked) return
        if (members.size > 1) {
            menu.addRow(context.getString(R.string.widget_stack_schedule), R.drawable.ic_menu_edit) {
                showSchedulePicker(context, item, viewModel)
            }
            menu.addRow(context.getString(R.string.widget_stack_unstack), R.drawable.ic_menu_to_back) {
                viewModel.unstackWidget(item.id)
            }
        }
        val candidates = stackCandidates(allItems, item, members.size)
        if (candidates.isNotEmpty()) {
            menu.addRow(context.getString(R.string.widget_stack_add), R.drawable.ic_menu_widgets) {
                showStackPicker(context, item, candidates, viewModel, labelOf)
            }
        }
    }

    private fun stackCandidates(
        items: List<LauncherItem>,
        host: LauncherItem,
        currentSize: Int
    ): List<LauncherItem> {
        if (currentSize >= WidgetStacks.MAX_STACK_MEMBERS) return emptyList()
        return items.filter { item ->
            val isWidget = item.container == ContainerType.WORKSPACE && item.itemType == ItemType.WIDGET
            val different = item.id != host.id && (host.stackId == null || item.stackId != host.stackId)
            isWidget && different
        }
    }

    private fun showStackPicker(
        context: Context,
        host: LauncherItem,
        candidates: List<LauncherItem>,
        viewModel: LauncherViewModel,
        labelOf: (LauncherItem) -> String
    ) {
        val labels = candidates.map(labelOf).toTypedArray()
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.widget_stack_add)
            .setItems(labels) { _, which ->
                viewModel.stackWidgets(host.id, candidates[which].id)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showSchedulePicker(
        context: Context,
        item: LauncherItem,
        viewModel: LauncherViewModel
    ) {
        val labels = SCHEDULE_PRESETS.map { context.getString(it.second) }.toTypedArray()
        val current = SCHEDULE_PRESETS.indexOfFirst { it.first == item.stackSchedule }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.widget_stack_schedule)
            .setSingleChoiceItems(labels, current) { dialog, which ->
                viewModel.setWidgetStackSchedule(item.id, SCHEDULE_PRESETS[which].first)
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
