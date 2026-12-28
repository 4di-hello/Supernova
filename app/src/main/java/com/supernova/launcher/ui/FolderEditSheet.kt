package com.supernova.launcher.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import com.supernova.launcher.R
import com.supernova.launcher.data.DrawerGroup
import com.supernova.launcher.data.GalleryIconCodec
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherItem
import com.supernova.launcher.databinding.SheetAppEditBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// A placed folder's Edit sheet (a launcher action's too): name, Hide label
// (folders only), icon (and Reshape, for a custom one), Swipe to open folder,
// and the swipe up and down actions. It is the app Edit sheet's layout with
// the app-only rows hidden. Name, label, icon and Reshape commit with Save,
// like the app sheet's fields; the swipe switch and actions commit at once,
// as the app sheet's swipe rows do.
object FolderEditSheet {

    @Suppress("LongParameterList")
    fun show(
        context: Context,
        scope: CoroutineScope,
        viewModel: LauncherViewModel,
        folder: LauncherItem,
        pickPhoto: PhotoPicker,
        onEditSwipe: (com.supernova.launcher.gesture.SwipeDirection, onPicked: (String?) -> Unit) -> Unit
    ) {
        val binding = SheetAppEditBinding.inflate(LayoutInflater.from(context))
        val dialog = Sheets.open(context)
        dialog.setContentView(binding.root)

        val original = IconChoice(folder.customIconPack, folder.customIconName, folder.iconBase64, folder.iconRaw)
        val icon = original.copy()

        binding.editTitle.text = context.shownFolderName(folder.label)
        binding.editLabel.setText(folder.label)
        hideAppRows(binding)
        bindIconRows(scope, viewModel, binding, icon, pickPhoto, folderApps(viewModel, folder))
        val isFolder = folder.itemType == ItemType.FOLDER
        if (isFolder) {
            bindHideLabel(binding, folder.hideLabel)
            bindFolderLocked(binding, folder.locked)
        }
        bindFolderSwipes(context, viewModel, binding, folder, isFolder, onEditSwipe)

        binding.cancelButton.setOnClickListener { dialog.dismiss() }
        binding.saveButton.setOnClickListener {
            saveFolderEdits(viewModel, binding, folder, isFolder, original, icon)
            dialog.dismiss()
        }
        dialog.show()
    }

    @Suppress("LongParameterList")
    private fun bindFolderSwipes(
        context: Context,
        viewModel: LauncherViewModel,
        binding: SheetAppEditBinding,
        folder: LauncherItem,
        isFolder: Boolean,
        onEditSwipe: (com.supernova.launcher.gesture.SwipeDirection, onPicked: (String?) -> Unit) -> Unit
    ) {
        val live = viewModel.state.value.model.items.firstOrNull { it.id == folder.id } ?: folder
        var swipeToOpen = live.swipeToOpen
        val labels = mutableMapOf(
            com.supernova.launcher.gesture.SwipeDirection.UP to live.swipeLabel,
            com.supernova.launcher.gesture.SwipeDirection.DOWN to live.swipeLabelDown,
            com.supernova.launcher.gesture.SwipeDirection.LEFT to live.swipeLabelLeft,
            com.supernova.launcher.gesture.SwipeDirection.RIGHT to live.swipeLabelRight
        )
        val rows = mapOf(
            com.supernova.launcher.gesture.SwipeDirection.UP to (binding.swipeUpRow to binding.swipeUpValue),
            com.supernova.launcher.gesture.SwipeDirection.DOWN to (binding.swipeDownRow to binding.swipeDownValue),
            com.supernova.launcher.gesture.SwipeDirection.LEFT to (binding.swipeLeftRow to binding.swipeLeftValue),
            com.supernova.launcher.gesture.SwipeDirection.RIGHT to (binding.swipeRightRow to binding.swipeRightValue)
        )
        fun renderSwipes() {
            val none = context.getString(R.string.swipe_none)
            rows.forEach { (dir, pair) ->
                val isOpenUp = dir == com.supernova.launcher.gesture.SwipeDirection.UP && swipeToOpen
                pair.second.text = if (isOpenUp) context.getString(R.string.open_folder) else labels[dir] ?: none
                if (dir == com.supernova.launcher.gesture.SwipeDirection.UP) {
                    pair.first.isEnabled = !swipeToOpen
                    pair.first.alpha = if (swipeToOpen) DISABLED_ALPHA else 1f
                }
            }
        }
        val swipeRows = if (viewModel.state.value.prefs.desktopLocked) View.GONE else View.VISIBLE
        binding.swipeToOpenRow.visibility = if (isFolder) swipeRows else View.GONE
        rows.values.forEach { (row, _) -> row.visibility = swipeRows }
        binding.swipeToOpenSwitch.isChecked = swipeToOpen
        renderSwipes()
        binding.swipeToOpenRow.setOnClickListener { binding.swipeToOpenSwitch.toggle() }
        binding.swipeToOpenSwitch.setOnCheckedChangeListener { _, checked ->
            swipeToOpen = checked
            viewModel.setFolderSwipeToOpen(folder.id, checked)
            renderSwipes()
        }
        rows.forEach { (dir, pair) ->
            pair.first.setOnClickListener {
                onEditSwipe(dir) { picked ->
                    labels[dir] = picked
                    renderSwipes()
                }
            }
        }
    }

