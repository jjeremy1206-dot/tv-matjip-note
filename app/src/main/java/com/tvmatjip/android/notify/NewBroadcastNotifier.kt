package com.tvmatjip.android.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tvmatjip.android.MainActivity
import com.tvmatjip.android.R
import com.tvmatjip.android.data.BroadcastRepository
import com.tvmatjip.android.widget.HomeWidgetUpdater
import java.time.LocalDate

/**
 * 매일 밤 새 맛집 로컬 알림(v0.7.0).
 *
 * 유료 서버·FCM 없이 원격 피드(broadcasts.json)의 최신 방영일을 `last_notified_date` 와 비교해,
 * 새로운 날짜의 방송이 올라왔을 때만 로컬 알림을 띄운다. 알림을 탭하면 MainActivity 가 열리며
 * 최신 방영일 목록으로 이동한다([EXTRA_OPEN_DATE]).
 */
object NewBroadcastNotifier {

    const val CHANNEL_ID = "new_broadcasts"
    const val CHANNEL_NAME = "새 맛집 알림"
    const val NOTIFICATION_ID = 7001
    const val EXTRA_OPEN_DATE = "com.tvmatjip.android.extra.OPEN_DATE"

    data class CheckResult(
        val notified: Boolean,
        val networkError: Boolean,
        val isNewDate: Boolean,
        val date: String?,
        val title: String?,
        val message: String
    )

    /** POST_NOTIFICATIONS(Android 13+) 권한과 시스템 알림 허용 여부를 함께 확인한다. */
    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Android 13+ 에서 런타임 권한을 아직 허용하지 않았는지(요청이 필요한지). */
    fun needsRuntimePermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "매일 밤 새로 방영된 TV 맛집이 올라오면 알려드려요"
        }
        manager.createNotificationChannel(channel)
    }

    /** 알림을 띄우고 탭하면 [dateIso] 방영일 목록으로 이동하게 연결한다. */
    @SuppressLint("MissingPermission")
    fun show(context: Context, content: NotificationContent): Boolean {
        if (!hasPermission(context)) return false
        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_DATE, content.date)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tv)
            .setContentTitle(content.title)
            .setContentText(content.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content.body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    /**
     * 원격 피드를 확인해서 새 방영일이면 알림을 띄운다.
     * [forceTest] 가 true 면(설정의 테스트 버튼) 새 방영일이 없어도 최신 방영일 기준 알림을 한 번 띄워 보여 준다.
     * 테스트로 띄운 알림은 [NotificationPrefs.KEY_LAST_DATE] 를 바꾸지 않는다(이미 최신이면 그대로).
     */
    suspend fun check(
        context: Context,
        forceTest: Boolean = false,
        todayIso: String? = LocalDate.now(NotificationSchedule.ZONE).toString()
    ): CheckResult {
        val app = context.applicationContext
        if (!forceTest && !NotificationPrefs.isEnabled(app)) {
            return CheckResult(false, false, false, null, null, "알림이 꺼져 있어요.")
        }
        val url = NotificationPrefs.remoteUrl(app)
        if (url.isBlank()) {
            return CheckResult(
                false, false, false, null, null,
                "원격 피드 주소가 비어 있어 새 맛집을 확인하지 못했어요."
            )
        }

        val repository = BroadcastRepository(app)
        val feed = repository.fetchRemote(url).getOrElse { error ->
            return CheckResult(
                false, true, false, null, null,
                "새 맛집 확인에 실패했어요(${error.message ?: "네트워크 오류"})."
            )
        }

        val latest = NotificationLogic.latestAirDate(feed.items)
            ?: return CheckResult(false, false, false, null, null, "피드에 방영일이 없어요.")

        // 밤 WorkManager 가 받아 둔 피드로 홈 위젯도 함께 갱신한다(v0.9.0).
        // 위젯은 원격 JSON 을 직접 받지 않고, 여기서 저장한 로컬 스냅샷을 읽는다.
        runCatching { HomeWidgetUpdater.sync(app, feed.items) }

        val last = NotificationPrefs.lastNotifiedDate(app)
        val isNewDate = NotificationLogic.shouldNotify(latest, last)
        if (!isNewDate && !forceTest) {
            return CheckResult(
                false, false, false, latest, null,
                "새로 올라온 방송이 없어요. (최신 방영일 ${latest})"
            )
        }

        // v0.9.0: 시도 다중선택 + 프로그램 다중선택. 둘 다 비어 있으면 전체 알림.
        val filter = NotificationFilter(
            regions = NotificationPrefs.regions(app),
            programs = NotificationPrefs.programs(app)
        )
        val content = NotificationLogic.build(feed.items, filter, todayIso, latest)
        if (content == null) {
            val message = if (NotificationLogic.hasCondition(filter)) {
                "관심 조건(${NotificationLogic.conditionLabel(filter)})에 맞는 맛집이 없어요. (최신 방영일 $latest)"
            } else {
                "알림 문구를 만들지 못했어요."
            }
            return CheckResult(false, false, isNewDate, latest, null, message)
        }

        if (!hasPermission(app)) {
            val reason = if (needsRuntimePermission(app)) {
                "알림 권한(POST_NOTIFICATIONS)이 허용되지 않았어요. 설정에서 알림을 허용해 주세요."
            } else {
                "기기 설정에서 이 앱의 알림이 꺼져 있어요."
            }
            return CheckResult(false, false, isNewDate, latest, content.title, reason)
        }

        val shown = show(app, content)
        if (!shown) {
            return CheckResult(
                false, false, isNewDate, latest, content.title,
                "알림을 띄우지 못했어요. 알림 권한을 확인해 주세요."
            )
        }
        if (isNewDate) NotificationPrefs.setLastNotifiedDate(app, latest)

        val message = if (isNewDate) {
            "새 맛집 알림을 보냈어요: ${content.title}"
        } else {
            "테스트 알림을 보냈어요: ${content.title}"
        }
        return CheckResult(true, false, isNewDate, latest, content.title, message)
    }

    /** 알림을 지운다(테스트 후 정리용은 아니고, 필요할 때 호출). */
    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }
}
