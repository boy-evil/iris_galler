package com.iris.gallery.cloud

import android.content.Context
import android.graphics.Bitmap
import com.iris.gallery.data.MediaImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okio.ByteString.Companion.encodeUtf8
import java.io.File
import java.io.IOException

internal data class TransferResult(
    val completed: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val thumbnailFailures: Int = 0,
    val error: Exception? = null,
) {
    val processed get() = completed + skipped + failed
}

/** Run on Dispatchers.IO. The caller supplies the visible, unlocked gallery snapshot. */
internal class PhotoSync(
    private val context: Context,
    config: CloudConfig,
    private val cloud: PhotoCloud,
) {
    // A name alone is not proof that two photos are identical. Only reuse a verified
    // digest for the same account, object and server revision.
    private val namespace = "${config.provider}|${config.baseUrl()}|${config.user}|"
    private val account = config.accountId
    private val library = context.cloudLibrary
    private val index = context.getSharedPreferences("cloud_revisions", Context.MODE_PRIVATE)
    private fun cacheKey(photo: CloudPhoto) = (namespace + photo.name).encodeUtf8().sha256().hex()

    private fun verifiedHash(photo: CloudPhoto): String? {
        val etag = photo.etag?.takeIf { it.isNotBlank() } ?: return null
        val cached = index.getString(cacheKey(photo), null) ?: return null
        return cached.takeIf { it.startsWith("$etag|") }?.substringAfterLast('|')
    }

    private fun remember(photo: CloudPhoto, hash: String) {
        if (!photo.etag.isNullOrBlank()) {
            index.edit().putString(cacheKey(photo), "${photo.etag}|$hash").apply()
        }
    }

    private fun matches(photo: CloudPhoto, size: Long, hash: String): Boolean {
        if (photo.size != null && size > 0 && photo.size != size) return false
        val remoteHash = verifiedHash(photo) ?: context.withPhotoFile {
            cloud.download(photo, it)
            it.sha256().also { digest -> remember(photo, digest) }
        }
        return remoteHash == hash
    }

    private fun copyLocal(image: MediaImage, file: File) {
        context.openOriginal(image).use { input ->
            val bytes = file.outputStream().use { input.copyTo(it, 65536) }
            if (bytes == 0L || (image.sizeBytes > 0 && image.sizeBytes != bytes)) throw IOException("Incomplete photo")
        }
    }

    suspend fun backUp(
        images: List<MediaImage>,
        progress: (TransferResult) -> Unit,
    ): TransferResult {
        val originals = cloud.list().associateBy { it.name }.toMutableMap()
        val renamed = originals.values.filter { it.localName() != it.name }.associateBy { it.localName() }
        cloud.prepareFolder()
        var thumbFolder = false
        var result = TransferResult()
        for (image in images) {
            currentCoroutineContext().ensureActive()
            try {
                require(image.canBackUp())
                var name = image.cloudName()
                // Files restored by Dav_album may already carry their full remote name.
                val existing = originals[name] ?: originals[image.name] ?: renamed[image.name]
                if (existing != null) {
                    val digest = context.openOriginal(image).sha256()
                    if (matches(existing, image.sizeBytes, digest)) {
                        val saved = image.cloud
                        if (saved?.account != account || saved.key != existing.name || saved.digest != digest ||
                            !File(saved.previewPath).isFile) {
                            context.withPhotoFile { file ->
                                copyLocal(image, file)
                                library.save(account, existing, context.decodePhoto(file, 1024), digest, image)
                            }
                        }
                        result = result.copy(skipped = result.skipped + 1)
                        progress(result)
                        continue
                    }
                }
                context.withPhotoFile { file ->
                    copyLocal(image, file)
                    val hash = file.sha256()
                    if (name in originals) {
                        name = "${name.substringBefore('_')}_${hash}_${image.name}"
                        if (name in originals) {
                            if (!matches(originals.getValue(name), file.length(), hash)) throw IOException("Name conflict")
                            library.save(account, originals.getValue(name), context.decodePhoto(file, 1024), hash, image)
                            result = result.copy(skipped = result.skipped + 1)
                            return@withPhotoFile
                        }
                    }
                    currentCoroutineContext().ensureActive()
                    val photo = CloudPhoto(name, file.length())
                    val preview = context.decodePhoto(file, 1024)
                    val etag = cloud.upload(photo, file, hash = hash)
                    val uploaded = photo.copy(etag = etag)
                    originals[name] = uploaded
                    remember(uploaded, hash)
                    library.save(account, uploaded, preview, hash, image)
                    result = result.copy(completed = result.completed + 1)
                    // Thumbnails are optional. Never report the original as missing if only this fails.
                    try {
                        currentCoroutineContext().ensureActive()
                        if (!thumbFolder) {
                            cloud.prepareFolder(thumbnails = true)
                            thumbFolder = true
                        }
                        val bitmap = context.decodePhoto(file, 300)
                        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it)) }
                        cloud.upload(photo, file, thumb = true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        result = result.copy(thumbnailFailures = result.thumbnailFailures + 1)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                result = result.copy(failed = result.failed + 1, error = e)
            }
            progress(result)
        }
        library.invalidate()
        return result
    }

    suspend fun syncPreviews(photos: List<CloudPhoto>, progress: (TransferResult) -> Unit): TransferResult {
        var result = TransferResult()
        for (photo in photos) {
            currentCoroutineContext().ensureActive()
            try {
                if (library.contains(account, photo)) {
                    result = result.copy(skipped = result.skipped + 1)
                } else {
                    context.withPhotoFile { file ->
                        val bitmap = try {
                            cloud.download(photo, file, thumb = true)
                            context.decodePhoto(file, 512)
                        } catch (e: IOException) {
                            currentCoroutineContext().ensureActive()
                            cloud.download(photo, file)
                            context.decodePhoto(file, 1024)
                        }
                        library.save(account, photo, bitmap)
                    }
                    result = result.copy(completed = result.completed + 1)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                result = result.copy(failed = result.failed + 1, error = e)
            }
            progress(result)
        }
        library.invalidate()
        return result
    }

    suspend fun restore(
        photos: List<CloudPhoto>,
        images: List<MediaImage>,
        expectedHash: String? = null,
        progress: (TransferResult) -> Unit,
    ): TransferResult {
        val byName = images.groupBy { it.name }
        val byKey = images.groupBy { it.cloudName() }
        var result = TransferResult()
        for (photo in photos) {
            currentCoroutineContext().ensureActive()
            try {
                context.withPhotoFile { file ->
                    val candidates = byName[photo.localName()].orEmpty() + byKey[photo.name].orEmpty()
                    val hashes = candidates.distinctBy { it.id }.mapNotNull { image ->
                        if (photo.size != null && image.sizeBytes > 0 && image.sizeBytes != photo.size) null
                        else runCatching { context.openOriginal(image).sha256() }.getOrNull()
                    }
                    if (verifiedHash(photo) in hashes && expectedHash == null) {
                        result = result.copy(skipped = result.skipped + 1)
                        return@withPhotoFile
                    }
                    cloud.download(photo, file)
                    val hash = file.sha256()
                    if (!expectedHash.isNullOrEmpty() && hash != expectedHash) throw IOException("Original changed")
                    remember(photo, hash)
                    if (hash in hashes) {
                        result = result.copy(skipped = result.skipped + 1)
                    } else {
                        val preview = context.decodePhoto(file, 1024)
                        currentCoroutineContext().ensureActive()
                        if (!library.contains(account, photo)) library.save(account, photo, preview, hash)
                        val saved = context.publishPhoto(file, photo)
                        library.linkDownload(account, photo, saved, hash)
                        result = result.copy(completed = result.completed + 1)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                result = result.copy(failed = result.failed + 1, error = e)
            }
            progress(result)
        }
        library.invalidate()
        return result
    }
}
