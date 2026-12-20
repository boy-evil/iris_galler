package com.iris.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iris.gallery.R
import com.iris.gallery.data.CornerStyle
import com.iris.gallery.data.MediaImage

internal enum class AlbumSection(val title: Int, val icon: ImageVector) {
    MEMORIES(R.string.section_memories, Icons.Outlined.AutoAwesome),
    DUPLICATES(R.string.section_duplicates, Icons.Outlined.ContentCopy),
}

internal data class AlbumOverviewState(
    val highlights: AlbumHighlights,
    val favorites: List<MediaImage>,
    val grid: LazyGridState,
    val trashCount: Int?,
    val onSection: (AlbumSection) -> Unit,
    val onPage: (AlbumPage) -> Unit,
    val onCreateGroup: () -> Unit,
)

private val shortcuts = listOf(
    AlbumPage.ALL to Icons.Outlined.PhotoLibrary,
    AlbumPage.FAVORITES to Icons.Filled.Favorite,
    AlbumPage.CAMERA to Icons.Outlined.PhotoCamera,
    AlbumPage.VIDEOS to Icons.Filled.Videocam,
    AlbumPage.CAPTURES to Icons.Outlined.Screenshot,
)

private val categories = listOf(
    AlbumPage.GIF to Icons.Outlined.Gif,
    AlbumPage.MOTION to Icons.Outlined.MotionPhotosOn,
    AlbumPage.DOCUMENT to Icons.Outlined.Description,
    AlbumPage.HD to Icons.Outlined.Hd,
    AlbumPage.RAW to Icons.Outlined.RawOn,
    AlbumPage.PANORAMA to Icons.Outlined.Panorama,
)

private fun AlbumDisplayItem.covers(): List<MediaImage> = when (this) {
    is AlbumDisplayItem.SingleAlbum -> listOf(album.cover)
    is AlbumDisplayItem.SubfolderGroup -> listOfNotNull(cluster.directAlbum?.cover) +
        cluster.subAlbums.take(4).map { it.cover }
    is AlbumDisplayItem.ManualGroup -> {
        val custom = group.coverMediaId?.let { id -> allImages.firstOrNull { it.id == id } }
        if (custom != null) listOf(custom) else albums.take(4).map { it.cover }
    }
}

