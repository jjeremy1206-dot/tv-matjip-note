package com.tvmatjip.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tvmatjip.android.notify.NewBroadcastNotifier
import com.tvmatjip.android.notify.NewBroadcastScheduler
import com.tvmatjip.android.ui.TvMatjipApp
import com.tvmatjip.android.ui.theme.TvMatjipTheme

class MainActivity : ComponentActivity() {

    /** 알림을 탭해 열린 경우 이동할 방영일(YYYY-MM-DD). TvMatjipApp 이 소비하면 null 이 된다. */
    private var pendingOpenDate by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingOpenDate = openDateFrom(intent)
        // 매일 밤 새 맛집 알림 작업 예약(이미 예약돼 있으면 KEEP, 스위치가 꺼져 있으면 취소).
        NewBroadcastScheduler.schedule(this)
        setContent {
            TvMatjipTheme {
                TvMatjipApp(
                    openDate = pendingOpenDate,
                    onOpenDateConsumed = { pendingOpenDate = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val date = openDateFrom(intent)
        if (date != null) pendingOpenDate = date
    }

    private fun openDateFrom(intent: Intent?): String? =
        intent?.getStringExtra(NewBroadcastNotifier.EXTRA_OPEN_DATE)?.takeIf { it.isNotBlank() }
}
