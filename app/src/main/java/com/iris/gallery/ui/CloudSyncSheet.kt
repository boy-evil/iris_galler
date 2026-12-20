package com.iris.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iris.gallery.R
import com.iris.gallery.cloud.CloudConfig
import com.iris.gallery.cloud.CloudCounts
import com.iris.gallery.cloud.CloudPhoto
import com.iris.gallery.cloud.estimateCloudCounts
import com.iris.gallery.data.MediaImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CloudSyncSheet(
    config: CloudConfig?,
    loading: Boolean,
    local: List<MediaImage>,
    remote: List<CloudPhoto>?,
    running: CloudAction?,
    processed: Int,
    total: Int,
    error: String,
    notice: CloudTransferNotice?,
    onDismiss: () -> Unit,
    onSettings: () -> Unit,
    onRefresh: () -> Unit,
    onBackup: () -> Unit,
    onManage: () -> Unit,
    onCancel: () -> Unit,
) {
    val checking = loading || running == CloudAction.CONNECT
    val transferring = running != null && running != CloudAction.CONNECT
    val blockDismiss by rememberUpdatedState(transferring)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !blockDismiss },
    )
    val counts by produceState<CloudCounts?>(null, local, remote, config) {
        value = null
        if (remote != null && config != null) {
            value = withContext(Dispatchers.Default) { estimateCloudCounts(local, remote, config.accountId) }
        }
    }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val (status, dot) = when {
        checking -> R.string.cloud_check_connection to colors.primary
        remote != null -> R.string.cloud_connected to Color(0xFF43A047)
        error.isNotBlank() -> R.string.cloud_disconnected to colors.error
        else -> R.string.cloud_unconfigured to colors.outline
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.cloud_sync), Modifier.weight(1f),
                    style = type.headlineSmall, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onSettings, enabled = !loading && !transferring) {
                    Icon(Icons.Outlined.Settings, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (config == null) stringResource(R.string.cloud_settings)
                        else stringResource(R.string.cloud_provider_settings, if (config.s3) "S3" else "WebDAV"))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.cloud_connection), Modifier.weight(1f), style = type.titleMedium)
                    Box(Modifier.size(10.dp).background(dot, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(status), color = colors.onSurfaceVariant)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.cloud_task), Modifier.weight(1f), style = type.titleMedium)
                    Text(
                        if (running == null) stringResource(R.string.cloud_idle) else stringResource(running.label),
                        color = colors.onSurfaceVariant,
                    )
                }
                if (checking) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (transferring) {
                    LinearProgressIndicator(
                        progress = { processed.toFloat() / total.coerceAtLeast(1) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.cloud_progress, processed, total), Modifier.weight(1f))
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
                    }
                }
            }
            HorizontalDivider()
            CloudCountRow(R.string.cloud_remote_photos, remote?.size) {
                FilledTonalButton(onClick = onRefresh, enabled = config != null && !checking && !transferring) {
                    Icon(Icons.Outlined.Refresh, stringResource(R.string.cloud_refresh))
                }
            }
            CloudCountRow(R.string.cloud_local_photos, local.size) {
                FilledTonalButton(
                    onClick = onBackup,
                    enabled = remote != null && local.isNotEmpty() && running == null,
                ) {
                    Icon(Icons.Outlined.CloudUpload, stringResource(R.string.cloud_upload))
                }
            }
            if (remote != null && !checking && !transferring) {
                counts?.let {
                    Text(stringResource(R.string.cloud_estimate, it.uploads, it.downloads),
                        style = type.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
            if (!checking && !transferring) {
                if (error.isNotBlank()) Text(error, color = colors.error)
                if (notice != null) {
                    Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceContainerHighest) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.cloud_last_task, stringResource(notice.action.label)),
                                style = type.titleSmall)
                            if (notice.message.isNotEmpty()) Text(notice.message, style = type.bodyMedium)
                            if (notice.error.isNotEmpty() && notice.error != error) {
                                Text(notice.error, color = colors.error, style = type.bodyMedium)
                            }
                        }
                    }
                }
                if (remote != null) {
                    OutlinedButton(onClick = onManage, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.cloud_manage))
                    }
                } else if (config == null && error.isEmpty()) {
                    Text(stringResource(R.string.cloud_setup_hint), style = type.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun CloudCountRow(label: Int, count: Int?, action: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            Text(count?.toString() ?: "—", style = MaterialTheme.typography.headlineMedium)
        }
        action()
    }
}