@Composable
internal fun AlbumOverview(
    overview: AlbumOverviewState,
    albums: List<AlbumDisplayItem>,
    cornerStyle: CornerStyle,
    showCount: Boolean,
    showLabels: Boolean,
    padding: PaddingValues,
    onOpen: (AlbumDisplayItem) -> Unit,
    onOptions: (AlbumDisplayItem) -> Unit,
) {
    val folders = remember(albums) { splitAlbumFolders(albums) }
    val visibleCategories = categories.filter { (page, _) ->
        when (page) {
            AlbumPage.RAW -> overview.highlights.hasRaw
            AlbumPage.PANORAMA -> overview.highlights.hasPanorama
            else -> true
        }
    }
    val colors = MaterialTheme.colorScheme
    val onPage = overview.onPage
    val bottom = padding.calculateBottomPadding()
    val grid = overview.grid
    // The first measurement on return can clamp the last row before the bottom bar reappears.
    val anchor = remember(grid) { grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset }
    LaunchedEffect(grid) {
        if (anchor.first > 0) {
            withFrameNanos { }
            if (!grid.isScrollInProgress) grid.requestScrollToItem(anchor.first, anchor.second)
        }
    }
    val width = LocalGalleryWidth.current ?: 360.dp
    val columns = if (width < 600.dp) 3 else (width.value / 140).toInt().coerceIn(4, 8)
    val coverSize = getThumbnailTargetSizePx(columns).coerceAtLeast(320)
    Box(Modifier.fillMaxSize().padding(
        start = padding.calculateStartPadding(LocalLayoutDirection.current),
        end = padding.calculateEndPadding(LocalLayoutDirection.current),
        top = padding.calculateTopPadding(),
    )) {
        LazyVerticalGrid(
            state = grid,
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = bottom + 94.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(shortcuts, key = { it.first.name }, contentType = { "shortcut" }) { (page, icon) ->
                val media = overview.highlights.media(page, overview.favorites)
                AlbumTile(
                    title = stringResource(page.title),
                    count = media.size.takeIf { showCount },
                    covers = media.take(1),
                    placeholder = icon,
                    badge = if (page == AlbumPage.FAVORITES || page == AlbumPage.VIDEOS) icon else null,
                    cornerStyle = cornerStyle,
                    targetSize = coverSize,
                    onClick = { onPage(page) },
                )
            }
            item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                OverviewHeading(R.string.album_overview_more) { onPage(AlbumPage.FOLDERS) }
            }
            items(folders.visible, key = { it.stableKey }, contentType = { "folder" }) { album ->
                AlbumTile(
                    title = album.displayName, count = album.totalItemCount.takeIf { showCount },
                    covers = album.covers(), placeholder = Icons.Outlined.Folder,
                    badge = if (album.isPinned) Icons.Outlined.PushPin else null,
                    cornerStyle = cornerStyle, targetSize = coverSize, showLabel = showLabels,
                    onClick = { onOpen(album) }, onLongClick = { onOptions(album) },
                )
            }
            if (folders.other.isNotEmpty()) {
                item(key = "other") {
                    AlbumTile(
                        title = stringResource(R.string.album_overview_other),
                        count = folders.other.size.takeIf { showCount },
                        covers = folders.other.take(4)
                            .mapNotNull { it.covers().firstOrNull() },
                        placeholder = Icons.Outlined.FolderCopy,
                        cornerStyle = cornerStyle, targetSize = coverSize,
                        onClick = { onPage(AlbumPage.OTHER) },
                    )
                }
            }
            item(key = "categories", span = { GridItemSpan(maxLineSpan) }) {
                OverviewHeading(R.string.album_overview_types)
            }
            items(visibleCategories, key = { it.first.name }, contentType = { "category" }) { (page, icon) ->
                Column(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                        .background(colors.surfaceContainer).clickable { onPage(page) }
                        .padding(horizontal = 4.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(icon, null, Modifier.size(28.dp), tint = colors.primary)
                    Text(stringResource(page.title), style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                }
            }
            if (overview.trashCount != null) {
                item(key = "manage", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        OverviewHeading(R.string.album_overview_manage)
                        AlbumSection.entries.forEach { section ->
                            Row(
                                Modifier.fillMaxWidth().clickable { overview.onSection(section) }.padding(vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                MenuGlyph(section.icon, 3)
                                Text(stringResource(section.title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                PreferenceArrow()
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().clickable { onPage(AlbumPage.TRASH) }.padding(vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MenuGlyph(Icons.Outlined.DeleteOutline, 1)
                            Text(stringResource(R.string.section_trash), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (showCount) Text(overview.trashCount.toString(), color = colors.onSurfaceVariant)
                            PreferenceArrow()
                        }
                    }
                }
            }
        }
        if (overview.trashCount != null) {
            FloatingActionButton(
                onClick = overview.onCreateGroup, shape = CircleShape,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = bottom + 18.dp),
                containerColor = colors.primary, contentColor = colors.onPrimary,
            ) {
                Icon(Icons.Outlined.Add, stringResource(R.string.action_create_album_group), Modifier.size(30.dp))
            }
        }
    }
}

@Composable
private fun OverviewHeading(title: Int, onAll: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 36.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(title), Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (onAll != null) TextButton(onClick = onAll, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text(stringResource(R.string.album_overview_folders), style = MaterialTheme.typography.bodySmall)
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp))
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AlbumTile(
    title: String,
    count: Int?,
    covers: List<MediaImage>,
    placeholder: ImageVector,
    cornerStyle: CornerStyle,
    targetSize: Int,
    badge: ImageVector? = null,
    showLabel: Boolean = true,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(cornerStyle.dp.dp)
    Column(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { if (!showLabel) contentDescription = title },
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            when (covers.size) {
                0 -> Icon(placeholder, null, Modifier.size(34.dp), tint = MaterialTheme.colorScheme.primary)
                1 -> MediaThumbnail(covers.first(), Modifier.fillMaxSize(), targetSizePx = targetSize,
                    showVideoDuration = false, showFormatBadge = false)
                else -> GroupCoverCollage(covers, cornerStyle, targetSize, Modifier.fillMaxSize())
            }
            if (badge != null && covers.isNotEmpty()) {
                Icon(badge, null, Modifier.align(Alignment.BottomStart).padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.32f), CircleShape).padding(4.dp).size(16.dp),
                    tint = Color.White)
            }
        }
        if (showLabel) Text(title, Modifier.padding(start = 4.dp, top = 8.dp),
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) Text(count.toString(), Modifier.padding(start = 4.dp, top = 2.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
