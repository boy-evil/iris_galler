package com.iris.gallery.cloud

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.iris.gallery.data.MediaRepository
import com.iris.gallery.data.RestoredTimestamps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

@SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
class CloudRestoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun restoreDavAlbumIntoGalleryAndBackUpAgain() = runBlocking(Dispatchers.IO) {
        for (s3 in listOf(false, true)) {
            val id = UUID.randomUUID().toString()
            val name = "1704067200000_旧相册 +%#$id.JPG"
            val original = jpeg(Color.RED)
            val thumb = jpeg(Color.GREEN)
            val encoded = encodeComponent(name)
            val key = "/MyPhotos/$encoded"
            val thumbnailKey = "/MyPhotos/.thumbs/$encoded"
            val objects = ConcurrentHashMap(mapOf(key to original, thumbnailKey to thumb))
            val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
            val responder = thread(isDaemon = true) {
                while (!server.isClosed) {
                    val socket = try { server.accept() } catch (_: SocketException) { break }
                    socket.use {
                        val stream = it.getInputStream().buffered()
                        fun line(): String = buildString {
                            while (true) {
                                val char = stream.read()
                                if (char < 0 || char == 10) break
                                if (char != 13) append(char.toChar())
                            }
                        }
                        val request = line().split(" ")
                        val method = request.first()
                        val path = request[1].removePrefix("/bucket")
                        var length = 0
                        while (true) {
                            val header = line()
                            if (header.isEmpty()) break
                            if (header.startsWith("Content-Length:", true)) length = header.substringAfter(':').trim().toInt()
                        }
                        var code = 200
                        val response = when {
                            method == "PROPFIND" -> {
                                code = 207
                                """<d:multistatus xmlns:d="DAV:"><d:response><d:href>$key</d:href></d:response></d:multistatus>""".toByteArray()
                            }
                            path.contains("list-type=2") ->
                                "<ListBucketResult><Contents><Key>MyPhotos%2F$encoded</Key></Contents></ListBucketResult>".toByteArray()
                            method == "MKCOL" -> byteArrayOf()
                            method == "PUT" -> {
                                val bytes = ByteArray(length)
                                java.io.DataInputStream(stream).readFully(bytes)
                                objects[path] = bytes
                                byteArrayOf()
                            }
                            else -> objects.getValue(path)
                        }
                        it.getOutputStream().apply {
                            write("HTTP/1.1 $code OK\r\nContent-Length: ${response.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            write(response)
                            flush()
                        }
                    }
                }
            }
            val repository = MediaRepository(context)
            val config = CloudConfig(
                if (s3) Provider.S3 else Provider.WEBDAV, "http://127.0.0.1:${server.localPort}",
                "test", "test", "bucket", allowHttp = true
            )
            val cloud = PhotoCloud(config)
            val sync = PhotoSync(context, config, cloud)
            try {
                val photo = cloud.list().single()
                assertEquals(name, photo.name)
                val library = context.cloudLibrary
                assertEquals(1, sync.syncPreviews(listOf(photo)) {}.completed)
                val legacy = library.load(config.accountId).single { it.cloud?.key == name }
                assertTrue(legacy.isCloudOnly)
                assertTrue(Color.green(BitmapFactory.decodeFile(legacy.path).getPixel(0, 0)) > 200)
                assertEquals(1, sync.syncPreviews(listOf(photo)) {}.skipped)
                context.withPhotoFile {
                    cloud.download(photo, it, thumb = true)
                    assertArrayEquals(thumb, it.readBytes())
                    assertTrue(Color.green(context.decodePhoto(it, 300).getPixel(0, 0)) > 200)
                }
                val result = sync.restore(listOf(photo), emptyList()) {}
                result.error?.let { throw it }
                assertEquals(1, result.completed)
                val media = repository.loadImages().single { it.name == name }
                assertTrue(media.path.contains("/$RESTORE_PATH"))
                assertEquals(1704067200000L, media.dateAdded)
                assertEquals(1704067200000L, media.dateTaken)
                assertEquals(1704067200000L, repository.loadImageByUri(media.uri)?.dateTaken)
                assertArrayEquals(original, context.openOriginal(media).use { it.readBytes() })
                val bitmap = context.contentResolver.openInputStream(media.uri).use { BitmapFactory.decodeStream(it) }
                assertTrue(Color.red(bitmap!!.getPixel(0, 0)) > 200)
                assertEquals(1, sync.restore(listOf(photo), listOf(media)) {}.skipped)
                assertEquals(1, sync.backUp(listOf(media)) {}.skipped)
                val entries = library.load(config.accountId)
                val linked = mergeCloudPhotos(listOf(media), entries).single()
                assertFalse(linked.isCloudOnly)
                assertEquals(name, linked.cloud?.key)
                library.verifyForRemoval(config, cloud, linked)
                assertTrue(library.load(config.copy(user = "other").accountId).isEmpty())
                assertFalse(media.copy(isVideo = true).canBackUp())
                assertFalse(media.copy(id = -1).canBackUp())
                val local = media.copy(name = "$id.jpg", path = "/storage/emulated/0/DCIM/$id.jpg", dateTaken = 1704067200123L)
                val localPhotos = listOf(linked, local)
                assertEquals(CloudCounts(1, 0), estimateCloudCounts(localPhotos, listOf(photo), config.accountId))
                assertEquals(CloudCounts(0, 1), estimateCloudCounts(emptyList(), listOf(photo), config.accountId))
                assertEquals(CloudCounts(1, 1), estimateCloudCounts(
                    listOf(linked), listOf(photo.copy(size = media.sizeBytes + 1)), config.accountId
                ))
                val uploaded = sync.backUp(listOf(local)) {}
                uploaded.error?.let { throw it }
                assertEquals(1, uploaded.completed)
                val listed = listOf(photo, CloudPhoto(local.cloudName()))
                assertEquals(CloudCounts(0, 0), estimateCloudCounts(localPhotos, listed, config.accountId))
                assertEquals(CloudCounts(1, 0), estimateCloudCounts(localPhotos + local, listed, config.accountId))
                assertArrayEquals(original, objects["/MyPhotos/1704067200000_$id.jpg"])
                assertNotNull(objects["/MyPhotos/.thumbs/1704067200000_$id.jpg"])
                val retained = library.load(config.accountId).single { it.name == local.name }
                assertTrue(retained.path.startsWith(context.noBackupFilesDir.path))
                assertEquals(local.path, retained.albumPath)
                assertEquals(local.bucketId, retained.bucketId)
                assertEquals(local.dateTaken, retained.dateTaken)
                assertFalse(retained.canBackUp())
                assertNotNull(com.iris.gallery.ui.loadThumbnailSync(context, retained))
                objects[key] = thumb
                assertThrows(java.io.IOException::class.java) { library.verifyForRemoval(config, cloud, linked) }
                val before = objects.keys.toSet()
                assertEquals(1, sync.backUp(listOf(media)) {}.completed)
                assertArrayEquals(thumb, objects[key])
                val newOriginal = (objects.keys - before).single { !it.contains("/.thumbs/") }
                assertArrayEquals(original, objects[newOriginal])
                objects[key] = "not a photo".toByteArray()
                assertEquals(1, sync.restore(listOf(photo), emptyList()) {}.failed)
                assertEquals(1, repository.loadImages().count { id in it.name })
                assertEquals(1, context.contentResolver.delete(media.uri, null, null))
                val offline = mergeCloudPhotos(emptyList(), entries).single()
                assertTrue(offline.isCloudOnly)
                assertTrue(Color.red(BitmapFactory.decodeFile(offline.path).getPixel(0, 0)) > 200)
                objects[key] = original
                assertEquals(1, sync.restore(listOf(photo), emptyList(), linked.cloud!!.digest) {}.completed)
                val restored = repository.loadImages().single { it.name == name }
                assertFalse(mergeCloudPhotos(listOf(restored), entries).single().isCloudOnly)
                val relinked = library.load(config.accountId).single { it.cloud?.key == name }
                assertEquals(restored.id, relinked.cloud?.sourceId)
                library.verifyForRemoval(config, cloud, mergeCloudPhotos(listOf(restored), listOf(relinked)).single())
                assertArrayEquals(original, context.openOriginal(restored).use { it.readBytes() })
                library.hideForVault(listOf(media))
                assertFalse(library.load(config.accountId).any { it.cloud?.key == name })
            } finally {
                server.close()
                responder.join(2000)
                repository.loadImages().filter { id in it.name && it.path.contains("/$RESTORE_PATH") }.forEach {
                    context.contentResolver.delete(it.uri, null, null)
                    RestoredTimestamps.removeDateAdded(context, it.path)
                }
            }
        }
    }

    private fun jpeg(color: Int): ByteArray {
        val image = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        return ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }
}
