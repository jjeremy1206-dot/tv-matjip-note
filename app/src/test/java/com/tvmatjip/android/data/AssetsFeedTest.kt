package com.tvmatjip.android.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** 앱에 내장된 broadcasts.json 자체를 검증한다(빌드 산출물에 들어가는 데이터). */
class AssetsFeedTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun assetFile(): File {
        val candidates = listOf(
            File("src/main/assets/broadcasts.json"),
            File("app/src/main/assets/broadcasts.json")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("assets/broadcasts.json 을 찾지 못했습니다. 실행 위치: ${File("").absolutePath}")
    }

    private fun loadFeed(): BroadcastFeed {
        val raw = assetFile().readText(Charsets.UTF_8)
        return json.decodeFromString(BroadcastFeed.serializer(), raw)
    }

    @Test
    fun `내장 피드가 파싱되고 항목이 2,253곳이다`() {
        val feed = loadFeed()
        assertEquals(1, feed.schemaVersion)
        assertEquals("내장 피드 수집 항목 수(방송·유튜브 2,136 + 미쉐린 117)", 2253, feed.items.size)
        assertTrue("피드 갱신 시각이 비었다", feed.updatedAt.isNotBlank())
    }

    @Test
    fun `2026 미쉐린 가이드 서울 부산 117곳이 등급별 지역별로 들어 있다`() {
        val feed = loadFeed()
        val michelin = BroadcastFilters.michelinOnly(feed.items)
        assertEquals(117, michelin.size)
        assertEquals(117, feed.items.count { BroadcastFilters.isMichelin(it) })
        assertTrue("미쉐린 항목이 방송·유튜브 목록에 섞이면 안 된다", BroadcastFilters.tvOnly(feed.items).none { BroadcastFilters.isMichelin(it) })
        assertEquals(2136, BroadcastFilters.tvOnly(feed.items).size)

        assertEquals("스타 46곳(3스타 1 + 2스타 10 + 1스타 35)", 46, michelin.count { it.program != "빕 구르망" })
        assertEquals(1, BroadcastFilters.byProgram(michelin, "미쉐린 3스타").size)
        assertEquals(10, BroadcastFilters.byProgram(michelin, "미쉐린 2스타").size)
        assertEquals(35, BroadcastFilters.byProgram(michelin, "미쉐린 1스타").size)
        assertEquals(71, BroadcastFilters.byProgram(michelin, "빕 구르망").size)
        assertEquals("서울 93곳(스타 42 + 빕 51)", 93, BroadcastFilters.byMichelinCity(michelin, "서울").size)
        assertEquals("부산 24곳(스타 4 + 빕 20)", 24, BroadcastFilters.byMichelinCity(michelin, "부산").size)
        assertEquals(51, BroadcastFilters.byMichelinCity(BroadcastFilters.byMichelinGrade(michelin, "빕 구르망"), "서울").size)
        assertEquals(20, BroadcastFilters.byMichelinCity(BroadcastFilters.byMichelinGrade(michelin, "빕 구르망"), "부산").size)
        assertEquals(31, BroadcastFilters.byMichelinCity(BroadcastFilters.byMichelinGrade(michelin, "미쉐린 1스타"), "서울").size)
        assertEquals(4, BroadcastFilters.byMichelinCity(BroadcastFilters.byMichelinGrade(michelin, "미쉐린 1스타"), "부산").size)

        for (item in michelin) {
            assertEquals("미쉐린", item.broadcaster)
            assertEquals("미쉐린 가이드 서울 & 부산 2026", item.channel)
            assertEquals("2026-03-05", item.airDate)
            assertTrue("등급 오류: ${item.id} → ${item.program}", item.program in BroadcastFilters.MICHELIN_GRADE_ORDER)
            assertTrue("지역 오류: ${item.id} → ${item.region}", item.region in BroadcastFilters.MICHELIN_CITIES)
            assertTrue("주소 없음: ${item.id}", item.address.isNotBlank())
            assertTrue("주소가 지역으로 시작하지 않음: ${item.id} → ${item.address}", item.address.startsWith(item.region))
            assertTrue("전화번호 없음: ${item.id}", item.phone.isNotBlank())
            assertTrue("대표메뉴 없음: ${item.id}", item.mainMenu.isNotBlank())
            assertTrue("등급·요리 메모 없음: ${item.id}", item.priceNote.startsWith(item.program))
            assertTrue("요약 없음: ${item.id}", item.summary.isNotBlank())
            assertTrue("출처가 미쉐린 공식 페이지가 아님: ${item.id} → ${item.sourceUrl}", item.sourceUrl.startsWith("https://guide.michelin.com/kr/ko/"))
            assertTrue("좌표 없음: ${item.id}", item.lat != null && item.lng != null)
        }
        val ids = michelin.map { it.id }
        assertEquals(117, ids.distinct().size)
        assertTrue(ids.all { it.startsWith("michelin-2026-") })
        assertEquals("미쉐린 3스타", BroadcastFilters.sortedMichelin(michelin).first().program)
        assertEquals("밍글스", BroadcastFilters.sortedMichelin(michelin).first().restaurant)
    }

