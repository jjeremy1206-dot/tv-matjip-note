package com.tvmatjip.android.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** 월간 달력의 하루 칸. */
data class CalendarDay(
    val date: LocalDate,
    val iso: String,
    val dayOfMonth: Int,
    /** 그 날 방영한 맛집 수. 0 이면 방영 정보가 없다. */
    val count: Int
) {
    val hasData: Boolean get() = count > 0
}

/**
 * 날짜 선택 달력의 순수 계산 로직. 화면(Compose)과 분리해 단위 테스트로 검증한다.
 *
 * 달력은 일요일 시작 7열이며, 그 달에 방영 데이터가 있는 날짜에만 건수(count)가 붙는다.
 */
object CalendarGrid {

    private val KOREAN = Locale.KOREAN
    val WEEKDAYS: List<String> = listOf("일", "월", "화", "수", "목", "금", "토")

    /** 건수 맵에서 방영 데이터가 있는 가장 이른 달과 가장 늦은 달. 데이터가 없으면 null. */
    fun monthRange(counts: Map<String, Int>): Pair<YearMonth, YearMonth>? {
        val months = counts.filterValues { it > 0 }
            .keys
            .mapNotNull { iso -> BroadcastFilters.parseDate(iso)?.let { YearMonth.from(it) } }
        if (months.isEmpty()) return null
        return months.min() to months.max()
    }

    /**
     * 한 달의 달력 칸 목록(7의 배수). 그 달의 1일 앞 빈칸은 null 이다.
     * 예: 2026년 12월은 1일이 화요일이라 [null, null, 12/1, 12/2, ...].
     */
    fun monthCells(month: YearMonth, counts: Map<String, Int>): List<CalendarDay?> {
        val first = month.atDay(1)
        // DayOfWeek: 월=1 … 일=7 → 일요일 시작 위치는 일요일만 0
        val leading = first.dayOfWeek.value % 7
        val daysInMonth = month.lengthOfMonth()
        val total = ((leading + daysInMonth + 6) / 7) * 7
        return List(total) { index ->
            val day = index - leading + 1
            if (day < 1 || day > daysInMonth) {
                null
            } else {
                val date = month.atDay(day)
                val iso = BroadcastFilters.toIso(date)
                CalendarDay(date = date, iso = iso, dayOfMonth = day, count = counts[iso] ?: 0)
            }
        }
    }

    /** 달 이동. minMonth·maxMonth 범위를 넘지 않도록 자른다. */
    fun shiftMonth(month: YearMonth, delta: Long, minMonth: YearMonth?, maxMonth: YearMonth?): YearMonth {
        var next = month.plusMonths(delta)
        if (minMonth != null && next < minMonth) next = minMonth
        if (maxMonth != null && next > maxMonth) next = maxMonth
        return next
    }

    /** 달력의 오른쪽(다음 달) 이동 가능 여부. */
    fun canGoNext(month: YearMonth, maxMonth: YearMonth?): Boolean = maxMonth != null && month < maxMonth

    /** 달력의 왼쪽(이전 달) 이동 가능 여부. */
    fun canGoPrev(month: YearMonth, minMonth: YearMonth?): Boolean = minMonth != null && month > minMonth

    /**
     * 달력을 열 때 처음 보여 줄 달.
     * 선택한 날짜가 있으면 그 달, 없으면 이번 달(데이터 범위 안이면 그 달), 아니면 데이터가 있는 마지막 달.
     */
    fun initialMonth(
        selectedDate: String?,
        today: LocalDate,
        range: Pair<YearMonth, YearMonth>?
    ): YearMonth {
        val (minMonth, maxMonth) = range ?: return YearMonth.from(today)
        val selected = BroadcastFilters.parseDate(selectedDate)?.let { YearMonth.from(it) }
        if (selected != null) return clamp(selected, minMonth, maxMonth)
        val todayMonth = YearMonth.from(today)
        return clamp(todayMonth, minMonth, maxMonth)
    }

    private fun clamp(month: YearMonth, minMonth: YearMonth, maxMonth: YearMonth): YearMonth = when {
        month < minMonth -> minMonth
        month > maxMonth -> maxMonth
        else -> month
    }

    /** 달력 제목: "2026년 12월" */
    fun monthTitle(month: YearMonth): String = "${month.year}년 ${month.monthValue}월"

    /** 그 달에 방영 데이터가 있는 날 수. */
    fun daysWithData(month: YearMonth, counts: Map<String, Int>): Int =
        monthCells(month, counts).count { it?.hasData == true }

    /** 날짜 표시: "2026-12-18 (금)" */
    fun fullDateLabel(iso: String): String {
        val date = BroadcastFilters.parseDate(iso) ?: return iso
        val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, KOREAN)
        return "${BroadcastFilters.toIso(date)} ($weekday)"
    }

    /** 상단 날짜 선택 버튼의 제목: "전체 날짜" 또는 "2026-12-18 (금) · 17곳" */
    fun selectorTitle(selectedDate: String?, counts: Map<String, Int>): String {
        if (selectedDate == null) return "전체 날짜"
        return "${fullDateLabel(selectedDate)} · ${counts[selectedDate] ?: 0}곳"
    }

    /**
     * 컴팩트 1줄 날짜 바(v0.8.2) 문구.
     * - 전체 날짜: "전체 날짜 · 총 2,135곳"
     * - 날짜 선택: "2026-12-18 (금) · 17곳"
     */
    fun selectorBarLabel(selectedDate: String?, counts: Map<String, Int>, totalCount: Int): String {
        if (selectedDate == null) {
            return "전체 날짜 · 총 ${String.format(Locale.KOREA, "%,d", totalCount)}곳"
        }
        return selectorTitle(selectedDate, counts)
    }

    /** 상단 날짜 선택 버튼의 보조 문구 */
    fun selectorSubtitle(selectedDate: String?, counts: Map<String, Int>, totalCount: Int): String {
        return if (selectedDate == null) {
            "총 ${String.format(Locale.KOREA, "%,d", totalCount)}곳 · 눌러서 달력에서 날짜 선택"
        } else {
            "이 날 방영 ${counts[selectedDate] ?: 0}곳 · 눌러서 날짜 변경"
        }
    }
}
