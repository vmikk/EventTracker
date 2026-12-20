package dev.vmikk.eventtracker.data.drive

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class OkHttpDriveApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: OkHttpDriveApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = OkHttpDriveApi(OkHttpClient(), server.url("/"), Dispatchers.IO)
    }

    @After
    fun tearDown() = server.close()

    private fun json(body: String, code: Int = 200) = MockResponse.Builder().code(code).body(body).build()

    @Test
    fun list_sendsExpectedRequestAndParsesFiles() = runTest {
        server.enqueue(
            json(
                """{"files":[{"id":"a","name":"eventtracker-x.etbk","size":"1234",
                |"modifiedTime":"2026-12-19T23:05:12.345Z","appProperties":{"device":"Pixel"},"extra":1}]}
                """.trimMargin(),
            ),
        )
        val files = api.listAppDataFiles("t")
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/drive/v3/files", request.url.encodedPath)
        assertEquals("appDataFolder", request.url.queryParameter("spaces"))
        assertEquals(
            "nextPageToken,files(id,name,size,modifiedTime,appProperties)",
            request.url.queryParameter("fields"),
        )
        assertEquals("1000", request.url.queryParameter("pageSize"))
        assertEquals("modifiedTime desc", request.url.queryParameter("orderBy"))
        assertEquals("Bearer t", request.headers["Authorization"])
        assertEquals(
            listOf(
                DriveFile(
                    "a",
                    "eventtracker-x.etbk",
                    1234L,
                    Instant.parse("2026-12-19T23:05:12.345Z"),
                    mapOf("device" to "Pixel"),
                ),
            ),
            files,
        )
    }

    @Test
    fun list_followsNextPageToken() = runTest {
        server.enqueue(json("""{"nextPageToken":"p2","files":[{"id":"a","name":"a"}]}"""))
        server.enqueue(json("""{"files":[{"id":"b","name":"b"}]}"""))
        val files = api.listAppDataFiles("t")
        assertEquals(listOf("a", "b"), files.map { it.id })
        assertNull(server.takeRequest().url.queryParameter("pageToken"))
        assertEquals("p2", server.takeRequest().url.queryParameter("pageToken"))
    }

    @Test
    fun upload_sendsMultipartRelated() = runTest {
        server.enqueue(json("""{"id":"n","name":"f.etbk","size":"3","modifiedTime":"2026-01-01T00:00:00Z"}"""))
        val file = api.upload("t", "f.etbk", "application/octet-stream", byteArrayOf(7, 8, 9), mapOf("device" to "P"))
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/upload/drive/v3/files", request.url.encodedPath)
        assertEquals("multipart", request.url.queryParameter("uploadType"))
        assertTrue(request.headers["Content-Type"]!!.startsWith("multipart/related"))
        assertEquals("Bearer t", request.headers["Authorization"])
        val body = request.body!!.utf8()
        assertTrue(body, body.contains("\"name\":\"f.etbk\""))
        assertTrue(body, body.contains("\"parents\":[\"appDataFolder\"]"))
        assertTrue(body, body.contains("\"appProperties\":{\"device\":\"P\"}"))
        assertTrue(body.contains("application/json; charset=UTF-8"))
        assertTrue(body.contains("application/octet-stream"))
        assertEquals("n", file.id)
        assertEquals(3L, file.sizeBytes)
    }

    @Test
    fun upload_mediaBytesArePresent() = runTest {
        server.enqueue(json("""{"id":"n","name":"f"}"""))
        val payload = ByteArray(300) { (it % 256).toByte() }
        api.upload("t", "f", "application/octet-stream", payload, emptyMap())
        val raw = server.takeRequest().body!!.toByteArray()
        val index = raw.toList().windowed(payload.size).indexOf(payload.toList())
        assertTrue("media bytes not found", index >= 0)
    }

    @Test
    fun download_returnsExactBytes() = runTest {
        val bytes = ByteArray(1000) { (it * 7).toByte() }
        server.enqueue(MockResponse.Builder().body(okio.Buffer().write(bytes)).build())
        assertArrayEquals(bytes, api.download("t", "id1"))
        val request = server.takeRequest()
        assertEquals("/drive/v3/files/id1", request.url.encodedPath)
        assertEquals("media", request.url.queryParameter("alt"))
    }

    @Test
    fun delete_sendsDelete() = runTest {
        server.enqueue(MockResponse.Builder().code(204).build())
        api.delete("t", "id1")
        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/drive/v3/files/id1", request.url.encodedPath)
    }

    @Test
    fun about_returnsEmail() = runTest {
        server.enqueue(json("""{"user":{"emailAddress":"me@example.com"}}"""))
        assertEquals("me@example.com", api.about("t").email)
        val request = server.takeRequest()
        assertEquals("/drive/v3/about", request.url.encodedPath)
        assertEquals("user(emailAddress)", request.url.queryParameter("fields"))
    }

    @Test
    fun errorBody_becomesDriveApiException() = runTest {
        server.enqueue(json("""{"error":{"code":403,"errors":[{"reason":"storageQuotaExceeded"}]}}""", 403))
        try {
            api.listAppDataFiles("t")
            fail("expected exception")
        } catch (e: DriveApiException) {
            assertEquals(403, e.status)
            assertEquals("storageQuotaExceeded", e.reason)
        }
    }

    @Test
    fun nonJsonErrorBody_hasNullReason() = runTest {
        server.enqueue(json("<html>bad gateway</html>", 502))
        try {
            api.about("t")
            fail("expected exception")
        } catch (e: DriveApiException) {
            assertEquals(502, e.status)
            assertNull(e.reason)
        }
    }

    @Test
    fun emptyErrorBody_hasNullReason() = runTest {
        server.enqueue(MockResponse.Builder().code(401).build())
        try {
            api.about("t")
            fail("expected exception")
        } catch (e: DriveApiException) {
            assertEquals(401, e.status)
            assertNull(e.reason)
        }
    }

    @Test
    fun connectionDropped_isIOException() = runTest {
        server.enqueue(MockResponse.Builder().onRequestStart(SocketEffect.CloseSocket()).build())
        try {
            api.about("t")
            fail("expected exception")
        } catch (e: DriveApiException) {
            fail("network failure must not be a DriveApiException")
        } catch (_: IOException) {
            // expected
        }
    }
}
