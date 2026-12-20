package com.iris.gallery.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForwardIos
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.DocumentsContract
import java.io.File
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import com.iris.gallery.data.PhotoGridLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.iris.gallery.R
import com.iris.gallery.data.AccentColor
import com.iris.gallery.data.DeleteMode
import com.iris.gallery.data.PreferredEditor
import com.iris.gallery.data.SecureSharingMode
import com.iris.gallery.data.SettingsPreferences
import com.iris.gallery.data.SettingsState
import com.iris.gallery.data.SUPPORTED_LANGUAGES
import com.iris.gallery.data.ThemeMode
import com.iris.gallery.data.getSystemDefaultLocale
import com.iris.gallery.ui.LanguageSelectionBottomSheet
import com.iris.gallery.ui.setAppLanguage

private enum class SettingsCategory {
    APPEARANCE,
    LAYOUT,
    VIEWER,
    PRIVACY_SECURITY,
    STORAGE,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    padding: PaddingValues = PaddingValues(0.dp),
    settings: SettingsState,
    preferences: SettingsPreferences,
    onOpenCloud: () -> Unit,
    excludedFolders: Set<String> = emptySet(),
    availableAlbums: List<MediaAlbum> = emptyList(),
    onRemoveExcludedFolder: (String) -> Unit = {},
    onAddExcludedFolder: (String) -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onRescanMedia: () -> Unit = {},
    onToggleShowHiddenItems: (Boolean) -> Unit = { preferences.setShowHiddenItems(it) },
    backupActions: BackupSettingsActions = BackupSettingsActions(),
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val backupController = rememberBackupSettingsController(
        settings = settings,
        preferences = preferences,
        actions = backupActions,
    )
    var showResetDialog by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showDisablePinDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showExcludedFoldersDialog by remember { mutableStateOf(false) }
    var showSecureSharingDialog by remember { mutableStateOf(false) }
    var activeCategory by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    var isSearching by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearching) {
        if (isSearching) {
            searchFocusRequester.requestFocus()
        }
    }

    BackHandler(enabled = isSearching) {
        isSearching = false
        searchQuery = ""
    }
    BackHandler(enabled = !isSearching && activeCategory != null) {
        activeCategory = null
    }

    val searchTokens = remember(searchQuery) {
        searchQuery.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    }
    fun matches(vararg texts: String): Boolean {
        if (searchTokens.isEmpty()) return true
        return searchTokens.all { token -> texts.any { it.contains(token, ignoreCase = true) } }
    }

    fun clearCache() {
        runCatching {
            context.cacheDir.deleteRecursively()
            context.externalCacheDir?.deleteRecursively()
        }
        Toast.makeText(context, context.getString(R.string.toast_cache_cleared), Toast.LENGTH_SHORT).show()
    }

    val currentLang = remember(settings.language) {
        SUPPORTED_LANGUAGES.firstOrNull { it.code == settings.language }
            ?: SUPPORTED_LANGUAGES.first()
    }

    val headerScroll = rememberHeaderScroll(activeCategory to isSearching)
    val hub = activeCategory == null && !isSearching
    Scaffold(
        modifier = Modifier.nestedScroll(headerScroll),
        topBar = {
            IrisTopBar(
                large = hub,
                compact = headerScroll.compact,
                title = {
                    if (isSearching) {
                        IrisSearchField(searchQuery, { searchQuery = it },
                            stringResource(R.string.search_settings_placeholder), searchFocusRequester)
                    } else {
                        val headerTitleRes = when (activeCategory) {
                            SettingsCategory.APPEARANCE -> R.string.settings_section_appearance
                            SettingsCategory.LAYOUT -> R.string.settings_section_layout
                            SettingsCategory.VIEWER -> R.string.settings_section_viewer
                            SettingsCategory.PRIVACY_SECURITY -> R.string.settings_section_privacy_security
                            SettingsCategory.STORAGE -> R.string.settings_section_storage
                            null -> R.string.section_settings
                        }
                        Text(
                            text = stringResource(headerTitleRes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (isSearching) {
                            isSearching = false
                            searchQuery = ""
                        } else if (activeCategory != null) {
                            activeCategory = null
                        } else {
                            onBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (!isSearching) {
                        IconButton(onClick = { isSearching = true }) {
                            Icon(Icons.Outlined.Search, stringResource(R.string.action_search))
                        }
                    }
                },
            )
        }
    ) { scaffoldPadding ->
        val languageSectionTitle = stringResource(R.string.settings_section_language)
        val languageTitle = stringResource(R.string.settings_language_title)
        val languageSysDefault = stringResource(R.string.settings_language_system_default)
        val langLabel = if (currentLang.code.isEmpty()) {
            val sysLocale = getSystemDefaultLocale(context)
            "${currentLang.flag} $languageSysDefault (${sysLocale.getDisplayLanguage(sysLocale).replaceFirstChar { it.uppercase() }})"
        } else {
            "${currentLang.flag} ${currentLang.nativeName}"
        }
        val showLanguageSection = matches(languageSectionTitle) || matches(languageTitle, langLabel)

        val appearanceSectionTitle = stringResource(R.string.settings_section_appearance)
        val appearanceSectionMatch = matches(appearanceSectionTitle)
        val themeModeTitle = stringResource(R.string.settings_theme_mode)
        val themeSystemStr = stringResource(R.string.settings_theme_system)
        val themeLightStr = stringResource(R.string.settings_theme_light)
        val themeDarkStr = stringResource(R.string.settings_theme_dark)
        val showThemeMode = appearanceSectionMatch || matches(themeModeTitle, themeSystemStr, themeLightStr, themeDarkStr)
        val amoledTitle = stringResource(R.string.settings_amoled_black_title)
        val amoledDesc = stringResource(R.string.settings_amoled_black_desc)
        val showAmoled = appearanceSectionMatch || matches(amoledTitle, amoledDesc)
        val materialYouTitle = stringResource(R.string.settings_material_you_title)
        val materialYouDesc = stringResource(R.string.settings_material_you_desc)
        val showMaterialYou = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (appearanceSectionMatch || matches(materialYouTitle, materialYouDesc))

        val customAccentsTitle = stringResource(R.string.settings_custom_accents)
        val showCustomAccents = appearanceSectionMatch || matches(customAccentsTitle)
        val layoutSectionTitle = stringResource(R.string.settings_section_layout)
        val layoutSectionMatch = matches(layoutSectionTitle)
        val gridLayoutTitle = stringResource(R.string.settings_grid_layout_title)
        val gridLayoutMosaic = stringResource(R.string.settings_grid_layout_mosaic)
        val gridLayoutSquare = stringResource(R.string.settings_grid_layout_square)
        val showGridLayout = layoutSectionMatch || matches(gridLayoutTitle, gridLayoutMosaic, gridLayoutSquare)
        val animateGifsTitle = stringResource(R.string.settings_animate_gif_thumbs_title)
        val animateGifsDesc = stringResource(R.string.settings_animate_gif_thumbs_desc)
        val showAnimateGifs = layoutSectionMatch || matches(animateGifsTitle, animateGifsDesc)
        val groupRawJpegTitle = stringResource(R.string.settings_group_raw_jpeg_title)
        val groupRawJpegDesc = stringResource(R.string.settings_group_raw_jpeg_desc)
        val showGroupRawJpeg = layoutSectionMatch || matches(groupRawJpegTitle, groupRawJpegDesc, "raw", "dng", "jpeg")
        val timelineDateSourceTitle = stringResource(R.string.settings_timeline_date_source_title)
        val timelineDateSourceTaken = stringResource(R.string.settings_timeline_date_source_taken)
        val timelineDateSourceModified = stringResource(R.string.settings_timeline_date_source_modified)
        val timelineDateSourceAdded = stringResource(R.string.settings_timeline_date_source_added)
        val showTimelineDateSource = layoutSectionMatch || matches(
            timelineDateSourceTitle,
            timelineDateSourceTaken,
            timelineDateSourceModified,
            timelineDateSourceAdded,
            "sort",
            "exposure",
            "exif",
        )

        val viewerSectionTitle = stringResource(R.string.settings_section_viewer)
        val viewerSectionMatch = matches(viewerSectionTitle)
        val autoplayTitle = stringResource(R.string.settings_autoplay_video_title)
        val autoplayDesc = stringResource(R.string.settings_autoplay_video_desc)
        val showAutoplay = viewerSectionMatch || matches(autoplayTitle, autoplayDesc)
        val loopTitle = stringResource(R.string.settings_loop_video_title)
        val loopDesc = stringResource(R.string.settings_loop_video_desc)
        val showLoop = viewerSectionMatch || matches(loopTitle, loopDesc)
        val videoGesturesTitle = stringResource(R.string.settings_video_gesture_controls_title)
        val videoGesturesDesc = stringResource(R.string.settings_video_gesture_controls_desc)
        val showVideoGestures = viewerSectionMatch || matches(videoGesturesTitle, videoGesturesDesc)
        val filmstripTitle = stringResource(R.string.settings_show_filmstrip_title)
        val filmstripDesc = stringResource(R.string.settings_show_filmstrip_desc)
        val showFilmstrip = viewerSectionMatch || matches(filmstripTitle, filmstripDesc)

        val privacySectionTitle = stringResource(R.string.settings_section_privacy_security)
        val legacyBehaviorSectionTitle = stringResource(R.string.settings_section_behavior)
        val privacySectionMatch = matches(privacySectionTitle, legacyBehaviorSectionTitle)
        val showHiddenItemsTitle = stringResource(R.string.settings_show_hidden_items_title)
        val showHiddenItemsDesc = stringResource(R.string.settings_show_hidden_items_desc)
        val showHiddenItemsToggle = layoutSectionMatch || matches(showHiddenItemsTitle, showHiddenItemsDesc)
        val appLockTitle = stringResource(R.string.settings_app_lock_title)
        val appLockDesc = stringResource(R.string.settings_app_lock_desc)
        val changePinStr = stringResource(R.string.settings_change_pin)
        val bioUnlockTitle = stringResource(R.string.settings_biometric_unlock_title)
        val bioUnlockDesc = stringResource(R.string.settings_biometric_unlock_desc)
        val showAppLock = privacySectionMatch || matches(appLockTitle, appLockDesc, changePinStr, bioUnlockTitle, bioUnlockDesc)
        val storageAccessTitle = stringResource(R.string.settings_storage_access_title)
        val storageAccessDescGranted = stringResource(R.string.settings_storage_access_desc_granted)
        val storageAccessDescPrompt = stringResource(R.string.settings_storage_access_desc_prompt)
        val showStorageAccess = Build.VERSION.SDK_INT <= 29 &&
            (privacySectionMatch || matches(storageAccessTitle, storageAccessDescGranted, storageAccessDescPrompt))
        val confirmDeleteTitle = stringResource(R.string.settings_confirm_delete_title)
        val confirmDeleteDesc = stringResource(R.string.settings_confirm_delete_desc)
        val showConfirmDelete = privacySectionMatch || matches(confirmDeleteTitle, confirmDeleteDesc)
        val deleteModeTitle = stringResource(R.string.settings_delete_mode_title)
        val deleteModeDesc = stringResource(R.string.settings_delete_mode_desc)
        val deleteModeTrash = stringResource(R.string.settings_delete_mode_trash)
        val deleteModePerm = stringResource(R.string.settings_delete_mode_permanent)
        val deleteModeAsk = stringResource(R.string.settings_delete_mode_always_ask)
        val showDeleteMode = privacySectionMatch || matches(deleteModeTitle, deleteModeDesc, deleteModeTrash, deleteModePerm, deleteModeAsk)
        val systemTrashTitle = stringResource(R.string.settings_system_trash_title)
        val systemTrashDesc = stringResource(R.string.settings_system_trash_desc)
        val showSystemTrash = Build.VERSION.SDK_INT >= 30 &&
            (privacySectionMatch || matches(systemTrashTitle, systemTrashDesc))
        val prefEditorTitle = stringResource(R.string.settings_preferred_editor_title)
        val prefEditorDesc = stringResource(R.string.settings_preferred_editor_desc)
        val editorAsk = stringResource(R.string.settings_editor_always_ask)
        val editorBuiltin = stringResource(R.string.settings_editor_builtin)
        val editorExternal = stringResource(R.string.settings_editor_external)
        val editorResetLabel = stringResource(R.string.settings_editor_reset)
        val savedExternalEditorName = remember(settings.preferredEditorComponent) {
            resolveEditorLabel(context, settings.preferredEditorComponent)
        }
        val savedVideoEditorName = remember(settings.preferredVideoEditorComponent) {
            resolveEditorLabel(context, settings.preferredVideoEditorComponent)
        }
        val showPreferredEditor = viewerSectionMatch || matches(
            prefEditorTitle,
            prefEditorDesc,
            editorAsk,
            editorBuiltin,
            editorExternal,
            editorResetLabel,
            savedExternalEditorName.orEmpty(),
            savedVideoEditorName.orEmpty(),
            "video",
        )
        val overwriteTitle = stringResource(R.string.settings_editor_overwrite_title)
        val overwriteDesc = stringResource(R.string.settings_editor_overwrite_desc)
        val showOverwrite = viewerSectionMatch || matches(overwriteTitle, overwriteDesc)
        val secureSharingTitle = stringResource(R.string.settings_secure_sharing_title)
        val secureSharingModeTitle = stringResource(settings.secureSharingMode.getTitleRes())
        val secureSharingModeDesc = stringResource(settings.secureSharingMode.getDescriptionRes())
        val showSecureSharing = privacySectionMatch || matches(secureSharingTitle, secureSharingModeTitle, secureSharingModeDesc)

        val storageSectionTitle = stringResource(R.string.settings_section_storage)
        val storageSectionMatch = matches(storageSectionTitle)
        val showCloudBackup = storageSectionMatch || matches(
            stringResource(R.string.cloud_title), stringResource(R.string.cloud_description)
        )
        val showBackupRestore = storageSectionMatch || matches(
            stringResource(R.string.settings_backup_title),
            stringResource(R.string.settings_backup_desc),
            stringResource(R.string.settings_backup_export),
            stringResource(R.string.settings_backup_import),
            stringResource(R.string.settings_auto_backup_title),
            stringResource(R.string.settings_auto_backup_desc),
        )
        val rescanMediaLabel = stringResource(R.string.settings_rescan_media)
        val excludedFoldersLabel = stringResource(R.string.excluded_folders_title)
        val clearCacheLabel = stringResource(R.string.settings_clear_cache)
        val resetAllLabel = stringResource(R.string.settings_reset_all)
        val showRescanMedia = storageSectionMatch || matches(rescanMediaLabel)
        val showExcludedFoldersBtn = storageSectionMatch || matches(excludedFoldersLabel)
        val showClearCache = storageSectionMatch || matches(clearCacheLabel)
        val showResetAll = storageSectionMatch || matches(resetAllLabel)

        val aboutTitle = stringResource(R.string.library_about_title)
        val aboutSubtitle = stringResource(R.string.library_about_subtitle)
        val showAboutSection = matches(aboutTitle, aboutSubtitle)

        val hasAnyAppearance = showThemeMode || showAmoled || showMaterialYou || showCustomAccents
        val hasAnyLayout = showGridLayout || showAnimateGifs || showGroupRawJpeg || showTimelineDateSource || showHiddenItemsToggle
        val hasAnyViewer = showAutoplay || showLoop || showVideoGestures || showFilmstrip || showPreferredEditor || showOverwrite
        val hasAnyPrivacySecurity = showAppLock || showStorageAccess || showConfirmDelete ||
            showDeleteMode || showSystemTrash || showSecureSharing
        val hasAnyStorage = showCloudBackup || showBackupRestore || showRescanMedia || showExcludedFoldersBtn || showClearCache || showResetAll
        val hasAnyMatches = showLanguageSection || hasAnyAppearance || hasAnyLayout ||
            hasAnyViewer || hasAnyPrivacySecurity || hasAnyStorage || showAboutSection

        val hubAppearanceDesc = stringResource(R.string.settings_hub_appearance_desc)
        val hubLayoutDesc = stringResource(R.string.settings_hub_layout_desc)
        val hubViewerDesc = stringResource(R.string.settings_hub_viewer_desc)
        val hubPrivacyDesc = stringResource(R.string.settings_hub_privacy_desc)
        val hubStorageDesc = stringResource(R.string.settings_hub_storage_desc)

        val showAllForSearch = searchTokens.isNotEmpty()
        val currentViewKey = if (showAllForSearch) "search" else activeCategory?.name ?: "hub"

        AnimatedContent(
            targetState = currentViewKey,
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding),
            contentAlignment = Alignment.TopCenter,
            transitionSpec = {
                when {
                    targetState == "search" || initialState == "search" -> {
                        fadeIn(tween(150)) togetherWith fadeOut(tween(120))
                    }
                    targetState == "hub" -> {
                        (fadeIn(tween(180)) + slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 8 }) togetherWith
                            (fadeOut(tween(140)) + slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { it / 8 })
                    }
                    else -> {
                        (fadeIn(tween(180)) + slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 8 }) togetherWith
                            (fadeOut(tween(140)) + slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 8 })
                    }
                }
            },
            label = "settings_navigation"
        ) { viewKey ->
            if (viewKey == "hub") {
                LazyColumn(
                    modifier = Modifier.widthIn(max = 740.dp).fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "display") {
                        GroupLabel(stringResource(R.string.group_display))
                        SettingsHubGroupCard(listOf(
                            SettingsHubEntry(Icons.Outlined.Palette, 4, appearanceSectionTitle, hubAppearanceDesc) {
                                activeCategory = SettingsCategory.APPEARANCE
                            },
                            SettingsHubEntry(Icons.Outlined.GridView, 1, layoutSectionTitle, hubLayoutDesc) {
                                activeCategory = SettingsCategory.LAYOUT
                            },
                            SettingsHubEntry(Icons.Outlined.PlayCircle, 5, viewerSectionTitle, hubViewerDesc) {
                                activeCategory = SettingsCategory.VIEWER
                            },
                        ))
                    }
                    item(key = "privacy") {
                        GroupLabel(stringResource(R.string.group_privacy))
                        SettingsHubGroupCard(listOf(
                            SettingsHubEntry(Icons.Outlined.Security, 2, privacySectionTitle, hubPrivacyDesc) {
                                activeCategory = SettingsCategory.PRIVACY_SECURITY
                            },
                            SettingsHubEntry(Icons.Outlined.CleaningServices, 3, storageSectionTitle, hubStorageDesc) {
                                activeCategory = SettingsCategory.STORAGE
                            },
                        ))
                    }
                    item(key = "general") {
                        GroupLabel(stringResource(R.string.group_general))
                        SettingsHubGroupCard(listOf(
                            SettingsHubEntry(Icons.Outlined.Language, 4, languageTitle, langLabel) {
                                showLanguageDialog = true
                            },
                            SettingsHubEntry(Icons.Outlined.Info, 0, aboutTitle, aboutSubtitle) { onOpenAbout() },
                        ))
                    }
                }
            } else {
                val isSearchView = viewKey == "search"
                val selectedCategory = if (isSearchView) null else runCatching { SettingsCategory.valueOf(viewKey) }.getOrNull()
                LazyColumn(
                    modifier = Modifier.widthIn(max = 740.dp).fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
        if (isSearchView && !hasAnyMatches) {
            item(key = "settings_empty_search") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = stringResource(R.string.empty_search_settings, searchQuery.trim()),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Section: Language & Region
        if (isSearchView && showLanguageSection) {
        item {
            SettingsSectionHeader(Icons.Outlined.Language, languageSectionTitle)
        }

        item {
            Card(
                shape = MaterialTheme.shapes.large,
                onClick = { showLanguageDialog = true },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = languageTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = langLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForwardIos,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        }

        // Appearance & Theme
        if ((isSearchView && hasAnyAppearance) || selectedCategory == SettingsCategory.APPEARANCE) {
        if (isSearchView) {
            item {
                SettingsSectionHeader(Icons.Outlined.Palette, appearanceSectionTitle)
            }
        }

        item {
            val appearanceBlocks = buildList<@Composable () -> Unit> {
                if (showThemeMode) {
                    add {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(themeModeTitle, style = MaterialTheme.typography.titleMedium)
                            IrisSegments(
                                listOf(themeSystemStr, themeLightStr, themeDarkStr),
                                settings.themeMode.ordinal,
                                { preferences.setThemeMode(ThemeMode.entries[it]) },
                                Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                if (showAmoled) {
                    add {
                        SettingsSwitchRow(
                            title = amoledTitle,
                            subtitle = amoledDesc,
                            checked = settings.amoledBlack,
                            onCheckedChange = { preferences.setAmoledBlack(it) }
                        )
                    }
                }
                if (showMaterialYou) {
                    add {
                        SettingsSwitchRow(
                            title = materialYouTitle,
                            subtitle = materialYouDesc,
                            checked = settings.accentColor == AccentColor.MATERIAL_YOU,
                            onCheckedChange = { isChecked ->
                                preferences.setAccentColor(if (isChecked) AccentColor.MATERIAL_YOU else AccentColor.IRIS)
                            }
                        )
                    }
                }
                if (showCustomAccents) {
                    add {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(customAccentsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(
                                    AccentColor.IRIS to Brush.linearGradient(listOf(Color(0xFF8A4AF3), Color(0xFF6C5CE7))),
                                    AccentColor.LAPIS_MESOPOTAMIA to Brush.linearGradient(listOf(Color(0xFF1976D2), Color(0xFF0288D1))),
                                    AccentColor.EMERALD to Brush.linearGradient(listOf(Color(0xFF00897B), Color(0xFF26A69A))),
                                    AccentColor.ISHTAR_AMBER to Brush.linearGradient(listOf(Color(0xFFF57C00), Color(0xFFFFA726))),
                                    AccentColor.ROSE to Brush.linearGradient(listOf(Color(0xFFD81B60), Color(0xFFEC407A))),
                                    AccentColor.MONOCHROME to Brush.linearGradient(listOf(Color(0xFF18181B), Color(0xFFA1A1AA))),
                                ).forEach { (accent, brush) ->
                                    val isSelected = settings.accentColor == accent
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(brush)
                                            .clickable { preferences.setAccentColor(accent) }
                                            .then(
                                                if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), CircleShape)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                Icons.Outlined.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            SettingsSectionCard(appearanceBlocks)
        }
        }

        // Layout & Grid Customization
        if ((isSearchView && hasAnyLayout) || selectedCategory == SettingsCategory.LAYOUT) {
        if (isSearchView) {
            item {
                SettingsSectionHeader(Icons.Outlined.GridView, layoutSectionTitle)
            }
        }

        item {
            val layoutBlocks = buildList<@Composable () -> Unit> {
                if (showGridLayout) {
                    add {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(gridLayoutTitle, style = MaterialTheme.typography.titleMedium)
                            IrisSegments(
                                listOf(gridLayoutMosaic, gridLayoutSquare), settings.photoGridLayout.ordinal,
                                { preferences.setPhotoGridLayout(PhotoGridLayout.entries[it]) },
                                Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                if (showAnimateGifs) {
                    add {
                        SettingsSwitchRow(
                            title = animateGifsTitle,
                            subtitle = animateGifsDesc,
                            checked = settings.animateGifThumbnails,
                            onCheckedChange = { preferences.setAnimateGifThumbnails(it) }
                        )
                    }
                }
                if (showGroupRawJpeg) {
                    add {
                        SettingsSwitchRow(
                            title = groupRawJpegTitle,
                            subtitle = groupRawJpegDesc,
                            checked = settings.groupRawJpegPairs,
                            onCheckedChange = { preferences.setGroupRawJpegPairs(it) }
                        )
                    }
                }
                if (showTimelineDateSource) {
                    add {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                timelineDateSourceTitle,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                stringResource(settings.timelineDateSource.getDescriptionRes()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                com.iris.gallery.data.TimelineDateSource.entries.forEach { source ->
                                    FilterChip(
                                        selected = settings.timelineDateSource == source,
                                        onClick = { preferences.setTimelineDateSource(source) },
                                        label = {
                                            Text(
                                                stringResource(source.getTitleRes()),
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                if (showHiddenItemsToggle) {
                    add {
                        SettingsSwitchRow(
                            title = showHiddenItemsTitle,
                            subtitle = showHiddenItemsDesc,
                            checked = settings.showHiddenItems,
                            onCheckedChange = onToggleShowHiddenItems
                        )
                    }
                }
            }
            SettingsSectionCard(layoutBlocks)
        }
        }

        // Viewer & Playback
        if ((isSearchView && hasAnyViewer) || selectedCategory == SettingsCategory.VIEWER) {
        if (isSearchView) {
            item {
                SettingsSectionHeader(Icons.Outlined.PlayCircle, viewerSectionTitle)
            }
        }

        item {
            val viewerBlocks = buildList<@Composable () -> Unit> {
                if (showAutoplay) {
                    add {
                        SettingsSwitchRow(
                            title = autoplayTitle,
                            subtitle = autoplayDesc,
                            checked = settings.autoPlayVideo,
                            onCheckedChange = { preferences.setAutoPlayVideo(it) }
                        )
                    }
                }
                if (showLoop) {
                    add {
                        SettingsSwitchRow(
                            title = loopTitle,
                            subtitle = loopDesc,
                            checked = settings.loopVideo,
                            onCheckedChange = { preferences.setLoopVideo(it) }
                        )
                    }
                }
                if (showVideoGestures) {
                    add {
                        SettingsSwitchRow(
                            title = videoGesturesTitle,
                            subtitle = videoGesturesDesc,
                            checked = settings.videoGestureControls,
                            onCheckedChange = { preferences.setVideoGestureControls(it) }
                        )
                    }
                }
                if (showFilmstrip) {
                    add {
                        SettingsSwitchRow(
                            title = filmstripTitle,
                            subtitle = filmstripDesc,
                            checked = settings.showFilmstrip,
                            onCheckedChange = { preferences.setShowFilmstrip(it) }
                        )
                    }
                }
                if (showPreferredEditor) {
                    add {
                        val externalEditorName = savedExternalEditorName
                        val videoEditorName = savedVideoEditorName
                        val currentDefaultLabel = when (settings.preferredEditor) {
                            PreferredEditor.ALWAYS_ASK -> editorAsk
                            PreferredEditor.BUILT_IN -> editorBuiltin
                            PreferredEditor.EXTERNAL -> externalEditorName ?: editorExternal
                        }
                        val hasCustomDefault = settings.preferredEditor != PreferredEditor.ALWAYS_ASK ||
                            settings.preferredEditorComponent.isNotBlank()

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        prefEditorTitle,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        stringResource(R.string.settings_editor_current_default, currentDefaultLabel),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (hasCustomDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (hasCustomDefault) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                                if (hasCustomDefault) {
                                    TextButton(onClick = { preferences.resetPreferredEditor() }) {
                                        Text(stringResource(R.string.settings_editor_reset))
                                    }
                                }
                            }
                            Text(
                                prefEditorDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    modifier = Modifier.weight(1f),
                                    selected = settings.preferredEditor == PreferredEditor.ALWAYS_ASK,
                                    onClick = { preferences.resetPreferredEditor() },
                                    label = { Text(editorAsk, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                                )
                                FilterChip(
                                    modifier = Modifier.weight(1f),
                                    selected = settings.preferredEditor == PreferredEditor.BUILT_IN,
                                    onClick = { preferences.setPreferredEditor(PreferredEditor.BUILT_IN) },
                                    label = { Text(editorBuiltin, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                                )
                            }
                            if (settings.preferredVideoEditorComponent.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.settings_video_editor_default,
                                            videoEditorName ?: editorExternal,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = { preferences.resetPreferredVideoEditor() }) {
                                        Text(stringResource(R.string.settings_editor_reset))
                                    }
                                }
                            }
                        }
                    }
                }
                if (showOverwrite) {
                    add {
                        SettingsSwitchRow(
                            title = overwriteTitle,
                            subtitle = overwriteDesc,
                            checked = settings.editorOverwriteOriginal,
                            onCheckedChange = { preferences.setEditorOverwriteOriginal(it) }
                        )
                    }
                }
            }
            SettingsSectionCard(viewerBlocks)
        }
        }

        // Privacy & Security
        if ((isSearchView && hasAnyPrivacySecurity) || selectedCategory == SettingsCategory.PRIVACY_SECURITY) {
        if (isSearchView) {
            item {
                SettingsSectionHeader(Icons.Outlined.Security, privacySectionTitle)
            }
        }

        item {
            val privacyBlocks = buildList<@Composable () -> Unit> {
                if (showAppLock) {
                    add {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    SettingsSwitchRow(
                        title = appLockTitle,
                        subtitle = appLockDesc,
                        checked = settings.appLockEnabled && settings.hasPin,
                        onCheckedChange = { isChecked ->
                            if (isChecked) {
                                if (settings.hasPin) {
                                    preferences.setAppLockEnabled(true)
                                } else {
                                    showSetPinDialog = true
                                }
                            } else {
                                if (settings.hasPin) {
                                    showDisablePinDialog = true
                                } else {
                                    preferences.setAppLockEnabled(false)
                                }
                            }
                        }
                    )

                    if (settings.hasPin) {
                        OutlinedButton(
                            onClick = { showChangePinDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(changePinStr)
                        }

                        if (isBiometricHardwareAvailable(context)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                            SettingsSwitchRow(
                                title = bioUnlockTitle,
                                subtitle = bioUnlockDesc,
                                checked = settings.appLockBiometricsEnabled,
                                onCheckedChange = { preferences.setAppLockBiometricsEnabled(it) }
                            )
                        }
                    }
                        }
                    }
                }
                if (showStorageAccess) {
                    add {
                        val hasStorage = remember(context) { com.iris.gallery.data.StorageAccess.hasWriteAccess(context) }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    storageAccessTitle,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    if (hasStorage) storageAccessDescGranted
                                    else storageAccessDescPrompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (hasStorage) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Outlined.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            } else {
                                Button(
                                    onClick = {
                                        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                        runCatching { context.startActivity(intent) }
                                    }
                                ) {
                                    Text(stringResource(R.string.settings_storage_access_button))
                                }
                            }
                        }
                    }
                }
                if (showConfirmDelete) {
                    add {
                        SettingsSwitchRow(
                            title = confirmDeleteTitle,
                            subtitle = confirmDeleteDesc,
                            checked = settings.confirmDelete,
                            onCheckedChange = { preferences.setConfirmDelete(it) }
                        )
                    }
                }
                if (showDeleteMode) {
                    add {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            deleteModeTitle,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            deleteModeDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IrisSegments(
                            listOf(deleteModeTrash, deleteModePerm, deleteModeAsk), settings.deleteMode.ordinal,
                            { preferences.setDeleteMode(DeleteMode.entries[it]) },
                            Modifier.fillMaxWidth(),
                        )
                    }
                    }
                }
                if (showSystemTrash) {
                    add {
                        SettingsSwitchRow(
                            title = systemTrashTitle,
                            subtitle = systemTrashDesc,
                            checked = settings.useSystemTrash,
                            onCheckedChange = { preferences.setUseSystemTrash(it) }
                        )
                    }
                }
                if (showSecureSharing) {
                    add {
                        Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showSecureSharingDialog = true }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Security,
                                    contentDescription = null,
                                    tint = if (settings.secureSharingMode != SecureSharingMode.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    secureSharingTitle,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                secureSharingModeTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (settings.secureSharingMode != SecureSharingMode.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                secureSharingModeDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowForwardIos,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    }
                }
            }
            SettingsSectionCard(privacyBlocks)
        }
        }

        // Cache & Reset
        if ((isSearchView && hasAnyStorage) || selectedCategory == SettingsCategory.STORAGE) {
        if (isSearchView) {
            item {
                SettingsSectionHeader(Icons.Outlined.CleaningServices, storageSectionTitle)
            }
        }

        if (showCloudBackup) {
            item {
                Card(
                    onClick = onOpenCloud,
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.cloud_title)) },
                        supportingContent = { Text(stringResource(R.string.cloud_description)) },
                        leadingContent = { Icon(Icons.Outlined.CloudSync, null) },
                        trailingContent = { Icon(Icons.AutoMirrored.Outlined.ArrowForwardIos, null, Modifier.size(16.dp)) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            }
        }
        if (showBackupRestore) {
            item {
                BackupAndRestoreCard(
                    settings = settings,
                    preferences = preferences,
                    controller = backupController,
                )
            }
        }

        if (showRescanMedia || showExcludedFoldersBtn || showClearCache || showResetAll) {
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (showRescanMedia) {
                        OutlinedButton(
                            onClick = onRescanMedia,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(rescanMediaLabel)
                        }
                    }

                    if (showExcludedFoldersBtn) {
                        OutlinedButton(
                            onClick = { showExcludedFoldersDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.FolderOff, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(excludedFoldersLabel)
                        }
                    }

                    if (showClearCache) {
                        OutlinedButton(
                            onClick = ::clearCache,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.CleaningServices, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(clearCacheLabel)
                        }
                    }

                    if (showResetAll) {
                        OutlinedButton(
                            onClick = { showResetDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.RestartAlt, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(resetAllLabel)
                        }
                    }
                }
            }
        }
        }
        }

        // About Iris Gallery
        if (isSearchView && showAboutSection) {
        item {
            SettingsSectionHeader(Icons.Outlined.Info, aboutTitle)
        }

        item {
            Card(
                shape = MaterialTheme.shapes.large,
                onClick = onOpenAbout,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            aboutTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            aboutSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForwardIos,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        }
                }
            }
        }
    }

    if (showSetPinDialog) {
        PinSetupBottomSheet(
            onDismiss = { showSetPinDialog = false },
            onPinConfirmed = { pin ->
                preferences.setPin(pin)
                showSetPinDialog = false
                Toast.makeText(context, context.getString(R.string.toast_pin_enabled), Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showChangePinDialog) {
        PinChangeBottomSheet(
            onDismiss = { showChangePinDialog = false },
            onVerifyOldPin = { pin -> preferences.verifyPin(pin) },
            onNewPinConfirmed = { pin ->
                preferences.setPin(pin)
                showChangePinDialog = false
                Toast.makeText(context, context.getString(R.string.toast_pin_changed), Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showDisablePinDialog) {
        PinDisableBottomSheet(
            onDismiss = { showDisablePinDialog = false },
            onVerifyPin = { pin -> preferences.verifyPin(pin) },
            onSuccess = {
                preferences.removePin()
                showDisablePinDialog = false
                Toast.makeText(context, context.getString(R.string.toast_pin_disabled), Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.settings_reset_dialog_title)) },
            text = { Text(stringResource(R.string.settings_reset_dialog_desc)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val previousLanguage = settings.language
                        preferences.resetToDefaults()
                        com.iris.gallery.IrisPhotoWidget.refreshAll(context)
                        showResetDialog = false
                        Toast.makeText(context, context.getString(R.string.toast_settings_reset), Toast.LENGTH_SHORT).show()
                        if (previousLanguage.isNotEmpty()) {
                            setAppLanguage(context, "")
                        }
                    }
                ) {
                    Text(stringResource(R.string.settings_reset_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showLanguageDialog) {
        LanguageSelectionBottomSheet(
            currentLanguageCode = settings.language,
            onDismiss = { showLanguageDialog = false },
            onLanguageSelected = { code ->
                preferences.setLanguage(code)
                setAppLanguage(context, code)
            }
        )
    }

    if (showSecureSharingDialog) {
        AlertDialog(
            onDismissRequest = { showSecureSharingDialog = false },
            icon = {
                Icon(
                    Icons.Outlined.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = { Text(stringResource(R.string.settings_secure_sharing_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.settings_secure_sharing_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    SecureSharingMode.values().forEach { mode ->
                        val isSelected = settings.secureSharingMode == mode
                        val modeIcon = when (mode) {
                            SecureSharingMode.OFF -> Icons.Outlined.Share
                            SecureSharingMode.STRIP_LOCATION -> Icons.Outlined.LocationOff
                            SecureSharingMode.STRIP_ALL -> Icons.Outlined.Security
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 0.5.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    preferences.setSecureSharingMode(mode)
                                    showSecureSharingDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    modeIcon,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        stringResource(mode.getTitleRes()),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        stringResource(mode.getDescriptionRes()),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        preferences.setSecureSharingMode(mode)
                                        showSecureSharingDialog = false
                                    }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSecureSharingDialog = false }) {
                    Text(stringResource(R.string.action_done_editing))
                }
            }
        )
    }

    if (showExcludedFoldersDialog) {
        ExcludedFoldersDialog(
            excludedFolders = excludedFolders,
            availableAlbums = availableAlbums,
            onRemoveExcludedFolder = onRemoveExcludedFolder,
            onAddExcludedFolder = onAddExcludedFolder,
            onDismissRequest = { showExcludedFoldersDialog = false }
        )
    }
}

private fun getPathFromTreeUri(uri: Uri): String? {
    val authority = uri.authority.orEmpty()
    val docId = try {
        DocumentsContract.getTreeDocumentId(uri)
    } catch (_: Exception) {
        try {
            DocumentsContract.getDocumentId(uri)
        } catch (_: Exception) {
            uri.lastPathSegment.orEmpty()
        }
    }
    if (docId.isBlank()) return null
    if (authority == "com.android.externalstorage.documents" || authority.endsWith(".documents")) {
        val split = docId.split(":")
        val type = split.getOrNull(0).orEmpty()
        val relPath = if (split.size > 1) split[1].removePrefix("/") else ""
        return if (type.equals("primary", ignoreCase = true)) {
            if (relPath.isBlank()) "/storage/emulated/0" else "/storage/emulated/0/$relPath"
        } else if (type.isNotBlank()) {
            if (relPath.isBlank()) "/storage/$type" else "/storage/$type/$relPath"
        } else {
            relPath
        }
    }
    if (docId.startsWith("raw:")) {
        return docId.removePrefix("raw:")
    }
    if (docId.startsWith("/")) {
        return docId
    }
    return null
}

@Composable
fun ExcludedFoldersDialog(
    excludedFolders: Set<String>,
    availableAlbums: List<MediaAlbum> = emptyList(),
    onRemoveExcludedFolder: (String) -> Unit,
    onAddExcludedFolder: (String) -> Unit = {},
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    var showChooserDialog by remember { mutableStateOf(false) }
    var showAlbumPickerDialog by remember { mutableStateOf(false) }

    val openDocumentTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            val resolved = getPathFromTreeUri(uri)
            if (resolved != null && resolved.isNotBlank()) {
                val clean = resolved.trimEnd('/')
                if (clean in excludedFolders) {
                    Toast.makeText(context, R.string.dialog_folder_already_excluded, Toast.LENGTH_SHORT).show()
                } else {
                    onAddExcludedFolder(clean)
                    Toast.makeText(context, R.string.toast_folder_excluded, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.excluded_folders_title)) },
        text = {
            if (excludedFolders.isEmpty()) {
                Text(stringResource(R.string.no_excluded_folders), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)
                ) {
                    items(excludedFolders.toList()) { folderPath ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(folderPath.substringAfterLast('/'), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(folderPath, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = {
                                onRemoveExcludedFolder(folderPath)
                                Toast.makeText(context, R.string.toast_folder_unexcluded, Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { showChooserDialog = true }) {
                Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.action_add_excluded_folder))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.action_done_editing))
            }
        }
    )

    if (showChooserDialog) {
        AlertDialog(
            onDismissRequest = { showChooserDialog = false },
            title = { Text(stringResource(R.string.dialog_add_excluded_folder_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showChooserDialog = false
                                showAlbumPickerDialog = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Outlined.PhotoAlbum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.exclude_option_choose_album),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    stringResource(R.string.exclude_option_choose_album_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showChooserDialog = false
                                openDocumentTreeLauncher.launch(null)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.exclude_option_system_picker),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    stringResource(R.string.exclude_option_system_picker_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showChooserDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showAlbumPickerDialog) {
        AlertDialog(
            onDismissRequest = { showAlbumPickerDialog = false },
            title = { Text(stringResource(R.string.dialog_choose_album_to_exclude_title)) },
            text = {
                if (availableAlbums.isEmpty()) {
                    Text(
                        stringResource(R.string.no_albums_to_exclude),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)
                    ) {
                        items(availableAlbums, key = { it.id }) { album ->
                            val folderPath = remember(album) {
                                album.images.firstOrNull { it.path.isNotBlank() }?.let { File(it.path).parent }
                                    ?: File(album.cover.path).parent
                                    ?: ""
                            }
                            val isAlreadyExcluded = remember(folderPath, excludedFolders) {
                                folderPath.isNotBlank() && folderPath in excludedFolders
                            }

                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isAlreadyExcluded)
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                    else
                                        MaterialTheme.colorScheme.surfaceContainer
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isAlreadyExcluded) {
                                        if (folderPath.isNotBlank()) {
                                            val clean = folderPath.trimEnd('/')
                                            onAddExcludedFolder(clean)
                                            Toast.makeText(context, R.string.toast_folder_excluded, Toast.LENGTH_SHORT).show()
                                            showAlbumPickerDialog = false
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Card(
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.size(52.dp)
                                    ) {
                                        MediaThumbnail(album.cover, Modifier.fillMaxSize())
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = album.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isAlreadyExcluded) {
                                                stringResource(R.string.dialog_folder_already_excluded)
                                            } else {
                                                "${stringResource(R.string.album_items_count, album.images.size)} • $folderPath"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isAlreadyExcluded)
                                                MaterialTheme.colorScheme.error
                                            else
                                                MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAlbumPickerDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(blocks: List<@Composable () -> Unit>) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            blocks.forEachIndexed { index, block ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
                block()
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(icon: ImageVector, title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(
            value = checked, role = Role.Switch, onValueChange = onCheckedChange,
        ).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked, onCheckedChange = null,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                uncheckedTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.34f),
                uncheckedBorderColor = Color.Transparent,
                uncheckedThumbColor = Color.White,
            ),
            thumbContent = {},
        )
    }
}

private data class SettingsHubEntry(
    val icon: ImageVector,
    val tone: Int,
    val title: String,
    val subtitle: String,
    val onClick: () -> Unit,
)

@Composable
private fun SettingsHubGroupCard(entries: List<SettingsHubEntry>) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            entries.forEach { entry ->
                PreferenceLink(entry.icon, entry.tone, entry.title, entry.subtitle, entry.onClick)
            }
        }
    }
}
