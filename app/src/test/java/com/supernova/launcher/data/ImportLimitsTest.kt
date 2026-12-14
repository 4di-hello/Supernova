package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ImportLimitsTest {

    private fun app(id: String, page: Int = 0, container: ContainerType = ContainerType.WORKSPACE, label: String = "") =
        LauncherItem(id = id, itemType = ItemType.APP, container = container, page = page, label = label)

    @Test
    fun anOrdinaryLayoutIsLeftAsItIs() {
        val model = LauncherModel(items = listOf(app("a"), app("b", page = 2)), pageCount = 3, defaultPage = 1)
        assertSame(model, ImportLimits.bounded(model))
    }

    @Test
    fun anAppsTagsAndNameFromABackupAreCutToWhatTheEditSheetTakes() {
        val huge = "x".repeat(5_000_000)
        val model = LauncherModel(
            appOverrides = mapOf("0/a/b" to AppOverride(customLabel = huge, searchTags = huge, hideLabel = true))
        )

        val kept = ImportLimits.bounded(model).appOverrides.getValue("0/a/b")

        assertEquals(ImportLimits.MAX_LABEL, kept.customLabel?.length)
        assertEquals(AppOverride.MAX_SEARCH_TAG_CHARS, kept.searchTags?.length)
        assertEquals(true, kept.hideLabel)
    }

    @Test
    fun focusProfilesFromABackupAreKeptToWhatTheSheetMakes() {
        val profiles = List(FocusProfiles.MAX_PROFILES + 30) { index ->
            FocusProfile(
                id = "p$index", name = "n".repeat(5_000),
                hiddenAppKeys = List(FocusProfiles.MAX_HIDDEN_PER_PROFILE + 10) { "0/a$it/b" }.toSet(),
                preferredPage = -7
            )
        }

        val kept = ImportLimits.bounded(LauncherModel(focusProfiles = profiles)).focusProfiles

        assertEquals(FocusProfiles.MAX_PROFILES, kept.size)
        assertEquals(FocusProfiles.MAX_NAME_LENGTH, kept.first().name.length)
        assertEquals(FocusProfiles.MAX_HIDDEN_PER_PROFILE, kept.first().hiddenAppKeys.size)
        assertEquals(null, kept.first().preferredPage)
    }

    @Test
    fun anOrdinaryFocusProfileIsLeftAsItIs() {
        val model = LauncherModel(focusProfiles = listOf(FocusProfile("w", "Work", setOf("0/a/b"), preferredPage = 1)))
        assertSame(model, ImportLimits.bounded(model))
    }

    @Test
    fun aWidgetStacksIdAndWindowFromABackupAreKeptShort() {
        val long = "s".repeat(1_000_000)
        val widget = LauncherItem(
            id = "w", itemType = ItemType.WIDGET, stackId = long, stackSchedule = long, label = "ok"
        )

        val kept = ImportLimits.bounded(LauncherModel(items = listOf(widget))).items.single()

        assertEquals(ImportLimits.MAX_STACK_TEXT, kept.stackId?.length)
        assertEquals(ImportLimits.MAX_STACK_TEXT, kept.stackSchedule?.length)
        assertEquals("ok", kept.label)
    }

    @Test
    fun theTagsSearchedAreOnlyTheFirstOnesAndASeparatorEndsOne() {
        val tags = AppOverride(searchTags = "mail, post;work\n" + "y".repeat(5_000_000)).parsedSearchTags()

        assertEquals(listOf("mail", "post", "work"), tags.take(3))
        assertEquals(AppOverride.MAX_SEARCH_TAG_CHARS - "mail, post;work\n".length, tags[3].length)
    }

    @Test
    fun aPageCountPastTheLimitIsCutBack() {
        val model = LauncherModel(pageCount = 1_000_000, defaultPage = 999_999)
        val bounded = ImportLimits.bounded(model)
        assertEquals(LauncherRepository.MAX_PAGES, bounded.pageCount)
        assertEquals(LauncherRepository.MAX_PAGES - 1, bounded.defaultPage)
    }

    @Test
    fun noPagesOrANegativeDefaultBecomeOnePage() {
        val bounded = ImportLimits.bounded(LauncherModel(pageCount = 0, defaultPage = -4))
        assertEquals(1, bounded.pageCount)
        assertEquals(0, bounded.defaultPage)
    }

    @Test
    fun anIconOnAPageNoPagerCanReachIsLeftOut() {
        val far = app("far", page = 999_999)
        val negative = app("neg", page = -1)
        // Dock and folder items keep their page field for other uses.
        val dock = app("dock", page = 999_999, container = ContainerType.DOCK)
        val bounded = ImportLimits.bounded(LauncherModel(items = listOf(app("a"), far, negative, dock)))
        assertEquals(listOf("a", "dock"), bounded.items.map { it.id })
    }

    @Test
    fun tooManyItemsAndTooLongLabelsAreCut() {
        val many = (0..ImportLimits.MAX_ITEMS + 5).map { app("i$it") }
        assertEquals(ImportLimits.MAX_ITEMS, ImportLimits.bounded(LauncherModel(items = many)).items.size)
        val long = app("long", label = "x".repeat(100_000))
        val cut = ImportLimits.bounded(LauncherModel(items = listOf(long))).items[0]
        assertEquals(ImportLimits.MAX_LABEL, cut.label.length)
    }

    @Test
    fun whatSatInAFolderThatWasCutGoesWithIt() {
        val far = LauncherRepository.MAX_PAGES + 5
        val folder = LauncherItem(id = "f", itemType = ItemType.FOLDER, page = far)
        val inner = LauncherItem(id = "g", itemType = ItemType.FOLDER, container = ContainerType.FOLDER, folderId = "f")
        val member = LauncherItem(id = "m", itemType = ItemType.APP, container = ContainerType.FOLDER, folderId = "f")
        val deeper = LauncherItem(id = "d", itemType = ItemType.APP, container = ContainerType.FOLDER, folderId = "g")
        val stays = LauncherItem(id = "s", itemType = ItemType.APP, container = ContainerType.FOLDER, folderId = "k")
        val keptFolder = LauncherItem(id = "k", itemType = ItemType.FOLDER)

        val items = listOf(folder, inner, member, deeper, keptFolder, stays)

        val bounded = ImportLimits.bounded(LauncherModel(items = items))

        assertEquals(listOf("k", "s"), bounded.items.map { it.id })
    }
}
