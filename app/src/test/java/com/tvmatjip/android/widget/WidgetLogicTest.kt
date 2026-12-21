package com.tvmatjip.android.widget

import com.tvmatjip.android.data.BroadcastItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 홈 위젯(v0.9.0): 표시할 최근 방송 맛집 선별과 날짜 문구 검증. */
class WidgetLogicTest {

    private fun item(
        id: String,
        date: String,
        restaurant: String = "가게-$id",
        region: String = "서울 강동구",
        program: String = "쯔양",
        broadcaster: String = "유튜브",
        airDate: String = date
    ) = BroadcastItem(
        id = id,
        airDate = airDate,
        broadcaster = broadcaster,
        program = program,
        restaurant = restaurant,
        region = region,
        lat = 37.55,
        lng = 127.14
    )

    private fun michelin(id: String, date: String, restaurant: String = "미쉐린-$id") = BroadcastItem(
        id = id,
        airDate = date,
        broadcaster = "미쉐린",
        channel = "미쉐린 가이드 서울 & 부산 2026",
        program = "미쉐린 3스타",
        restaurant = restaurant,
        region = "서울"
    )

    // ── 날짜 포맷 ──────────────────────────────────────────────────

    @Test
    fun `실제 방송일을 한글 날짜 라벨로 바꾼다`() {
        assertEquals("12월 20일", WidgetLogic.dateLabel("2026-12-20"))
        assertEquals("12월 19일", WidgetLogic.dateLabel("2026-12-19"))
        assertEquals("1월 5일", WidgetLogic.dateLabel("2026-01-05"))
        assertEquals("7월 1일", WidgetLogic.dateLabel("2025-07-01"))
        // 잘못된 값은 그대로 돌려준다
        assertEquals("not-a-date", WidgetLogic.dateLabel("not-a-date"))
        assertEquals("", WidgetLogic.dateLabel("  "))
    }

    @Test
    fun `머리말은 최근 방송 맛집과 실제 방송일로 만들고 오늘 방송이라는 고정 문구를 쓰지 않는다`() {
        val header = WidgetLogic.header("2026-12-20")
        assertEquals("최근 방송 맛집 · 12월 20일", header)
        assertFalse(header.contains("오늘"))
    }

    // ── 표시 데이터 선별 ───────────────────────────────────────────

    @Test
    fun `최근 방송일 항목이 3곳보다 적으면 그 앞 방송일 항목으로 채워 최대 3곳을 고른다`() {
        val items = listOf(
            item("d19-1", "2026-12-19", restaurant = "어제집1"),
            item("d19-2", "2026-12-19", restaurant = "어제집2"),
            item("d19-3", "2026-12-19", restaurant = "어제집3"),
            item("d18-1", "2026-12-18", restaurant = "그제집1"),
            item("d20-1", "2026-12-20", restaurant = "오늘올라온집")
        )
        val snapshot = WidgetLogic.snapshot(items, nowMillis = 123L)!!
        assertEquals("2026-12-20", snapshot.dateIso)
        assertEquals("최근 방송 맛집 · 12월 20일", snapshot.header)
        assertEquals(3, snapshot.items.size)
        // 최신 방송일(12-20)이 맨 앞, 그다음 12-19 항목이 채운다
        assertEquals("오늘올라온집", snapshot.items[0].name)
        assertEquals("12.20 (일)", snapshot.items[0].dateChip)
        assertTrue(snapshot.items.drop(1).all { it.dateChip == "12.19 (토)" })
        assertEquals(123L, snapshot.savedAtMillis)
    }

    @Test
    fun `최근 방송일 항목이 4곳 이상이면 정렬 순서대로 3곳만 고른다`() {
        val items = listOf(
            item("seoul-2", "2026-12-20", restaurant = "나집", broadcaster = "SBS", program = "생방송 투데이"),
            item("seoul-4", "2026-12-20", restaurant = "다집", broadcaster = "SBS", program = "생방송 투데이"),
            item("seoul-1", "2026-12-20", restaurant = "가집", broadcaster = "SBS", program = "생방송 투데이"),
            item("seoul-3", "2026-12-20", restaurant = "라집", broadcaster = "SBS", program = "생방송 투데이")
        )
        val snapshot = WidgetLogic.snapshot(items)!!
        // 같은 날짜·방송사·프로그램이면 상호 가나다순
        assertEquals(listOf("가집", "나집", "다집"), snapshot.items.map { it.name })
        assertTrue(snapshot.items.all { it.dateChip == "12.20 (일)" })
    }

    @Test
    fun `미쉐린 항목은 위젯에서 제외하고 방송 항목의 날짜만 머리말로 쓴다`() {
        val items = listOf(
            michelin("mic-1", "2026-12-21", restaurant = "밍글스"),
            item("tv-1", "2026-12-20", restaurant = "굴한마당")
        )
        val snapshot = WidgetLogic.snapshot(items)!!
        assertEquals("2026-12-20", snapshot.dateIso)
        assertEquals("최근 방송 맛집 · 12월 20일", snapshot.header)
        assertEquals(listOf("굴한마당"), snapshot.items.map { it.name })
        assertFalse(snapshot.items.any { it.name == "밍글스" })
    }

    @Test
    fun `항목의 지역 프로그램 방영일 칩을 함께 담는다`() {
        val snapshot = WidgetLogic.snapshot(
            listOf(item("tv-1", "2026-12-20", restaurant = "굴한마당", region = "서울 강동구", program = "쯔양"))
        )!!
        val row = snapshot.items.single()
        assertEquals("굴한마당", row.name)
        assertEquals("서울 강동구", row.region)
        assertEquals("쯔양", row.program)
        assertEquals("12.20 (일)", row.dateChip)
    }

    @Test
    fun `방송 항목이 없으면 위젯 데이터를 만들지 않는다`() {
        assertNull(WidgetLogic.snapshot(emptyList()))
        assertNull(WidgetLogic.snapshot(listOf(michelin("mic-1", "2026-12-20"))))
        // 날짜가 모두 잘못된 항목도 제외
        assertNull(WidgetLogic.snapshot(listOf(item("bad", "2026-98-99", airDate = "잘못된 날짜"))))
    }
}
