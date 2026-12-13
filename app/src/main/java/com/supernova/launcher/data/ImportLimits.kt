package com.supernova.launcher.data

// A restored layout kept to what the launcher can show. A backup file can say
// anything: a page count of a million, an icon on page 999999 (the pager
// makes a page for every item), a label of a megabyte. Each is cut back to
// the launcher's own limits before anything is written.
object ImportLimits {

    const val MAX_ITEMS = 10_000
    const val MAX_FEED_CARDS = 200
    const val MAX_LABEL = 500

    fun bounded(model: LauncherModel): LauncherModel {
        val maxPages = LauncherRepository.MAX_PAGES
        val items = model.items
            .filter { it.container != ContainerType.WORKSPACE || it.page in 0 until maxPages }
            .take(MAX_ITEMS)
            .map { item -> if (item.label.length > MAX_LABEL) item.copy(label = item.label.take(MAX_LABEL)) else item }
        val pageCount = model.pageCount.coerceIn(1, maxPages)
        val bounded = model.copy(
            items = items,
            pageCount = pageCount,
            defaultPage = model.defaultPage.coerceIn(0, pageCount - 1),
            feedCards = model.feedCards.take(MAX_FEED_CARDS)
        )
        return if (bounded == model) model else bounded
    }
}
