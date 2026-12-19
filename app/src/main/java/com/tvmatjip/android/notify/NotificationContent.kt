package com.tvmatjip.android.notify

import com.tvmatjip.android.data.BroadcastFilters
import com.tvmatjip.android.data.BroadcastItem
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * 새 맛집 알림의 문구 하나.
 * - [title]: 알림 제목 (예: "오늘 방송된 인천 맛집 3곳 (전체 17곳)")
 * - [body]: 알림 본문 (대표 식당명 미리보기)
 */
data class NotificationContent(
    val date: String,
    val title: String,
    val body: String,
    val preview: String
)

/**
 * 알림 문구 포맷팅·중복 방지 계산.
 * Android 클래스에 의존하지 않으므로 JVM 단위 테스트로 검증한다.
 */
object NotificationLogic {

    const val REGION_ALL = "전체"

    /** 설정 화면의 '알림 관심 지역' 선택지: 전체 + 8개 권역. */
    val REGION_OPTIONS: List<String> = listOf(REGION_ALL) + BroadcastFilters.REGION_ORDER

    /** 본문 미리보기에 넣는 대표 식당명 수. */
    const val PREVIEW_LIMIT = 3

    /**
     * 알림은 방송·유튜브 항목만 대상으로 한다(v0.8.0).
     * 미쉐린 가이드 항목(broadcaster == "미쉐린")은 '오늘 방송된 맛집' 알림에 넣지 않는다.
     */
    fun tvItems(items: List<BroadcastItem>): List<BroadcastItem> = BroadcastFilters.tvOnly(items)

    /** 피드 항목 중 가장 최근 방영일(YYYY-MM-DD). 항목이 없거나 날짜가 모두 잘못됐으면 null. */
    fun latestAirDate(items: List<BroadcastItem>): String? =
        tvItems(items).mapNotNull { BroadcastFilters.parseDate(it.airDate) }
            .maxOrNull()
            ?.let { BroadcastFilters.toIso(it) }

    /**
     * 어젯밤 마지막으로 알린 날짜([lastNotifiedDate])보다 최신 방영일([latestAirDate])이 뒤일 때만 알린다.
     * 마지막 알림 기록이 없거나(첫 실행) 깨진 값이면 최신 방영일이 있는 한 알린다.
     */
    fun shouldNotify(latestAirDate: String?, lastNotifiedDate: String?): Boolean {
        val latest = BroadcastFilters.parseDate(latestAirDate) ?: return false
        val last = BroadcastFilters.parseDate(lastNotifiedDate) ?: return true
        return latest.isAfter(last)
    }

    /** 관심 지역(권역)으로 걸러 낸 항목 수. "전체"·빈 값·null 이면 전체 건수. 미쉐린 항목은 제외한다. */
    fun countForRegion(items: List<BroadcastItem>, region: String?): Int {
        val tv = tvItems(items)
        val r = region?.trim().orEmpty()
        if (r.isEmpty() || r == REGION_ALL) return tv.size
        return BroadcastFilters.byRegion(tv, r).size
    }

    /**
     * 대표 식당명 미리보기. 같은 상호는 한 번만 넣고, 앞의 [limit]곳 뒤에 남는 곳이 있으면 "외 N곳"을 붙인다.
     * 예: "성수족발 · 진미평양냉면 · 우래옥 외 4곳"
     */
    fun previewNames(items: List<BroadcastItem>, limit: Int = PREVIEW_LIMIT): String {
        val names = items.map { it.restaurant.trim() }.filter { it.isNotEmpty() }.distinct()
        if (names.isEmpty()) return ""
        val head = names.take(limit).joinToString(" · ")
        val rest = names.size - limit
        return if (rest > 0) "$head 외 ${rest}곳" else head
    }

    /**
     * 최신 방영일(또는 [dateOverride])의 방송분으로 알림 문구를 만든다.
     *
     * - 관심 지역이 설정되어 있으면: "오늘 방송된 인천 맛집 3곳 (전체 17곳)"
     * - 전체면: "오늘 방송된 TV 맛집 17곳이 올라왔어요"
     * - 최신 방영일이 오늘([todayIso])이 아니면 "오늘" 대신 그 방영일 라벨을 쓴다.
     * - 본문에는 대표 식당명을 [PREVIEW_LIMIT]곳까지 미리 보여 준다.
     */
    fun build(
        items: List<BroadcastItem>,
        region: String?,
        todayIso: String? = null,
        dateOverride: String? = null
    ): NotificationContent? {
        val tv = tvItems(items)
        val date = BroadcastFilters.parseDate(dateOverride)?.let { BroadcastFilters.toIso(it) }
            ?: latestAirDate(tv)
            ?: return null
        val targetDate = BroadcastFilters.parseDate(date) ?: return null
        val dayItems = tv.filter { BroadcastFilters.parseDate(it.airDate) == targetDate }
        val total = dayItems.size
        if (total == 0) return null

        val isToday = BroadcastFilters.parseDate(todayIso) == targetDate
        val dayPrefix = if (isToday) "오늘 방송된" else "${BroadcastFilters.dateChipLabel(date)} 방송된"

        val interest = region?.trim().orEmpty().takeUnless { it.isEmpty() || it == REGION_ALL }
        if (interest == null) {
            val preview = previewNames(dayItems)
            return NotificationContent(
                date = date,
                title = "$dayPrefix TV 맛집 ${total}곳이 올라왔어요",
                body = if (preview.isNotEmpty()) {
                    "대표: $preview"
                } else {
                    "탭해서 방영분을 확인해 보세요"
                },
                preview = preview
            )
        }

        val regionItems = BroadcastFilters.byRegion(dayItems, interest)
        val count = regionItems.size
        val preview = previewNames(regionItems)
        return NotificationContent(
            date = date,
            title = if (count > 0) {
                "$dayPrefix $interest 맛집 ${count}곳 (전체 ${total}곳)"
            } else {
                "$dayPrefix $interest 맛집은 없어요 (전체 ${total}곳)"
            },
            body = if (preview.isNotEmpty()) {
                "대표: $preview"
            } else {
                "다른 지역 맛집 ${total}곳이 올라왔어요. 탭해서 확인해 보세요"
            },
            preview = preview
        )
    }
}

/**
 * 매일 밤 정해진 시각(21:40 KST) 이후에 울리도록 WorkManager 초기 지연을 계산한다.
 * 순수 계산이라 JVM 단위 테스트로 검증한다.
 */
object NotificationSchedule {

    const val HOUR = 21
    const val MINUTE = 40
    const val REPEAT_HOURS = 24L

    /** 한국은 서머타임이 없지만, 기기 시간대와 무관하게 KST 기준으로 맞춘다. */
    val ZONE: ZoneId = ZoneId.of("Asia/Seoul")

    /** [nowMillis]에서 다음 21:40(KST)까지 남은 밀리초. 이미 21:40을 지났으면 내일 21:40. */
    fun initialDelayMillis(nowMillis: Long, zone: ZoneId = ZONE): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        var target = now.toLocalDate().atTime(HOUR, MINUTE).atZone(zone)
        if (!target.isAfter(now)) target = target.plusDays(1)
        return Duration.between(now, target).toMillis().coerceAtLeast(0L)
    }
}
