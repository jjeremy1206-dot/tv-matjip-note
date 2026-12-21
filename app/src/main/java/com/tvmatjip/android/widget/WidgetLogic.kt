package com.tvmatjip.android.widget

import com.tvmatjip.android.data.BroadcastFilters
import com.tvmatjip.android.data.BroadcastItem
import kotlinx.serialization.Serializable

/** 위젯 한 줄에 보여 줄 맛집. */
@Serializable
data class WidgetItem(
    val name: String,
    val region: String,
    val program: String,
    val dateChip: String
)

/** 앱이 저장해 두는 홈 위젯 스냅샷(원격 JSON 을 위젯이 직접 받지 않는다). */
@Serializable
data class WidgetSnapshot(
    val dateIso: String,
    val header: String,
    val items: List<WidgetItem>,
    val savedAtMillis: Long = 0L
)

/**
 * 홈 위젯(v0.9.0)에 넣을 데이터 선별과 날짜 문구 계산.
 * Android 클래스에 의존하지 않으므로 JVM 단위 테스트로 검증한다.
 */
object WidgetLogic {

    /** 위젯에 보여 줄 맛집 수. */
    const val ITEM_LIMIT = 3

    const val HEADER_PREFIX = "최근 방송 맛집"

    /** ISO 날짜 → 한글 날짜 라벨. 예: "2026-12-20" → "12월 20일". 잘못된 값은 그대로 돌려준다. */
    fun dateLabel(iso: String): String {
        val date = BroadcastFilters.parseDate(iso) ?: return iso.trim()
        return "${date.monthValue}월 ${date.dayOfMonth}일"
    }

    /**
     * 위젯 머리말. 예: "최근 방송 맛집 · 12월 20일"
     * 데이터가 밤에 갱신되고 최신 방송일이 어제인 경우가 보통이므로 "오늘 방송" 같은 고정 문구를 쓰지 않는다.
     */
    fun header(latestIso: String): String = "$HEADER_PREFIX · ${dateLabel(latestIso)}"

    /**
     * 위젯에 보여 줄 최근 방송 맛집을 고른다.
     *
     * - 방송·유튜브 항목만 쓴다(미쉐린 제외).
     * - 정렬은 앱 목록과 같은 최근 방영일 → 방송사 → 프로그램 → 상호 순(최신이 먼저).
     * - 최대 [ITEM_LIMIT]곳을 고르고, 머리말 날짜는 가장 최근 방영일(실제 방송일)이다.
     * - 최근 방영일 방송분이 3곳보다 적으면 그 앞 방영일 항목으로 채우고,
     *   각 줄에 자기 방영일 칩을 함께 보여 준다.
     * - 방송 항목이 없으면 null.
     */
    fun snapshot(items: List<BroadcastItem>, nowMillis: Long = 0L): WidgetSnapshot? {
        val tv = BroadcastFilters.tvOnly(items)
            .filter { BroadcastFilters.parseDate(it.airDate) != null }
        if (tv.isEmpty()) return null
        val latestIso = BroadcastFilters.availableDates(tv).firstOrNull() ?: return null
        val selected = BroadcastFilters.sortedForDisplay(tv).take(ITEM_LIMIT)
        return WidgetSnapshot(
            dateIso = latestIso,
            header = header(latestIso),
            items = selected.map { item ->
                WidgetItem(
                    name = item.restaurant.trim(),
                    region = item.region.trim().ifBlank { item.address.trim() },
                    program = item.program.trim(),
                    dateChip = BroadcastFilters.dateChipLabel(item.airDate)
                )
            },
            savedAtMillis = nowMillis
        )
    }
}