    @Test
    fun `모든 항목이 필수 사실 정보를 갖춘다`() {
        val feed = loadFeed()
        for (item in feed.items) {
            assertTrue("id 없음: $item", item.id.isNotBlank())
            assertTrue("airDate 없음: ${item.id}", item.airDate.isNotBlank())
            assertTrue("broadcaster 없음: ${item.id}", item.broadcaster.isNotBlank())
            assertTrue("program 없음: ${item.id}", item.program.isNotBlank())
            assertTrue("restaurant 없음: ${item.id}", item.restaurant.isNotBlank())
            assertTrue("region 없음: ${item.id}", item.region.isNotBlank())
            assertTrue("출처 URL 없음: ${item.id}", item.sourceUrl.startsWith("http"))
            assertNotNull("방영일 형식 오류: ${item.id}", BroadcastFilters.parseDate(item.airDate))
            // blogUrl 은 선택 필드다. 비어 있지 않으면 정상 주소여야 한다.
            assertTrue(
                "blogUrl 형식 오류: ${item.id} → ${item.blogUrl}",
                item.blogUrl.isBlank() || item.blogUrl.startsWith("http")
            )
        }
    }

    @Test
    fun `id 는 중복되지 않고 방영일은 수집 기간 안에 있다`() {
        val feed = loadFeed()
        val ids = feed.items.map { it.id }
        assertEquals("id 중복: ${ids.size - ids.distinct().size}건", ids.size, ids.distinct().size)

        val from = LocalDate.parse("2022-04-22")
        val to = LocalDate.parse("2026-12-20")
        for (item in feed.items) {
            val date = BroadcastFilters.parseDate(item.airDate)!!
            assertTrue(
                "${item.id} 방영일($date)이 수집 기간(2022-04-22~2026-12-20) 밖이다",
                !date.isBefore(from) && !date.isAfter(to)
            )
        }
    }

    @Test
    fun `2022년부터 2026년까지 데이터가 있고 방영일이 12월 20일까지다`() {
        val feed = loadFeed()
        val dates = BroadcastFilters.availableDates(feed.items)
        assertEquals("2026-12-20", dates.first())
        assertEquals("2022-04-22", dates.last())
        // 2026년 12개 달 모두 방영 데이터가 있다(달력에서 1월~12월 이동 가능).
        val months = dates.filter { it.startsWith("2026") }.map { it.substring(0, 7) }.distinct().sorted()
        assertEquals(
            listOf(
                "2026-01", "2026-02", "2026-03", "2026-04", "2026-05", "2026-06",
                "2026-07", "2026-08", "2026-09", "2026-10", "2026-11", "2026-12"
            ),
            months
        )
        // 12/6(일)은 쯔양 백필분 1곳이 들어와 있다.
        assertTrue(dates.contains("2026-12-06"))
        assertTrue(dates.contains("2026-12-11"))
        assertTrue(dates.contains("2026-12-19"))
        assertTrue(dates.contains("2026-12-20"))
        assertTrue(dates.contains("2026-01-02"))
        // 풍자 〈또간집〉 백필로 2022~2025년 방영분도 들어 있고, 쯔양 백필로 2026년 1~12월이 모두 찼다.
        assertTrue(dates.contains("2022-04-22"))
        assertTrue(dates.contains("2023-10-06"))
        assertTrue(dates.contains("2025-08-22"))
    }

    @Test
    fun `평일은 하루 두 곳 이상 수록됐다`() {
        val feed = loadFeed()
        val counts = BroadcastFilters.countByDate(feed.items)
        // 12/1~12/14 중 평일(월~금)만 확인한다.
        for (day in 1..14) {
            val date = LocalDate.of(2026, 12, day)
            if (date.dayOfWeek.value >= 6) continue
            val iso = date.toString()
            val count = counts[iso] ?: 0
            assertTrue("$iso 평일 수록 건수가 $count 곳이다", count >= 2)
        }
    }

