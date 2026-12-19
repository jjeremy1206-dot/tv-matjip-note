package com.tvmatjip.android.notify

import com.tvmatjip.android.data.BroadcastItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** 새 맛집 알림(v0.7.0): 문구 포맷팅·지역별 카운트·중복 방지·예약 시각 계산 검증. */
class NotificationLogicTest {

    private fun item(
        id: String,
        date: String = "2026-12-18",
        region: String = "서울 마포구",
        restaurant: String = "가게-$id"
    ) = BroadcastItem(
        id = id,
        airDate = date,
        broadcaster = "SBS",
        program = "생방송 투데이",
        restaurant = restaurant,
        region = region,
        lat = 37.5,
        lng = 127.0,
        coordPrecision = "exact"
    )

    /** 2026-12-18: 17곳 (인천 3 · 서울 5 · 경기 4 · 강원 2 · 충청 1 · 전라 1 · 경상 1, 제주 0곳) */
    private fun dec18(): List<BroadcastItem> = buildList {
        repeat(3) { add(item("ic-$it", region = "인천 미추홀구", restaurant = "인천맛집$it")) }
        repeat(5) { add(item("seoul-$it", region = "서울 성동구", restaurant = "서울맛집$it")) }
        repeat(4) { add(item("gg-$it", region = "경기 수원시", restaurant = "경기맛집$it")) }
        repeat(2) { add(item("gw-$it", region = "강원 춘천시", restaurant = "강원맛집$it")) }
        add(item("cc-0", region = "충남 홍성군", restaurant = "충청맛집0"))
        add(item("jl-0", region = "전북 전주시", restaurant = "전라맛집0"))
        add(item("gs-0", region = "경남 창원시", restaurant = "경상맛집0"))
    }

    /** 2026-12-17: 6곳 */
    private fun dec17(): List<BroadcastItem> = listOf(
        item("d17-0", date = "2026-12-17", region = "인천 연수구", restaurant = "어제인천0"),
        item("d17-1", date = "2026-12-17", region = "인천 연수구", restaurant = "어제인천1"),
        item("d17-2", date = "2026-12-17", region = "서울 종로구", restaurant = "어제서울2"),
        item("d17-3", date = "2026-12-17", region = "경기 화성시", restaurant = "어제경기3"),
        item("d17-4", date = "2026-12-17", region = "제주 제주시", restaurant = "어제제주4"),
        item("d17-5", date = "2026-12-17", region = "부산 해운대구", restaurant = "어제부산5")
    )

    private fun feed(): List<BroadcastItem> = dec17() + dec18()

    // ── 최신 방영일 / 중복 방지 ────────────────────────────────────

    @Test
    fun `최신 방영일은 가장 늦은 날짜다`() {
        assertEquals("2026-12-18", NotificationLogic.latestAirDate(feed()))
        assertEquals("2026-12-17", NotificationLogic.latestAirDate(dec17()))
        assertNull(NotificationLogic.latestAirDate(emptyList()))
        assertNull(NotificationLogic.latestAirDate(listOf(item("x", date = "잘못된 날짜"))))
    }

    @Test
    fun `미쉐린 항목은 오늘 방송된 맛집 알림에 잡히지 않는다`() {
        fun michelin(id: String, date: String, restaurant: String) = BroadcastItem(
            id = id,
            airDate = date,
            broadcaster = "미쉐린",
            channel = "미쉐린 가이드 서울 & 부산 2026",
            program = "미쉐린 3스타",
            restaurant = restaurant,
            region = "서울"
        )
        // 미쉐린 발표일(03.05)이 방송보다 늦거나 최신이어도 알림 날짜는 방송만 본다.
        val withMichelin = feed() + michelin("mic-1", "2026-12-20", "밍글스") +
            michelin("mic-2", "2026-03-05", "하쿠시") + michelin("mic-3", "2026-12-18", "모수")
        assertEquals("2026-12-18", NotificationLogic.latestAirDate(withMichelin))
        assertEquals("방송 17+6곳만 센다(미쉐린 3곳 제외)", 23, NotificationLogic.countForRegion(withMichelin, "전체"))
        assertEquals(6, NotificationLogic.countForRegion(withMichelin, "서울"))

        val content = NotificationLogic.build(withMichelin, "전체", todayIso = "2026-12-18")!!
        assertEquals("오늘 방송된 TV 맛집 17곳이 올라왔어요", content.title)
        assertFalse(content.body.contains("밍글스"))
        assertFalse(content.body.contains("모수"))
        assertFalse(content.body.contains("하쿠시"))

        // 미쉐린만 있으면 알림을 만들지 않는다.
        assertNull(NotificationLogic.latestAirDate(listOf(michelin("mic-only", "2026-12-20", "밍글스"))))
        assertNull(NotificationLogic.build(listOf(michelin("mic-only", "2026-12-18", "밍글스")), "전체", todayIso = "2026-12-18"))
    }