    @Suppress("LongParameterList")
    private fun saveFolderEdits(
        viewModel: LauncherViewModel,
        binding: SheetAppEditBinding,
        folder: LauncherItem,
        isFolder: Boolean,
        original: IconChoice,
        icon: IconChoice
    ) {
        val typed = binding.editLabel.text?.toString().orEmpty().trim()
        if (typed != folder.label) {
            if (isFolder) viewModel.renameFolder(folder.id, typed) else viewModel.renameShortcut(folder.id, typed)
        }
        val hideLabel = binding.hideLabelSwitch.isChecked
        if (isFolder && hideLabel != folder.hideLabel) viewModel.setFolderHideLabel(folder.id, hideLabel)
        val locked = binding.folderLockedSwitch.isChecked
        if (isFolder && locked != folder.locked) {
            if (locked) {
                viewModel.setFolderLocked(folder.id, true)
            } else {
                val context = binding.root.context
                com.supernova.launcher.security.BiometricGate.authenticate(
                    context = context,
                    title = context.shownFolderName(folder.label),
                    subtitle = context.getString(R.string.biometric_folder_subtitle),
                    scopeKey = "folder:${folder.id}",
                    required = true
                ) { viewModel.setFolderLocked(folder.id, false) }
            }
        }
        if (icon.pack != original.pack || icon.name != original.name || icon.photo != original.photo) {
            if (icon.photo != null) {
                viewModel.setFolderIcon(folder.id, null, null, icon.photo)
            } else {
                viewModel.setFolderIcon(folder.id, icon.pack, icon.name)
            }
        }
        if (icon.savedRaw != original.raw) viewModel.setFolderIconRaw(folder.id, icon.savedRaw)
    }

    // A drawer folder's name and icon, opened from its Drawer groups page,
    // which has its Hide label. The same rows as a placed folder's. Its apps
    // have no home screen icon to swipe.
    fun showDrawerFolder(
        context: Context,
        scope: CoroutineScope,
        viewModel: LauncherViewModel,
        group: DrawerGroup,
        pickPhoto: PhotoPicker
    ) {
        val binding = SheetAppEditBinding.inflate(LayoutInflater.from(context))
        val dialog = Sheets.open(context)
        dialog.setContentView(binding.root)

        val icon = IconChoice(group.iconPack, group.iconName, group.iconBase64, group.iconRaw)
        val original = icon.copy()
        binding.editTitle.text = group.name
        binding.editLabel.setText(group.name)
        hideAppRows(binding)
        binding.swipeToOpenRow.visibility = View.GONE
        binding.swipeUpRow.visibility = View.GONE
        binding.swipeDownRow.visibility = View.GONE
        binding.swipeLeftRow.visibility = View.GONE
        binding.swipeRightRow.visibility = View.GONE
        bindIconRows(scope, viewModel, binding, icon, pickPhoto, viewModel.appsInGroup(group))

        binding.cancelButton.setOnClickListener { dialog.dismiss() }
        binding.saveButton.setOnClickListener {
            val typed = binding.editLabel.text?.toString().orEmpty().trim()
            if (typed.isNotEmpty()) viewModel.renameGroup(group, typed)
            if (icon.copy(raw = icon.savedRaw) != original) {
                viewModel.setGroupIcon(
                    group.id,
                    group.copy(
                        iconPack = icon.pack, iconName = icon.name, iconBase64 = icon.photo, iconRaw = icon.savedRaw
                    )
                )
            }
            dialog.dismiss()
        }

        dialog.show()
    }

