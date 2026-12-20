package com.iris.gallery.cloud

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Scale
import coil3.size.Precision
import coil3.toBitmap
import com.iris.gallery.data.MediaImage
import com.iris.gallery.data.RestoredTimestamps
import com.iris.gallery.data.TimelineDateSource
import com.iris.gallery.data.timelineTimestamp
import okio.ByteString.Companion.encodeUtf8
import java.io.File
import java.io.IOException

internal const val RESTORE_PATH = "Pictures/Iris Cloud/"

// MediaProvider clears DATE_TAKEN on publication if the original has no EXIF capture date.
internal fun restoredCaptureTime(path: String): Long? =
    if (path.contains("/$RESTORE_PATH")) CloudPhoto(path.substringAfterLast('/')).taken else null

internal fun MediaImage.canBackUp(): Boolean =
    id > 0 && !isVideo && uri.authority == MediaStore.AUTHORITY && isPhotoName(name) &&
        !path.contains("/.") && !path.contains("/Android/data/", ignoreCase = true)

internal fun MediaImage.cloudName(): String {
    // An original restored by Iris already carries the full remote filename.
    if (path.contains("/$RESTORE_PATH")) return name
    val time = timelineTimestamp(TimelineDateSource.DATE_TAKEN)
    return "${time / 1000 * 1000}_$name"
}

internal fun Context.openOriginal(item: MediaImage) = contentResolver.openInputStream(
    if (Build.VERSION.SDK_INT >= 29 &&
        checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED
    ) MediaStore.setRequireOriginal(item.uri) else item.uri
) ?: throw IOException("Missing local photo")

internal inline fun <T> Context.withPhotoFile(block: (File) -> T): T {
    val file = File.createTempFile("iris-cloud-", ".tmp", cacheDir)
    return try {
        block(file)
    } finally {
        file.delete()
    }
}

// Reuse the gallery decoders for HEIF, AVIF, GIF and EXIF orientation. The original is never re-encoded.
internal suspend fun Context.decodePhoto(file: File, size: Int): Bitmap {
    val request = ImageRequest.Builder(this).data(file).size(size).scale(Scale.FIT).precision(Precision.INEXACT)
        .memoryCachePolicy(CachePolicy.DISABLED)
        .diskCachePolicy(CachePolicy.DISABLED)
        .allowHardware(false).build()
    val result = imageLoader.execute(request) as? SuccessResult ?: throw IOException("Invalid photo")
    return result.image.toBitmap()
}

internal fun CloudPhoto.localName(): String {
    if (name.none { it in "\"*:<>?|" } && name.toByteArray().size <= 220) return name
    val stamp = taken?.let { "${it}_" }.orEmpty()
    return stamp + name.encodeUtf8().sha256().hex() + "." + name.substringAfterLast('.')
}

internal fun Context.publishPhoto(file: File, photo: CloudPhoto): Uri {
    val name = photo.localName()
    val taken = photo.taken
    if (Build.VERSION.SDK_INT < 29) {
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStorageDirectory(), RESTORE_PATH)
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create photo folder")
        val target = File(dir, name)
        if (!target.createNewFile()) throw IOException("Existing local file")
        try {
            file.inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
            if (taken != null) target.setLastModified(taken)
            MediaScannerConnection.scanFile(this, arrayOf(target.path), arrayOf(photo.mime), null)
            return Uri.fromFile(target)
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, photo.mime)
        put(MediaStore.Images.Media.RELATIVE_PATH, RESTORE_PATH)
        put(MediaStore.Images.Media.IS_PENDING, 1)
        if (taken != null) put(MediaStore.Images.Media.DATE_TAKEN, taken)
    }
    val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val uri = contentResolver.insert(collection, values) ?: throw IOException("Cannot create media row")
    try {
        val output = contentResolver.openOutputStream(uri) ?: throw IOException("Cannot open media row")
        output.use { out -> file.inputStream().use { it.copyTo(out) } }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        if (contentResolver.update(uri, values, null, null) != 1) throw IOException("Cannot publish photo")
    } catch (e: Exception) {
        contentResolver.delete(uri, null, null)
        throw e
    }
    if (taken != null) {
        contentResolver.query(uri, arrayOf(MediaStore.Images.Media.DATA), null, null, null)?.use {
            if (it.moveToFirst()) RestoredTimestamps.recordDateAdded(this, it.getString(0), taken)
        }
    }
    return uri
}
