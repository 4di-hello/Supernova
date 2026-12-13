package com.supernova.launcher.data

import kotlinx.serialization.Serializable

// A named Focus profile (e.g. Work, Weekend, Study) that temporarily hides a
// curated set of distracting apps from the drawer/search and can optionally
// jump the workspace to a preferred home page when activated.
@Serializable
data class FocusProfile(
    val id: String,
    val name: String,
    val hiddenAppKeys: Set<String> = emptySet(),
    val preferredPage: Int? = null
)

object FocusProfiles {

    const val MAX_PROFILES = 20
    const val MAX_NAME_LENGTH = 60
    const val MAX_HIDDEN_PER_PROFILE = 5_000

    // A restored backup's profiles, kept to what the sheet can make: the
    // count, the names and the hidden apps (the sheet only offers installed
    // ones), a page of zero or more.
    fun bounded(profiles: List<FocusProfile>): List<FocusProfile> = profiles
        .take(MAX_PROFILES)
        .map { profile ->
            profile.copy(
                name = profile.name.take(MAX_NAME_LENGTH),
                hiddenAppKeys = profile.hiddenAppKeys.take(MAX_HIDDEN_PER_PROFILE).toSet(),
                preferredPage = profile.preferredPage?.takeIf { it >= 0 }
            )
        }

    fun active(profiles: List<FocusProfile>, activeId: String): FocusProfile? =
        if (activeId.isBlank()) null else profiles.firstOrNull { it.id == activeId }

    fun effectiveHiddenKeys(
        baseHidden: Set<String>,
        profiles: List<FocusProfile>,
        activeId: String
    ): Set<String> {
        val current = active(profiles, activeId)
        return if (current == null || current.hiddenAppKeys.isEmpty()) {
            baseHidden
        } else {
            baseHidden + current.hiddenAppKeys
        }
    }

    // Cycles "" -> profile[0] -> ... -> profile[n-1] -> "".
    fun nextActiveId(profiles: List<FocusProfile>, currentId: String): String {
        if (profiles.isEmpty()) return ""
        val idx = profiles.indexOfFirst { it.id == currentId }
        return when {
            idx < 0 -> profiles.first().id
            idx + 1 < profiles.size -> profiles[idx + 1].id
            else -> ""
        }
    }

    fun upsert(profiles: List<FocusProfile>, profile: FocusProfile): List<FocusProfile> {
        val cleanName = profile.name.trim().take(MAX_NAME_LENGTH)
        if (cleanName.isEmpty() || profile.id.isBlank()) return profiles
        val sanitized = profile.copy(
            name = cleanName,
            preferredPage = profile.preferredPage?.takeIf { it >= 0 }
        )
        val existing = profiles.indexOfFirst { it.id == sanitized.id }
        return when {
            existing >= 0 -> profiles.toMutableList().apply { set(existing, sanitized) }
            profiles.size < MAX_PROFILES -> profiles + sanitized
            else -> profiles
        }
    }

    fun remove(profiles: List<FocusProfile>, profileId: String): List<FocusProfile> =
        profiles.filterNot { it.id == profileId }

    fun resolvedPreferredPage(profile: FocusProfile?, pageCount: Int): Int? {
        val page = profile?.preferredPage
        return if (page != null && pageCount > 0) page.coerceIn(0, pageCount - 1) else null
    }
}
