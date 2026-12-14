package com.tvmatjip.android.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 방송 데이터 저장소.
 *
 * 1순위: 원격 JSON 피드(설정에서 URL 지정) → 성공하면 내부 저장소에 캐시
 * 2순위: 캐시된 원격 JSON
 * 3순위: 앱에 내장된 assets/broadcasts.json
 *
 * 어느 단계에서 실패해도 앱은 내장 데이터로 안전하게 폴백한다.
 */
class BroadcastRepository(private val context: Context) {

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val cacheFile: File get() = File(context.filesDir, CACHE_FILE_NAME)

    fun parseFeed(raw: String): BroadcastFeed {
        val feed = json.decodeFromString(BroadcastFeed.serializer(), raw)
        require(feed.items.isNotEmpty()) { "피드에 방송 항목이 없습니다." }
        return feed
    }

    fun loadFromAssets(): BroadcastFeed {
        val raw = context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parseFeed(raw)
    }

    fun readCache(): String? {
        val file = cacheFile
        if (!file.exists()) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun writeCache(raw: String) {
        runCatching { cacheFile.writeText(raw, Charsets.UTF_8) }
    }

    fun clearCache() {
        runCatching { if (cacheFile.exists()) cacheFile.delete() }
    }

    /** 원격 피드를 내려받아 파싱한다. 실패는 Result.failure 로 돌려준다. */
    suspend fun fetchRemote(url: String): Result<BroadcastFeed> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = RemoteFeedLoader.download(url)
            val feed = parseFeed(raw)
            writeCache(raw)
            feed
        }
    }

    companion object {
        const val ASSET_NAME = "broadcasts.json"
        const val CACHE_FILE_NAME = "broadcasts_remote.json"
    }
}
