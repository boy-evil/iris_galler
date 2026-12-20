package com.iris.gallery.cloud

import com.iris.gallery.data.MediaImage

internal data class CloudCounts(val uploads: Int, val downloads: Int)

// A directory listing is enough for an estimate. PhotoSync still verifies the contents
// before skipping a transfer. Count each remote object at most once.
internal fun estimateCloudCounts(
    local: List<MediaImage>,
    remote: List<CloudPhoto>,
    accountId: String,
): CloudCounts {
    val remaining = remote.associateByTo(HashMap()) { it.name }
    val renamed = remote.mapNotNull { photo ->
        photo.localName().takeIf { it != photo.name }?.let { it to photo.name }
    }.toMap()
    var uploads = 0
    for (image in local) {
        fun match(key: String?): Boolean {
            val photo = remaining[key] ?: return false
            if (photo.size != null && image.sizeBytes > 0 && image.sizeBytes != photo.size) return false
            remaining.remove(key)
            return true
        }
        val linked = image.cloud?.takeIf { it.account == accountId }?.key
        if (!match(linked) && !match(image.cloudName()) && !match(image.name) && !match(renamed[image.name])) {
            uploads++
        }
    }
    return CloudCounts(uploads, remaining.size)
}
