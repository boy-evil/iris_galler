package com.iris.gallery.cloud

import com.sun.net.httpserver.HttpServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.time.Instant

class PhotoCloudTest {
    private val s3 = CloudConfig(
        Provider.S3, "https://s3.amazonaws.com", "AKIAIOSFODNN7EXAMPLE",
        "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY", "examplebucket", pathStyle = false
    )
    private val name = "1704067200000_照片 +%!'()#&.JPG"
    private val encoded = "1704067200000_%E7%85%A7%E7%89%87%20%2B%25%21%27%28%29%23%26.JPG"

    @Test fun matchesDavAlbumS3SignatureVector() {
        assertEquals("https://examplebucket.s3.amazonaws.com/", s3.baseUrl().toString())
        val url = "https://examplebucket.s3.amazonaws.com/?max-keys=2&prefix=J".toHttpUrl()
        val headers = s3.signedHeaders(
            "GET", url, "".encodeUtf8().sha256().hex(), Instant.parse("2013-05-24T00:00:00Z")
        )
        assertTrue(headers.getValue("Authorization").endsWith(
            "Signature=34b48302e7b5fa45bde8084f4b7868a86f0a534bc59db6670ed5711ef69dc6f7"
        ))
        assertEquals(encoded, encodeComponent(name))
        assertThrows(IllegalArgumentException::class.java) { s3.copy(endpoint = "http://localhost").baseUrl() }
        assertThrows(IllegalArgumentException::class.java) { s3.copy(endpoint = "https://host/?key=test").baseUrl() }
    }

    @Test fun webDavUnderstandsEscapedHrefsAndIgnoresNonOriginals() {
        val xml = """<d:multistatus xmlns:d="DAV:">
            <d:response><d:href>/dav/MyPhotos/</d:href></d:response>
            <d:response><d:href>https://dav.example/dav/MyPhotos/$encoded</d:href>
             <d:propstat><d:prop><d:getcontentlength>342</d:getcontentlength>
             <d:getetag>"abc"</d:getetag></d:prop></d:propstat></d:response>
            <d:response><d:href>/dav/MyPhotos/a+b&amp;c.heic</d:href></d:response>
            <d:response><d:href>/dav/MyPhotos/.thumbs/skip.jpg</d:href></d:response>
            <d:response><d:href>/dav/MyPhotos/%2E%2E%2Fbad.png</d:href></d:response>
            <d:response><d:href>/dav/MyPhotos/.hidden.webp</d:href></d:response>
            <d:response><d:href>/dav/MyPhotos/folder.jpg</d:href><d:propstat><d:prop>
              <d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
            </d:multistatus>"""
        val photos = readListing(xml.byteInputStream(), false).photos
        assertEquals(listOf(CloudPhoto(name, 342, "\"abc\""), CloudPhoto("a+b&c.heic")), photos)
        assertEquals(1704067200000L, photos.first().taken)
        assertEquals("image/jpeg", photos.first().mime)
    }

    @Test fun rejectsUnsafeOrIncompleteListings() {
        listOf(
            "<ListBucketResult><IsTruncated>true</IsTruncated></ListBucketResult>",
            "<html>login</html>",
            "<!DOCTYPE a [<!ENTITY x 'value'>]><ListBucketResult/>",
        ).forEach { xml ->
            assertThrows(InvalidListing::class.java) { readListing(xml.byteInputStream(), true) }
        }
    }

