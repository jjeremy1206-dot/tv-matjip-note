package com.tvmatjip.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** 날짜 선택 달력의 월 그리드·달 이동·표시 문구 계산을 검증한다. */
class CalendarGridTest {

    private val counts = mapOf(
        "2026-12-18" to 17,
        "2026-12-17" to 6,
        "2026-12-14" to 7,
        "2026-12-01" to 4,
        "2026-01-02" to 9,
        "2026-06-01" to 19
    )

    @Test
    fun `2026년 12월 달력은 일요일 시작이고 1일 앞에 빈칸 두 개가 있다`() {
        val cells = CalendarGrid.monthCells(YearMonth.of(2026, 12), counts)
        // 12/1(화) → 일·월 두 칸 비어 있고, 31일까지라 5주(35칸)
        assertEquals(35, cells.size)
        assertNull(cells[0])
        assertNull(cells[1])
        assertEquals("2026-12-01", cells[2]?.iso)
        assertEquals(4, cells[2]?.count)
        assertEquals("2026-12-31", cells[32]?.iso)
        assertNull(cells[33])
        assertNull(cells[34])
    }

    @Test
    fun `방영 데이터가 있는 날짜만 건수를 갖고 없는 날짜는 0이다`() {
        val cells = CalendarGrid.monthCells(YearMonth.of(2026, 12), counts)
        val byDay = cells.filterNotNull().associateBy { it.dayOfMonth }

        val dec18 = byDay.getValue(18)
        assertEquals("2026-12-18", dec18.iso)
        assertEquals(17, dec18.count)
        assertTrue(dec18.hasData)

        // 12/6(일)은 방영 데이터가 없다
        val dec6 = byDay.getValue(6)
        assertEquals(0, dec6.count)
        assertFalse(dec6.hasData)

        // 12/17, 12/14, 12/1
        assertEquals(6, byDay.getValue(17).count)
        assertEquals(7, byDay.getValue(14).count)
        assertEquals(4, byDay.getValue(1).count)
    }

    @Test
    fun `1일이 일요일인 달은 빈칸 없이 시작하고 토요일 시작인 달은 6주가 된다`() {
        val feb = CalendarGrid.monthCells(YearMonth.of(2026, 2), emptyMap())
        assertEquals(28, feb.size) // 2026-02-01 은 일요일, 28일 → 4주
        assertEquals("2026-02-01", feb.first()?.iso)
        assertEquals("2026-02-28", feb.last()?.iso)
        assertTrue(feb.first()!!.dayOfMonth == 1)

        val aug = CalendarGrid.monthCells(YearMonth.of(2026, 8), emptyMap())
        assertEquals(42, aug.size) // 2026-08-01 은 토요일 → 앞 빈칸 6 + 31일 = 6주
        assertNull(aug[0])
        assertEquals("2026-08-01", aug[6]?.iso)
        assertEquals("2026-08-31", aug[36]?.iso)
        assertTrue(aug.drop(37).all { it == null })
    }

    @Test
    fun `방영 데이터가 있는 달 범위는 가장 이른 달과 늦은 달이다`() {
        assertEquals(
            YearMonth.of(2026, 1) to YearMonth.of(2026, 12),
            CalendarGrid.monthRange(counts)
        )
        assertNull(CalendarGrid.monthRange(emptyMap()))
        // 건수 0 인 날짜는 달 범위에 넣지 않는다
        assertEquals(
            YearMonth.of(2026, 6) to YearMonth.of(2026, 12),
            CalendarGrid.monthRange(mapOf("2026-01-02" to 0, "2026-06-01" to 1, "2026-12-18" to 3))
        )
    }

