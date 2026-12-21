package com.tvmatjip.android.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.tvmatjip.android.data.BroadcastItem

/**
 * 앱 데이터가 갱신될 때(앱 새로고침·내장 데이터 복귀·밤 WorkManager) 홈 위젯 캐시를 다시 쓰고
 * 홈 화면에 놓인 위젯들을 갱신한다(v0.9.0).
 */
object HomeWidgetUpdater {

    suspend fun sync(context: Context, items: List<BroadcastItem>) {
        val app = context.applicationContext
        val snapshot = WidgetLogic.snapshot(items, System.currentTimeMillis())
        if (snapshot != null) HomeWidgetCache.save(app, snapshot) else HomeWidgetCache.clear(app)
        // 위젯이 홈 화면에 없으면 글랜스가 조용히 넘어간다. 실패해도 앱 동작에는 영향 없다.
        runCatching { HomeWidget().updateAll(app) }
    }
}
