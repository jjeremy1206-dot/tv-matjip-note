package com.tvmatjip.android.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 날짜/방송사 필터, 검색, 정렬 로직 검증. */
class BroadcastFiltersTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun item(
        id: String,
        airDate: String,
        broadcaster: String,
        program: String,
        restaurant: String,
        region: String,
        menu: String = "",
        summary: String = ""
    ) = BroadcastItem(
        id = id,
        airDate = airDate,
        broadcaster = broadcaster,
        program = program,
        restaurant = restaurant,
        region = region,
        mainMenu = menu,
        summary = summary
    )

    private val sample = listOf(
        item("1", "2026-12-14", "SBS", "생방송 투데이", "행복한 소풍", "경기 성남시", "석쇠불고기"),
        item("2", "2026-12-14", "KBS", "2TV 생생정보", "옛터", "경기 군포시", "오리백숙"),
        item("3", "2026-12-12", "KBS", "동네 한 바퀴", "성수족발", "서울 성동구", "족발"),
        item("4", "2026-12-11", "SBS", "생방송 투데이", "소소막창 한남본점", "서울 용산구", "돼지파막창"),
        item("5", "2026-12-11", "MBN", "전현무계획4", "시골집", "강원 원주시", "소양구이")
    )

    @Test
    fun `날짜 필터는 그 날 방영분만 남긴다`() {
        assertEquals(listOf("1", "2"), BroadcastFilters.byDate(sample, "2026-12-14").map { it.id })
        assertEquals(listOf("3"), BroadcastFilters.byDate(sample, "2026-12-12").map { it.id })
        assertEquals(5, BroadcastFilters.byDate(sample, null).size)
        assertEquals(0, BroadcastFilters.byDate(sample, "2026-12-13").size)
    }

    @Test
    fun `방송사 필터는 전체와 특정 방송사를 구분한다`() {
        assertEquals(5, BroadcastFilters.byBroadcaster(sample, "전체").size)
        assertEquals(5, BroadcastFilters.byBroadcaster(sample, null).size)
        assertEquals(2, BroadcastFilters.byBroadcaster(sample, "KBS").size)
        assertEquals(0, BroadcastFilters.byBroadcaster(sample, "MBC").size)
    }

    @Test
    fun `날짜와 방송사 필터를 함께 적용한다`() {
        val result = BroadcastFilters.byBroadcaster(
            BroadcastFilters.byDate(sample, "2026-12-14"),
            "KBS"
        )
        assertEquals(listOf("2"), result.map { it.id })
    }

    @Test
    fun `검색은 상호 지역 메뉴 프로그램을 모두 본다`() {
        assertEquals(listOf("3"), BroadcastFilters.search(sample, "족발").map { it.id })
        assertEquals(listOf("4"), BroadcastFilters.search(sample, "용산").map { it.id })
        assertEquals(listOf("1", "4"), BroadcastFilters.search(sample, "생방송").map { it.id })
        assertEquals(listOf("5"), BroadcastFilters.search(sample, "원주").map { it.id })
        assertEquals(0, BroadcastFilters.search(sample, "없는가게").size)
        assertEquals(5, BroadcastFilters.search(sample, "  ").size)
    }

    @Test
    fun `검색은 대소문자를 구분하지 않는다`() {
        val withEnglish = sample + item("6", "2026-12-14", "SBS", "Life Master", "O Donut", "서울 용산구")
        assertEquals(listOf("6"), BroadcastFilters.search(withEnglish, "o donut").map { it.id })
    }

    @Test
    fun `방영일 목록은 최근 순으로 중복 없이 나온다`() {
        assertEquals(
            listOf("2026-12-14", "2026-12-12", "2026-12-11"),
            BroadcastFilters.availableDates(sample)
        )
    }

    @Test
    fun `방송사 목록은 SBS KBS MBN 순서로 정렬된다`() {
        assertEquals(listOf("SBS", "KBS", "MBN"), BroadcastFilters.availableBroadcasters(sample))
    }

    @Test
    fun `날짜별 건수를 센다`() {
        val counts = BroadcastFilters.countByDate(sample)
        assertEquals(2, counts["2026-12-14"])
        assertEquals(1, counts["2026-12-12"])
        assertEquals(2, counts["2026-12-11"])
    }

    @Test
    fun `날짜 칩 라벨은 월 일 요일 순이다`() {
        assertEquals("12.14 (월)", BroadcastFilters.dateChipLabel("2026-12-14"))
        assertEquals("12.13 (일)", BroadcastFilters.dateChipLabel("2026-12-13"))
        assertEquals("12.12 (토)", BroadcastFilters.dateChipLabel("2026-12-12"))
        assertEquals("12.11 (금)", BroadcastFilters.dateChipLabel("2026-12-11"))
        // 형식이 깨져도 예외 없이 원문을 돌려준다
        assertEquals("2026/12/14", BroadcastFilters.dateChipLabel("2026/12/14"))
    }

    @Test
    fun `정렬은 최근 방영일이 먼저 온다`() {
        val sorted = BroadcastFilters.sortedForDisplay(sample.shuffled())
        assertEquals("2026-12-14", sorted.first().airDate)
        assertEquals("2026-12-11", sorted.last().airDate)
    }

    @Test
    fun `빈 결과 안내 문구에 날짜와 방송사가 들어간다`() {
        val message = BroadcastFilters.emptyMessage("2026-12-13", "MBC")
        assertTrue(message.contains("12.13 (일)"))
        assertTrue(message.contains("MBC"))
    }

    @Test
    fun `프로그램 필터는 전체와 특정 프로그램을 구분한다`() {
        assertEquals(5, BroadcastFilters.byProgram(sample, "전체").size)
        assertEquals(5, BroadcastFilters.byProgram(sample, null).size)
        assertEquals(2, BroadcastFilters.byProgram(sample, "생방송 투데이").size)
        assertEquals(1, BroadcastFilters.byProgram(sample, "전현무계획4").size)
        assertEquals(0, BroadcastFilters.byProgram(sample, "오늘N").size)
    }

    @Test
    fun `날짜 방송사 프로그램 세 필터를 함께 적용한다`() {
        val result = BroadcastFilters.byProgram(
            BroadcastFilters.byBroadcaster(
                BroadcastFilters.byDate(sample, "2026-12-11"),
                "SBS"
            ),
            "생방송 투데이"
        )
        assertEquals(listOf("4"), result.map { it.id })
    }

    @Test
    fun `프로그램 목록은 주요 맛집 프로그램이 먼저 온다`() {
        val programs = BroadcastFilters.availablePrograms(sample)
        assertEquals(listOf("2TV 생생정보", "생방송 투데이", "동네 한 바퀴", "전현무계획4"), programs)
    }

    @Test
    fun `칩에 쓰는 프로그램 짧은 이름`() {
        assertEquals("생생정보", BroadcastFilters.programShortName("2TV 생생정보"))
        assertEquals("맛있는 녀석들", BroadcastFilters.programShortName("THE 맛있는 녀석들"))
        assertEquals("오늘N", BroadcastFilters.programShortName("오늘N"))
        assertEquals("생방송 투데이", BroadcastFilters.programShortName("생방송 투데이"))
    }

    @Test
    fun `blogUrl 은 선택 필드로 읽히고 없으면 빈 문자열이다`() {
        val raw = """
            {
              "items": [
                {"id":"a","airDate":"2026-12-12","broadcaster":"KBS","program":"동네 한 바퀴",
                 "restaurant":"성수족발","region":"서울 성동구",
                 "blogUrl":"https://blog.naver.com/example/1"},
                {"id":"b","airDate":"2026-12-12","broadcaster":"KBS","program":"동네 한 바퀴",
                 "restaurant":"송정국수","region":"서울 성동구"}
              ]
            }
        """.trimIndent()
        val feed = json.decodeFromString(BroadcastFeed.serializer(), raw)
        assertEquals("https://blog.naver.com/example/1", feed.items[0].blogUrl)
        assertEquals("", feed.items[1].blogUrl)
    }

    @Test
    fun `알 수 없는 필드가 있어도 파싱된다`() {
        val raw = """
            {
              "schemaVersion": 2,
              "updatedAt": "2026-12-15T07:00:00+09:00",
              "futureField": "원격 피드가 늘어나도 앱은 깨지지 않는다",
              "items": [
                {
                  "id": "x1",
                  "airDate": "2026-12-15",
                  "broadcaster": "SBS",
                  "program": "생방송 투데이",
                  "restaurant": "새 가게",
                  "region": "서울 중구",
                  "futureItemField": 42
                }
              ]
            }
        """.trimIndent()
        val feed = json.decodeFromString(BroadcastFeed.serializer(), raw)
        assertEquals(1, feed.items.size)
        assertEquals("새 가게", feed.items.first().restaurant)
        assertEquals("", feed.items.first().phone)
    }
}