    @Test fun rejectsRepeatedTokensAndKeepsCredentialsOutOfErrors() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var calls = 0
        server.createContext("/") { exchange ->
            exchange.use {
                calls++
                val bytes = """<ListBucketResult><IsTruncated>true</IsTruncated>
                    <NextContinuationToken>repeat</NextContinuationToken></ListBucketResult>""".toByteArray()
                it.sendResponseHeaders(if (calls > 2) 403 else 200, bytes.size.toLong())
                it.responseBody.write(bytes)
            }
        }
        server.start()
        try {
            val config = s3.copy(
                endpoint = "http://127.0.0.1:${server.address.port}/s3 proxy",
                pathStyle = true, allowHttp = true, sessionToken = "test-session-token"
            )
            val client = PhotoCloud(config)
            assertThrows(InvalidListing::class.java) { client.list() }
            val error = assertThrows(CloudHttpError::class.java) { client.list() }
            assertEquals(403, error.status)
            for (value in listOf(config.user, config.password, config.sessionToken)) {
                assertFalse(config.toString().contains(value))
                assertFalse(error.toString().contains(value))
            }
        } finally {
            server.stop(0)
        }
    }

    @Test fun webDavAndS3RoundTripUsingDavAlbumLayout() {
        for (useS3 in listOf(false, true)) {
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            val objects = mutableMapOf<String, ByteArray>()
            val calls = mutableListOf<String>()
            val root = if (useS3) "/dav/examplebucket/" else "/dav/"
            val failures = mutableListOf<Throwable>()
            server.createContext("/") { exchange ->
                exchange.use {
                    try {
                        val path = it.requestURI.rawPath
                        val method = it.requestMethod
                        val headers = it.requestHeaders
                        calls += method
                        if (useS3) {
                            assertTrue(headers.getFirst("Authorization").contains("x-amz-security-token"))
                            assertEquals("token", headers.getFirst("x-amz-security-token"))
                        } else {
                            assertEquals("Basic dTpw", headers.getFirst("Authorization"))
                        }
                        var status = 200
                        val result = when {
                            method == "MKCOL" -> { status = 405; byteArrayOf() }
                            method == "PROPFIND" -> {
                                assertEquals("1", headers.getFirst("Depth"))
                                assertEquals("/dav/MyPhotos/", path)
                                status = 207
                                """<multistatus xmlns="DAV:"><response><href>$path$encoded</href></response></multistatus>""".toByteArray()
                            }
                            it.requestURI.rawQuery != null -> {
                                assertEquals(root, path)
                                val query = it.requestURI.rawQuery
                                assertTrue(query.endsWith("delimiter=%2F&encoding-type=url&list-type=2&prefix=MyPhotos%2F"))
                                val contents = if (query.contains("continuation-token=")) {
                                    assertTrue(query.startsWith("continuation-token=a%2B%2F%3D%26&"))
                                    "<Contents><Key>MyPhotos%2Fsecond.png</Key></Contents>"
                                } else {
                                    """<Contents><Key>MyPhotos%2F$encoded</Key></Contents>
                                       <Contents><Key>MyPhotos%2F.thumbs%2Ffile.jpg</Key></Contents>
                                       <IsTruncated>true</IsTruncated><NextContinuationToken>a+/=&amp;</NextContinuationToken>"""
                                }
                                """<ListBucketResult xmlns="http://s3.amazonaws.com/doc/2006-03-01/">$contents</ListBucketResult>""".toByteArray()
                            }
                            method == "PUT" -> {
                                assertEquals("*", headers.getFirst("If-None-Match"))
                                val bytes = it.requestBody.readBytes()
                                if (useS3) assertEquals(bytes.toByteString().sha256().hex(), headers.getFirst("x-amz-content-sha256"))
                                objects[path] = bytes
                                byteArrayOf()
                            }
                            else -> objects.getValue(path)
                        }
                        it.sendResponseHeaders(status, result.size.toLong())
                        it.responseBody.write(result)
                    } catch (e: Throwable) {
                        failures.add(e)
                        it.sendResponseHeaders(500, -1)
                    }
                }
            }
            server.start()
            val file = File.createTempFile("iris-cloud", ".jpg")
            try {
                val endpoint = "http://127.0.0.1:${server.address.port}/dav"
                val config = if (useS3) s3.copy(endpoint = endpoint, pathStyle = true, sessionToken = "token", allowHttp = true)
                else CloudConfig(endpoint = endpoint, user = "u", password = "p", allowHttp = true)
                val client = PhotoCloud(config)
                client.prepareFolder()
                client.prepareFolder(true)
                val photos = client.list()
                assertEquals(if (useS3) 2 else 1, photos.size)
                assertEquals(name, photos.first().name)
                file.writeText("original")
                client.upload(photos.first(), file)
                file.writeText("thumb")
                client.upload(photos.first(), file, true)
                assertEquals(setOf(root + PHOTO_DIR + encoded, root + THUMB_DIR + encoded), objects.keys)
                client.download(photos.first(), file)
                assertEquals("original", file.readText())
                client.download(photos.first(), file, true)
                assertEquals("thumb", file.readText())
                assertEquals(if (useS3) 0 else 2, calls.count { it == "MKCOL" })
            } finally {
                file.delete()
                server.stop(0)
                failures.firstOrNull()?.let { throw it }
            }
        }
    }
}
