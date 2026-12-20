package com.iris.gallery.cloud

import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Response
import okio.ByteString.Companion.encodeUtf8
import okio.HashingSink
import okio.blackholeSink
import okio.buffer
import okio.source
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

internal class CloudHttpError(val status: Int) : IOException("HTTP $status")

internal fun InputStream.sha256(): String {
    val digest = HashingSink.sha256(blackholeSink())
    source().use { input -> digest.buffer().use { it.writeAll(input) } }
    return digest.hash.hex()
}

internal fun File.sha256(): String = inputStream().sha256()

internal class PhotoCloud(private val config: CloudConfig) {
    private val base = config.baseUrl()
    private val http = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.MINUTES)
        .writeTimeout(2, TimeUnit.MINUTES)
        .build()
    // Some DAV providers serve originals from a signed CDN URL. OkHttp removes
    // Authorization on cross-origin redirects. Never redirect PUTs or S3 signatures.
    private val downloads = if (config.s3) http else http.newBuilder().followRedirects(true).build()

    fun cancel() = http.dispatcher.cancelAll()

    private fun url(key: String, query: Map<String, String>): HttpUrl {
        val path = key.split('/').joinToString("/") { encodeComponent(it) }
        return base.newBuilder().apply {
            encodedPath(base.encodedPath + path)
            if (query.isNotEmpty()) {
                encodedQuery(query.entries.map { "${encodeComponent(it.key)}=${encodeComponent(it.value)}" }
                    .sorted().joinToString("&"))
            }
        }.build()
    }

    private fun <T> request(
        method: String,
        key: String,
        query: Map<String, String> = emptyMap(),
        file: File? = null,
        hash: String = "".encodeUtf8().sha256().hex(),
        mime: String = "application/octet-stream",
        read: (Response) -> T,
    ): T {
        val target = url(key, query)
        val request = Request.Builder().url(target)
            .method(method, file?.asRequestBody(mime.toMediaType())).apply {
                if (config.s3) {
                    config.signedHeaders(method, target, hash).forEach { (name, value) -> header(name, value) }
                } else {
                    if (config.user.isNotEmpty() || config.password.isNotEmpty()) {
                        header("Authorization", Credentials.basic(config.user, config.password, Charsets.UTF_8))
                    }
                    if (method == "PROPFIND") header("Depth", if (key.isEmpty()) "0" else "1")
                }
                // Only create objects. A concurrent writer must not silently lose its original.
                if (method == "PUT") header("If-None-Match", "*")
            }.build()
        val transport = if (method == "GET") downloads else http
        return transport.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw CloudHttpError(response.code)
            read(response)
        }
    }

    fun prepareFolder(thumbnails: Boolean = false) {
        if (config.s3) return
        try {
            request("MKCOL", (if (thumbnails) THUMB_DIR else PHOTO_DIR).trimEnd('/')) { }
        } catch (e: CloudHttpError) {
            if (e.status != 405 && e.status != 301) throw e
        }
    }

    fun list(): List<CloudPhoto> {
        if (!config.s3) {
            try {
                return request("PROPFIND", PHOTO_DIR) {
                    if (it.code != 207) throw InvalidListing()
                    readListing(it.body!!.byteStream(), false).photos.distinctBy { photo -> photo.name }
                }
            } catch (e: CloudHttpError) {
                if (e.status != 404) throw e
                // An empty account may not have MyPhotos yet. Verify the configured base URL.
                request("PROPFIND", "") { if (it.code != 207) throw InvalidListing() }
                return emptyList()
            }
        }
        val seen = hashSetOf<String>()
        val photos = mutableListOf<CloudPhoto>()
        val query = mutableMapOf(
            "list-type" to "2", "prefix" to PHOTO_DIR, "delimiter" to "/", "encoding-type" to "url"
        )
        while (true) {
            val page = request("GET", "", query) { readListing(it.body!!.byteStream(), true) }
            photos.addAll(page.photos)
            val next = page.nextToken ?: break
            if (!seen.add(next)) throw InvalidListing()
            query["continuation-token"] = next
        }
        return photos.distinctBy { it.name }
    }

    fun upload(photo: CloudPhoto, file: File, thumb: Boolean = false, hash: String = file.sha256()): String? {
        require(isPhotoName(photo.name))
        val dir = if (thumb) THUMB_DIR else PHOTO_DIR
        val mime = if (thumb) "image/jpeg" else photo.mime
        return request("PUT", dir + photo.name, file = file, hash = hash, mime = mime) { it.header("ETag") }
    }

    fun download(photo: CloudPhoto, file: File, thumb: Boolean = false) {
        require(isPhotoName(photo.name))
        val dir = if (thumb) THUMB_DIR else PHOTO_DIR
        request("GET", dir + photo.name) {
            if (it.code != 200) throw CloudHttpError(it.code)
            val count = file.outputStream().use { out -> it.body!!.byteStream().copyTo(out, 65536) }
            if (count == 0L || (!thumb && photo.size != null && count != photo.size)) {
                throw IOException("Incomplete photo")
            }
        }
    }
}
