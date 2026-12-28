package com.supernova.launcher.ui.settings

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.R
import com.supernova.launcher.data.FocusProfile
import com.supernova.launcher.data.FocusProfiles
import com.supernova.launcher.ui.AppChecklist
import com.supernova.launcher.ui.FadingButton
import com.supernova.launcher.ui.FadingTextView
import com.supernova.launcher.ui.LauncherViewModel
import com.supernova.launcher.ui.Sheets
import java.util.UUID

// Bottom sheet to activate, create, edit (hidden apps + preferred home page),
// or delete Focus profiles without leaving Settings.
object FocusProfileSheet {

    private const val PAD_H_DP = 20
    private const val PAD_V_DP = 12
    private const val ROW_MIN_DP = 52
    private const val TITLE_SP = 18f
    private const val ROW_SP = 15f
    private const val SUB_SP = 13f

    fun show(context: Context, viewModel: LauncherViewModel, onChanged: () -> Unit = {}) {
        val dialog = Sheets.open(context)
        val density = context.resources.displayMetrics.density
        val padH = (PAD_H_DP * density).toInt()
        val padV = (PAD_V_DP * density).toInt()
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
        }
        val title = FadingTextView(context).apply {
            setText(R.string.focus_profiles)
            textSize = TITLE_SP
            setTextColor(context.getColor(R.color.textPrimary))
            setPadding(0, 0, 0, padV)
        }
        val listHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(context).apply { addView(listHost) }
        val addButton = FadingButton(context).apply {
            setText(R.string.focus_profile_new)
            setOnClickListener {
                openEditor(context, viewModel, existing = null) {
                    onChanged()
                    dialog.dismiss()
                    show(context, viewModel, onChanged)
                }
            }
        }
        root.addView(title)
        root.addView(
            scroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        root.addView(addButton)
        populateList(context, viewModel, listHost, density) {
            onChanged()
            dialog.dismiss()
        }
        dialog.setContentView(root)
        dialog.show()
    }

    private fun populateList(
        context: Context,
        viewModel: LauncherViewModel,
        host: LinearLayout,
        density: Float,
        onDone: () -> Unit
    ) {
        host.removeAllViews()
        val activeId = viewModel.state.value.prefs.activeFocusProfile
        host.addView(
            makeRow(
                context = context,
                density = density,
                title = context.getString(R.string.focus_profile_none),
                subtitle = if (activeId.isBlank()) context.getString(R.string.focus_profile_active) else null,
                onClick = {
                    viewModel.setActiveFocusProfile("")
                    Toast.makeText(context, R.string.focus_profile_off_toast, Toast.LENGTH_SHORT).show()
                    onDone()
                },
                onLongClick = null
            )
        )
        viewModel.focusProfiles().forEach { profile ->
            val isActive = profile.id == activeId
            val summary = formatSummary(context, profile, isActive)
            host.addView(
                makeRow(
                    context = context,
                    density = density,
                    title = profile.name,
                    subtitle = summary,
                    onClick = {
                        viewModel.setActiveFocusProfile(profile.id)
                        Toast.makeText(
                            context, context.getString(R.string.focus_profile_on_toast, profile.name),
                            Toast.LENGTH_SHORT
                        ).show()
                        onDone()
                    },
                    onLongClick = { showProfileActions(context, viewModel, profile, onDone) }
                )
            )
        }
    }

    private fun formatSummary(context: Context, profile: FocusProfile, active: Boolean): String {
        val count = profile.hiddenAppKeys.size
        val hiddenPart = context.resources.getQuantityString(R.plurals.focus_profile_hidden_count, count, count)
        val pagePart = profile.preferredPage?.let { context.getString(R.string.focus_profile_page_num, it + 1) }
        val activePart = if (active) context.getString(R.string.focus_profile_active) else null
        return listOfNotNull(activePart, hiddenPart, pagePart).joinToString(" · ")
    }

