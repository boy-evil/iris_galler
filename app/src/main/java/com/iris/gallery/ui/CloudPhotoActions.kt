package com.iris.gallery.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.iris.gallery.R
import com.iris.gallery.cloud.*
import com.iris.gallery.data.MediaImage
import kotlinx.coroutines.*

@Composable
internal fun RemoveLocalPhotosDialog(
    photos: List<MediaImage>,
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
) {
    val context = LocalContext.current
    var checking by remember { mutableStateOf(false) }
    var completed by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var client by remember { mutableStateOf<PhotoCloud?>(null) }
    DisposableEffect(Unit) { onDispose { client?.cancel() } }
    LaunchedEffect(checking) {
        if (!checking) return@LaunchedEffect
        try {
            val config = withContext(Dispatchers.IO) { requireNotNull(CloudAccount(context).read()) }
            val cloud = PhotoCloud(config)
            client = cloud
            withContext(Dispatchers.IO) {
                photos.forEachIndexed { index, image ->
                    ensureActive()
                    context.cloudLibrary.verifyForRemoval(config, cloud, image)
                    completed = index + 1
                }
            }
            ensureActive()
            onVerified()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
            checking = false
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cloud_free)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.cloud_free_confirm, photos.size))
                if (checking) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(R.string.cloud_checking, completed, photos.size))
                }
                if (failed) Text(stringResource(R.string.cloud_unsafe), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = { failed = false; completed = 0; checking = true }, enabled = !checking) {
                Text(stringResource(R.string.cloud_verify_remove))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

@Composable
internal fun CloudOriginalButton(image: MediaImage, onSaved: () -> Unit) {
    val context = LocalContext.current
    val link = requireNotNull(image.cloud)
    var loading by remember(link) { mutableStateOf(false) }
    var client by remember(link) { mutableStateOf<PhotoCloud?>(null) }
    DisposableEffect(link) { onDispose { client?.cancel() } }
    LaunchedEffect(link, loading) {
        if (!loading) return@LaunchedEffect
        try {
            val config = withContext(Dispatchers.IO) { requireNotNull(CloudAccount(context).read()) }
            require(config.accountId == link.account)
            val cloud = PhotoCloud(config)
            client = cloud
            val result = withContext(Dispatchers.IO) {
                PhotoSync(context, config, cloud).restore(
                    listOf(CloudPhoto(link.key)), emptyList(), expectedHash = link.digest
                ) {}
            }
            if (result.completed != 1) throw result.error ?: IllegalStateException()
            Toast.makeText(context, R.string.cloud_saved, Toast.LENGTH_SHORT).show()
            onSaved()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Toast.makeText(context, R.string.cloud_transfer_error, Toast.LENGTH_LONG).show()
        } finally {
            loading = false
        }
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = { loading = true }, enabled = !loading) {
            if (loading) CircularProgressIndicator(Modifier.size(20.dp))
            else Icon(Icons.Outlined.CloudDownload, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (loading) R.string.cloud_downloading else R.string.cloud_get_original))
        }
    }
}
