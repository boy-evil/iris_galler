package com.iris.gallery.cloud

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.util.AtomicFile
import com.iris.gallery.IrisApplication
import com.iris.gallery.data.CloudLink
import com.iris.gallery.data.MediaImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import okio.ByteString.Companion.encodeUtf8
import org.json.JSONObject
import java.io.File
import java.io.IOException

internal val Context.cloudLibrary get() = (applicationContext as IrisApplication).cloudLibrary

/** Private, durable previews. Never put these in MediaStore, the gallery snapshot or cacheDir. */
internal class CloudLibrary(private val context: Context) {
    private val dir = File(context.noBackupFilesDir, "cloud-previews")
    private val db by lazy {
        dir.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(File(dir, "library.db"), null).apply {
            execSQL("""CREATE TABLE IF NOT EXISTS previews (
                id INTEGER PRIMARY KEY AUTOINCREMENT, account TEXT NOT NULL, remote TEXT NOT NULL,
                digest TEXT NOT NULL, mediaId INTEGER NOT NULL, path TEXT NOT NULL, metadata TEXT NOT NULL,
                hidden INTEGER NOT NULL DEFAULT 0, UNIQUE(account,remote))""")
        }
    }
    val changes = MutableStateFlow(0)
    fun invalidate() = changes.update { it + 1 }

    private fun file(account: String, name: String) =
        File(dir, (account + name).encodeUtf8().sha256().hex() + ".jpg")

    fun contains(account: String, photo: CloudPhoto): Boolean =
        db.rawQuery("SELECT hidden FROM previews WHERE account=? AND remote=?", arrayOf(account, photo.name))
            .use { it.moveToFirst() && (it.getInt(0) != 0 || file(account, photo.name).isFile) }

