package com.supernova.launcher.data

// A restored layout kept to what the launcher can show. A backup file can say
// anything: a page count of a million, an icon on page 999999 (the pager
// makes a page for every item), a label of a megabyte. Each is cut back to
// the launcher's own limits before anything is written.
object ImportLimits {

    const val MAX_ITEMS = 10_000
    const val MAX_FEED_CARDS = 200
    const val MAX_LABEL = 500
    const val MAX_STACK_TEXT = 64

    fun bounded(model: LauncherModel): LauncherModel {
        val maxPages = LauncherRepository.MAX_PAGES
        val kept = model.items
            .filter { it.container != ContainerType.WORKSPACE || it.page in 0 until maxPages }
            .take(MAX_ITEMS)
        val items = withoutMembersOfCut(kept, model.items)
            .map(::bounded)
        val pageCount = model.pageCount.coerceIn(1, maxPages)
        val bounded = model.copy(
            items = items,
            appOverrides = model.appOverrides.mapValues { (_, override) -> bounded(override) },
            focusProfiles = FocusProfiles.bounded(model.focusProfiles),
            pageCount = pageCount,
            defaultPage = model.defaultPage.coerceIn(0, pageCount - 1),
            feedCards = model.feedCards.take(MAX_FEED_CARDS)
        )
        return if (bounded == model) model else bounded
    }

    // The texts of an item that every page draw or stack lookup walks: its
    // label, and a widget stack's id and time window.
    private fun bounded(item: LauncherItem): LauncherItem {
        val tooLong = item.label.length > MAX_LABEL ||
            (item.stackId?.length ?: 0) > MAX_STACK_TEXT ||
            (item.stackSchedule?.length ?: 0) > MAX_STACK_TEXT
        return if (!tooLong) {
            item
        } else {
            item.copy(
                label = item.label.take(MAX_LABEL),
                stackId = item.stackId?.take(MAX_STACK_TEXT),
                stackSchedule = item.stackSchedule?.take(MAX_STACK_TEXT)
            )
        }
    }

    // The two texts of an app's edit that are matched or drawn on every
    // search and every drawer row.
    private fun bounded(override: AppOverride): AppOverride = override.copy(
        customLabel = override.customLabel?.take(MAX_LABEL),
        searchTags = override.searchTags?.take(AppOverride.MAX_SEARCH_TAG_CHARS)
    )

    // What sat in a folder that was cut goes with it, and so on down nested
    // folders: kept, it would be stored and counted but never shown.
    private fun withoutMembersOfCut(kept: List<LauncherItem>, all: List<LauncherItem>): List<LauncherItem> {
        if (kept.size == all.size) return kept
        val keptIds = kept.mapTo(HashSet()) { it.id }
        val cut = all.filter { it.id !in keptIds }.mapTo(HashSet()) { it.id }
        var out = kept
        while (true) {
            val (orphans, rest) = out.partition { it.container == ContainerType.FOLDER && it.folderId in cut }
            if (orphans.isEmpty()) return out
            orphans.mapTo(cut) { it.id }
            out = rest
        }
    }
}
