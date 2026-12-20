package com.iris.gallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryNavigationTest {
    @Test
    fun visibilityChangesAlwaysLeaveAReachableStartupTab() {
        // Walk all non-empty tab combinations.
        val tabs = StartupTab.entries
        for (mask in 1 until (1 shl tabs.size)) {
            val visible = tabs.filterIndexed { index, _ -> mask and (1 shl index) != 0 }
            val state = SettingsState(
                showMediaTab = StartupTab.MEDIA in visible,
                showAlbumsTab = StartupTab.ALBUMS in visible,
                showFavoritesTab = StartupTab.FAVORITES in visible,
                showLibraryTab = StartupTab.LIBRARY in visible,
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
    fun oldLayoutsKeepCollectionsReachableWithoutDuplicateTabs() {
        val legacy = SettingsState(
            showAlbumsTab = false, showLibraryTab = true,
            showFavoritesTab = true, startupTab = StartupTab.FAVORITES,
            showAlbumLabels = false, showTimelineHeaders = false,
            appLockEnabled = true, showHiddenItems = false, confirmDelete = true,
        )
        val layout = legacy.withStandardLayout()
        val tabs = listOf(StartupTab.MEDIA, StartupTab.ALBUMS)
        assertEquals(NavBarStyle.FLOATING, layout.navBarStyle)
        assertEquals(tabs, SettingsState().visibleTabs)
        assertEquals(tabs, layout.visibleTabs)
        assertEquals(StartupTab.MEDIA, layout.startupTab)
        assertTrue(layout.showAlbumLabels && layout.showTimelineHeaders)
        assertTrue(layout.appLockEnabled && !layout.showHiddenItems && layout.confirmDelete)
        assertEquals(layout, layout.withStandardLayout())
    }
}
