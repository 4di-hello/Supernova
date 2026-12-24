package com.supernova.launcher.search

import com.supernova.launcher.data.LaunchableApp

// Matches the drawer's visible apps with the same AppMatcher rules the
// drawer filter uses. Suppliers keep it decoupled from the ViewModel class:
// both are cheap snapshot reads.
class AppSearchProvider(
    private val apps: () -> List<LaunchableApp>,
    private val launchCounts: () -> Map<String, Int> = { emptyMap() },
    private val searchTags: (LaunchableApp) -> List<String> = { emptyList() }
) : SearchProvider {

    override val id: String = ID

    override fun search(query: String): List<SearchResult> {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return emptyList()
        val counts = launchCounts()
        return apps()
            .mapNotNull { app -> matchApp(app, trimmed)?.let { app to it } }
            // How well the name matches comes first, so a typo-tolerant or
            // tag-only hit never outranks a real name match however often it is
            // launched.
            .sortedWith(
                compareBy<Pair<LaunchableApp, AppMatcher.Match>> { rankTier(it.second.tier) }
                    .thenByDescending { counts[countKey(it.first)] ?: 0 }
                    .then(com.supernova.launcher.data.LabelOrder.by { it.first.label })
            )
            .take(MAX_RESULTS)
            .map { (app, match) -> SearchResult.App(app, match.ranges) }
    }

    private fun matchApp(app: LaunchableApp, query: String): AppMatcher.Match? {
        AppMatcher.match(app.label, query)?.let { return it }
        val tagTier = searchTags(app).mapNotNull { AppMatcher.match(it, query)?.tier }.minOrNull()
        return tagTier?.let { AppMatcher.Match(TIER_TAG_OFFSET + it, emptyList()) }
    }

    // A typo on the app's name stands level with a run, as it always has;
    // tag hits always rank after direct name matches.
    private fun rankTier(tier: Int): Int =
        if (tier < TIER_TAG_OFFSET) tier.coerceAtMost(AppMatcher.TIER_LOOSE) else tier

    companion object {
        const val ID = "apps"
        // Two rows of the search window's grid.
        const val MAX_RESULTS = 10
        private const val TIER_TAG_OFFSET = AppMatcher.TIER_TYPO + 1

        // Same "userSerial/pkg/cls" key the launch-count store uses.
        fun countKey(app: LaunchableApp): String =
            "${app.userSerial}/${app.packageName}/${app.className}"
    }
}
