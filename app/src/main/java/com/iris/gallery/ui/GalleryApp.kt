@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.iris.gallery.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.core.content.PermissionChecker
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.res.stringResource
import com.iris.gallery.data.MediaImage
import com.iris.gallery.data.ExifEditRequest
import com.iris.gallery.data.saveExifToMedia
import com.iris.gallery.data.resolveMediaUri
import com.iris.gallery.ui.GalleryViewModel
import com.iris.gallery.ui.EditorScreen
import com.iris.gallery.ui.AppLockScreen
import com.iris.gallery.data.SettingsPreferences
import com.iris.gallery.data.SettingsState
import androidx.compose.material.icons.outlined.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.FastOutSlowInEasing
import com.iris.gallery.data.AlbumAction
import com.iris.gallery.data.AlbumOperationResult
import com.iris.gallery.R
import java.io.File

private var isSessionAppUnlocked = false

enum class TrashFeedbackType {
    MOVED_TO_TRASH,
    RESTORED,
    PERMANENTLY_DELETED,
    MOVED_TO_ALBUM,
    COPIED_TO_ALBUM,
}

data class TrashFeedback(
    val type: TrashFeedbackType,
    val count: Int,
    val albumName: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

private fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        Manifest.permission.ACCESS_MEDIA_LOCATION,
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.ACCESS_MEDIA_LOCATION,
    )
    Build.VERSION.SDK_INT >= 29 -> arrayOf(
        Manifest.permission.READ_EXTERNAL_STORAGE,
        Manifest.permission.ACCESS_MEDIA_LOCATION,
    )
    else -> arrayOf(
        Manifest.permission.READ_EXTERNAL_STORAGE,
    )
}

private fun requiredPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT <= 29 -> mediaPermissions() + Manifest.permission.WRITE_EXTERNAL_STORAGE
    else -> mediaPermissions()
}

private fun hasMediaPermission(context: android.content.Context): Boolean {
    fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PermissionChecker.PERMISSION_GRANTED
    return when {
        Build.VERSION.SDK_INT >= 34 -> {
            // On Android 14+, user may choose "Select photos" which grants
            // READ_MEDIA_VISUAL_USER_SELECTED without the full media permissions.
            (granted(Manifest.permission.READ_MEDIA_IMAGES) && granted(Manifest.permission.READ_MEDIA_VIDEO)) ||
            granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        }
        else -> mediaPermissions().all { granted(it) }
    }
}

private fun hasStorageWritePermission(context: android.content.Context): Boolean {
    if (Build.VERSION.SDK_INT >= 30) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.WRITE_EXTERNAL_STORAGE
    ) == PermissionChecker.PERMISSION_GRANTED
}

/**
 * When only some originals could be deleted, keep the trash copies for the ones
 * that are already gone. Rolling all of them back would delete the only copy.
 */
private fun trashRollbackItems(moveResult: com.iris.gallery.data.TrashMoveResult): List<MediaImage> {
    val alreadyDeleted = moveResult.deletedOriginalIds
    return moveResult.trashedMedia.filterIndexed { index, _ ->
        moveResult.originalMedia.getOrNull(index)?.id !in alreadyDeleted
    }
}

private data class PendingMoveData(
    val mediaList: List<MediaImage>,
    val targetDir: java.io.File,
    val targetAlbumName: String,
    val alreadyMoved: List<MediaImage>,
    val callback: (AlbumOperationResult) -> Unit
)