    @Test
    fun `최신 방영일이 마지막 알림 날짜보다 뒤일 때만 새 알림이다`() {
        assertTrue(NotificationLogic.shouldNotify("2026-12-18", "2026-12-17"))
        assertTrue("첫 실행(기록 없음)은 알린다", NotificationLogic.shouldNotify("2026-12-18", null))
        assertTrue("기록이 비어 있으면 알린다", NotificationLogic.shouldNotify("2026-12-18", ""))
        assertTrue("기록이 깨졌으면 알린다", NotificationLogic.shouldNotify("2026-12-18", "not-a-date"))
        assertFalse("같은 날짜는 두 번 알리지 않는다", NotificationLogic.shouldNotify("2026-12-18", "2026-12-18"))
        assertFalse("더 오래된 날짜는 알리지 않는다", NotificationLogic.shouldNotify("2026-12-17", "2026-12-18"))
        assertFalse("최신 방영일이 없으면 알리지 않는다", NotificationLogic.shouldNotify(null, "2026-12-17"))
        assertFalse(NotificationLogic.shouldNotify("", null))
    }

    // ── 지역별 카운트 ──────────────────────────────────────────────

    @Test
    fun `관심 지역별 건수를 센다`() {
        val day = dec18()
        assertEquals(17, NotificationLogic.countForRegion(day, "전체"))
        assertEquals(17, NotificationLogic.countForRegion(day, null))
        assertEquals(17, NotificationLogic.countForRegion(day, " "))
        assertEquals(3, NotificationLogic.countForRegion(day, "인천"))
        assertEquals(4, NotificationLogic.countForRegion(day, "경기"))
        // 제주는 12/18 방영분에 없다
        assertEquals(0, NotificationLogic.countForRegion(day, "제주"))
    }

    // ── 문구 포맷팅 ────────────────────────────────────────────────

    @Test
    fun `관심 지역이 있으면 지역 건수와 전체 건수를 함께 보여 준다`() {
        val content = NotificationLogic.build(feed(), "인천", todayIso = "2026-12-18")!!
        assertEquals("2026-12-18", content.date)
        assertEquals("오늘 방송된 인천 맛집 3곳 (전체 17곳)", content.title)
        assertEquals("대표: 인천맛집0 · 인천맛집1 · 인천맛집2", content.body)
        assertEquals("인천맛집0 · 인천맛집1 · 인천맛집2", content.preview)
    }

    @Test
    fun `관심 지역이 전체면 전체 건수와 대표 식당명 미리보기를 보여 준다`() {
        val content = NotificationLogic.build(feed(), "전체", todayIso = "2026-12-18")!!
        assertEquals("오늘 방송된 TV 맛집 17곳이 올라왔어요", content.title)
        assertTrue(content.body.startsWith("대표: "))
        assertTrue("3곳 뒤에는 '외 N곳'이 붙는다: ${content.body}", content.body.endsWith("외 14곳"))
        assertEquals(3, content.preview.split(" · ").size)
        // 어제(12/17) 항목은 섞이지 않는다
        assertFalse(content.body.contains("어제"))
        // 관심 지역이 없어도 전체와 같다
        assertEquals(content.title, NotificationLogic.build(feed(), null, todayIso = "2026-12-18")!!.title)
    }

    @Test
    fun `관심 지역에 그날 방송분이 없으면 전체 건수와 안내를 보여 준다`() {
        val content = NotificationLogic.build(feed(), "제주", todayIso = "2026-12-18")!!
        assertEquals("오늘 방송된 제주 맛집은 없어요 (전체 17곳)", content.title)
        assertTrue(content.body.contains("다른 지역 맛집 17곳"))
        assertEquals("", content.preview)
    }