    private fun showProfileActions(
        context: Context,
        viewModel: LauncherViewModel,
        profile: FocusProfile,
        onDone: () -> Unit
    ) {
        val options = arrayOf(
            context.getString(R.string.focus_profile_edit_apps),
            context.getString(R.string.focus_profile_set_page),
            context.getString(R.string.remove)
        )
        MaterialAlertDialogBuilder(context)
            .setTitle(profile.name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> openEditor(context, viewModel, profile, onDone)
                    1 -> pickPreferredPage(context, viewModel, profile, onDone)
                    2 -> {
                        viewModel.deleteFocusProfile(profile.id)
                        onDone()
                    }
                }
            }
            .show()
    }

    private fun openEditor(
        context: Context,
        viewModel: LauncherViewModel,
        existing: FocusProfile?,
        onSaved: () -> Unit
    ) {
        val apps = viewModel.appsForPicking()
        val checked = BooleanArray(apps.size) { i ->
            existing?.hiddenAppKeys?.contains(viewModel.hiddenKey(apps[i])) == true
        }
        val initialTitle = existing?.name ?: context.getString(R.string.focus_profile_default_name)
        AppChecklist(
            context = context,
            apps = apps,
            checked = checked,
            iconFor = { viewModel.appCatalog().iconFor(it) },
            labelOf = { it.label }
        ).showRenamable(initialTitle) { ticks, typedName ->
            val name = typedName.trim().ifEmpty { initialTitle }
            val hidden = apps.indices.filter { ticks[it] }.mapTo(LinkedHashSet()) { viewModel.hiddenKey(apps[it]) }
            val saved = existing?.copy(name = name, hiddenAppKeys = hidden)
                ?: FocusProfile(id = UUID.randomUUID().toString(), name = name, hiddenAppKeys = hidden)
            if (existing == null && viewModel.focusProfiles().size >= FocusProfiles.MAX_PROFILES) {
                Toast.makeText(context, R.string.focus_profile_limit_reached, Toast.LENGTH_SHORT).show()
                return@showRenamable
            }
            viewModel.saveFocusProfile(saved)
            onSaved()
        }
    }

    private fun pickPreferredPage(
        context: Context,
        viewModel: LauncherViewModel,
        profile: FocusProfile,
        onSaved: () -> Unit
    ) {
        val pages = viewModel.state.value.model.pageCount.coerceAtLeast(1)
        val labels = arrayOf(context.getString(R.string.option_none)) +
            (1..pages).map { context.getString(R.string.focus_profile_page_num, it) }.toTypedArray()
        val current = profile.preferredPage?.let { it + 1 }?.coerceIn(0, pages) ?: 0
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.focus_profile_set_page)
            .setSingleChoiceItems(labels, current) { dialog, which ->
                val page = if (which == 0) null else which - 1
                viewModel.saveFocusProfile(profile.copy(preferredPage = page))
                dialog.dismiss()
                onSaved()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    @Suppress("LongParameterList")
    private fun makeRow(
        context: Context,
        density: Float,
        title: String,
        subtitle: String?,
        onClick: () -> Unit,
        onLongClick: (() -> Unit)?
    ): LinearLayout {
        val padV = (PAD_V_DP * density / 2f).toInt()
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (ROW_MIN_DP * density).toInt()
            setPadding(0, padV, 0, padV)
            isClickable = true
            setOnClickListener { onClick() }
            if (onLongClick != null) {
                setOnLongClickListener {
                    onLongClick()
                    true
                }
            }
            addView(
                FadingTextView(context).apply {
                    text = title
                    textSize = ROW_SP
                    setTextColor(context.getColor(R.color.textPrimary))
                }
            )
            if (!subtitle.isNullOrBlank()) {
                addView(
                    FadingTextView(context).apply {
                        text = subtitle
                        textSize = SUB_SP
                        setTextColor(context.getColor(R.color.textSecondary))
                    }
                )
            }
        }
    }
}
