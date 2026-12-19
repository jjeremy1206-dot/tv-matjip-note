package com.tvmatjip.android.notify

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * 매일 밤 21:40(KST) 이후 주기적으로 도는 WorkManager 작업.
 * 원격 피드를 확인해 새 방영일이 있으면 로컬 알림을 띄운다.
 */
class NewBroadcastWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!NotificationPrefs.isEnabled(applicationContext)) return Result.success()
        val result = NewBroadcastNotifier.check(applicationContext, forceTest = false)
        return if (result.networkError) Result.retry() else Result.success()
    }
}

/**
 * 알림 작업 예약. 앱을 열 때(MainActivity)와 설정 스위치를 켤 때 [schedule],
 * 스위치를 끌 때 [cancel] 을 부른다.
 * PeriodicWorkRequest + ExistingPeriodicWorkPolicy.KEEP 로 이미 예약된 작업은 그대로 둔다.
 */
object NewBroadcastScheduler {

    const val UNIQUE_NAME = "daily_new_broadcasts"
    const val TAG = "new_broadcasts"

    /** 다음 21:40(KST)까지 기다렸다가 하루(24시간)마다 확인하는 주기 작업을 예약한다. */
    fun schedule(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        if (!NotificationPrefs.isEnabled(app)) {
            cancel(app)
            return
        }
        val request = PeriodicWorkRequestBuilder<NewBroadcastWorker>(
            NotificationSchedule.REPEAT_HOURS,
            TimeUnit.HOURS
        )
            .setInitialDelay(NotificationSchedule.initialDelayMillis(nowMillis), TimeUnit.MILLISECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .addTag(TAG)
            .build()

        WorkManager.getInstance(app).enqueueUniquePeriodicWork(
            UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_NAME)
    }
}