    @Test
    fun `여러 방송사와 프로그램이 포함된다`() {
        val feed = loadFeed()
        val broadcasters = BroadcastFilters.availableBroadcasters(feed.items)
        assertTrue("SBS 누락: $broadcasters", broadcasters.contains("SBS"))
        assertTrue("KBS 누락: $broadcasters", broadcasters.contains("KBS"))
        assertTrue("MBC 누락: $broadcasters", broadcasters.contains("MBC"))
        assertTrue("MBN 누락: $broadcasters", broadcasters.contains("MBN"))

        val programs = BroadcastFilters.availablePrograms(feed.items)
        assertTrue("생생정보 누락: $programs", programs.contains("2TV 생생정보"))
        assertTrue("생방송 투데이 누락: $programs", programs.contains("생방송 투데이"))
        assertTrue("오늘N 누락: $programs", programs.contains("오늘N"))
        assertTrue("6시 내고향 누락: $programs", programs.contains("6시 내고향"))
        assertTrue("동네 한 바퀴 누락: $programs", programs.contains("동네 한 바퀴"))
        assertTrue("생활의 달인 누락: $programs", programs.contains("생활의 달인"))
        assertTrue("유튜브 누락: $broadcasters", broadcasters.contains("유튜브"))
        assertTrue("성시경의 먹을텐데 누락: $programs", programs.contains("성시경의 먹을텐데"))
        assertTrue("풍자 또간집 누락: $programs", programs.contains("풍자 또간집"))
        assertTrue("쯔양 누락: $programs", programs.contains("쯔양"))
        assertEquals(
            "유튜브 방송사 필터 결과(먹을텐데 40 + 또간집 268 + 쯔양 138)",
            446,
            BroadcastFilters.byBroadcaster(feed.items, "유튜브").size
        )
        assertEquals(
            "쯔양 프로그램 필터 결과",
            138,
            BroadcastFilters.byProgram(feed.items, "쯔양").size
        )
        assertTrue(
            "성시경의 먹을텐데 프로그램 필터 결과가 40곳 미만: ${BroadcastFilters.byProgram(feed.items, "성시경의 먹을텐데").size}",
            BroadcastFilters.byProgram(feed.items, "성시경의 먹을텐데").size >= 40
        )
        assertEquals(
            "풍자 또간집 프로그램 필터 결과",
            268,
            BroadcastFilters.byProgram(feed.items, "풍자 또간집").size
        )
    }

    @Test
    fun `풍자 또간집은 2022년부터 2026년까지 회차별로 들어 있고 인천이 8곳이다`() {
        val feed = loadFeed()
        val ttoganjip = BroadcastFilters.byProgram(feed.items, "풍자 또간집")
        assertEquals(268, ttoganjip.size)
        val years = ttoganjip.map { it.airDate.substring(0, 4) }.distinct().sorted()
        assertEquals(listOf("2022", "2023", "2024", "2025", "2026"), years)
        assertTrue(ttoganjip.all { it.broadcaster == "유튜브" })
        assertTrue(ttoganjip.all { it.sourceUrl.startsWith("https://www.youtube.com/watch") })
        assertTrue(ttoganjip.all { it.episode.startsWith("EP.") })
        assertEquals(8, BroadcastFilters.byRegion(ttoganjip, "인천").size)
    }

    @Test
    fun `쯔양은 2026년 국내 식당 138곳이고 서울 경기 인천에 많다`() {
        val feed = loadFeed()
        val tzuyang = BroadcastFilters.byProgram(feed.items, "쯔양")
        assertEquals(138, tzuyang.size)
        assertTrue(tzuyang.all { it.broadcaster == "유튜브" })
        assertTrue(tzuyang.all { it.channel == "tzuyang쯔양" })
        assertTrue(tzuyang.all { it.sourceUrl.startsWith("https://www.youtube.com/watch") })
        val months = tzuyang.map { it.airDate.substring(0, 7) }.distinct().sorted()
        assertEquals(
            listOf(
                "2026-01", "2026-02", "2026-03", "2026-04", "2026-05", "2026-06",
                "2026-07", "2026-08", "2026-09", "2026-10", "2026-11", "2026-12"
            ),
            months
        )
        val minDate = tzuyang.minOf { it.airDate }
        val maxDate = tzuyang.maxOf { it.airDate }
        assertEquals("2026-01-06", minDate)
        assertEquals("2026-12-20", maxDate)
        assertEquals(42, BroadcastFilters.byRegion(tzuyang, "서울").size)
        assertEquals(24, BroadcastFilters.byRegion(tzuyang, "경기").size)
        assertEquals(16, BroadcastFilters.byRegion(tzuyang, "인천").size)
        assertEquals(0, BroadcastFilters.byRegion(tzuyang, "제주").size)
        // 모든 항목이 주소·좌표를 갖추고, 전화번호는 확인된 111곳만 채워져 있다.
        assertTrue(tzuyang.all { it.address.isNotBlank() })
        assertTrue(tzuyang.all { it.lat != null && it.lng != null })
        assertEquals(111, tzuyang.count { it.phone.isNotBlank() })
        assertTrue(tzuyang.any { it.restaurant == "이삭손칼국수" && it.airDate == "2026-12-18" })
        assertTrue(tzuyang.any { it.restaurant == "굴한마당" && it.airDate == "2026-12-20" })
    }

