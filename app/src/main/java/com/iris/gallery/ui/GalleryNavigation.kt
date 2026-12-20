package com.iris.gallery.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.iris.gallery.R
import com.iris.gallery.data.NavLabelMode
import com.iris.gallery.data.StartupTab

internal val LocalGalleryWidth = staticCompositionLocalOf<Dp?> { null }

@Composable
internal fun GalleryFrame(
    rail: @Composable () -> Unit,
    modifier: Modifier,
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    Row(Modifier.fillMaxSize()) {
        rail()
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            CompositionLocalProvider(LocalGalleryWidth provides maxWidth) {
                Scaffold(modifier = modifier, topBar = topBar, bottomBar = bottomBar, content = content)
            }
        }
    }
}

internal enum class GalleryTab(
    val tab: StartupTab,
    val labelRes: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    MEDIA(StartupTab.MEDIA, R.string.tab_media, Icons.Outlined.PhotoLibrary),
    ALBUMS(StartupTab.ALBUMS, R.string.tab_albums, Icons.Outlined.PhotoAlbum),
    FAVORITES(StartupTab.FAVORITES, R.string.tab_favorites, Icons.Outlined.FavoriteBorder);

    val destination: Int get() = tab.pageIndex
}

@Composable
private fun AnimatedNavigationIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    tiltEnabled: Boolean = true,
) {
    val scale by animateFloatAsState(
        if (selected) 1.06f else 1f,
        tween(260, easing = FastOutSlowInEasing),
        label = "navigation icon scale",
    )
    val rotation by animateFloatAsState(
        if (selected || !tiltEnabled) 0f else -7f,
        tween(300, easing = FastOutSlowInEasing),
        label = "navigation icon rotation",
    )
    Icon(icon, null, Modifier.graphicsLayer {
        scaleX = scale
        scaleY = scale
        rotationZ = rotation
    })
}

@Composable
internal fun GalleryNavigation(
    tabs: List<GalleryTab>,
    current: GalleryTab,
    labels: NavLabelMode,
    tilt: Boolean,
    rail: Boolean,
    floating: Boolean,
    onSelect: (Int) -> Unit,
) {
    val item: @Composable (Int, Modifier) -> Unit = { index, modifier ->
        val tab = tabs[index]
        val selected = tab == current
        val label = stringResource(tab.labelRes)
        val show = labels == NavLabelMode.ALWAYS || (selected && labels == NavLabelMode.SELECTED_ONLY)
        val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        CompositionLocalProvider(LocalContentColor provides tint) {
            Column(
                modifier.heightIn(min = if (labels == NavLabelMode.HIDDEN) 52.dp else 62.dp)
                    .clip(MaterialTheme.shapes.large)
                    .selectable(selected, role = Role.Tab, onClick = { onSelect(index) })
                    .semantics { if (!show) contentDescription = label }
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedNavigationIcon(tab.icon, selected, tilt)
                if (show) Text(
                    label, style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    val surface = MaterialTheme.colorScheme.surfaceContainer
    if (rail) {
        Surface(Modifier.fillMaxHeight(), color = surface) {
            Column(
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Start + WindowInsetsSides.Vertical
                )).width(88.dp).selectableGroup().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) { tabs.indices.forEach { item(it, Modifier.fillMaxWidth()) } }
        }
    } else {
        Box(
            Modifier.fillMaxWidth().then(if (floating) Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                else Modifier.background(surface)).navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.widthIn(max = if (floating) 460.dp else 580.dp).fillMaxWidth(),
                shape = if (floating) CircleShape else androidx.compose.ui.graphics.RectangleShape,
                color = if (floating) MaterialTheme.colorScheme.surfaceContainerHigh else surface,
                shadowElevation = if (floating) 6.dp else 0.dp,
            ) {
                Row(
                    Modifier.selectableGroup().padding(horizontal = if (floating) 12.dp else 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { tabs.indices.forEach { item(it, Modifier.weight(1f)) } }
            }
        }
    }
}
