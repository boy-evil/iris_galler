package com.iris.gallery.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSettingsTest {
    @Test
    fun legacyBackupKeepsSupportedSettingsAndSkipsRemovedActions() {
        val legacy = """
            {
                "format": "iris-gallery-backup",
                "version": 1,
                "settings": {
                    "mediaFilter": 2,
                    "memoriesNotificationEnabled": true,
                    "memoriesNotificationHour": 9,
                    "memoriesNotificationMinute": 30,
                    "selectionPillActions": ["share", "lock", "delete"],
                    "photoGridLayout": "GRID",
                    "showHiddenItems": true
                }
            }
        """.trimIndent()
        val restored = BackupManager.restoreFromJson(
            legacy, SettingsState(), LibraryPreferencesState(), emptyList(), hasAllFilesAccess = true,
        ).getOrThrow()
        assertEquals(PhotoGridLayout.GRID, restored.settings.photoGridLayout)
        assertEquals(listOf("share", "delete"), restored.settings.selectionPillActions)
        assertTrue(restored.settings.showHiddenItems)

        val exported = BackupManager.buildBackupJson(
            restored.settings, restored.library, restored.customTitles, restored.favorites, emptyList(),
        )
        val settings = JSONObject(exported).getJSONObject("settings")
        assertFalse(settings.has("mediaFilter"))
        assertFalse(settings.keys().asSequence().any { it.startsWith("memoriesNotification") })
    }
}
