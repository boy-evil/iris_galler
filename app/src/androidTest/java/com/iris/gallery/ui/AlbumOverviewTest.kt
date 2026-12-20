package com.iris.gallery.ui

import android.net.Uri
import com.iris.gallery.data.MediaImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumOverviewTest {
    private fun item(id: Long, folder: String, name: String = "photo.jpg") = MediaImage(
        id = id, uri = Uri.EMPTY, name = name, dateTaken = id, width = 4000, height = 2000,
        path = "/storage/emulated/0/Pictures/$folder/$name", bucketId = id, bucketName = folder,
        isVideo = name.endsWith(".mp4"), durationMs = 0,
    )

    @Test fun screenRecordingsBelongToBothShortcutsWithoutDuplicatingAllMedia() {
        val camera = item(1, "Camera")
        val recording = item(2, "Screen recordings", "recording.mp4")
        val screenshot = item(3, "Pictures", "Screenshot_001.png")
        val chinese = item(4, "录屏", "video.mp4")
        val images = listOf(camera, recording, screenshot, chinese)
        val highlights = buildHighlights(images)
        assertEquals(images, highlights.all)
        assertEquals(listOf(camera), highlights.camera)
        assertEquals(listOf(recording, chinese), highlights.videos)
        assertEquals(listOf(recording, screenshot, chinese), highlights.captures)
        assertEquals(listOf(camera), highlights.media(AlbumPage.FAVORITES, listOf(camera)))
    }

    @Test fun previewIsBoundedAndTheRestStaysInOrder() {
        val albums = listOf("Camera", "Screenshots", "Pinned", "A", "B", "C", "D", "E")
            .mapIndexed { index, name ->
                val photo = item(index.toLong(), name)
                AlbumDisplayItem.SingleAlbum(MediaAlbum(photo.id, name, photo, listOf(photo)), name == "Pinned")
            }
        val preview = splitAlbumFolders(albums)
        assertEquals(listOf("Pinned", "A", "B", "C"), preview.visible.map { it.displayName })
        assertEquals(listOf("D", "E"), preview.other.map { it.displayName })
        assertTrue(splitAlbumFolders(albums.take(6)).other.isEmpty())
        assertTrue(splitAlbumFolders(emptyList()).visible.isEmpty())
    }

    @Test fun mediaTypesUseMetadataAndIgnoreVideoResolution() {
        val selfie = item(1, "Camera", "SELFIE_1.jpg")
        val portrait = item(2, "人像")
        val scan = item(3, "Scans", "scan_01.jpg").copy(width = 1200, height = 900)
        val video = item(4, "Camera", "large.mp4")
        val images = listOf(selfie, portrait, scan, video)
        assertEquals(listOf(scan), filterAlbumCategory(images, AlbumPage.DOCUMENT))
        assertEquals(listOf(selfie, portrait), filterAlbumCategory(images, AlbumPage.HD))
    }
}