@Composable
internal fun GalleryApp(
    settings: SettingsState,
    settingsPreferences: SettingsPreferences,
    requestedType: String? = null,
    initialViewUri: Uri? = null,
    initialEditMode: Boolean = false,
    initialMemories: Boolean = false,
    initialOpenLatest: Boolean = false,
    initialIntentGeneration: Long = 0L,
    onPick: ((MediaImage) -> Unit)? = null,
    viewModel: GalleryViewModel = viewModel(),
) {
    val context = LocalContext.current
    val permissions = remember { requiredPermissions() }
    var permitted by remember {
        mutableStateOf(hasMediaPermission(context))
    }
    var pendingWriteRequest by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permitted = hasMediaPermission(context)
        if (pendingWriteRequest) {
            pendingWriteRequest = false
            val message = if (hasStorageWritePermission(context)) {
                R.string.toast_storage_permission_granted
            } else {
                R.string.toast_storage_permission_needed
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    fun ensureStorageWrite(): Boolean {
        if (hasStorageWritePermission(context)) return true
        pendingWriteRequest = true
        permissionLauncher.launch(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE))
        return false
    }
    val coroutineScope = rememberCoroutineScope()
    var trashFeedback by remember { mutableStateOf<TrashFeedback?>(null) }
    var pendingPermanentDeleteMedia by remember { mutableStateOf<List<MediaImage>?>(null) }
    var pendingPermanentDeleteInternalMedia by remember { mutableStateOf<List<MediaImage>?>(null) }
    var pendingPermanentDeleteCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val pending = pendingPermanentDeleteMedia
        val pendingInternal = pendingPermanentDeleteInternalMedia
        val cb = pendingPermanentDeleteCallback
        pendingPermanentDeleteMedia = null
        pendingPermanentDeleteInternalMedia = null
        pendingPermanentDeleteCallback = null
        if (result.resultCode == Activity.RESULT_OK) {
            if (!pendingInternal.isNullOrEmpty()) {
                coroutineScope.launch {
                    val delIds = ((pending ?: emptyList()) + pendingInternal).map { it.id }.toSet()
                    val delPaths = ((pending ?: emptyList()) + pendingInternal).map { it.path }.toSet()
                    viewModel.markMediaDeleted(delIds, delPaths)
                    viewModel.deletePermanently(pendingInternal)
                    trashFeedback = TrashFeedback(TrashFeedbackType.PERMANENTLY_DELETED, (pending?.size ?: 0) + pendingInternal.size)
                    viewModel.checkForChanges()
                    cb?.invoke()
                }
            } else {
                if (pending != null) {
                    val delIds = pending.map { it.id }.toSet()
                    val delPaths = pending.map { it.path }.toSet()
                    viewModel.markMediaDeleted(delIds, delPaths)
                    trashFeedback = TrashFeedback(TrashFeedbackType.PERMANENTLY_DELETED, pending.size)
                }
                viewModel.checkForChanges()
                cb?.invoke()
            }
        }
    }
    var pendingRename by remember { mutableStateOf<Triple<MediaImage, String, (MediaImage?) -> Unit>?>(null) }
    val renameLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val pending = pendingRename
        pendingRename = null
        if (result.resultCode == Activity.RESULT_OK && pending != null) {
            val (media, newName, callback) = pending
            viewModel.renameMedia(media, newName) { updated ->
                callback(updated)
            }
        } else {
            pending?.third?.invoke(null)
        }
    }
    var pendingMetadata by remember { mutableStateOf<Triple<MediaImage, ContentValues, Pair<ExifEditRequest, ((MediaImage?) -> Unit)?>>?>(null) }
    val metadataWriteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        val pending = pendingMetadata
        pendingMetadata = null
        if (it.resultCode == Activity.RESULT_OK && pending != null) {
            val (media, values, reqAndCb) = pending
            val (request, callback) = reqAndCb
            coroutineScope.launch {
                val uri = canonicalMediaUri(context, media)
                withContext(Dispatchers.IO) {
                    saveExifToMedia(context, uri, media.path, request)
                    if (media.id > 0 && uri.toString().startsWith("content://media/")) {
                        runCatching { context.contentResolver.update(uri, values, null, null) }
                    }
                }
                if (media.path.isNotBlank() && !media.path.startsWith(context.filesDir.absolutePath)) {
                    android.media.MediaScannerConnection.scanFile(context, arrayOf(media.path), null, null)
                }
                val updated = viewModel.updateMediaMetadata(media, request)
                callback?.invoke(updated)
                Toast.makeText(context, R.string.toast_metadata_updated, Toast.LENGTH_SHORT).show()
            }
        } else {
            pending?.third?.second?.invoke(null)
        }
    }
    var isAppUnlocked by remember {
        mutableStateOf(!settings.appLockEnabled || !settings.hasPin || isSessionAppUnlocked)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentShowHiddenItems by androidx.compose.runtime.rememberUpdatedState(settings.showHiddenItems)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.flushPendingAutoBackup()
            } else if (event == Lifecycle.Event.ON_RESUME) {
                if (permitted) {
                    viewModel.checkForChanges()
                    if (currentShowHiddenItems) {
                        viewModel.refreshHiddenMedia()
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val cloudPreviews by viewModel.cloudPreviews.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val hiddenMedia by viewModel.hiddenMedia.collectAsStateWithLifecycle()
    val duplicateState by viewModel.duplicateState.collectAsStateWithLifecycle()

    var pendingMove by remember { mutableStateOf<PendingMoveData?>(null) }
    val moveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val pending = pendingMove
        pendingMove = null
        if (result.resultCode == Activity.RESULT_OK && pending != null) {
            coroutineScope.launch {
                val secondResult = viewModel.moveMediaToAlbum(pending.mediaList, pending.targetDir, pending.targetAlbumName)
                val totalMoved = pending.alreadyMoved + secondResult.movedMedia
                val totalSuccess = totalMoved.size
                val totalFailed = secondResult.failedCount
                val combinedResult = AlbumOperationResult(
                    successCount = totalSuccess,
                    failedCount = totalFailed,
                    targetAlbumName = pending.targetAlbumName,
                    action = AlbumAction.MOVE,
                    movedMedia = totalMoved,
                    successfulSourceMedia = secondResult.successfulSourceMedia,
                    failedMedia = secondResult.failedMedia
                )
                pending.callback(combinedResult)
            }
        } else {
            pending?.let { p ->
                val fallbackResult = AlbumOperationResult(
                    successCount = p.alreadyMoved.size,
                    failedCount = p.mediaList.size,
                    targetAlbumName = p.targetAlbumName,
                    action = AlbumAction.MOVE,
                    movedMedia = p.alreadyMoved,
                    successfulSourceMedia = emptyList(),
                    failedMedia = p.mediaList
                )
                p.callback(fallbackResult)
            }
        }
    }

    var pendingTrashMove by remember { mutableStateOf<com.iris.gallery.data.TrashMoveResult?>(null) }
    var pendingTrashCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
    val trashDeleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val pending = pendingTrashMove
        val cb = pendingTrashCallback
        pendingTrashMove = null
        pendingTrashCallback = null
        if (result.resultCode == Activity.RESULT_OK) {
            if (pending != null) {
                val delIds = pending.originalMedia.map { it.id }.toSet()
                val delPaths = pending.originalMedia.map { it.path }.toSet()
                viewModel.markMediaDeleted(delIds, delPaths)
            }
            viewModel.checkForChanges()
            val count = pending?.trashedMedia?.size ?: 0
            trashFeedback = TrashFeedback(TrashFeedbackType.MOVED_TO_TRASH, count)
            cb?.invoke()
        } else {
            pending?.let { moveResult ->
                coroutineScope.launch {
                    viewModel.rollbackTrashMove(trashRollbackItems(moveResult))
                    viewModel.checkForChanges()
                }
            }
        }
    }

    var pendingSystemTrashMedia by remember { mutableStateOf<List<MediaImage>?>(null) }
    var pendingSystemTrashCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingSystemTrashInternalMedia by remember { mutableStateOf<List<MediaImage>?>(null) }
    val systemTrashLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val items = pendingSystemTrashMedia
        val cb = pendingSystemTrashCallback
        val internalItems = pendingSystemTrashInternalMedia
        pendingSystemTrashMedia = null
        pendingSystemTrashCallback = null
        pendingSystemTrashInternalMedia = null
        if (result.resultCode == Activity.RESULT_OK && items != null) {
            val delIds = items.map { it.id }.toSet()
            val delPaths = items.map { it.path }.toSet()
            viewModel.markMediaDeleted(delIds, delPaths)
            if (internalItems.isNullOrEmpty()) {
                viewModel.checkForChanges()
                trashFeedback = TrashFeedback(TrashFeedbackType.MOVED_TO_TRASH, items.size)
                cb?.invoke()
            } else {
                coroutineScope.launch {
                    val moveResult = viewModel.moveToTrash(internalItems)
                    viewModel.checkForChanges()
                    trashFeedback = TrashFeedback(TrashFeedbackType.MOVED_TO_TRASH, items.size + moveResult.trashedMedia.size)
                    cb?.invoke()
                }
            }
        }
    }

    var pendingSystemRestoreMedia by remember { mutableStateOf<List<MediaImage>?>(null) }
    var pendingSystemRestoreInternalMedia by remember { mutableStateOf<List<MediaImage>?>(null) }
    var pendingSystemRestoreCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
    val systemRestoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val items = pendingSystemRestoreMedia
        val internalItems = pendingSystemRestoreInternalMedia
        val cb = pendingSystemRestoreCallback
        pendingSystemRestoreMedia = null
        pendingSystemRestoreInternalMedia = null
        pendingSystemRestoreCallback = null
        if (result.resultCode == Activity.RESULT_OK && items != null) {
            val ids = items.map { it.id }.toSet()
            val paths = items.map { it.path }.toSet()
            viewModel.restoreSystemTrash(ids, paths)
            if (internalItems.isNullOrEmpty()) {
                trashFeedback = TrashFeedback(TrashFeedbackType.RESTORED, items.size)
                cb?.invoke()
            } else {
                coroutineScope.launch {
                    val internalResult = viewModel.restoreFromTrash(internalItems)
                    val totalRestored = items.size + internalResult.restored.size
                    trashFeedback = TrashFeedback(TrashFeedbackType.RESTORED, totalRestored)
                    if (internalResult.failed > 0) {
                        Toast.makeText(context, context.getString(R.string.toast_restore_failed_count, internalResult.failed), Toast.LENGTH_LONG).show()
                    }
                    if (totalRestored > 0) {
                        cb?.invoke()
                    }
                }
            }
        }
    }

    var standaloneExternalMedia by remember { mutableStateOf<MediaImage?>(null) }
    var standaloneEditorMedia by remember { mutableStateOf<MediaImage?>(null) }

    LaunchedEffect(initialViewUri, initialEditMode, permitted, initialIntentGeneration) {
        if (!permitted && initialViewUri != null) {
            val resolved = withContext(Dispatchers.IO) { resolveMediaUri(context, initialViewUri) }
            if (initialEditMode) {
                standaloneEditorMedia = resolved
                standaloneExternalMedia = null
            } else {
                standaloneExternalMedia = resolved
                standaloneEditorMedia = null
            }
        }
    }

    LaunchedEffect(permitted) {
        if (permitted) {
            viewModel.checkForChanges()
            viewModel.registerObserver()
            viewModel.rescanNewFilesInBackground()
        }
    }
    LaunchedEffect(Unit) {
        com.iris.gallery.data.AutoBackupScheduler.scheduleFromSettings(context)
    }

    if (!permitted) {
        if (standaloneEditorMedia != null) {
            EditorScreen(standaloneEditorMedia!!, onClose = { standaloneEditorMedia = null }, onSaved = { saved, overwritten ->
                if (saved) standaloneEditorMedia = null
                val msg = if (!saved) {
                    context.getString(R.string.toast_edited_failed)
                } else if (overwritten) {
                    context.getString(R.string.toast_edited_overwritten)
                } else {
                    context.getString(R.string.toast_edited_saved)
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            })
        } else if (standaloneExternalMedia != null) {
            androidx.compose.runtime.key(standaloneExternalMedia!!.uri, initialIntentGeneration) {
            PhotoViewer(
                images = listOf(standaloneExternalMedia!!),
                initialPage = 0,
                favorites = emptySet(),
                autoPlay = settings.autoPlayVideo,
                loop = settings.loopVideo,
                videoDoubleTapToZoom = settings.videoDoubleTapToZoom,
                videoGestureControls = settings.videoGestureControls,
                secureSharingMode = settings.secureSharingMode,
                onSetSecureSharingMode = { settingsPreferences.setSecureSharingMode(it) },
                dismissedSecureSharingTip = settings.dismissedSecureSharingTip,
                onDismissSecureSharingTip = { settingsPreferences.setDismissedSecureSharingTip(true) },
                showViewerUserComments = settings.showViewerUserComments,
                viewerHeaderStyle = settings.viewerHeaderStyle,
                showViewerPageCount = settings.showViewerPageCount,
                showViewerTime = settings.showViewerTime,
                showFilmstrip = settings.showFilmstrip,
                dismissedFilmstripTip = settings.dismissedFilmstripTip,
                onDismissFilmstripTip = { settingsPreferences.setDismissedFilmstripTip(true) },
                pinchToRotate = settings.pinchToRotate,
                showImageRotateButton = settings.showImageRotateButton,
                dismissedRotateTip = settings.dismissedRotateTip,
                onDismissRotateTip = { settingsPreferences.setDismissedRotateTip(true) },
                doubleTapZoomLevel = settings.doubleTapZoomLevel,
                multiStageZoom = settings.multiStageZoom,
                timelineDateFormat = settings.timelineDateFormat,
                customTimelineDateFormat = settings.customTimelineDateFormat,
                smartYearHiding = settings.smartYearHiding,
                isInTrash = false,
                confirmDeleteSetting = settings.confirmDelete,
                deleteMode = settings.deleteMode,
                videoMuted = settings.videoMuted,
                onSetVideoMuted = { settingsPreferences.setVideoMuted(it) },
                preferredEditor = settings.preferredEditor,
                preferredEditorComponent = settings.preferredEditorComponent,
                lastUsedEditorId = settings.lastUsedEditorId,
                preferredVideoEditorComponent = settings.preferredVideoEditorComponent,
                lastUsedVideoEditorId = settings.lastUsedVideoEditorId,
                onSetPreferredEditor = { settingsPreferences.setPreferredEditor(it) },
                onSetPreferredExternalEditor = { settingsPreferences.setPreferredExternalEditor(it) },
                onSetLastUsedEditorId = { settingsPreferences.setLastUsedEditorId(it) },
                onSetPreferredVideoEditor = { settingsPreferences.setPreferredVideoEditorComponent(it) },
                onSetLastUsedVideoEditorId = { settingsPreferences.setLastUsedVideoEditorId(it) },
                availableAlbums = emptyList(),
                onToggleFavorite = { },
                onClose = { standaloneExternalMedia = null },
                onDelete = { items, _ ->
                    val deleted = items.any { item ->
                        runCatching { context.contentResolver.delete(item.uri, null, null) > 0 }
                            .onFailure { android.util.Log.w("IrisGallery", "standalone delete failed", it) }
                            .getOrDefault(false)
                    }
                    if (deleted) {
                        standaloneExternalMedia = null
                    } else {
                        Toast.makeText(context, context.getString(R.string.toast_could_not_request_removal), Toast.LENGTH_SHORT).show()
                    }
                },
                onRestore = { _, _ -> },
                onEditMetadata = { _, _ -> },
                onEdit = { standaloneEditorMedia = it; standaloneExternalMedia = null },
                onMoveToAlbum = { _, _, _, cb -> cb(AlbumOperationResult(0, 0, "", AlbumAction.MOVE)) },
                onCopyToAlbum = { _, _, _, cb -> cb(AlbumOperationResult(0, 0, "", AlbumAction.COPY)) },
            )
            }
        } else {
            PermissionScreen { permissionLauncher.launch(permissions) }
        }
    } else {
        AnimatedContent(
            targetState = (!settings.appLockEnabled || !settings.hasPin || isAppUnlocked),
            transitionSpec = {
                (fadeIn(animationSpec = tween(320, easing = FastOutSlowInEasing)) +
                 scaleIn(initialScale = 0.94f, animationSpec = tween(320, easing = FastOutSlowInEasing)))
                    .togetherWith(
                        fadeOut(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                        scaleOut(targetScale = 1.06f, animationSpec = tween(220, easing = FastOutSlowInEasing))
                    )
            },
            label = "AppLockTransition"
        ) { unlocked ->
            if (!unlocked) {
                AppLockScreen(
                    isPicker = onPick != null,
                    biometricsEnabled = settings.appLockBiometricsEnabled,
                    onVerifyPin = { pin -> settingsPreferences.verifyPin(pin) },
                    pinLockoutRemainingMs = { settingsPreferences.pinLockoutRemainingMs() },
                    onResetLock = {
                        settingsPreferences.removePin()
                        Toast.makeText(context, R.string.app_lock_reset_success, Toast.LENGTH_LONG).show()
                    },
                    onUnlocked = {
                        isSessionAppUnlocked = true
                        isAppUnlocked = true
                    }
                )
            } else {
                val visibleMedia = remember(state.images, cloudPreviews, onPick != null, hiddenMedia, settings.showHiddenItems, settings.groupRawJpegPairs, settings.timelineDateSource, requestedType, libraryState.excludedFolders) {
                    val merged = if (settings.showHiddenItems && hiddenMedia.isNotEmpty()) {
                        val existingPaths = state.images.mapTo(HashSet(state.images.size)) { it.path }
                        val extras = hiddenMedia.filter { it.path.isNotBlank() && it.path !in existingPaths }
                        if (extras.isEmpty()) state.images
                        else state.images + extras
                    } else {
                        state.images
                    }
                    val requested = when {
                        requestedType?.startsWith("image/") == true -> merged.filterNot { it.isVideo }
                        requestedType?.startsWith("video/") == true -> merged.filter { it.isVideo }
                        else -> merged
                    }
                    val combined = if (onPick == null) com.iris.gallery.cloud.mergeCloudPhotos(requested, cloudPreviews) else requested
                    val filtered = combined.filterNot { isPathExcluded(it.albumPath, libraryState.excludedFolders) }
                    val canGroupRawPairs = settings.groupRawJpegPairs &&
                        (requestedType == null || requestedType == "*/*" || requestedType == "image/*")
                    val grouped = if (canGroupRawPairs) com.iris.gallery.data.groupRawJpegPairs(filtered) else filtered
                    if (cloudPreviews.isEmpty() && settings.timelineDateSource == com.iris.gallery.data.TimelineDateSource.DATE_TAKEN &&
                        (!settings.showHiddenItems || hiddenMedia.isEmpty())
                    ) {
                        grouped
                    } else {
                        grouped.sortedWith(com.iris.gallery.data.timelineComparator(settings.timelineDateSource))
                    }
                }
                var showHiddenAccessDialog by remember { mutableStateOf(false) }
                var awaitingHiddenAllFilesAccessGrant by remember { mutableStateOf(false) }
                DisposableEffect(lifecycleOwner) {
                    val hiddenAccessObserver = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME && awaitingHiddenAllFilesAccessGrant) {
                            awaitingHiddenAllFilesAccessGrant = false
                            if (Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()) {
                                settingsPreferences.setShowHiddenItems(true)
                                viewModel.refreshHiddenMedia()
                            }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(hiddenAccessObserver)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(hiddenAccessObserver) }
                }

                val onRescanMedia: () -> Unit = {
                    Toast.makeText(context, R.string.toast_rescan_started, Toast.LENGTH_SHORT).show()
                    viewModel.rescanMedia {
                        Toast.makeText(context, R.string.toast_rescan_completed, Toast.LENGTH_SHORT).show()
                    }
                }
                AnimatedContent(
                    targetState = settings.language,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(280, easing = FastOutSlowInEasing)) +
                         scaleIn(initialScale = 0.98f, animationSpec = tween(280, easing = FastOutSlowInEasing)))
                            .togetherWith(
                                fadeOut(animationSpec = tween(180, easing = FastOutSlowInEasing)) +
                                scaleOut(targetScale = 1.01f, animationSpec = tween(180, easing = FastOutSlowInEasing))
                            )
                    },
                    label = "language_transition"
                ) { _ ->
                    GalleryScaffold(
                        trashFeedback = trashFeedback,
                        onTrashFeedbackChange = { trashFeedback = it },
                        settings = settings,
                        settingsPreferences = settingsPreferences,
                        images = visibleMedia,
                        trashed = state.trashed,
                        pinnedAlbums = libraryState.pinnedAlbums,
                        albumCovers = libraryState.albumCovers,
                        albumSort = libraryState.albumSort,
                        albumOrder = libraryState.albumOrder,
                        albumMediaSort = libraryState.albumMediaSort,
                        albumMediaSortOverrides = libraryState.albumMediaSortOverrides,
                        albumGroups = libraryState.albumGroups,
                        loading = state.loading,
                        error = state.error,
                        favorites = remember(favorites, cloudPreviews) {
                            favorites + cloudPreviews.filter { it.cloud?.sourceId in favorites }.map { it.id }
                        },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onTogglePinnedAlbum = viewModel::togglePinnedAlbum,
                        onSetAlbumCover = viewModel::setAlbumCover,
                        onSetAlbumSort = viewModel::setAlbumSort,
                        onSetAlbumOrder = viewModel::setAlbumOrder,
                        onSetAlbumMediaSort = viewModel::setAlbumMediaSort,
                        onSetAlbumMediaSortOverride = viewModel::setAlbumMediaSortOverride,
                        onCreateAlbumGroup = { name, ids -> viewModel.createAlbumGroup(name, ids) },
                        onRenameAlbumGroup = viewModel::renameAlbumGroup,
                        onSetAlbumGroupCover = viewModel::setAlbumGroupCover,
                        onDeleteAlbumGroup = viewModel::deleteAlbumGroup,
                        onSetAlbumGroupMembers = viewModel::setAlbumGroupMembers,
                        onAddAlbumToGroup = viewModel::addAlbumToGroup,
                        onRemoveAlbumFromGroup = viewModel::removeAlbumFromGroup,
                        onToggleShowHiddenItems = { show ->
                            if (show && Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
                                showHiddenAccessDialog = true
                            } else {
                                settingsPreferences.setShowHiddenItems(show)
                            }
                        },
                        excludedFolders = libraryState.excludedFolders,
                        onAddExcludedFolder = viewModel::addExcludedFolder,
                        onRemoveExcludedFolder = viewModel::removeExcludedFolder,
                        onPick = onPick,
                        onTrash = trash@{ media, onConfirmed ->
                            val needsWrite = media.any { it.id > 0 && !it.path.startsWith(context.filesDir.absolutePath) }
                            if (needsWrite && !ensureStorageWrite()) return@trash
                            if (media.isNotEmpty()) {
                                val systemMedia = media.filter { it.id > 0 && !it.path.startsWith(context.filesDir.absolutePath) }
                                val internalMedia = media.filter { it.id < 0 || it.path.startsWith(context.filesDir.absolutePath) }
                                if (settings.useSystemTrash && Build.VERSION.SDK_INT >= 30 && systemMedia.isNotEmpty()) {
                                    val uris = systemMedia.map { canonicalMediaUri(context, it) }
                                    val request = runCatching {
                                        MediaStore.createTrashRequest(context.contentResolver, uris, true)
                                    }.onFailure {
                                        android.util.Log.e("IrisTrash", "createTrashRequest failed for uris: $uris", it)
                                    }.getOrNull()

                                    if (request != null) {
                                        pendingSystemTrashMedia = systemMedia
                                        pendingSystemTrashCallback = onConfirmed
                                        pendingSystemTrashInternalMedia = internalMedia
                                        systemTrashLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                                    } else {
                                        // Fallback to in-app trash if platform trash request fails
                                        coroutineScope.launch {
                                            val moveResult = viewModel.moveToTrash(media)
                                            if (moveResult.trashedMedia.isNotEmpty()) {
                                                val alreadyDeletedTrash = moveResult.originalMedia.filter { it.id in moveResult.deletedOriginalIds }
                                                if (alreadyDeletedTrash.isNotEmpty()) {
                                                    viewModel.markMediaDeleted(alreadyDeletedTrash.map { it.id }.toSet(), alreadyDeletedTrash.map { it.path }.toSet())
                                                }
                                                val remainingTrashOriginals = moveResult.originalMedia.filter { it.id !in moveResult.deletedOriginalIds }
                                                if (moveResult.silentSuccess || remainingTrashOriginals.isEmpty()) {
                                                    val delIds = moveResult.originalMedia.map { it.id }.toSet()
                                                    val delPaths = moveResult.originalMedia.map { it.path }.toSet()
                                                    viewModel.markMediaDeleted(delIds, delPaths)
                                                    viewModel.checkForChanges()
                                                    trashFeedback = TrashFeedback(TrashFeedbackType.MOVED_TO_TRASH, moveResult.trashedMedia.size)
                                                    onConfirmed?.invoke()
                                                } else if (Build.VERSION.SDK_INT >= 30) {
                                                    runCatching {
                                                        pendingTrashMove = moveResult
                                                        pendingTrashCallback = onConfirmed
                                                        val delRequest = MediaStore.createDeleteRequest(
                                                            context.contentResolver,
                                                            remainingTrashOriginals.map { canonicalMediaUri(context, it) }
                                                        )
                                                        trashDeleteLauncher.launch(IntentSenderRequest.Builder(delRequest.intentSender).build())
                                                    }.onFailure {
                                                        val allDeleted = remainingTrashOriginals.all { item ->
                                                            runCatching {
                                                                context.contentResolver.delete(canonicalMediaUri(context, item), null, null) > 0 ||
                                                                java.io.File(item.path).delete() ||
                                                                (item.path.isNotBlank() && !java.io.File(item.path).exists())
                                                            }.getOrDefault(false)
                                                        }
                                                        if (allDeleted) {
                                                            val delIds = moveResult.originalMedia.map { it.id }.toSet()
                                                            val delPaths = moveResult.originalMedia.map { it.path }.toSet()
                                                            viewModel.markMediaDeleted(delIds, delPaths)
                                                            viewModel.checkForChanges()
                                                            trashFeedback = TrashFeedback(TrashFeedbackType.MOVED_TO_TRASH, moveResult.trashedMedia.size)
                                                            onConfirmed?.invoke()
                                                        } else {
                                                            pendingTrashMove = null
                                                            pendingTrashCallback = null
                                                            viewModel.rollbackTrashMove(trashRollbackItems(moveResult))
                                                            Toast.makeText(context, context.getString(R.string.toast_could_not_request_removal), Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    coroutineScope.launch {
                                        val moveResult = viewModel.moveToTrash(media)
                                        if (moveResult.trashedMedia.isNotEmpty()) {
                                            val alreadyDeletedTrash = moveResult.originalMedia.filter { it.id in moveResult.deletedOriginalIds }
                                            if (alreadyDeletedTrash.isNotEmpty()) {
                                                viewModel.markMediaDeleted(alreadyDeletedTrash.map { it.id }.toSet(), alreadyDeletedTrash.map { it.path }.toSet())
                                            }
                                            val remainingTrashOriginals = moveResult.originalMedia.filter { it.id !in moveResult.deletedOriginalIds }
                                            if (moveResult.silentSuccess || remainingTrashOriginals.isEmpty()) {
                                                val delIds = moveResult.originalMedia.map { it.id }.toSet()
                                                val delPaths = moveResult.originalMedia.map { it.path }.toSet()
                                                viewModel.markMediaDeleted(delIds, delPaths)
                                                viewModel.checkForChanges()
                                                trashFeedback = TrashFeedback(TrashFeedbackType.MOVED_TO_TRASH, moveResult.trashedMedia.size)
                                                onConfirmed?.invoke()
                                            } else if (Build.VERSION.SDK_INT >= 30) {
                                                runCatching {
                                                    pendingTrashMove = moveResult
                                                    pendingTrashCallback = onConfirmed
                                                    val request = MediaStore.createDeleteRequest(
                                                        context.contentResolver,
                                                        remainingTrashOriginals.map { canonicalMediaUri(context, it) }
                                                    )
                                                    trashDeleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                                                }.onFailure {
                                                    val allDeleted = remainingTrashOriginals.all { item ->
                                                        runCatching {
                                                            context.contentResolver.delete(canonicalMediaUri(context, item), null, null) > 0 ||
                                                            java.io.File(item.path).delete() ||
                                                            (item.path.isNotBlank() && !java.io.File(item.path).exists())
                                                        }.getOrDefault(false)
                                                    }
                                                    if (allDeleted) {
                                                        val delIds = moveResult.originalMedia.map { it.id }.toSet()
                                                        val delPaths = moveResult.originalMedia.map { it.path }.toSet()
                                                        viewModel.markMediaDeleted(delIds, delPaths)
                                                        viewModel.checkForChanges()
                                                        trashFeedback = TrashFeedback(TrashFeedbackType.MOVED_TO_TRASH, moveResult.trashedMedia.size)
                                                        onConfirmed?.invoke()
                                                    } else {
                                                        pendingTrashMove = null
                                                        pendingTrashCallback = null
                                                        viewModel.rollbackTrashMove(trashRollbackItems(moveResult))
                                                        Toast.makeText(context, context.getString(R.string.toast_could_not_request_removal), Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            } else {
                                                val allDeleted = remainingTrashOriginals.all { item ->
                                                    runCatching {
                                                        context.contentResolver.delete(canonicalMediaUri(context, item), null, null) > 0 ||
                                                        java.io.File(item.path).delete() ||
                                                        (item.path.isNotBlank() && !java.io.File(item.path).exists())
                                                    }.getOrDefault(false)
                                                }
                                                if (allDeleted) {
                                                    val delIds = moveResult.originalMedia.map { it.id }.toSet()
                                                    val delPaths = moveResult.originalMedia.map { it.path }.toSet()
                                                    viewModel.markMediaDeleted(delIds, delPaths)
                                                    viewModel.checkForChanges()
                                                    trashFeedback = TrashFeedback(TrashFeedbackType.MOVED_TO_TRASH, moveResult.trashedMedia.size)
                                                    onConfirmed?.invoke()
                                                } else {
                                                    viewModel.rollbackTrashMove(trashRollbackItems(moveResult))
                                                    Toast.makeText(context, context.getString(R.string.toast_could_not_request_removal), Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        onRestore = { media, onConfirmed ->
                            if (media.isNotEmpty()) {
                                val systemMedia = media.filter { it.id > 0 && !it.path.startsWith(context.filesDir.absolutePath) }
                                val internalMedia = media.filter { it.id < 0 || it.path.startsWith(context.filesDir.absolutePath) }
                                if (Build.VERSION.SDK_INT >= 30 && systemMedia.isNotEmpty()) {
                                    runCatching {
                                        pendingSystemRestoreMedia = systemMedia
                                        pendingSystemRestoreInternalMedia = internalMedia
                                        pendingSystemRestoreCallback = onConfirmed
                                        val uris = systemMedia.map { canonicalMediaUri(context, it) }
                                        val request = MediaStore.createTrashRequest(context.contentResolver, uris, false)
                                        systemRestoreLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                                    }.onFailure {
                                        pendingSystemRestoreMedia = null
                                        pendingSystemRestoreInternalMedia = null
                                        pendingSystemRestoreCallback = null
                                        coroutineScope.launch {
                                            if (internalMedia.isNotEmpty()) {
                                                val internalResult = viewModel.restoreFromTrash(internalMedia)
                                                if (internalResult.restored.isNotEmpty()) {
                                                    trashFeedback = TrashFeedback(TrashFeedbackType.RESTORED, internalResult.restored.size)
                                                    onConfirmed?.invoke()
                                                }
                                                Toast.makeText(
                                                    context,
                                                    context.getString(R.string.toast_restore_failed_count, systemMedia.size + internalResult.failed),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            } else {
                                                Toast.makeText(
                                                    context,
                                                    context.getString(R.string.toast_restore_failed_count, systemMedia.size),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    }
                                } else {
                                    coroutineScope.launch {
                                        val result = viewModel.restoreFromTrash(media)
                                        if (result.restored.isNotEmpty()) {
                                            trashFeedback = TrashFeedback(TrashFeedbackType.RESTORED, result.restored.size)
                                            onConfirmed?.invoke()
                                        }
                                        if (result.failed > 0) {
                                            Toast.makeText(context, context.getString(R.string.toast_restore_failed_count, result.failed), Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            }
                        },
                        // Only the verified MediaStore rows. Never fall back to deleting by
                        // path or purging an older trash entry with the same filename.
                        onRemoveVerifiedOriginals = remove@{ originals, onRemoved ->
                            if (!ensureStorageWrite()) return@remove
                            if (Build.VERSION.SDK_INT >= 30) {
                                try {
                                    val request = MediaStore.createDeleteRequest(
                                        context.contentResolver, originals.map { it.uri }
                                    )
                                    pendingPermanentDeleteMedia = originals
                                    pendingPermanentDeleteInternalMedia = null
                                    pendingPermanentDeleteCallback = onRemoved
                                    deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                                } catch (_: Exception) {
                                    pendingPermanentDeleteMedia = null
                                    pendingPermanentDeleteCallback = null
                                    Toast.makeText(context, R.string.toast_could_not_request_removal, Toast.LENGTH_LONG).show()
                                }
                            } else {
                                coroutineScope.launch {
                                    val removed = withContext(Dispatchers.IO) {
                                        originals.filter { item ->
                                            runCatching { context.contentResolver.delete(item.uri, null, null) == 1 }.getOrDefault(false)
                                        }
                                    }
                                    if (removed.isNotEmpty()) {
                                        viewModel.markMediaDeleted(removed.map { it.id }, removed.map { it.path })
                                        onRemoved()
                                    }
                                    if (removed.size != originals.size) {
                                        Toast.makeText(context, R.string.toast_could_not_request_removal, Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        },
                        onDeletePermanently = deletePermanently@{ media, onConfirmed ->
                            val needsWrite = media.any { it.id > 0 && !it.path.startsWith(context.filesDir.absolutePath) }
                            if (needsWrite && !ensureStorageWrite()) return@deletePermanently
                            if (media.isNotEmpty()) {
                                val internalItems = media.filter { it.id < 0 || it.path.startsWith(context.filesDir.absolutePath) }
                                val externalItems = media.filter { it.id > 0 && !it.path.startsWith(context.filesDir.absolutePath) }
                                coroutineScope.launch {
                                    if (externalItems.isEmpty()) {
                                        val delIds = internalItems.map { it.id }.toSet()
                                        val delPaths = internalItems.map { it.path }.toSet()
                                        viewModel.markMediaDeleted(delIds, delPaths)
                                        viewModel.deletePermanently(internalItems)
                                        trashFeedback = TrashFeedback(TrashFeedbackType.PERMANENTLY_DELETED, internalItems.size)
                                        onConfirmed?.invoke()
                                    } else if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
                                        runCatching {
                                            val request = MediaStore.createDeleteRequest(
                                                context.contentResolver,
                                                externalItems.map { canonicalMediaUri(context, it) }
                                            )
                                            pendingPermanentDeleteMedia = externalItems
                                            pendingPermanentDeleteInternalMedia = internalItems.takeIf { it.isNotEmpty() }
                                            pendingPermanentDeleteCallback = onConfirmed
                                            deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                                        }.onFailure {
                                            val allDeleted = externalItems.all { item ->
                                                runCatching {
                                                    val uri = canonicalMediaUri(context, item)
                                                    val deleted = context.contentResolver.delete(
                                                        uri,
                                                        android.os.Bundle().apply {
                                                            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
                                                        }
                                                    ) > 0
                                                    deleted || java.io.File(item.path).delete()
                                                }.getOrDefault(false)
                                            }
                                            if (allDeleted) {
                                                val allItems = internalItems + externalItems
                                                val delIds = allItems.map { it.id }.toSet()
                                                val delPaths = allItems.map { it.path }.toSet()
                                                viewModel.markMediaDeleted(delIds, delPaths)
                                                viewModel.deletePermanently(allItems)
                                                trashFeedback = TrashFeedback(TrashFeedbackType.PERMANENTLY_DELETED, allItems.size)
                                                onConfirmed?.invoke()
                                            } else {
                                                pendingPermanentDeleteMedia = null
                                                pendingPermanentDeleteInternalMedia = null
                                                pendingPermanentDeleteCallback = null
                                                Toast.makeText(context, context.getString(R.string.toast_could_not_request_removal), Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    } else {
                                        val allItems = internalItems + externalItems
                                        val delIds = allItems.map { it.id }.toSet()
                                        val delPaths = allItems.map { it.path }.toSet()
                                        viewModel.markMediaDeleted(delIds, delPaths)
                                        viewModel.deletePermanently(allItems)
                                        trashFeedback = TrashFeedback(TrashFeedbackType.PERMANENTLY_DELETED, allItems.size)
                                        onConfirmed?.invoke()
                                    }
                                }
                            }
                        },
                        onRescanMedia = onRescanMedia,
                        onEditMetadata = { media, request, callback ->
                            val values = ContentValues().apply {
                                put(MediaStore.MediaColumns.DISPLAY_NAME, request.displayName)
                                if (request.title.isNotBlank()) {
                                    put(MediaStore.MediaColumns.TITLE, request.title)
                                } else {
                                    putNull(MediaStore.MediaColumns.TITLE)
                                }
                                if (request.imageDescription != null) {
                                    put(MediaStore.Images.Media.DESCRIPTION, request.imageDescription)
                                } else {
                                    putNull(MediaStore.Images.Media.DESCRIPTION)
                                }
                                put(MediaStore.Images.Media.DATE_TAKEN, request.dateTakenMillis)
                                put(MediaStore.Images.Media.ORIENTATION, request.orientation)
                            }

                            coroutineScope.launch {
                            val uri = canonicalMediaUri(context, media)
                            val directSaved = withContext(Dispatchers.IO) {
                                runCatching {
                                    saveExifToMedia(context, uri, media.path, request)
                                }.getOrDefault(false)
                            }

                            val mediaStoreUpdated = withContext(Dispatchers.IO) {
                                runCatching {
                                    if (media.id > 0 && uri.toString().startsWith("content://media/")) {
                                        context.contentResolver.update(uri, values, null, null) > 0
                                    } else false
                                }.getOrDefault(false)
                            }

                            if (directSaved || mediaStoreUpdated) {
                                if (media.path.isNotBlank() && !media.path.startsWith(context.filesDir.absolutePath)) {
                                    android.media.MediaScannerConnection.scanFile(context, arrayOf(media.path), null, null)
                                }
                                val updated = viewModel.updateMediaMetadata(media, request)
                                callback(updated)
                                Toast.makeText(context, R.string.toast_metadata_updated, Toast.LENGTH_SHORT).show()
                            } else if (Build.VERSION.SDK_INT >= 30) {
                                runCatching {
                                    if (!uri.toString().startsWith("content://media/")) {
                                        error("Non-MediaStore URI cannot request write permission: $uri")
                                    }
                                    pendingMetadata = Triple(media, values, Pair(request, callback))
                                    val writeReq = MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
                                    metadataWriteLauncher.launch(IntentSenderRequest.Builder(writeReq.intentSender).build())
                                }.onFailure { e ->
                                    android.util.Log.e("IrisGallery", "Failed to create write request for metadata", e)
                                    pendingMetadata = null
                                    callback(null)
                                    Toast.makeText(context, context.getString(R.string.toast_could_not_request_metadata), Toast.LENGTH_LONG).show()
                                }
                            } else {
                                callback(null)
                                Toast.makeText(context, context.getString(R.string.toast_could_not_request_metadata), Toast.LENGTH_LONG).show()
                            }
                            }
                        },
                        duplicateState = duplicateState,
                        onScanDuplicates = viewModel::scanDuplicates,
                        onCancelDuplicateScan = viewModel::cancelDuplicateScan,
                        onMoveToAlbum = { media, dir, name, onComplete ->
                            coroutineScope.launch {
                                val firstResult = viewModel.moveMediaToAlbum(media, dir, name)
                                if (firstResult.failedMedia.isNotEmpty() && Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
                                    val uris = firstResult.failedMedia.filter { it.id > 0 }.map { canonicalMediaUri(context, it) }
                                    if (uris.isNotEmpty()) {
                                        runCatching {
                                            val writeReq = MediaStore.createWriteRequest(context.contentResolver, uris)
                                            pendingMove = PendingMoveData(
                                                mediaList = firstResult.failedMedia,
                                                targetDir = dir,
                                                targetAlbumName = name,
                                                alreadyMoved = firstResult.movedMedia,
                                                callback = onComplete
                                            )
                                            moveLauncher.launch(IntentSenderRequest.Builder(writeReq.intentSender).build())
                                        }.onFailure { e ->
                                            android.util.Log.e("IrisGallery", "Failed to create write request for move", e)
                                            pendingMove = null
                                            onComplete(firstResult)
                                        }
                                    } else {
                                        onComplete(firstResult)
                                    }
                                } else {
                                    onComplete(firstResult)
                                }
                            }
                        },
                        onCopyToAlbum = { media, dir, name, onComplete ->
                            coroutineScope.launch {
                                val result = viewModel.copyMediaToAlbum(media, dir, name)
                                onComplete(result)
                            }
                        },
                        getAlbumDir = viewModel::getAlbumDirectory,
                        createAlbumDir = viewModel::createNewAlbumDirectory,
                        onRefresh = { viewModel.quickRefresh() },
                        onExportBackupJson = viewModel::exportBackupJson,
                        onParseBackupPreview = viewModel::parseBackupPreview,
                        onImportBackupJson = { raw -> viewModel.importBackupJson(raw) },
                        onRunAutoBackupNow = { viewModel.runAutoBackupNow(force = true) },
                        onRenameMedia = { media, newName, callback ->
                            viewModel.renameMedia(media, newName) { updated ->
                                if (updated != null) {
                                    callback(updated)
                                } else if (Build.VERSION.SDK_INT >= 30) {
                                    runCatching {
                                        pendingRename = Triple(media, newName, callback)
                                        val writeReq = MediaStore.createWriteRequest(
                                            context.contentResolver,
                                            listOf(canonicalMediaUri(media))
                                        )
                                        renameLauncher.launch(IntentSenderRequest.Builder(writeReq.intentSender).build())
                                    }.onFailure {
                                        pendingRename = null
                                        callback(null)
                                    }
                                } else {
                                    callback(null)
                                }
                            }
                        },
                        initialMemories = initialMemories,
                        initialViewUri = initialViewUri,
                        initialEditMode = initialEditMode,
                        initialOpenLatest = initialOpenLatest,
                        initialIntentGeneration = initialIntentGeneration,
                        onInvalidMedia = { ghost ->
                            viewModel.markMediaDeleted(setOf(ghost.id), setOf(ghost.path))
                            viewModel.purgeGhostMedia(ghost)
                        },
                    )
                }

                if (showHiddenAccessDialog) {
                    AlertDialog(
                        onDismissRequest = { showHiddenAccessDialog = false },
                        title = { Text(stringResource(R.string.hidden_items_permission_title)) },
                        text = { Text(stringResource(R.string.hidden_items_permission_desc)) },
                        confirmButton = {
                            Button(onClick = {
                                showHiddenAccessDialog = false
                                awaitingHiddenAllFilesAccessGrant = true
                                val intent = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                runCatching { context.startActivity(intent) }
                                    .onFailure {
                                        runCatching {
                                            context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                                        }
                                    }
                            }) {
                                Text(stringResource(R.string.action_grant_access))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showHiddenAccessDialog = false }) {
                                Text(stringResource(R.string.action_cancel))
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionScreen(onGrant: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(96.dp),
            ) {
                Image(painterResource(R.mipmap.ic_launcher_foreground), stringResource(R.string.app_name),
                    modifier = Modifier.padding(4.dp))
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.permission_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.permission_desc),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.widthIn(max = 400.dp),
            )
            Spacer(modifier = Modifier.height(32.dp))
            Button(
                onClick = onGrant,
                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 28.dp, vertical = 14.dp),
            ) {
                Text(
                    text = stringResource(R.string.permission_button),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}
