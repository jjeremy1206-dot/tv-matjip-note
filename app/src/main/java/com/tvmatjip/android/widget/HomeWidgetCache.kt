package com.tvmatjip.android.widget

import android.content.Context
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 홈 위젯이 읽는 로컬 캐시(v0.9.0).
 * 앱이 데이터를 받거나 밤 WorkManager 가 피드를 확인했을 때 이 작은 스냅샷 파일을 다시 쓴다.
 * 위젯은 원격 JSON 을 직접 내려받지 않고 이 파일만 읽는다.
 */
object HomeWidgetCache {

    const val FILE_NAME = "home_widget.json"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun file(context: Context): File =
        File(context.applicationContext.filesDir, FILE_NAME)

    fun save(context: Context, snapshot: WidgetSnapshot) {
        runCatching {
            file(context).writeText(
                json.encodeToString(WidgetSnapshot.serializer(), snapshot),
                Charsets.UTF_8
            )
        }
    }

    fun read(context: Context): WidgetSnapshot? {
        val f = file(context)
        if (!f.exists()) return null
        return runCatching {
            json.decodeFromString(WidgetSnapshot.serializer(), f.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun clear(context: Context) {
        runCatching { if (file(context).exists()) file(context).delete() }
    }
}
