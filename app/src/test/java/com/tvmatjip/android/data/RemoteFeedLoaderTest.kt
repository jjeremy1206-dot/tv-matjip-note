package com.tvmatjip.android.data

import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.Closeable
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket

/**
 * 원격 피드 다운로드 경로를 실제 HTTP 응답으로 검증한다.
 * 앱의 '원격 JSON 동기화'가 쓰는 코드와 같은 코드다.
 *
 * 안드로이드 단위 테스트 클래스패스에는 com.sun.net.httpserver 가 없어서
 * 최소 HTTP 서버를 소켓으로 직접 띄운다.
 */
class RemoteFeedLoaderTest {

    private class TinyHttpServer(private val routes: Map<String, Pair<Int, String>>) : Closeable {
        private val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        private val worker = Thread({ serve() }, "tiny-http").apply {
            isDaemon = true
            start()
        }

        val port: Int = serverSocket.localPort

        private fun serve() {
            while (!serverSocket.isClosed) {
                val client = try {
                    serverSocket.accept()
                } catch (error: Exception) {
                    return
                }
                client.use { socket ->
                    val reader = socket.getInputStream().bufferedReader(Charsets.UTF_8)
                    val requestLine = reader.readLine() ?: return@use
                    val path = requestLine.split(" ").getOrNull(1) ?: "/"
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val (status, body) = routes[path] ?: (404 to "")
                    val payload = body.toByteArray(Charsets.UTF_8)
                    val reason = if (status == 200) "OK" else "Not Found"
                    val header = buildString {
                        append("HTTP/1.1 $status $reason\r\n")
                        append("Content-Type: application/json; charset=utf-8\r\n")
                        append("Content-Length: ${payload.size}\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    val output = socket.getOutputStream()
                    output.write(header.toByteArray(Charsets.UTF_8))
                    output.write(payload)
                    output.flush()
                }
            }
        }

        override fun close() {
            runCatching { serverSocket.close() }
            runCatching { worker.join(500) }
        }
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val feedJson = """
        {
          "schemaVersion": 1,
          "updatedAt": "2026-12-15T07:00:00+09:00",
          "generatedBy": "github-actions-collector",
          "items": [
            {
              "id": "remote-1",
              "airDate": "2026-12-14",
              "broadcaster": "SBS",
              "program": "생방송 투데이",
              "restaurant": "원격테스트식당",
              "region": "서울 중구",
              "sourceUrl": "https://example.com/a"
            }
          ]
        }
    """.trimIndent()

    private lateinit var server: TinyHttpServer

    @Before
    fun startServer() {
        server = TinyHttpServer(
            mapOf(
                "/feed.json" to (200 to feedJson),
                "/broken.json" to (200 to "{ not json"),
                "/missing.json" to (404 to "")
            )
        )
    }

    @After
    fun stopServer() {
        server.close()
    }

    private fun url(path: String): String = "http://127.0.0.1:${server.port}$path"

    @Test
    fun `원격 JSON 을 받아 그대로 파싱한다`() {
        val raw = RemoteFeedLoader.download(url("/feed.json"))
        val feed = json.decodeFromString(BroadcastFeed.serializer(), raw)
        assertEquals(1, feed.items.size)
        assertEquals("원격테스트식당", feed.items.first().restaurant)
        assertEquals("2026-12-14", feed.items.first().airDate)
    }

    @Test
    fun `404 응답은 실패로 처리한다`() {
        try {
            RemoteFeedLoader.download(url("/missing.json"))
            fail("404 인데 성공했다")
        } catch (expected: Exception) {
            assertTrue(expected.message.orEmpty().contains("404"))
        }
    }

    @Test
    fun `깨진 JSON 은 파싱 단계에서 실패해 폴백할 수 있다`() {
        val raw = RemoteFeedLoader.download(url("/broken.json"))
        assertTrue(raw.isNotBlank())
        try {
            json.decodeFromString(BroadcastFeed.serializer(), raw)
            fail("깨진 JSON 인데 파싱이 성공했다")
        } catch (expected: Exception) {
            assertTrue(true)
        }
    }

    @Test
    fun `http 로 시작하지 않는 주소는 거부한다`() {
        try {
            RemoteFeedLoader.download("ftp://example.com/feed.json")
            fail("ftp 주소인데 통과했다")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("http"))
        }
    }

    @Test
    fun `연결할 수 없는 주소는 예외로 끝난다`() {
        try {
            RemoteFeedLoader.download("http://127.0.0.1:1/feed.json", connectTimeoutMs = 800)
            fail("연결 실패인데 성공했다")
        } catch (expected: Exception) {
            assertTrue(true)
        }
    }

    @Test
    fun `내장 데이터와 원격 데이터가 같은 스키마로 읽힌다`() {
        val asset = listOf(
            File("src/main/assets/broadcasts.json"),
            File("app/src/main/assets/broadcasts.json")
        ).first { it.exists() }
        val assetFeed = json.decodeFromString(
            BroadcastFeed.serializer(),
            asset.readText(Charsets.UTF_8)
        )
        val remoteFeed = json.decodeFromString(BroadcastFeed.serializer(), feedJson)
        assertEquals(assetFeed.schemaVersion, remoteFeed.schemaVersion)
        assertTrue(assetFeed.items.size > remoteFeed.items.size)
    }
}
