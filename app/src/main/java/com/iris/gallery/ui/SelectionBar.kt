package com.iris.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iris.gallery.R
import com.iris.gallery.data.ALL_SELECTION_PILL_ACTIONS
import com.iris.gallery.data.DEFAULT_SELECTION_PILL_ACTIONS

@Composable
internal fun SelectionBar(
    floating: Boolean,
    customActions: List<String>,
    trash: Boolean,
    vault: Boolean,
    favorites: Boolean,
    onSetCover: (() -> Unit)?,
    onCustomize: () -> Unit,
    onAction: (String) -> Unit,
) {
    val actions = remember(floating, customActions, trash, vault) {
        when {
            trash -> listOf("restore", "share", "delete")
            vault -> listOf("unlock", "share", "delete")
            floating -> customActions.filter { it in ALL_SELECTION_PILL_ACTIONS }.distinct()
                .ifEmpty { DEFAULT_SELECTION_PILL_ACTIONS }
            else -> listOf("share", "move", "favorite", "delete")
        }
    }
    val overflow = remember(actions) {
        ALL_SELECTION_PILL_ACTIONS.filterNot { it in actions || it == "select_all" }
    }
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val compact = floating || wideGalleryWindow()
    Box(
        Modifier.fillMaxWidth()
            .then(if (floating) Modifier.padding(horizontal = 12.dp, vertical = 8.dp) else Modifier.background(surface))
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 560.dp),
            shape = if (floating) MaterialTheme.shapes.extraLarge else RectangleShape,
            color = surface, shadowElevation = if (floating) 6.dp else 0.dp,
        ) {
            Row(
                Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    if (floating) Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState())
                    else Modifier.weight(actions.size.toFloat()),
                ) {
                    actions.forEach { action ->
                        val (icon, label) = when {
                            action == "restore" -> Icons.Outlined.RestoreFromTrash to R.string.action_restore
                            action == "unlock" -> Icons.Outlined.LockOpen to R.string.action_remove_from_locked
                            action == "delete" && trash -> Icons.Outlined.DeleteForever to R.string.action_delete_permanently
                            else -> selectionActionIcon(action, favorites) to selectionActionLabelRes(action, favorites)
                        }
                        val tint = when {
                            action == "delete_permanent" || (action == "delete" && (trash || vault)) -> MaterialTheme.colorScheme.error
                            action == "favorite" && favorites -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        SelectionButton(
                            label, compact, if (floating) Modifier.width(48.dp) else Modifier.weight(1f),
                            icon = { Icon(icon, it, tint = tint) },
                            onClick = { onAction(action) },
                        )
                    }
                }
                if (!trash && !vault) {
                    var expanded by remember { mutableStateOf(false) }
                    Box(if (floating) Modifier.width(48.dp) else Modifier.weight(1f)) {
                        SelectionButton(
                            R.string.action_more, compact, Modifier.fillMaxWidth(),
                            icon = { Icon(Icons.Outlined.MoreHoriz, it) },
                            onClick = { expanded = true },
                        )
                        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                            if (onSetCover != null) DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_set_album_cover)) },
                                leadingIcon = { Icon(Icons.Outlined.Wallpaper, null) },
                                onClick = { expanded = false; onSetCover() },
                            )
                            overflow.forEach { action ->
                                val tint = if (action == "delete_permanent") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                DropdownMenuItem(
                                    text = { Text(stringResource(selectionActionLabelRes(action, favorites)), color = tint) },
                                    leadingIcon = { Icon(selectionActionIcon(action, favorites), null, tint = tint) },
                                    onClick = { expanded = false; onAction(action) },
                                )
                            }
                            if (floating) DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_customize_toolbar)) },
                                leadingIcon = { Icon(Icons.Outlined.Tune, null) },
                                onClick = { expanded = false; onCustomize() },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionButton(
    labelRes: Int,
    compact: Boolean,
    modifier: Modifier,
    icon: @Composable (String?) -> Unit,
    onClick: () -> Unit,
) {
    val label = stringResource(labelRes)
    Column(
        modifier.heightIn(min = if (compact) 48.dp else 56.dp)
            .clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        icon(if (compact) label else null)
        if (!compact) Text(label, style = MaterialTheme.typography.labelMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