    @Test
    fun `달 이동은 데이터가 있는 첫 달과 마지막 달을 넘지 않는다`() {
        val min = YearMonth.of(2026, 1)
        val max = YearMonth.of(2026, 12)
        assertEquals(YearMonth.of(2026, 11), CalendarGrid.shiftMonth(YearMonth.of(2026, 12), -1, min, max))
        assertEquals(YearMonth.of(2026, 12), CalendarGrid.shiftMonth(YearMonth.of(2026, 12), 1, min, max))
        assertEquals(YearMonth.of(2026, 1), CalendarGrid.shiftMonth(YearMonth.of(2026, 1), -1, min, max))
        assertEquals(YearMonth.of(2026, 2), CalendarGrid.shiftMonth(YearMonth.of(2026, 1), 1, min, max))

        assertFalse(CalendarGrid.canGoPrev(min, min))
        assertTrue(CalendarGrid.canGoPrev(YearMonth.of(2026, 2), min))
        assertFalse(CalendarGrid.canGoNext(max, max))
        assertTrue(CalendarGrid.canGoNext(YearMonth.of(2026, 11), max))
    }

    @Test
    fun `달력을 열면 선택한 날짜의 달을 먼저 보여준다`() {
        val range = YearMonth.of(2026, 1) to YearMonth.of(2026, 12)
        val today = LocalDate.of(2026, 12, 18)

        assertEquals(
            YearMonth.of(2026, 3),
            CalendarGrid.initialMonth("2026-03-21", today, range)
        )
        // 선택 날짜가 없으면 이번 달
        assertEquals(
            YearMonth.of(2026, 12),
            CalendarGrid.initialMonth(null, today, range)
        )
        // 이번 달이 데이터 범위 밖이면 범위 안으로 맞춘다
        assertEquals(
            YearMonth.of(2026, 12),
            CalendarGrid.initialMonth(null, LocalDate.of(2027, 5, 1), range)
        )
        assertEquals(
            YearMonth.of(2026, 1),
            CalendarGrid.initialMonth("2025-11-03", today, range)
        )
        // 데이터가 없으면 이번 달
        assertEquals(
            YearMonth.of(2026, 12),
            CalendarGrid.initialMonth(null, today, null)
        )
    }

    @Test
    fun `달 제목과 날짜 표시는 한국어 형식이다`() {
        assertEquals("2026년 12월", CalendarGrid.monthTitle(YearMonth.of(2026, 12)))
        assertEquals("2026년 1월", CalendarGrid.monthTitle(YearMonth.of(2026, 1)))
        assertEquals("2026-12-18 (금)", CalendarGrid.fullDateLabel("2026-12-18"))
        assertEquals("2026-12-14 (월)", CalendarGrid.fullDateLabel("2026-12-14"))
        // 형식이 깨지면 원문 유지
        assertEquals("2026/12/18", CalendarGrid.fullDateLabel("2026/12/18"))
        assertEquals(
            listOf("일", "월", "화", "수", "목", "금", "토"),
            CalendarGrid.WEEKDAYS
        )
    }

    @Test
    fun `그 달의 방영 있는 날 수를 센다`() {
        assertEquals(4, CalendarGrid.daysWithData(YearMonth.of(2026, 12), counts))
        assertEquals(1, CalendarGrid.daysWithData(YearMonth.of(2026, 1), counts))
        assertEquals(0, CalendarGrid.daysWithData(YearMonth.of(2026, 2), counts))
    }

    @Test
    fun `상단 날짜 선택 버튼 문구는 전체 날짜와 선택 날짜를 구분한다`() {
        assertEquals("전체 날짜", CalendarGrid.selectorTitle(null, counts))
        assertEquals("2026-12-18 (금) · 17곳", CalendarGrid.selectorTitle("2026-12-18", counts))
        assertEquals(
            "총 1,687곳 · 눌러서 달력에서 날짜 선택",
            CalendarGrid.selectorSubtitle(null, counts, 1687)
        )
        assertEquals(
            "이 날 방영 17곳 · 눌러서 날짜 변경",
            CalendarGrid.selectorSubtitle("2026-12-18", counts, 1687)
        )
    }

    @Test
    fun `컴팩트 날짜 바 문구는 전체 날짜와 건수를 한 줄로 보여 준다`() {
        assertEquals(
            "전체 날짜 · 총 1,687곳",
            CalendarGrid.selectorBarLabel(null, counts, 1687)
        )
        assertEquals(
            "2026-12-18 (금) · 17곳",
            CalendarGrid.selectorBarLabel("2026-12-18", counts, 1687)
        )
    }
}
