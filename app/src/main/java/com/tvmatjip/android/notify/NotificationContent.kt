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
 * 관심 알림 조건(v0.9.0): 시도(권역) 다중선택 + 프로그램 다중선택.
 * 둘 다 비어 있으면 조건 없음(전체 새 맛집 알림)으로 본다.
 */
data class NotificationFilter(
    val regions: Set<String> = emptySet(),
    val programs: Set<String> = emptySet()
) {
    val isEmpty: Boolean get() = regions.isEmpty() && programs.isEmpty()
}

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

    /** 알림 제목에 나열할 최대 조건 수. 넘으면 "외 N개"로 줄인다. */
    const val CONDITION_LABEL_LIMIT = 3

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

    // ── 다중선택 관심 조건(v0.9.0) ────────────────────────────────

    /** 조건에서 실제로 쓰는 시도(권역) 집합. "전체"·빈 값은 무시한다. */
    private fun activeRegions(filter: NotificationFilter): Set<String> =
        filter.regions.map { it.trim() }.filter { it.isNotEmpty() && it != REGION_ALL }.toSet()

    /** 조건에서 실제로 쓰는 프로그램 목록. */
    private fun activePrograms(filter: NotificationFilter): List<String> =
        filter.programs.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /** 조건이 실제로 비어 있는지(전체 알림인지). */
    fun hasCondition(filter: NotificationFilter): Boolean =
        activeRegions(filter).isNotEmpty() || activePrograms(filter).isNotEmpty()

    /**
     * 항목 하나가 관심 조건에 맞는지.
     * - 시도를 골랐으면 그 권역 항목만, 안 골랐으면 모든 시도.
     * - 프로그램을 골랐으면 그 프로그램만, 안 골랐으면 모든 프로그램.
     * - 둘 다 골랐으면 둘 다 맞아야 한다(AND).
     */
    fun matches(item: BroadcastItem, filter: NotificationFilter): Boolean {
        val regions = activeRegions(filter)
        val programs = activePrograms(filter)
        val regionOk = regions.isEmpty() || BroadcastFilters.regionOf(item) in regions
        val programOk = programs.isEmpty() || programs.any {
            it.equals(item.program.trim(), ignoreCase = true)
        }
        return regionOk && programOk
    }

    /** 관심 조건에 맞는 방송·유튜브 항목만 남긴다(미쉐린 제외). */
    fun filterItems(items: List<BroadcastItem>, filter: NotificationFilter): List<BroadcastItem> =
        tvItems(items).filter { matches(it, filter) }

    /** 관심 조건에 맞는 항목 수. 조건이 비어 있으면 전체(방송·유튜브) 건수. */
    fun countForFilter(items: List<BroadcastItem>, filter: NotificationFilter): Int {
        val tv = tvItems(items)
        if (!hasCondition(filter)) return tv.size
        return tv.count { matches(it, filter) }
    }

    /**
     * 알림 문구에 보여 줄 선택 조건 라벨. 예: "인천 · 생방송 투데이"
     * 시도는 서울·인천·… 권역 순, 프로그램은 주요 프로그램 순으로 정렬하고,
     * [CONDITION_LABEL_LIMIT]개를 넘으면 뒤를 "외 N개"로 줄인다.
     */
    fun conditionLabel(filter: NotificationFilter): String {
        val regions = activeRegions(filter)
        val programs = activePrograms(filter)
        val orderedRegions = BroadcastFilters.REGION_ORDER.filter { r -> regions.any { it.equals(r, ignoreCase = true) } } +
            regions.filter { r -> BroadcastFilters.REGION_ORDER.none { it.equals(r, ignoreCase = true) } }.sorted()
        val orderedPrograms = BroadcastFilters.PREFERRED_PROGRAMS.filter { p -> programs.any { it.equals(p, ignoreCase = true) } } +
            programs.filter { p -> BroadcastFilters.PREFERRED_PROGRAMS.none { it.equals(p, ignoreCase = true) } }.sorted()
        val conditions = orderedRegions + orderedPrograms
        if (conditions.isEmpty()) return ""
        return if (conditions.size <= CONDITION_LABEL_LIMIT) {
            conditions.joinToString(" · ")
        } else {
            conditions.take(CONDITION_LABEL_LIMIT).joinToString(" · ") +
                " 외 ${conditions.size - CONDITION_LABEL_LIMIT}개"
        }
    }

    /**
     * v0.9.0 다중선택 조건으로 알림 문구를 만든다.
     *
     * - 조건 미선택: 기존처럼 전체 새 맛집 알림 — "오늘 방송된 TV 맛집 17곳이 올라왔어요"
     * - 조건 선택: 조건에 맞는 방영분만 — "관심 지역 새 맛집 3곳 — 인천 · 생방송 투데이"
     *   (프로그램만 골랐으면 "관심 프로그램 새 맛집 3곳 — 생방송 투데이")
     * - 조건에 맞는 항목이 0곳이면 알림을 띄우지 않는다(null).
     */
    fun build(
        items: List<BroadcastItem>,
        filter: NotificationFilter,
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

        if (!hasCondition(filter)) {
            val dayPrefix = if (isToday) "오늘 방송된" else "${BroadcastFilters.dateChipLabel(date)} 방송된"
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

        val matched = dayItems.filter { matches(it, filter) }
        if (matched.isEmpty()) return null
        val label = conditionLabel(filter)
        val preview = previewNames(matched)
        val headline = if (activeRegions(filter).isNotEmpty()) "관심 지역 새 맛집" else "관심 프로그램 새 맛집"
        val body = buildString {
            if (!isToday) append(BroadcastFilters.dateChipLabel(date)).append(" 방송 · ")
            if (preview.isNotEmpty()) append("대표: ").append(preview) else append("탭해서 방영분을 확인해 보세요")
        }
        return NotificationContent(
            date = date,
            title = "$headline ${matched.size}곳 — $label",
            body = body,
            preview = preview
        )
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
