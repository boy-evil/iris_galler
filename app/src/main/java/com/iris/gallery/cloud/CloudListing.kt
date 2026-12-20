package com.iris.gallery.cloud

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.IOException
import java.io.InputStream
import java.net.URLDecoder

internal const val PHOTO_DIR = "MyPhotos/"
internal const val THUMB_DIR = "MyPhotos/.thumbs/"
internal val photoTypes = mapOf(
    "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png",
    "heic" to "image/heic", "heif" to "image/heif", "webp" to "image/webp",
    "gif" to "image/gif", "avif" to "image/avif", "bmp" to "image/bmp",
)

internal fun isPhotoName(name: String): Boolean =
    name.isNotBlank() && !name.startsWith('.') &&
        name.none { it == '/' || it == '\\' || it.isISOControl() } &&
        name.substringAfterLast('.', "").lowercase() in photoTypes

internal data class CloudPhoto(val name: String, val size: Long? = null, val etag: String? = null) {
    val taken = name.substringBefore('_', "").toLongOrNull()?.takeIf { it in 1..253402300799999L }
    val mime get() = photoTypes.getValue(name.substringAfterLast('.').lowercase())
}

internal class InvalidListing : IOException()
internal data class Listing(val photos: List<CloudPhoto>, val nextToken: String?)

// URLDecoder treats '+' as a space in form data, but here it is part of the filename.
private fun decodePath(value: String): String =
    URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")

private fun davName(href: String): String? {
    val path = href.trim().substringBefore('?').substringBefore('#')
    if (path.endsWith('/')) return null
    val parent = path.substringBeforeLast('/', "")
    if (parent.isNotEmpty() && parent.substringAfterLast('/') != PHOTO_DIR.trimEnd('/')) return null
    return decodePath(path.substringAfterLast('/'))
}

// Read one response at a time. Never follow remote hrefs or use them as local paths.
internal fun readListing(input: InputStream, s3: Boolean): Listing {
    val xml = XmlPullParserFactory.newInstance().newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        setInput(input, null)
    }
    val results = mutableListOf<CloudPhoto>()
    val root = if (s3) "ListBucketResult" else "multistatus"
    val entry = if (s3) "Contents" else "response"
    var key: String? = null
    var size: Long? = null
    var etag: String? = null
    var collection = false
    var next: String? = null
    var truncated = false
    var foundRoot = false
    var entryDepth = 0
    while (true) {
        when (xml.nextToken()) {
            XmlPullParser.DOCDECL -> throw InvalidListing()
            XmlPullParser.END_DOCUMENT -> break
            XmlPullParser.START_TAG -> when {
                xml.depth == 1 -> {
                    if (xml.name != root) throw InvalidListing()
                    foundRoot = true
                }
                xml.name == entry && xml.depth == 2 -> {
                    entryDepth = xml.depth
                    collection = false
                    key = null
                    size = null
                    etag = null
                }
                s3 && xml.name == "IsTruncated" -> truncated = xml.nextText().trim() == "true"
                s3 && xml.name == "NextContinuationToken" -> next = xml.nextText()
                entryDepth > 0 && s3 -> when (xml.name) {
                    "Key" -> key = xml.nextText()
                    "Size" -> size = xml.nextText().trim().toLongOrNull()
                    "ETag" -> etag = xml.nextText().trim()
                }
                entryDepth > 0 -> when (xml.name) {
                    "href" -> if (xml.depth == entryDepth + 1) key = xml.nextText()
                    "collection" -> collection = true
                    "getcontentlength" -> size = xml.nextText().trim().toLongOrNull()
                    "getetag" -> etag = xml.nextText().trim()
                }
            }
            XmlPullParser.END_TAG -> if (xml.depth == entryDepth && xml.name == entry) {
                entryDepth = 0
                val raw = key ?: continue
                if (collection) continue
                val name = try {
                    if (s3) {
                        val decoded = decodePath(raw)
                        if (!decoded.startsWith(PHOTO_DIR)) continue
                        decoded.removePrefix(PHOTO_DIR)
                    } else davName(raw)
                } catch (_: IllegalArgumentException) {
                    null
                }
                if (name != null && isPhotoName(name)) results.add(CloudPhoto(name, size, etag))
            }
        }
    }
    if (!foundRoot || (truncated && next.isNullOrEmpty())) throw InvalidListing()
    return Listing(results, if (truncated) next else null)
}
