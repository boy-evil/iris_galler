package com.iris.gallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryNavigationTest {
    @Test
    fun visibilityChangesAlwaysLeaveAReachableStartupTab() {
        // Walk all non-empty combinations, including a vault-only configuration.
        val tabs = StartupTab.entries
        for (mask in 1 until (1 shl tabs.size)) {
            val visible = tabs.filterIndexed { index, _ -> mask and (1 shl index) != 0 }
            val state = SettingsState(
                showMediaTab = StartupTab.MEDIA in visible,
                showAlbumsTab = StartupTab.ALBUMS in visible,
                showFavoritesTab = StartupTab.FAVORITES in visible,
                showLibraryTab = StartupTab.LIBRARY in visible,
                showVaultTab = StartupTab.VAULT in visible,
                startupTab = visible.last(),
            )
            assertEquals(visible, state.visibleTabs)
            for (tab in tabs) {
                val result = state.withTabVisibility(tab, tab !in visible)
                assertTrue(result.startupTab in result.visibleTabs)
                if (visible.size == 1 && tab in visible) assertEquals(state, result)
                if (tab != state.startupTab) assertEquals(state.startupTab, result.startupTab)
                else assertEquals(visible.first(), result.startupTab)
            }
        }
    }

    @Test
    fun freshLibraryStartsWithShortcutsAndIncludesEveryToolOnce() {
        val keys = normalizeLibraryOrder(emptyList())
        assertEquals(listOf("memories", "editor"), keys.take(2))
        assertEquals(9, keys.distinct().size)
        assertEquals(keys.distinct(), keys)
    }

    @Test
    fun onlyTheUnmodifiedLegacyOrderAdoptsTheNewGroups() {
        val old = listOf("memories", "duplicates", "locked", "trash", "editor", "formats",
            "folder_view", "excluded_folders", "rescan")
        assertEquals(DEFAULT_LIBRARY_ORDER, readLibraryOrder(old))
        assertEquals(old.reversed(), readLibraryOrder(old.reversed()))
    }

    @Test
    fun customOrderSurvivesCleanupAndNewToolsAreAppended() {
        val custom = listOf("rescan", "formats", "locked")
        val normalized = normalizeLibraryOrder(custom + listOf("unknown", "locked"))
        assertEquals(custom, normalized.take(custom.size))
        assertEquals(DEFAULT_LIBRARY_ORDER.toSet(), normalized.toSet())
        assertEquals(DEFAULT_LIBRARY_ORDER.size, normalized.size)
    }
}
