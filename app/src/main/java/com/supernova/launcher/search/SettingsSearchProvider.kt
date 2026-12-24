package com.supernova.launcher.search

import android.content.Context
import android.content.Intent
import com.supernova.launcher.SettingsActivity
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.runLogged
import com.supernova.launcher.ui.settings.SettingsSearchIndex

// Supernova's own settings as search results, found as Settings' own search
// finds them (SettingsSearchIndex), from two letters on: one letter matches
// half the catalogue. The index is built on the first such query, off the
// main thread with the rest of the async tier, and kept. A row a setting
// hides now isn't offered: the tap would land on nothing to see.
class SettingsSearchProvider(
    index: () -> SettingsSearchIndex,
    private val prefs: () -> LauncherPrefs
) : SearchProvider {

    override val id: String = ID

    private val index by lazy(index)

    override fun search(query: String): List<SearchResult> {
        if (query.trim().length < MIN_QUERY) return emptyList()
        val current = prefs()
        // Every hit first: the rows hidden right now go before the cut, so
        // they can't crowd out the ones that show.
        return index.search(query, current)
            .filter { it.entry.hiddenBy(current) == null }
            .distinctBy { it.entry.sectionTitleRes to it.entry.itemTitleRes }
            .take(MAX_RESULTS)
            .map { hit ->
                SearchResult.Setting(
                    sectionTitleRes = hit.entry.sectionTitleRes,
                    titleRes = hit.entry.itemTitleRes,
                    label = hit.entry.itemLabel,
                    section = hit.entry.sectionLabel
                )
            }
    }

    companion object {
        const val ID = "settings"
        const val MIN_QUERY = 2
        const val MAX_RESULTS = 3

        // Settings, on the row found, flashed as Settings' own search does.
        fun open(context: Context, setting: SearchResult.Setting) {
            runLogged("open setting") {
                context.startActivity(
                    Intent(context, SettingsActivity::class.java)
                        .putExtra(SettingsActivity.EXTRA_SECTION_TITLE_RES, setting.sectionTitleRes)
                        .putExtra(SettingsActivity.EXTRA_HIGHLIGHT_TITLE_RES, setting.titleRes)
                )
            }
        }
    }
}