    fun save(
        account: String, photo: CloudPhoto, bitmap: Bitmap, digest: String = "",
        local: MediaImage? = null,
    ) {
        val database = db
        val target = AtomicFile(file(account, photo.name))
        val stream = target.startWrite()
        try {
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 87, stream))
            target.finishWrite(stream)
        } catch (e: Exception) {
            target.failWrite(stream)
            throw e
        }
        val taken = local?.dateTaken?.takeIf { it > 0 } ?: photo.taken ?: System.currentTimeMillis()
        val originalPath = local?.path ?: "/storage/emulated/0/$RESTORE_PATH${photo.localName()}"
        val metadata = JSONObject().apply {
            put("originalPath", originalPath)
            put("name", local?.name ?: photo.name)
            put("taken", taken)
            put("added", local?.dateAdded ?: taken)
            put("modified", local?.dateModified ?: taken)
            put("width", bitmap.width)
            put("height", bitmap.height)
            put("bucketId", local?.bucketId ?: "/storage/emulated/0/Pictures/Iris Cloud".lowercase().hashCode().toLong())
            put("album", local?.bucketName ?: "Iris Cloud")
            put("size", local?.sizeBytes ?: photo.size ?: 0L)
            put("title", local?.title.orEmpty())
        }
        val values = ContentValues().apply {
            put("account", account)
            put("remote", photo.name)
            put("digest", digest)
            put("mediaId", local?.id ?: 0L)
            put("path", originalPath)
            put("metadata", metadata.toString())
            put("hidden", 0)
        }
        if (database.update("previews", values, "account=? AND remote=?", arrayOf(account, photo.name)) == 0) {
            database.insertOrThrow("previews", null, values)
        }
    }

    fun load(account: String): List<MediaImage> = buildList {
        db.rawQuery(
            "SELECT id,remote,digest,mediaId,path,metadata FROM previews WHERE account=? AND hidden=0",
            arrayOf(account)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val key = cursor.getString(1)
                val jpeg = file(account, key)
                if (!jpeg.isFile || jpeg.length() == 0L) continue
                val data = JSONObject(cursor.getString(5))
                val link = CloudLink(
                    account, key, cursor.getString(2), cursor.getLong(3), cursor.getString(4),
                    jpeg.path, data.optString("originalPath", cursor.getString(4))
                )
                add(MediaImage(
                    id = -70_000_000_000_000L - cursor.getLong(0),
                    uri = Uri.fromFile(jpeg), path = jpeg.path, cloud = link,
                    name = data.getString("name"), dateTaken = data.getLong("taken"),
                    dateAdded = data.getLong("added"), dateModified = data.getLong("modified"),
                    width = data.getInt("width"), height = data.getInt("height"),
                    bucketId = data.getLong("bucketId"), bucketName = data.getString("album"),
                    title = data.getString("title"), sizeBytes = data.getLong("size"),
                    mimeType = "image/jpeg", isVideo = false, durationMs = 0,
                ))
            }
        }
    }

    // MediaStore assigns a new ID (and sometimes a different display name) on download.
    // Keep the original album metadata for the next time the user frees space.
    fun linkDownload(account: String, photo: CloudPhoto, uri: Uri, digest: String) {
        if (uri.authority != MediaStore.AUTHORITY) return
        val columns = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATA)
        context.contentResolver.query(uri, columns, null, null, null)?.use {
            if (!it.moveToFirst() || it.isNull(1)) return
            db.execSQL(
                "UPDATE previews SET mediaId=?, path=?, digest=? WHERE account=? AND remote=? AND hidden=0",
                arrayOf(it.getLong(0), it.getString(1), digest, account, photo.name)
            )
        }
    }

    // A vault move must not turn a private original into a visible cloud preview.
    fun hideForVault(images: List<MediaImage>) {
        if (!dir.exists()) return
        for (item in images) {
            db.execSQL(
                "UPDATE previews SET hidden=1 WHERE mediaId=? OR path=? OR remote=? OR remote=?",
                arrayOf(item.id, item.path, item.name, item.cloudName())
            )
        }
        invalidate()
    }

    fun verifyForRemoval(config: CloudConfig, client: PhotoCloud, image: MediaImage) {
        val link = requireNotNull(image.cloud)
        require(image.canBackUp() && config.accountId == link.account && link.digest.isNotBlank())
        require(link.sourceId == image.id && link.sourcePath == image.path)
        require(file(link.account, link.key).path == link.previewPath)
        db.rawQuery(
            "SELECT 1 FROM previews WHERE account=? AND remote=? AND digest=? AND mediaId=? AND hidden=0",
            arrayOf(link.account, link.key, link.digest, image.id.toString())
        ).use { require(it.moveToFirst()) }
        val bitmap = BitmapFactory.decodeFile(link.previewPath) ?: throw IOException("Missing preview")
        bitmap.recycle()
        // Check actual remote bytes even when a server returned an unchanged ETag.
        context.withPhotoFile { tmp ->
            client.download(CloudPhoto(link.key), tmp)
            if (tmp.sha256() != link.digest || context.openOriginal(image).sha256() != link.digest) {
                throw IOException("Backup or original changed")
            }
        }
    }
}

/** Prefer MediaStore. An offline preview fills the same position only after the original disappears. */
internal fun mergeCloudPhotos(local: List<MediaImage>, previews: List<MediaImage>): List<MediaImage> {
    if (previews.isEmpty()) return local
    val byId = local.associateBy { it.id }
    val byKey = HashMap<String, MediaImage>()
    for (item in local) if (item.canBackUp()) {
        byKey[item.cloudName()] = item
        byKey[item.name] = item
    }
    val links = HashMap<Long, CloudLink>()
    val missing = mutableListOf<MediaImage>()
    for (preview in previews) {
        val link = preview.cloud ?: continue
        val original = byId[link.sourceId]?.takeIf { !it.isVideo && it.path == link.sourcePath }
            ?: byKey[link.key]?.takeIf { preview.sizeBytes == 0L || it.sizeBytes == preview.sizeBytes }
        if (original == null) missing.add(preview)
        else if (original.id == link.sourceId && original.path == link.sourcePath && link.digest.isNotEmpty()) {
            links[original.id] = link
        }
    }
    return local.map { item -> links[item.id]?.let { item.copy(cloud = it) } ?: item } + missing
}
