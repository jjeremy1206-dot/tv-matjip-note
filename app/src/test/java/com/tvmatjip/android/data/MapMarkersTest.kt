package com.tvmatjip.android.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 지도 탭: 방송 맛집 → Leaflet 마커 변환, 좌표 검증, JSON 인코딩 검증. */
class MapMarkersTest {

    private fun item(
        id: String,
        lat: Double? = null,
        lng: Double? = null,
        name: String = "가게",
        menu: String = "",
        address: String = "",
        coordPrecision: String = ""
    ) = BroadcastItem(
        id = id,
        airDate = "2026-12-18",
        broadcaster = "SBS",
        program = "생방송 투데이",
        restaurant = name,
        region = "서울 마포구",
        address = address,
        mainMenu = menu,
        lat = lat,
        lng = lng,
        coordPrecision = coordPrecision
    )

    @Test
    fun `좌표가 있는 항목만 마커로 만든다`() {
        val items = listOf(
            item("a", 37.5, 126.9),
            item("b"),
            item("c", 37.5, null),
            item("d", null, 126.9)
        )
        val markers = MapMarkers.fromItems(items)
        assertEquals(listOf("a"), markers.map { it.id })
        assertEquals(1, MapMarkers.countWithCoords(items))
    }

    @Test
    fun `대한민국 밖 좌표나 뒤바뀐 좌표는 거른다`() {
        assertFalse("도쿄 좌표를 국내로 받았다", MapMarkers.hasValidCoord(35.6, 139.7))
        assertFalse(MapMarkers.hasValidCoord(0.0, 0.0))
        assertFalse(MapMarkers.hasValidCoord(Double.NaN, 126.9))
        assertFalse("위경도를 바꿔 넣은 좌표", MapMarkers.hasValidCoord(126.9, 37.5))
        assertFalse(MapMarkers.hasValidCoord(null, null))
        assertTrue(MapMarkers.hasValidCoord(37.5665, 126.9780))
        assertTrue(MapMarkers.hasValidCoord(33.4996, 126.5312)) // 제주
    }

    @Test
    fun `찜 여부와 메뉴 방영일 주소가 마커에 들어간다`() {
        val markers = MapMarkers.fromItems(
            listOf(item("a", 37.55, 126.92, name = "성수족발", menu = "족발", address = "서울 성동구 성수동")),
            favorites = setOf("a")
        )
        assertEquals(1, markers.size)
        val m = markers.first()
        assertEquals("a", m.id)
        assertEquals("성수족발", m.name)
        assertEquals("족발", m.menu)
        assertEquals("2026-12-18", m.airDate)
        assertEquals("서울 성동구 성수동", m.address)
        assertEquals("SBS", m.broadcaster)
        assertEquals("생방송 투데이", m.program)
        assertTrue(m.fav)
        assertFalse(MapMarkers.fromItems(listOf(item("b", 37.55, 126.92))).first().fav)
    }

    @Test
    fun `마커 JSON 은 Leaflet setItems 에 바로 넣을 수 있는 배열이다`() {
        val json = MapMarkers.encode(
            MapMarkers.fromItems(
                listOf(item("a", 37.5, 126.9, name = "이름 \"따옴표\"", menu = "메뉴")),
                favorites = setOf("a")
            )
        )
        val array = Json.parseToJsonElement(json).jsonArray
        assertEquals(1, array.size)
        val obj = array[0].jsonObject
        assertEquals("a", obj.getValue("id").jsonPrimitive.content)
        assertEquals("이름 \"따옴표\"", obj.getValue("name").jsonPrimitive.content)
        assertEquals(37.5, obj.getValue("lat").jsonPrimitive.double, 0.000001)
        assertEquals(126.9, obj.getValue("lng").jsonPrimitive.double, 0.000001)
        assertTrue(obj.getValue("fav").jsonPrimitive.boolean)
    }

    @Test
    fun `좌표가 없으면 빈 배열이 인코딩된다`() {
        assertEquals("[]", MapMarkers.encode(MapMarkers.fromItems(listOf(item("a")))))
    }

    @Test
    fun `찜 id 목록은 JSON 문자열 배열로 인코딩된다`() {
        assertEquals("[\"a\",\"b\"]", MapMarkers.encodeIds(listOf("a", "b")))
        assertEquals("[]", MapMarkers.encodeIds(emptyList()))
    }

    @Test
    fun `좌표 정밀도가 exact 가 아니면 대략적 위치로 본다`() {
        assertFalse(MapMarkers.isApproximatePrecision("exact"))
        assertFalse(MapMarkers.isApproximatePrecision("EXACT"))
        assertFalse("정밀도를 모를 때는 표시하지 않는다", MapMarkers.isApproximatePrecision(""))
        assertFalse(MapMarkers.isApproximatePrecision(null))
        assertFalse(MapMarkers.isApproximatePrecision("none"))
        assertTrue("동·읍·면", MapMarkers.isApproximatePrecision("dong"))
        assertTrue("시군구", MapMarkers.isApproximatePrecision("region"))
        assertTrue("시도", MapMarkers.isApproximatePrecision("sido"))
        assertTrue("도로 중심", MapMarkers.isApproximatePrecision("street"))
        assertTrue(MapMarkers.isApproximatePrecision(" dong "))
    }

    @Test
    fun `coordPrecision 이 마커 JSON 에 그대로 들어간다`() {
        val markers = MapMarkers.fromItems(
            listOf(
                item("a", 37.55, 126.92, coordPrecision = "exact"),
                item("b", 37.56, 126.93, coordPrecision = "dong")
            )
        )
        assertEquals("exact", markers[0].coordPrecision)
        assertEquals("dong", markers[1].coordPrecision)
        val array = Json.parseToJsonElement(MapMarkers.encode(markers)).jsonArray
        assertEquals("exact", array[0].jsonObject.getValue("coordPrecision").jsonPrimitive.content)
        assertEquals("dong", array[1].jsonObject.getValue("coordPrecision").jsonPrimitive.content)
        // 정밀도를 넘기지 않은 항목은 빈 문자열이다
        assertEquals("", defaultMarker().coordPrecision)
    }

    @Test
    fun `지도 안내 문구는 위치 근사값을 알린다`() {
        assertTrue(MapMarkers.APPROXIMATE_NOTICE.contains("근사값"))
        assertTrue(MapMarkers.APPROXIMATE_NOTICE.contains("차이가 있을 수 있어요"))
        assertEquals("대략적 위치", MapMarkers.APPROXIMATE_LABEL)
    }

    @Test
    fun `지역 점프 칩은 전국과 8개 권역을 대한민국 좌표로 덮는다`() {
        assertEquals(
            listOf("전국", "서울", "인천", "경기", "강원", "충청", "전라", "경상", "제주"),
            MapMarkers.REGION_JUMPS.map { it.name }
        )
        assertTrue(
            MapMarkers.REGION_JUMPS.all { jump ->
                MapMarkers.hasValidCoord(jump.lat, jump.lng) && jump.zoom in 5..14
            }
        )
    }

    private fun defaultMarker(): MapMarker =
        MapMarkers.fromItems(listOf(item("z", 37.5, 127.0))).first()
}