    @Test
    fun `오늘이 아닌 방영일은 오늘 대신 날짜 라벨을 쓴다`() {
        val content = NotificationLogic.build(feed(), "전체", todayIso = "2026-12-19")!!
        assertEquals("12.18 (금) 방송된 TV 맛집 17곳이 올라왔어요", content.title)
        assertEquals("2026-12-18", content.date)
    }

    @Test
    fun `특정 방영일을 지정하면 그 날짜 방송분만 센다`() {
        val content = NotificationLogic.build(
            feed(), "인천", todayIso = "2026-12-17", dateOverride = "2026-12-17"
        )!!
        assertEquals("2026-12-17", content.date)
        assertEquals("오늘 방송된 인천 맛집 2곳 (전체 6곳)", content.title)
        assertEquals("대표: 어제인천0 · 어제인천1", content.body)
    }

    @Test
    fun `방영분이 없으면 문구를 만들지 않는다`() {
        assertNull(NotificationLogic.build(emptyList(), "전체", todayIso = "2026-12-18"))
        assertNull(
            NotificationLogic.build(dec18(), "전체", dateOverride = "2026-12-01")
        )
    }

    @Test
    fun `대표 식당명 미리보기는 중복을 빼고 제한 수를 지킨다`() {
        val items = listOf(
            item("1", restaurant = "성수족발"),
            item("2", restaurant = "성수족발"),
            item("3", restaurant = "진미평양냉면"),
            item("4", restaurant = "우래옥"),
            item("5", restaurant = "을밀대")
        )
        assertEquals("성수족발 · 진미평양냉면 · 우래옥 외 1곳", NotificationLogic.previewNames(items))
        assertEquals("성수족발 · 진미평양냉면 외 2곳", NotificationLogic.previewNames(items, limit = 2))
        assertEquals("성수족발 · 진미평양냉면 · 우래옥 · 을밀대", NotificationLogic.previewNames(items, limit = 10))
        assertEquals("", NotificationLogic.previewNames(emptyList()))
    }

    // ── 예약 시각 계산 ────────────────────────────────────────────

    private fun kstMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute, second)
            .atZone(ZoneId.of("Asia/Seoul"))
            .toInstant()
            .toEpochMilli()

    @Test
    fun `다음 21시 40분까지 남은 시간을 계산한다`() {
        val hour = 3_600_000L
        val minute = 60_000L
        assertEquals(
            "20:00 → 같은 날 21:40 (1시간 40분)",
            100 * minute,
            NotificationSchedule.initialDelayMillis(kstMillis(2026, 12, 19, 20, 0))
        )
        assertEquals(
            "21:39 → 같은 날 21:40 (1분)",
            minute,
            NotificationSchedule.initialDelayMillis(kstMillis(2026, 12, 19, 21, 39))
        )
        assertEquals(
            "21:40 정각 → 내일 21:40 (24시간)",
            24 * hour,
            NotificationSchedule.initialDelayMillis(kstMillis(2026, 12, 19, 21, 40))
        )
        assertEquals(
            "21:41 → 내일 21:40 (23시간 59분)",
            23 * hour + 59 * minute,
            NotificationSchedule.initialDelayMillis(kstMillis(2026, 12, 19, 21, 41))
        )
        assertEquals(
            "자정 직후 00:30 → 같은 날 21:40 (21시간 10분)",
            21 * hour + 10 * minute,
            NotificationSchedule.initialDelayMillis(kstMillis(2026, 12, 20, 0, 30))
        )
    }

    @Test
    fun `예약 시각은 기기 시간대와 무관하게 KST 기준이다`() {
        // 2026-12-19 12:00 UTC = 2026-12-19 21:00 KST → 40분 뒤
        val nowUtcNoon = LocalDateTime.of(2026, 12, 19, 12, 0)
            .atZone(ZoneId.of("UTC"))
            .toInstant()
            .toEpochMilli()
        assertEquals(40 * 60_000L, NotificationSchedule.initialDelayMillis(nowUtcNoon))
        assertEquals(21, NotificationSchedule.HOUR)
        assertEquals(40, NotificationSchedule.MINUTE)
        assertEquals(24L, NotificationSchedule.REPEAT_HOURS)
    }
}
