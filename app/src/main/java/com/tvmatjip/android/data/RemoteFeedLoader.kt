package com.tvmatjip.android.data

import java.net.HttpURLConnection
import java.net.URL

/**
 * 원격 JSON 피드를 내려받는 부분만 떼어 낸 객체.
 * Android Context 와 무관하게 동작하므로 JVM 단위 테스트로 검증한다.
 */
object RemoteFeedLoader {

    const val MAX_BYTES = 4 * 1024 * 1024

    fun download(
        url: String,
        connectTimeoutMs: Int = 10_000,
        readTimeoutMs: Int = 15_000
    ): String {
        val trimmed = url.trim()
        require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            "http:// 또는 https:// 로 시작하는 주소를 넣어 주세요."
        }
        val connection = (URL(trimmed).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "TVMatjipNote-Android/0.3.1")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("서버 응답 코드 $code")
            val length = connection.contentLengthLong
            if (length > MAX_BYTES) error("피드가 너무 큽니다(${length / 1024}KB).")

            val builder = StringBuilder()
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(8 * 1024)
                while (true) {
                    val read = reader.read(buffer)
                    if (read <= 0) break
                    builder.append(buffer, 0, read)
                    if (builder.length > MAX_BYTES) error("피드가 너무 큽니다.")
                }
            }
            if (builder.isBlank()) error("피드가 비어 있습니다.")
            return builder.toString()
        } finally {
            connection.disconnect()
        }
    }
}
