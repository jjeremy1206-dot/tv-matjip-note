package com.tvmatjip.android.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun `지역 필터는 권역별로 묶고 전체를 구분한다`() {
        assertEquals(5, BroadcastFilters.byRegion(sample, "전체").size)
        assertEquals(5, BroadcastFilters.byRegion(sample, null).size)
        assertEquals(listOf("3", "4"), BroadcastFilters.byRegion(sample, "서울").map { it.id })
        assertEquals(listOf("1", "2"), BroadcastFilters.byRegion(sample, "경기").map { it.id })
        assertEquals(listOf("5"), BroadcastFilters.byRegion(sample, "강원").map { it.id })
        assertEquals(0, BroadcastFilters.byRegion(sample, "제주").size)
        assertEquals(listOf("서울", "경기", "강원"), BroadcastFilters.availableRegions(sample))
    }

    @Test
    fun `지역 분류는 시도와 광역시 전남광주 변형을 처리한다`() {
        fun group(region: String, address: String = "") =
            BroadcastFilters.regionOf(item("r", "2026-12-14", "SBS", "생방송 투데이", "가게", region).copy(address = address))

        assertEquals("서울", group("서울 종로구"))
        assertEquals("인천", group("인천 강화군"))
        assertEquals("경기", group("경기 화성시"))
        assertEquals("강원", group("강원 속초시"))
        assertEquals("충청", group("충북 청주시"))
        assertEquals("충청", group("충남 천안시"))
        assertEquals("충청", group("대전 유성구"))
        assertEquals("충청", group("세종"))
        assertEquals("전라", group("전북 전주시"))
        assertEquals("전라", group("전남 순천시"))
        assertEquals("전라", group("전남광주 목포시"))
        assertEquals("전라", group("광주 광산구"))
        assertEquals("경상", group("경북 경주시"))
        assertEquals("경상", group("경남 창원시"))
        assertEquals("경상", group("부산 해운대구"))
        assertEquals("경상", group("대구 중구"))
        assertEquals("경상", group("울산 남구"))
        assertEquals("제주", group("제주 제주시"))
        // region 이 비면 address 앞부분으로 분류한다
        assertEquals("서울", group("", "서울특별시 성동구 왕십리로 1"))
        assertEquals("전라", group("", "전남광주통합특별시 여수시 시청서1길 10"))
        assertEquals("충청", group("", "충청남도 태안군 1"))
        assertEquals("경상", group("", "경상북도 안동시 1"))
        assertEquals("경기", group("", "화성특례시 서신면 1"))
        assertNull(group("", "알 수 없는 곳"))
    }

    @Test
    fun `지역 분류에 맞지 않는 항목은 기타로 모인다`() {
        val withOther = sample + item("7", "2026-12-14", "SBS", "생방송 투데이", "외딴집", "어딘가")
        assertEquals(
            listOf("서울", "경기", "강원", BroadcastFilters.REGION_OTHER),
            BroadcastFilters.availableRegions(withOther)
        )
        assertEquals(listOf("7"), BroadcastFilters.byRegion(withOther, BroadcastFilters.REGION_OTHER).map { it.id })
        assertEquals(0, BroadcastFilters.byRegion(sample, BroadcastFilters.REGION_OTHER).size)
    }

    @Test
    fun `날짜 방송사 프로그램 지역 필터를 모두 함께 적용한다`() {
        val dateRegion = BroadcastFilters.byRegion(
            BroadcastFilters.byDate(sample, "2026-12-12"),
            "서울"
        )
        assertEquals(listOf("3"), dateRegion.map { it.id })
        assertEquals(0, BroadcastFilters.byRegion(BroadcastFilters.byDate(sample, "2026-12-14"), "서울").size)

        val all = BroadcastFilters.byRegion(
            BroadcastFilters.byProgram(
                BroadcastFilters.byBroadcaster(
                    BroadcastFilters.byDate(sample, "2026-12-11"),
                    "SBS"
                ),
                "생방송 투데이"
            ),
            "서울"
        )
        assertEquals(listOf("4"), all.map { it.id })
        assertEquals(0, BroadcastFilters.byRegion(all, "경기").size)
    }

    @Test
    fun `지역만 조건으로 비었을 때 안내 문구에 지역이 들어간다`() {
        val dateAndRegion = BroadcastFilters.emptyMessage("2026-12-13", null, null, "서울")
        assertTrue(dateAndRegion.contains("12.13 (일)"))
        assertTrue(dateAndRegion.contains("서울"))
        assertTrue(BroadcastFilters.emptyMessage(null, null, null, "제주").contains("제주"))
    }

    @Test
    fun `프로그램 목록은 주요 맛집 프로그램이 먼저 온다`() {
        val programs = BroadcastFilters.availablePrograms(sample)
        assertEquals(listOf("2TV 생생정보", "생방송 투데이", "동네 한 바퀴", "전현무계획4"), programs)
    }

    @Test
    fun `풍자 또간집은 생생정보 생방송 투데이 다음 선호 순서에 온다`() {
        val withTtoganjip = sample + item("t1", "2026-12-18", "유튜브", "풍자 또간집", "오사또해장국", "인천 영종구")
        val programs = BroadcastFilters.availablePrograms(withTtoganjip)
        assertEquals(
            listOf("2TV 생생정보", "생방송 투데이", "풍자 또간집", "동네 한 바퀴", "전현무계획4"),
            programs
        )
        assertEquals(listOf("t1"), BroadcastFilters.byProgram(withTtoganjip, "풍자 또간집").map { it.id })
        assertEquals(listOf("t1"), BroadcastFilters.byBroadcaster(withTtoganjip, "유튜브").map { it.id })
    }

    @Test
    fun `쯔양은 또간집 먹을텐데 다음 선호 순서에 온다`() {
        val withTzuyang = sample + item("z1", "2026-12-18", "유튜브", "쯔양", "이삭손칼국수", "서울 중구") +
            item("z2", "2026-12-16", "유튜브", "쯔양", "금문왕손짜장", "경북 상주시") +
            item("z3", "2026-12-15", "유튜브", "성시경의 먹을텐데", "먹을텐데집", "서울 마포구") +
            item("z4", "2026-12-14", "유튜브", "풍자 또간집", "또간집집", "서울 강남구")
        val programs = BroadcastFilters.availablePrograms(withTzuyang)
        assertEquals(
            listOf("2TV 생생정보", "생방송 투데이", "풍자 또간집", "동네 한 바퀴", "전현무계획4", "성시경의 먹을텐데", "쯔양"),
            programs
        )
        assertTrue(programs.indexOf("쯔양") > programs.indexOf("풍자 또간집"))
        assertTrue(programs.indexOf("쯔양") > programs.indexOf("성시경의 먹을텐데"))
        assertEquals(listOf("z1", "z2"), BroadcastFilters.byProgram(withTzuyang, "쯔양").map { it.id })
        assertEquals(listOf("z1", "z2"), BroadcastFilters.byBroadcaster(withTzuyang, "유튜브").filter { it.program == "쯔양" }.map { it.id })
    }

    @Test
    fun `칩에 쓰는 프로그램 짧은 이름`() {
        assertEquals("생생정보", BroadcastFilters.programShortName("2TV 생생정보"))
        assertEquals("맛있는 녀석들", BroadcastFilters.programShortName("THE 맛있는 녀석들"))
        assertEquals("먹을텐데", BroadcastFilters.programShortName("성시경의 먹을텐데"))
        assertEquals("또간집", BroadcastFilters.programShortName("풍자 또간집"))
        assertEquals("오늘N", BroadcastFilters.programShortName("오늘N"))
        assertEquals("생방송 투데이", BroadcastFilters.programShortName("생방송 투데이"))
        assertEquals("쯔양", BroadcastFilters.programShortName("쯔양"))
    }

    // ── 미쉐린 가이드(v0.8.0) ────────────────────────────────────

    private fun michelinItem(
        id: String,
        program: String,
        restaurant: String,
        city: String = "서울"
    ) = BroadcastItem(
        id = id,
        airDate = "2026-03-05",
        broadcaster = "미쉐린",
        channel = "미쉐린 가이드 서울 & 부산 2026",
        program = program,
        restaurant = restaurant,
        region = city,
        address = "$city 어딘가 1",
        phone = "02-000-0000",
        mainMenu = "코스",
        priceNote = "$program · 한식",
        summary = "소개",
        sourceUrl = "https://guide.michelin.com/kr/ko/test"
    )

    private val michelinSample = listOf(
        michelinItem("m-bib", "빕 구르망", "우래옥"),
        michelinItem("m-1", "미쉐린 1스타", "하쿠시"),
        michelinItem("m-1b", "미쉐린 1스타", "기가스"),
        michelinItem("m-3", "미쉐린 3스타", "밍글스"),
        michelinItem("m-2", "미쉐린 2스타", "모수"),
        michelinItem("m-busan", "빕 구르망", "뫼밀집", city = "부산")
    )

    @Test
    fun `방송·유튜브 목록은 미쉐린을 제외한다`() {
        val mixed = sample + michelinSample
        assertEquals(5, BroadcastFilters.tvOnly(mixed).size)
        assertTrue(BroadcastFilters.tvOnly(mixed).none { BroadcastFilters.isMichelin(it) })
        assertEquals(6, BroadcastFilters.michelinOnly(mixed).size)
        assertEquals(listOf("2026-12-14", "2026-12-12", "2026-12-11"), BroadcastFilters.availableDates(BroadcastFilters.tvOnly(mixed)))
        assertTrue("미쉐린 방송사가 방송사 목록에 섞이면 안 된다", "미쉐린" !in BroadcastFilters.availableBroadcasters(BroadcastFilters.tvOnly(mixed)))
        assertTrue("미쉐린 등급이 프로그램 목록에 섞이면 안 된다", "빕 구르망" !in BroadcastFilters.availablePrograms(BroadcastFilters.tvOnly(mixed)))
    }

    @Test
    fun `미쉐린 등급과 지역 필터가 각각 동작한다`() {
        assertEquals(6, BroadcastFilters.byMichelinGrade(michelinSample, null).size)
        assertEquals(6, BroadcastFilters.byMichelinGrade(michelinSample, "전체").size)
        assertEquals(listOf("m-3"), BroadcastFilters.byMichelinGrade(michelinSample, "미쉐린 3스타").map { it.id })
        assertEquals(listOf("m-1", "m-1b").sorted(), BroadcastFilters.byMichelinGrade(michelinSample, "미쉐린 1스타").map { it.id }.sorted())
        assertEquals(2, BroadcastFilters.byMichelinGrade(michelinSample, "빕 구르망").size)
        assertEquals(listOf("m-bib", "m-1", "m-1b", "m-3", "m-2"), BroadcastFilters.byMichelinCity(michelinSample, "서울").map { it.id })
        assertEquals(listOf("m-busan"), BroadcastFilters.byMichelinCity(michelinSample, "부산").map { it.id })
        assertEquals(1, BroadcastFilters.byMichelinCity(BroadcastFilters.byMichelinGrade(michelinSample, "빕 구르망"), "부산").size)
        assertEquals(listOf("서울", "부산"), michelinSample.map { BroadcastFilters.michelinCity(it) }.distinct())
    }

    @Test
    fun `미쉐린 정렬은 3스타 2스타 1스타 빕 구르망 순이고 같은 등급은 가나다순이다`() {
        val sorted = BroadcastFilters.sortedMichelin(michelinSample.shuffled())
        // 빕 구르망 안에서는 '뫼밀집'(ㅁ)이 '우래옥'(ㅇ)보다 먼저 온다.
        assertEquals(listOf("m-3", "m-2", "m-1b", "m-1", "m-busan", "m-bib"), sorted.map { it.id })
    }

    @Test
    fun `미쉐린 라벨은 등급과 지역을 보여주고 방송은 날짜 라벨을 그대로 쓴다`() {
        assertEquals("미쉐린 3스타 · 서울", BroadcastFilters.michelinLabel(michelinSample.first { it.id == "m-3" }))
        assertEquals("빕 구르망 · 부산", BroadcastFilters.michelinLabel(michelinSample.first { it.id == "m-busan" }))
        assertEquals("미쉐린 3스타 · 서울", BroadcastFilters.headlineLabel(michelinSample.first { it.id == "m-3" }))
        assertEquals("12.14 (월)", BroadcastFilters.headlineLabel(sample.first()))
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
