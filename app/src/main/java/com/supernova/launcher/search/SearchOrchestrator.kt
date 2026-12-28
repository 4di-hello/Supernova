package com.supernova.launcher.search

import com.supernova.launcher.runLogged
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Two-tier fan-out for the global search overlay. The immediate tier (apps,
// calculator, web fallback) runs synchronously for completion and Enter.
// The drawer uses onPreview for these and paints the list just once, when
// all providers have answered. The overlay paints both passes. The async tier
// (shortcuts, contacts - binder and content-provider backed) runs in a
// cancel-and-restart coroutine and re-delivers the merged list. A new query
// cancels the previous async pass; a stale pass that already finished is
// dropped by the generation check on the main dispatcher.
class SearchOrchestrator(
    private val immediateProviders: List<SearchProvider>,
    private val asyncProviders: List<SearchProvider>,
    private val scope: CoroutineScope,
    private val backgroundDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
    // Per-provider enable flags, keyed by SearchProvider.id; the controller
    // backs this with the search prefs.
    private val isEnabled: (String) -> Boolean = { true }
) {

    private var asyncJob: Job? = null
    private var generation = 0
    private var shortcuts: List<SearchResult.Shortcut> = emptyList()

    // Must be called from the main thread (the generation guard relies on
    // callbacks and searches sharing the main dispatcher).
    fun search(
        query: String,
        onPreview: ((List<SearchResult>) -> Unit)? = null,
        onResults: (List<SearchResult>) -> Unit
    ) {
        asyncJob?.cancel()
        generation++
        val startedGeneration = generation

        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            shortcuts = emptyList()
            onResults(emptyList())
            return
        }

        val immediate = collect(immediateProviders, trimmed)
        val active = asyncProviders.filter { isEnabled(it.id) }
        // Keep matching rows attached while the next lookup runs. Otherwise
        // every keystroke removes the whole section for one or more frames.
        if (active.none { it.id == ShortcutSearchProvider.ID }) shortcuts = emptyList()
        val retained = ShortcutSearchProvider.matching(shortcuts, trimmed, immediate)
        val first = if (active.isEmpty()) onResults else onPreview ?: onResults
        first(sectioned(immediate + retained))
        if (active.isEmpty()) return
        asyncJob = scope.launch(backgroundDispatcher) {
            val async = active.flatMap { provider ->
                runLogged("search provider") { provider.search(trimmed) }.getOrDefault(emptyList())
            }
            ensureActive()
            withContext(mainDispatcher) {
                if (generation == startedGeneration) {
                    shortcuts = async.filterIsInstance<SearchResult.Shortcut>()
                    // A batched list needs its single delivery even if the
                    // preview was already correct or no shortcut matched.
                    if (onPreview != null || async != retained) onResults(sectioned(immediate + async))
                }
            }
        }
    }

    fun cancel() {
        asyncJob?.cancel()
        asyncJob = null
        shortcuts = emptyList()
        // Orphans any async pass already past its ensureActive check.
        generation++
    }

    private fun collect(providers: List<SearchProvider>, query: String): List<SearchResult> =
        providers.filter { isEnabled(it.id) }.flatMap { provider ->
            runLogged("search provider") { provider.search(query) }.getOrDefault(emptyList())
        }

    // Stable sort groups results into display sections regardless of which
    // tier produced them, keeping each provider's own ordering within a group.
    private fun sectioned(results: List<SearchResult>): List<SearchResult> =
        results.sortedBy(::sectionRank)

    private fun sectionRank(result: SearchResult): Int = SECTION_ORDER.indexOf(result::class)

    private companion object {
        // The display sections, top to bottom.
        val SECTION_ORDER = listOf(
            SearchResult.Calculation::class,
            SearchResult.App::class,
            SearchResult.Card::class,
            SearchResult.Folder::class,
            SearchResult.Shortcut::class,
            SearchResult.Contact::class,
            SearchResult.Setting::class,
            SearchResult.SystemSetting::class,
            SearchResult.Web::class,
            SearchResult.ProviderChips::class
        )
    }
}
