package com.iris.gallery.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.iris.gallery.R
import com.iris.gallery.cloud.*
import com.iris.gallery.data.MediaImage
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal enum class CloudAction(val label: Int) {
    CONNECT(R.string.cloud_connecting),
    BACKUP(R.string.cloud_upload),
    RESTORE(R.string.cloud_download),
    PREVIEWS(R.string.cloud_sync_previews),
}

internal data class CloudTransferNotice(
    val accountId: String,
    val action: CloudAction,
    val message: String,
    val error: String,
)

private fun Context.cloudError(e: Exception): String = when (e) {
    is CloudHttpError -> when (e.status) {
        401, 403 -> getString(R.string.cloud_auth_error)
        else -> getString(R.string.cloud_http_error, e.status)
    }
    is IllegalArgumentException -> getString(R.string.cloud_config_error)
    is InvalidListing -> getString(R.string.cloud_listing_error)
    is SecurityException -> getString(R.string.cloud_permission_error)
    else -> getString(R.string.cloud_transfer_error)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CloudBackupScreen(
    images: List<MediaImage>,
    startInStatus: Boolean,
    lastTransfer: CloudTransferNotice?,
    onTransfer: (CloudTransferNotice?) -> Unit,
    onRestored: () -> Unit,
    onRemoveLocal: (List<MediaImage>) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = remember { CloudAccount(context) }
    val local = remember(images) { images.filter { it.canBackUp() } }
    var showStatus by remember { mutableStateOf(startInStatus) }
    var savedConfig by remember { mutableStateOf<CloudConfig?>(null) }
    var config by remember { mutableStateOf(CloudConfig()) }
    var loading by remember { mutableStateOf(true) }
    var saved by remember { mutableStateOf(false) }
    var client by remember { mutableStateOf<PhotoCloud?>(null) }
    var remote by remember { mutableStateOf<List<CloudPhoto>>(emptyList()) }
    var preview by remember { mutableStateOf<CloudPhoto?>(null) }
    var confirm by remember { mutableStateOf<CloudAction?>(null) }
    var running by remember { mutableStateOf<CloudAction?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var currentClient by remember { mutableStateOf<PhotoCloud?>(null) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var total by remember { mutableIntStateOf(0) }
    var progress by remember { mutableStateOf(TransferResult()) }
    val busy = running != null
    val connected = client

    LaunchedEffect(account) {
        try {
            withContext(Dispatchers.IO) { account.read() }?.let {
                savedConfig = it
                config = it
                saved = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            saved = true
            error = context.getString(R.string.cloud_account_error)
        } finally {
            loading = false
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            currentClient?.cancel()
            client?.cancel()
        }
    }

    fun cancel() {
        job?.cancel()
        currentClient?.cancel()
    }

    fun start(action: CloudAction, selected: CloudPhoto? = null) {
        if (running != null) return
        val photos = if (selected == null) remote else listOf(selected)
        val current = config
        val saveConnection = action == CloudAction.CONNECT && !showStatus && connected == null
        val source = local
        total = if (action == CloudAction.BACKUP) source.size else photos.size
        running = action
        progress = TransferResult()
        error = ""
        message = ""
        job = scope.launch {
            try {
                val cloud = connected ?: PhotoCloud(current)
                currentClient = cloud
                if (action != CloudAction.CONNECT) {
                    val result = withContext(Dispatchers.IO) {
                        val sync = PhotoSync(context, current, cloud)
                        when (action) {
                            CloudAction.BACKUP -> sync.backUp(source) { progress = it }
                            CloudAction.PREVIEWS -> sync.syncPreviews(photos) { progress = it }
                            else -> sync.restore(photos, source) { progress = it }
                        }
                    }
                    message = context.getString(
                        R.string.cloud_result, result.completed, result.skipped, result.failed
                    )
                    if (result.thumbnailFailures > 0) {
                        message += "\n" + context.getString(R.string.cloud_thumbnail_error, result.thumbnailFailures)
                    }
                    result.error?.let { error = context.cloudError(it) }
                }
                if (action == CloudAction.CONNECT || action == CloudAction.BACKUP) {
                    val listing = withContext(Dispatchers.IO) {
                        cloud.list().sortedWith(compareByDescending<CloudPhoto> { it.taken }.thenBy { it.name })
                    }
                    if (saveConnection) {
                        try {
                            withContext(Dispatchers.IO) { account.save(current) }
                            saved = true
                            savedConfig = current
                            if (startInStatus) showStatus = true
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            error = context.getString(R.string.cloud_account_error)
                            return@launch
                        }
                    }
                    // Publishing a client opens the preview grid. Finish the save and select
                    // the status sheet first so a metadata-only check never loads photos.
                    remote = listing
                    client = cloud
                }
            } catch (e: CancellationException) {
                if (action != CloudAction.CONNECT) {
                    message = context.getString(R.string.cloud_cancelled, progress.completed)
                }
                throw e
            } catch (e: Exception) {
                error = context.cloudError(e)
                if (showStatus && (action == CloudAction.CONNECT || action == CloudAction.BACKUP)) {
                    client = null
                    remote = emptyList()
                }
            } finally {
                if (action != CloudAction.CONNECT) {
                    context.cloudLibrary.invalidate()
                    onTransfer(CloudTransferNotice(current.accountId, action, message, error))
                }
                if (action == CloudAction.RESTORE && progress.completed > 0) onRestored()
                running = null
                currentClient = null
            }
        }
    }

    // A status check only lists the saved account. Never save edits or fetch originals here.
    LaunchedEffect(showStatus, loading) {
        if (showStatus && !loading && savedConfig != null && client == null) {
            start(CloudAction.CONNECT)
        }
    }

    fun editConnection() {
        if (running == CloudAction.CONNECT) cancel()
        client?.cancel()
        client = null
        remote = emptyList()
        error = ""
        message = ""
        showStatus = false
    }

    fun back() {
        when {
            busy -> cancel()
            startInStatus && !showStatus -> {
                if (client == null) {
                    config = savedConfig ?: CloudConfig()
                    error = if (saved && savedConfig == null) context.getString(R.string.cloud_account_error) else ""
                }
                showStatus = true
            }
            else -> onBack()
        }
    }
    BackHandler { back() }
    if (showStatus) {
        val accountId = remember(savedConfig) { savedConfig?.let { runCatching { it.accountId }.getOrNull() } }
        CloudSyncSheet(
            config = savedConfig,
            loading = loading,
            local = local,
            remote = if (connected != null) remote else null,
            running = running,
            processed = progress.processed,
            total = total,
            error = error,
            notice = lastTransfer?.takeIf { it.accountId == accountId },
            onDismiss = onBack,
            onSettings = ::editConnection,
            onRefresh = { start(CloudAction.CONNECT) },
            onBackup = { confirm = CloudAction.BACKUP },
            onManage = { showStatus = false },
            onCancel = ::cancel,
        )
    } else Scaffold(
        topBar = {
            IrisTopBar(
                title = { Text(stringResource(R.string.cloud_title)) },
                navigationIcon = {
                    IconButton(onClick = ::back) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (connected != null) {
                        IconButton(enabled = !busy, onClick = { start(CloudAction.CONNECT) }) {
                            Icon(Icons.Outlined.Refresh, stringResource(R.string.cloud_refresh))
                        }
                        IconButton(enabled = !busy, onClick = ::editConnection) {
                            Icon(Icons.Outlined.Settings, stringResource(R.string.cloud_settings))
                        }
                    }
                }
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (loading || busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                if (busy) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (running == CloudAction.CONNECT) stringResource(R.string.cloud_connecting)
                            else stringResource(R.string.cloud_progress, progress.processed, total),
                            Modifier.weight(1f)
                        )
                        TextButton(onClick = ::cancel) { Text(stringResource(R.string.action_cancel)) }
                    }
                }
            }
            if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodyMedium)
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            if (connected == null && !loading && !busy) {
                CloudForm(config, saved, startInStatus, onChange = { config = it; error = "" }, onForget = {
                    account.forget()
                    saved = false
                    savedConfig = null
                    onTransfer(null)
                    config = CloudConfig()
                    error = ""
                    message = ""
                }, onConnect = { start(CloudAction.CONNECT) })
            } else if (connected != null) {
                val backedUp = remember(local, config, remote) {
                    val account = config.accountId
                    val names = remote.mapTo(hashSetOf()) { it.name }
                    local.filter { it.cloud?.account == account && it.cloud.key in names }
                }
                Text(
                    (if (config.s3) "S3 · ${config.bucket}" else "WebDAV") + " · " + config.baseUrl().host,
                    style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { confirm = CloudAction.BACKUP },
                        enabled = !busy && local.isNotEmpty(), modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.cloud_backup, local.size)) }
                    OutlinedButton(
                        onClick = { confirm = CloudAction.RESTORE },
                        enabled = !busy && remote.isNotEmpty(), modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.cloud_download_all)) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { confirm = CloudAction.PREVIEWS },
                        enabled = !busy && remote.isNotEmpty(), modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.cloud_sync_previews)) }
                    TextButton(
                        onClick = { onRemoveLocal(backedUp) },
                        enabled = !busy && backedUp.isNotEmpty(), modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.cloud_free_count, backedUp.size)) }
                }
                Text(stringResource(R.string.cloud_offline_hint), style = MaterialTheme.typography.bodySmall)
                Text(
                    stringResource(if (remote.isEmpty()) R.string.cloud_empty else R.string.cloud_count, remote.size),
                    style = MaterialTheme.typography.titleSmall
                )
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(104.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(remote, key = { it.name }) { photo ->
                        CloudImage(connected, photo, thumb = true, Modifier.aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp)).clickable(enabled = !busy) { preview = photo })
                    }
                }
            }
        }
    }
    val pending = confirm
    if (pending != null) {
        val actionLabel = when (pending) {
            CloudAction.BACKUP -> R.string.cloud_upload
            CloudAction.PREVIEWS -> R.string.cloud_sync_previews
            else -> R.string.cloud_download_all
        }
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(R.string.cloud_title)) },
            text = {
                Text(when (pending) {
                    CloudAction.BACKUP -> stringResource(R.string.cloud_confirm_backup, local.size)
                    CloudAction.PREVIEWS -> stringResource(R.string.cloud_confirm_previews, remote.size)
                    else -> stringResource(R.string.cloud_confirm_restore, remote.size)
                })
            },
            confirmButton = {
                TextButton(onClick = { confirm = null; start(pending) }) {
                    Text(stringResource(actionLabel))
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
    preview?.let { photo ->
        if (connected != null) {
            val safeArea = WindowInsets.safeDrawing.asPaddingValues()
            Dialog(
                onDismissRequest = { preview = null },
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
            ) {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.padding(safeArea).padding(horizontal = 16.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(photo.name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            IconButton(onClick = { preview = null }) {
                                Icon(Icons.Outlined.Close, stringResource(R.string.action_close))
                            }
                        }
                        CloudImage(connected, photo, thumb = false, Modifier.fillMaxWidth().weight(1f))
                        Button(onClick = { preview = null; start(CloudAction.RESTORE, photo) }) {
                            Text(stringResource(R.string.cloud_download))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudForm(
    config: CloudConfig,
    saved: Boolean,
    returnToStatus: Boolean,
    onChange: (CloudConfig) -> Unit,
    onForget: () -> Unit,
    onConnect: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(stringResource(if (returnToStatus) R.string.cloud_status_hint else R.string.cloud_hint),
            style = MaterialTheme.typography.bodyMedium)
        IrisSegments(
            Provider.entries.map { if (it == Provider.S3) "S3" else "WebDAV" },
            config.provider.ordinal,
            onSelect = { index ->
                val provider = Provider.entries[index]
                if (provider != config.provider) onChange(CloudConfig(provider))
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CloudField(config.endpoint, if (config.s3) R.string.cloud_endpoint else R.string.cloud_url) {
                    onChange(config.copy(endpoint = it.trim(), allowHttp = false))
                }
                if (config.endpoint.startsWith("http:", ignoreCase = true)) {
                    CloudCheck(config.allowHttp, R.string.cloud_http) { onChange(config.copy(allowHttp = it)) }
                }
                if (config.s3) {
                    CloudField(config.bucket, R.string.cloud_bucket) { onChange(config.copy(bucket = it.trim())) }
                    CloudField(config.region, R.string.cloud_region) { onChange(config.copy(region = it.trim())) }
                }
                CloudField(config.user, if (config.s3) R.string.cloud_access_key else R.string.cloud_user) {
                    onChange(config.copy(user = if (config.s3) it.trim() else it))
                }
                CloudField(config.password, if (config.s3) R.string.cloud_secret_key else R.string.cloud_password, true) {
                    onChange(config.copy(password = it))
                }
                if (config.s3) {
                    CloudField(config.sessionToken, R.string.cloud_session_token, true) {
                        onChange(config.copy(sessionToken = it.trim()))
                    }
                    CloudCheck(config.pathStyle, R.string.cloud_path_style) { onChange(config.copy(pathStyle = it)) }
                }
            }
        }
        Button(
            onClick = onConnect, modifier = Modifier.fillMaxWidth(),
            enabled = config.endpoint.isNotBlank() &&
                (!config.endpoint.startsWith("http:", ignoreCase = true) || config.allowHttp)
        ) { Text(stringResource(if (returnToStatus) R.string.cloud_save_connection else R.string.cloud_connect)) }
        if (saved) TextButton(onClick = onForget, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.cloud_forget))
        }
    }
}

@Composable
private fun CloudField(value: String, label: Int, secret: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true, modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        shape = MaterialTheme.shapes.small,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Uri),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None
    )
}

@Composable
private fun CloudCheck(value: Boolean, label: Int, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = value, onCheckedChange = onChange)
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
    }
}

private val previewSlots = Semaphore(3)

@Composable
private fun CloudImage(client: PhotoCloud, photo: CloudPhoto, thumb: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    var failed by remember(client, photo, thumb) { mutableStateOf(false) }
    var bitmap by remember(client, photo, thumb) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(client, photo, thumb) {
        try {
            bitmap = withContext(Dispatchers.IO) {
                previewSlots.withPermit {
                    context.withPhotoFile { file ->
                        if (thumb) {
                            try {
                                client.download(photo, file, thumb = true)
                                return@withPhotoFile context.decodePhoto(file, 320)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                // Dav_album may have uploaded the original without a usable thumbnail.
                                ensureActive()
                            }
                        }
                        client.download(photo, file)
                        context.decodePhoto(file, if (thumb) 320 else 2048)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val loaded = bitmap
        when {
            loaded != null -> Image(
                loaded.asImageBitmap(), photo.name, Modifier.fillMaxSize(),
                contentScale = if (thumb) ContentScale.Crop else ContentScale.Fit
            )
            failed -> Icon(Icons.Outlined.BrokenImage, stringResource(R.string.cloud_transfer_error))
            else -> CircularProgressIndicator(Modifier.size(24.dp))
        }
    }
}