    @Test
    fun `전체 데이터에서도 날짜별 건수와 날짜 필터 정렬이 맞다`() {
        val feed = loadFeed()
        val counts = BroadcastFilters.countByDate(feed.items)
        // 모든 항목이 날짜별 건수에 한 번씩 잡힌다.
        assertEquals(feed.items.size, counts.values.sum())
        assertEquals(21, counts["2026-12-18"])
        assertEquals(7, counts["2026-12-17"])
        assertEquals(3, counts["2026-12-19"])
        assertEquals(1, counts["2026-12-20"])
        assertEquals(1, counts["2026-12-06"])
        // 최근 날짜 순
        val dates = counts.keys.toList()
        assertEquals(dates.sortedDescending(), dates)

        val dec18 = BroadcastFilters.sortedForDisplay(BroadcastFilters.byDate(feed.items, "2026-12-18"))
        assertEquals(21, dec18.size)
        assertTrue(dec18.all { it.airDate == "2026-12-18" })

        val sorted = BroadcastFilters.sortedForDisplay(feed.items)
        assertEquals(feed.items.size, sorted.size)
        assertEquals("2026-12-20", sorted.first().airDate)
        assertEquals("2022-04-22", sorted.last().airDate)
        assertEquals(feed.items.size, BroadcastFilters.byDate(feed.items, null).size)
    }

    @Test
    fun `전체 항목이 8개 지역 권역 중 하나로 빠짐없이 분류된다`() {
        val feed = loadFeed()
        val regions = BroadcastFilters.availableRegions(feed.items)
        assertEquals(BroadcastFilters.REGION_ORDER, regions)
        val regionTotal = BroadcastFilters.REGION_ORDER.sumOf { BroadcastFilters.byRegion(feed.items, it).size }
        assertEquals("권역별 합이 전체 건수와 다르다", feed.items.size, regionTotal)
        assertEquals(0, BroadcastFilters.byRegion(feed.items, BroadcastFilters.REGION_OTHER).size)
        assertTrue(BroadcastFilters.REGION_ORDER.all { BroadcastFilters.byRegion(feed.items, it).isNotEmpty() })
    }

    @Test
    fun `지도 좌표 lat lng 이 대부분 항목에 채워지고 대한민국 범위 안이다`() {
        val feed = loadFeed()
        val withCoords = feed.items.count { it.lat != null && it.lng != null }
        assertTrue("좌표가 채워진 항목이 1,600곳 미만: $withCoords", withCoords >= 1600)
        for (item in feed.items) {
            // lat·lng 은 둘 다 있거나 둘 다 없어야 한다.
            assertEquals("lat/lng 짝이 안 맞음: ${item.id}", item.lat != null, item.lng != null)
            val lat = item.lat
            val lng = item.lng
            if (lat != null && lng != null) {
                assertTrue("위도 범위 오류: ${item.id} → $lat", lat in 33.0..39.0)
                assertTrue("경도 범위 오류: ${item.id} → $lng", lng in 124.0..132.0)
            }
        }
        // 지오코딩 회구 확인: 서울 종로구 계동길 5(선채 안국)는 정확한 좌표가 있어야 한다.
        val seonchae = feed.items.firstOrNull { it.id == "comedy-tasty-594-seonchae-anguk" }
        assertNotNull(seonchae)
        assertTrue(seonchae!!.lat!! in 37.55..37.60)
        assertTrue(seonchae.lng!! in 126.95..127.02)
    }

    @Test
    fun `coordPrecision 이 있으면 알려진 정밀도 값이고 좌표가 있다`() {
        val feed = loadFeed()
        val allowed = setOf("exact", "street", "dong", "region", "sido", "area", "none")
        for (item in feed.items) {
            if (item.coordPrecision.isBlank()) continue
            assertTrue(
                "알 수 없는 coordPrecision: ${item.id} → ${item.coordPrecision}",
                item.coordPrecision in allowed
            )
            if (item.coordPrecision == "exact") {
                assertNotNull("exact 인데 좌표가 없다: ${item.id}", item.lat)
                assertNotNull("exact 인데 좌표가 없다: ${item.id}", item.lng)
            }
        }
    }

    @Test
    fun `깨진 JSON 은 예외로 끝나 폴백할 수 있다`() {
        try {
            json.decodeFromString(BroadcastFeed.serializer(), "{ this is not json }")
            fail("깨진 JSON 인데 파싱이 성공했다")
        } catch (expected: Exception) {
            assertTrue(true)
        }
    }
}
