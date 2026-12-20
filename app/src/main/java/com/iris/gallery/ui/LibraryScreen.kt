package com.iris.gallery.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.iris.gallery.R
import com.iris.gallery.data.DEFAULT_LIBRARY_ORDER
import com.iris.gallery.data.normalizeLibraryOrder

private data class LibraryItemEntry(
    val key: String,
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
)

@Composable
fun LibraryScreen(
    padding: PaddingValues,
    trashCount: Int,
    lockedCount: Int,
    order: List<String> = DEFAULT_LIBRARY_ORDER,
    isEditingOrder: Boolean = false,
    onOrderChanged: (List<String>) -> Unit = {},
    onOpen: (String) -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    val startPadding = padding.calculateStartPadding(layoutDirection)
    val endPadding = padding.calculateEndPadding(layoutDirection)
    val topPadding = padding.calculateTopPadding()
    val bottomPadding = padding.calculateBottomPadding()

    val entries = listOf(
        LibraryItemEntry("memories", Icons.Outlined.AutoAwesome, stringResource(R.string.library_memories_title), stringResource(R.string.library_memories_subtitle)),
        LibraryItemEntry("duplicates", Icons.Outlined.ContentCopy, stringResource(R.string.library_duplicates_title), stringResource(R.string.library_duplicates_subtitle)),
        LibraryItemEntry("locked", Icons.Outlined.Lock, stringResource(R.string.library_locked_title), stringResource(R.string.library_locked_subtitle, lockedCount)),
        LibraryItemEntry("trash", Icons.Outlined.DeleteOutline, stringResource(R.string.library_trash_title), stringResource(R.string.library_trash_subtitle, trashCount)),
        LibraryItemEntry("editor", Icons.Outlined.Edit, stringResource(R.string.library_editor_title), stringResource(R.string.library_editor_subtitle)),
        LibraryItemEntry("formats", Icons.Outlined.PhotoLibrary, stringResource(R.string.library_formats_title), stringResource(R.string.library_formats_subtitle)),
        LibraryItemEntry("folder_view", Icons.Outlined.Folder, stringResource(R.string.section_folder_view), stringResource(R.string.section_folder_view_desc)),
        LibraryItemEntry("excluded_folders", Icons.Outlined.FolderOff, stringResource(R.string.excluded_folders_title), stringResource(R.string.excluded_folders_desc)),
        LibraryItemEntry("rescan", Icons.Outlined.Refresh, stringResource(R.string.rescan_media_title), stringResource(R.string.rescan_media_subtitle)),
    )
    val entriesByKey = entries.associateBy { it.key }
    val orderedKeys = remember(order) { normalizeLibraryOrder(order) }

    val grouped = orderedKeys == DEFAULT_LIBRARY_ORDER && !isEditingOrder
    val headings = mapOf(
        2 to R.string.group_browse,
        4 to R.string.group_organize,
        7 to R.string.group_maintenance,
    )
    Box(
        Modifier.fillMaxSize().padding(start = startPadding, top = topPadding, end = endPadding),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            Modifier.widthIn(max = 720.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp + bottomPadding),
        ) {
            if (!isEditingOrder) {
                item(key = "shortcuts", contentType = "shortcuts") {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 12.dp)
                            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        orderedKeys.take(2).forEach { key ->
                            val entry = entriesByKey.getValue(key)
                            Surface(
                                onClick = { onOpen(key) },
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MenuGlyph(entry.icon, toneFor(key))
                                    Text(entry.title, style = MaterialTheme.typography.titleMedium)
                                    Text(entry.subtitle, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            } else {
                item(key = "reset") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(enabled = orderedKeys != DEFAULT_LIBRARY_ORDER,
                            onClick = { onOrderChanged(DEFAULT_LIBRARY_ORDER) }) {
                            Text(stringResource(R.string.library_reset_order))
                        }
                    }
                }
            }

            val rows = if (isEditingOrder) orderedKeys else orderedKeys.drop(2)
            itemsIndexed(rows, key = { _, key -> key }, contentType = { _, _ -> "entry" }) { index, key ->
                val position = index + if (isEditingOrder) 0 else 2
                val entry = entriesByKey.getValue(key)
                val first = index == 0 || (grouped && position in headings)
                val last = index == rows.lastIndex || (grouped && position + 1 in headings)
                val top = if (first) 20.dp else 0.dp
                val bottom = if (last) 20.dp else 0.dp
                Column(Modifier.animateItem().padding(bottom = if (last) 12.dp else 0.dp)) {
                    if (grouped) headings[position]?.let { GroupLabel(stringResource(it)) }
                    Surface(
                        shape = RoundedCornerShape(top, top, bottom, bottom),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        fun move(delta: Int) {
                            val updated = orderedKeys.toMutableList()
                            updated.add(position + delta, updated.removeAt(position))
                            onOrderChanged(updated)
                        }
                        PreferenceLink(
                            icon = entry.icon, tone = toneFor(key), title = entry.title, subtitle = entry.subtitle,
                            onClick = if (isEditingOrder) null else ({ onOpen(key) }),
                        ) {
                            if (isEditingOrder) {
                                IconButton(onClick = { move(-1) }, enabled = position > 0) {
                                    Icon(Icons.Outlined.ArrowUpward, stringResource(R.string.action_move_up))
                                }
                                IconButton(onClick = { move(1) }, enabled = position < orderedKeys.lastIndex) {
                                    Icon(Icons.Outlined.ArrowDownward, stringResource(R.string.action_move_down))
                                }
                            } else if (key != "rescan") {
                                PreferenceArrow()
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun toneFor(key: String) = when (key) {
    "memories", "locked" -> 4
    "editor", "formats" -> 1
    "folder_view", "duplicates" -> 3
    "trash" -> 5
    "rescan" -> 2
    else -> 0
}

@Composable
internal fun PreferenceArrow() {
    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null,
        tint = MaterialTheme.colorScheme.outline)
}

@Composable
internal fun PreferenceLink(
    icon: ImageVector,
    tone: Int,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
    trailing: @Composable () -> Unit = { PreferenceArrow() },
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MenuGlyph(icon, tone)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row { trailing() }
    }
}
