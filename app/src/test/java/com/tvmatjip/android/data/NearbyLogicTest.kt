package com.tvmatjip.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** "내 주변" 거리순 정렬(v0.9.0): 하버사인 거리·표시 포맷·정렬 규칙 검증. */
class NearbyLogicTest {

    private fun item(
        id: String,
        lat: Double?,
        lng: Double?,
        date: String = "2026-12-18",
        restaurant: String = "가게-$id",
        program: String = "생방송 투데이",
        broadcaster: String = "SBS"
    ) = BroadcastItem(
        id = id,
        airDate = date,
        broadcaster = broadcaster,
        program = program,
        restaurant = restaurant,
        region = "인천 연수구",
        lat = lat,
        lng = lng
    )

    // ── 하버사인 거리 ──────────────────────────────────────────────

    @Test
    fun `하버사인 거리를 킬로미터로 계산한다`() {
        // 같은 지점은 0
        assertEquals(0.0, NearbyLogic.haversineKm(37.5665, 126.9780, 37.5665, 126.9780), 1e-9)
        // 위도 1도는 약 111.2km
        assertEquals(111.195, NearbyLogic.haversineKm(37.0, 127.0, 38.0, 127.0), 0.01)
        // 서울시청(37.5665, 126.9780) → 강남역(37.4979, 127.0276) 약 8.79km
        assertEquals(8.793, NearbyLogic.haversineKm(37.5665, 126.9780, 37.4979, 127.0276), 0.02)
    }

    @Test
    fun `좌표가 없거나 범위를 벗어난 항목은 거리를 계산하지 않는다`() {
        val userLat = 37.5
        val userLng = 127.0
        assertNull(NearbyLogic.distanceKm(item("none", null, null), userLat, userLng))
        assertNull(NearbyLogic.distanceKm(item("zero", 0.0, 0.0), userLat, userLng))
        assertNotNull(NearbyLogic.distanceKm(item("ok", 37.501, 127.0), userLat, userLng))
    }

    // ── 거리 라벨 ──────────────────────────────────────────────────

    @Test
    fun `1km 미만은 뭉뚱그려 표시하고 1km 이상은 소수 한 자리로 표시한다`() {
        assertEquals("", NearbyLogic.formatDistance(null))
        assertEquals("", NearbyLogic.formatDistance(Double.NaN))
        assertEquals("", NearbyLogic.formatDistance(-0.1))
        assertEquals("약 500m 이내", NearbyLogic.formatDistance(0.0))
        assertEquals("약 500m 이내", NearbyLogic.formatDistance(0.111))
        assertEquals("약 500m 이내", NearbyLogic.formatDistance(0.999))
        assertEquals("약 1.0km", NearbyLogic.formatDistance(1.0))
        assertEquals("약 1.2km", NearbyLogic.formatDistance(1.24))
        assertEquals("약 2.2km", NearbyLogic.formatDistance(2.2238))
        assertEquals("약 12.3km", NearbyLogic.formatDistance(12.34))
        assertEquals("약 35.6km", NearbyLogic.formatDistance(35.6067))
    }

    @Test
    fun `1km 미만이어도 미터 단위 정확한 값을 주장하지 않는다`() {
        val label = NearbyLogic.formatDistance(0.42)
        assertEquals("약 500m 이내", label)
        assertEquals(false, label.contains("420"))
        assertEquals(false, label.contains("0.4"))
    }

    // ── 거리순 정렬 ────────────────────────────────────────────────

    @Test
    fun `내 위치에서 가까운 순서로 정렬한다`() {
        val userLat = 37.5
        val userLng = 127.0
        val far = item("far", 37.52, 127.0)       // 약 2.2km
        val near = item("near", 37.501, 127.0)    // 약 0.11km
        val mid = item("mid", 37.51, 127.0)       // 약 1.1km
        val ranked = NearbyLogic.rank(listOf(far, near, mid), userLat, userLng)
        assertEquals(listOf("near", "mid", "far"), ranked.map { it.item.id })
        assertEquals("약 500m 이내", NearbyLogic.formatDistance(ranked[0].distanceKm))
        assertEquals("약 1.1km", NearbyLogic.formatDistance(ranked[1].distanceKm))
        assertEquals("약 2.2km", NearbyLogic.formatDistance(ranked[2].distanceKm))
    }

    @Test
    fun `같은 좌표끼리는 최근 방송일순으로 2차 정렬한다`() {
        val userLat = 37.5
        val userLng = 127.0
        // 같은 좌표(37.51, 127.0)인 3곳: 날짜만 다르다
        val old = item("old", 37.51, 127.0, date = "2026-12-10", restaurant = "가게-가")
        val recent = item("recent", 37.51, 127.0, date = "2026-12-19", restaurant = "가게-다")
        val middle = item("middle", 37.51, 127.0, date = "2026-12-15", restaurant = "가게-나")
        val closer = item("closer", 37.501, 127.0, date = "2026-12-01", restaurant = "가게-라")

        val ranked = NearbyLogic.rank(listOf(old, recent, middle, closer), userLat, userLng)
        // 가장 가까운 곳이 먼저, 그다음 같은 좌표 3곳은 최근 방송일순(12-19 → 12-15 → 12-10)
        assertEquals(listOf("closer", "recent", "middle", "old"), ranked.map { it.item.id })
        // 같은 좌표끼리 거리가 같다
        assertEquals(ranked[1].distanceKm!!, ranked[2].distanceKm!!, 1e-9)
        assertEquals(ranked[1].distanceKm!!, ranked[3].distanceKm!!, 1e-9)
    }

    @Test
    fun `좌표가 없는 항목은 거리 라벨 없이 맨 뒤로 보낸다`() {
        val userLat = 37.5
        val userLng = 127.0
        val noCoord = item("nocoord", null, null)
        val far = item("far", 37.52, 127.0)
        val near = item("near", 37.501, 127.0)
        val ranked = NearbyLogic.rank(listOf(noCoord, far, near), userLat, userLng)
        assertEquals(listOf("near", "far", "nocoord"), ranked.map { it.item.id })
        assertNull(ranked.last().distanceKm)
        assertEquals("", NearbyLogic.formatDistance(ranked.last().distanceKm))
        assertEquals("약 500m 이내", NearbyLogic.distanceLabel(ranked.first().item, userLat, userLng))
        assertNull(NearbyLogic.distanceLabel(noCoord, userLat, userLng))
    }

    @Test
    fun `빈 목록은 빈 결과를 돌려준다`() {
        assertTrue(NearbyLogic.rank(emptyList(), 37.5, 127.0).isEmpty())
    }
}
