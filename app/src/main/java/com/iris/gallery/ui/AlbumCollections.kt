package com.iris.gallery.ui

import com.iris.gallery.R
import com.iris.gallery.data.MediaImage
import com.iris.gallery.data.isGif
import com.iris.gallery.data.isMotionPhoto
import com.iris.gallery.data.isPanorama
import com.iris.gallery.data.isRaw
import com.iris.gallery.data.isScreenshot

internal enum class AlbumPage(val title: Int) {
    OVERVIEW(R.string.tab_albums),
    FOLDERS(R.string.album_overview_folders),
    OTHER(R.string.album_overview_other),
    ALL(R.string.album_overview_all),
    FAVORITES(R.string.tab_favorites),
    CAMERA(R.string.album_sample_camera),
    VIDEOS(R.string.tab_videos),
    CAPTURES(R.string.album_overview_captures),
    GIF(R.string.album_overview_gif),
    MOTION(R.string.album_overview_motion),
    DOCUMENT(R.string.album_overview_document),
    HD(R.string.album_overview_hd),
    RAW(R.string.viewer_variant_raw),
    PANORAMA(R.string.album_overview_panorama),
    TRASH(R.string.section_trash);

    val showsMedia get() = this != OVERVIEW && this != FOLDERS && this != OTHER
}

internal enum class CaptureSource { CAMERA, SCREEN, OTHER }

private val screenFolder = Regex("""screen[ _-]?(shots?|records?|recorder|recordings?|captures?)|截图|截屏|录屏|屏幕录制""", RegexOption.IGNORE_CASE)
private val cameraFolder = Regex("""camera|100andro|100media|100apple|相机|相機""", RegexOption.IGNORE_CASE)

internal fun captureSource(folder: String, name: String): CaptureSource = when {
    screenFolder.matches(folder) || screenFolder.matchesAt(name, 0) -> CaptureSource.SCREEN
    cameraFolder.matches(folder) -> CaptureSource.CAMERA
    else -> CaptureSource.OTHER
}

private fun MediaImage.source(): CaptureSource {
    if (isScreenshot) return CaptureSource.SCREEN
    val folder = albumPath.substringBeforeLast('/', "").substringAfterLast('/').ifBlank { bucketName }
    return captureSource(folder, name)
}

internal data class AlbumHighlights(
    val all: List<MediaImage>,
    val camera: List<MediaImage>,
    val videos: List<MediaImage>,
    val captures: List<MediaImage>,
    val hasRaw: Boolean,
    val hasPanorama: Boolean,
) {
    fun media(page: AlbumPage, favorites: List<MediaImage>): List<MediaImage> = when (page) {
        AlbumPage.ALL -> all
        AlbumPage.FAVORITES -> favorites
        AlbumPage.CAMERA -> camera
        AlbumPage.VIDEOS -> videos
        AlbumPage.CAPTURES -> captures
        else -> error("Not a highlight: $page")
    }
}

internal fun buildHighlights(images: List<MediaImage>): AlbumHighlights {
    val camera = mutableListOf<MediaImage>()
    val captures = mutableListOf<MediaImage>()
    val videos = mutableListOf<MediaImage>()
    images.forEach { image ->
        if (image.isVideo) videos.add(image)
        when (image.source()) {
            CaptureSource.CAMERA -> camera.add(image)
            CaptureSource.SCREEN -> captures.add(image)
            CaptureSource.OTHER -> Unit
        }
    }
    return AlbumHighlights(
        images, camera, videos, captures,
        hasRaw = images.any { it.pairedRaw != null || it.isRaw },
        hasPanorama = images.any { it.isPanorama },
    )
}

private val documents = Regex("""documents?|scanner|scan[_-]|文档|扫描""", RegexOption.IGNORE_CASE)

internal fun filterAlbumCategory(images: List<MediaImage>, page: AlbumPage): List<MediaImage> {
    fun MediaImage.matches(pattern: Regex) = !isVideo &&
        (pattern.containsMatchIn(name) || pattern.containsMatchIn(bucketName))
    return when (page) {
        AlbumPage.DOCUMENT -> images.filter { it.matches(documents) }
        AlbumPage.GIF -> images.filter { it.isGif }
        AlbumPage.MOTION -> images.filter { it.isMotionPhoto }
        AlbumPage.HD -> images.filter { !it.isVideo && it.width.toLong() * it.height >= 8_000_000L }
        AlbumPage.RAW -> images.mapNotNull { if (it.isRaw) it else it.pairedRaw }
        AlbumPage.PANORAMA -> images.filter { it.isPanorama }
        else -> error("Not a media category: $page")
    }
}

internal const val ALBUM_PREVIEW_LIMIT = 4

// Keep manual groups and pinned folders visible. Camera and screenshot folders already
// have dedicated shortcuts and remain manageable from the complete folder list.
internal data class FolderPreview(
    val visible: List<AlbumDisplayItem>,
    val other: List<AlbumDisplayItem>,
)

internal fun splitAlbumFolders(items: List<AlbumDisplayItem>): FolderPreview {
    val folders = items.filter { item ->
        item !is AlbumDisplayItem.SingleAlbum || item.isPinned ||
            captureSource(item.album.name, "") == CaptureSource.OTHER
    }
    return FolderPreview(folders.take(ALBUM_PREVIEW_LIMIT), folders.drop(ALBUM_PREVIEW_LIMIT))
}