    // What the icon rows hold until Save.
    private data class IconChoice(var pack: String?, var name: String?, var photo: String?, var raw: Boolean) {
        val isCustom: Boolean get() = photo != null || name != null

        // Back on the default icon, a later custom one starts reshaped.
        val savedRaw: Boolean get() = raw && isCustom
    }

    // A placed folder's; the whole row toggles it, as in the app sheet.
    private fun bindHideLabel(binding: SheetAppEditBinding, hidden: Boolean) {
        binding.hideLabelRow.visibility = View.VISIBLE
        binding.hideLabelSwitch.isChecked = hidden
        binding.hideLabelRow.setOnClickListener { binding.hideLabelSwitch.toggle() }
    }

    private fun bindFolderLocked(binding: SheetAppEditBinding, locked: Boolean) {
        binding.folderLockedRow.visibility = View.VISIBLE
        binding.folderLockedSwitch.isChecked = locked
        binding.folderLockedRow.setOnClickListener { binding.folderLockedSwitch.toggle() }
    }

    // A folder's sheet keeps its name, icon and swipe rows, and a placed one
    // gets Hide label back (bindHideLabel); the preview, style and shape are
    // an app's.
    private fun hideAppRows(binding: SheetAppEditBinding) {
        binding.previewCard.visibility = View.GONE
        binding.hideLabelRow.visibility = View.GONE
        binding.folderLockedRow.visibility = View.GONE
        binding.shapeRow.visibility = View.GONE
        binding.variantRow.visibility = View.GONE
        binding.resetButton.visibility = View.GONE
    }

    // The sheet's parts plus the folder's apps; the apps lead the picker.
    @Suppress("LongParameterList")
    private fun bindIconRows(
        scope: CoroutineScope,
        viewModel: LauncherViewModel,
        binding: SheetAppEditBinding,
        icon: IconChoice,
        pickPhoto: PhotoPicker,
        // The folder's apps, whose icons lead the picker's grids (#255).
        apps: List<LaunchableApp>
    ) {
        val context = binding.root.context
        fun renderIcon() {
            binding.iconValue.text = icon.photo?.let { context.getString(R.string.icon_photo) }
                ?: icon.name?.let { IconPickerSheet.pickLabel(viewModel, icon.pack, it) }
                ?: context.getString(R.string.option_default)
            // The default icon is the folder's own preview: nothing to fit.
            binding.reshapeRow.visibility = if (icon.isCustom) View.VISIBLE else View.GONE
        }
        renderIcon()
        binding.reshapeSwitch.isChecked = !icon.raw
        binding.reshapeRow.setOnClickListener { binding.reshapeSwitch.toggle() }
        binding.reshapeSwitch.setOnCheckedChangeListener { _, checked -> icon.raw = !checked }

        // One row for the icon: Default, an app's icon, a photo or an icon pack.
        val onPhoto = { fromFiles: Boolean ->
            pickPhoto(fromFiles) { uri ->
                if (uri == null) return@pickPhoto
                scope.launch {
                    val encoded = withContext(Dispatchers.IO) {
                        GalleryIconCodec.encode(context.applicationContext, uri, folder = true)
                    }
                    if (encoded == null) {
                        Toast.makeText(context, R.string.photo_load_failed, Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    icon.photo = encoded
                    icon.pack = null
                    icon.name = null
                    renderIcon()
                }
            }
        }
        binding.iconRow.setOnClickListener {
            IconPickerSheet.show(context, scope, viewModel, onPickPhoto = onPhoto, folderApps = apps) { pack, name ->
                icon.pack = pack
                icon.name = name
                // A pack icon (or a reset to default) replaces any photo.
                icon.photo = null
                renderIcon()
            }
        }
    }

    // A home or dock folder's apps in its own order; shortcuts and a
    // launcher action have no app icon to offer.
    private fun folderApps(viewModel: LauncherViewModel, folder: LauncherItem): List<LaunchableApp> {
        if (folder.itemType != ItemType.FOLDER) return emptyList()
        val apps = viewModel.state.value.apps
        return viewModel.folderMembers(folder.id)
            .filter { it.itemType == ItemType.APP }
            .mapNotNull { item ->
                apps.firstOrNull {
                    it.packageName == item.packageName && it.className == item.className &&
                        it.userSerial == item.userSerial
                }
            }
    }

    private const val DISABLED_ALPHA = 0.5f
}
