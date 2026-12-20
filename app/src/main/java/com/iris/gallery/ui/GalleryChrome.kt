package com.iris.gallery.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iris.gallery.R

@Composable
internal fun IrisAppIcon(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.iris_app_icon),
        contentDescription = stringResource(R.string.app_name),
        modifier = modifier.shadow(2.dp, RoundedCornerShape(23), clip = true),
    )
}

@Composable
internal fun wideGalleryWindow(): Boolean {
    val config = LocalConfiguration.current
    val width = config.screenWidthDp
    return width >= 840 || (width >= 600 && config.screenHeightDp in 1 until (width * 1.2f).toInt())
}

// Observe only scroll consumed by the page. Refresh, pinch and pager gestures retain ownership.
internal class HeaderScroll(private val threshold: Float) : NestedScrollConnection {
    var compact by mutableStateOf(false)
        private set
    private var distance = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        distance = (distance - consumed.y).coerceIn(0f, threshold)
        if (available.y > 0 || distance == 0f) compact = false
        else if (distance >= threshold) compact = true
        return Offset.Zero
    }
}

@Composable
internal fun rememberHeaderScroll(page: Any?): HeaderScroll {
    val threshold = with(LocalDensity.current) { 48.dp.toPx() }
    return remember(page, threshold) { HeaderScroll(threshold) }
}

@Composable
internal fun IrisTopBar(
    title: @Composable () -> Unit,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    large: Boolean = false,
    compact: Boolean = false,
    bottom: @Composable () -> Unit = {},
) {
    val config = LocalConfiguration.current
    val expanded = large && !compact && !wideGalleryWindow() &&
        config.screenWidthDp >= 350 && config.fontScale <= 1.3f
    val height by animateDpAsState(if (expanded) 84.dp else 58.dp, tween(200), label = "bar height")
    val size by animateFloatAsState(if (expanded) 33f else 21f, tween(200), label = "title size")
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
        )) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = height)
                    .padding(start = if (large) 20.dp else 6.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                navigationIcon()
                Box(Modifier.weight(1f).padding(end = 4.dp)) {
                    ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(
                        fontSize = size.sp, lineHeight = (size + 8).sp,
                    )) { title() }
                }
                actions()
            }
            bottom()
        }
    }
}

@Composable
internal fun IrisSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    focus: FocusRequester,
) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = query, onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        singleLine = true, cursorBrush = SolidColor(colors.primary),
        decorationBox = { input ->
            Row(
                Modifier.fillMaxWidth().background(colors.surfaceContainer, CircleShape)
                    .heightIn(min = 48.dp).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Search, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(
                        placeholder, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    input()
                }
                if (query.isNotEmpty()) IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Clear, stringResource(R.string.clear_search))
                } else Spacer(Modifier.width(6.dp))
            }
        },
    )
}

@Composable
internal fun IrisSegments(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.selectableGroup().background(colors.surfaceVariant, MaterialTheme.shapes.extraLarge)
            .height(IntrinsicSize.Min).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Box(
                Modifier.weight(1f).fillMaxHeight().heightIn(min = 40.dp)
                    .clip(MaterialTheme.shapes.large)
                    .then(if (active) Modifier.background(colors.surfaceContainer) else Modifier)
                    .selectable(active, role = Role.Tab, onClick = { onSelect(index) })
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) colors.primary else colors.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun GroupLabel(text: String) {
    Text(
        text, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp)
            .semantics { heading() },
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
internal fun MenuGlyph(icon: ImageVector, tone: Int) {
    val colors = MaterialTheme.colorScheme
    val tint = when (tone) {
        1 -> androidx.compose.ui.graphics.Color(0xFF287AF5)
        2 -> androidx.compose.ui.graphics.Color(0xFF0AA678)
        3 -> androidx.compose.ui.graphics.Color(0xFFED862B)
        4 -> androidx.compose.ui.graphics.Color(0xFF8863EF)
        5 -> androidx.compose.ui.graphics.Color(0xFFEB5369)
        else -> colors.onSurfaceVariant
    }
    Box(Modifier.size(38.dp).background(tint.copy(alpha = 0.13f), MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
    }
}
