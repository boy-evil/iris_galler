package com.iris.gallery.cloud

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class Provider { WEBDAV, S3 }

internal data class CloudConfig(
    val provider: Provider = Provider.WEBDAV,
    val endpoint: String = "",
    val user: String = "",
    val password: String = "",
    val bucket: String = "",
    val region: String = "us-east-1",
    val sessionToken: String = "",
    val pathStyle: Boolean = true,
    val allowHttp: Boolean = false,
) {
    val s3 get() = provider == Provider.S3
    val accountId get() = "$provider|${baseUrl()}|$user".encodeUtf8().sha256().hex()

    fun baseUrl(): HttpUrl {
        val url = endpoint.trim().toHttpUrl()
        require(url.isHttps || allowHttp)
        require(url.username.isEmpty() && url.password.isEmpty() && url.query == null && url.fragment == null)
        require(':' !in user && user.none { it.isISOControl() })
        if (s3) {
            require(bucket.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9._-]*")))
            require(region.matches(Regex("[a-zA-Z0-9-]+")))
            require(user.isNotBlank() && password.isNotBlank())
            require(sessionToken.all { it in '!'..'~' })
        }
        return url.newBuilder().apply {
            if (s3 && !pathStyle) host("$bucket.${url.host}")
            val path = if (s3) {
                url.pathSegments.joinToString("/") { encodeComponent(it) }.trimEnd('/')
                    .let { if (it.isEmpty()) "/" else "/$it/" }
            } else url.encodedPath.trimEnd('/') + "/"
            encodedPath(if (s3 && pathStyle) "$path$bucket/" else path)
        }.build()
    }

    // Never include credentials in diagnostics or Compose state descriptions.
    override fun toString() = "CloudConfig($provider)"
}

internal fun encodeComponent(value: String): String = buildString {
    val hex = "0123456789ABCDEF"
    for (byte in value.toByteArray()) {
        val b = byte.toInt() and 255
        val c = b.toChar()
        if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~") {
            append(c)
        } else {
            append('%').append(hex[b shr 4]).append(hex[b and 15])
        }
    }
}

private val awsDate = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT)
    .withZone(ZoneOffset.UTC)

internal fun CloudConfig.signedHeaders(
    method: String,
    url: HttpUrl,
    hash: String,
    now: Instant = Instant.now(),
): Map<String, String> {
    val timestamp = awsDate.format(now)
    val day = timestamp.take(8)
    val authority = url.toUri().rawAuthority
    val headers = sortedMapOf(
        "host" to authority,
        "x-amz-content-sha256" to hash,
        "x-amz-date" to timestamp,
    )
    if (sessionToken.isNotEmpty()) headers["x-amz-security-token"] = sessionToken
    val signed = headers.keys.joinToString(";")
    val canonicalHeaders = headers.entries.joinToString("") { "${it.key}:${it.value}\n" }
    val canonical = listOf(
        method, url.encodedPath, url.encodedQuery.orEmpty(), canonicalHeaders, signed, hash
    ).joinToString("\n")
    val scope = "$day/$region/s3/aws4_request"
    val toSign = "AWS4-HMAC-SHA256\n$timestamp\n$scope\n${canonical.encodeUtf8().sha256().hex()}"
    val signingKey = listOf(day, region, "s3", "aws4_request").fold("AWS4$password".encodeUtf8()) {
        key: ByteString, part -> part.encodeUtf8().hmacSha256(key)
    }
    val signature = toSign.encodeUtf8().hmacSha256(signingKey).hex()
    headers["Authorization"] = "AWS4-HMAC-SHA256 Credential=$user/$scope, SignedHeaders=$signed, Signature=$signature"
    return headers
}
