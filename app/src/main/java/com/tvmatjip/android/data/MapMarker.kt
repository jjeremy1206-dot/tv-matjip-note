package com.tvmatjip.android.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * 지도(Leaflet WebView)에 넘기는 마커 하나.
 * 이 객체 그대로 JSON 배열이 되어 `map.js` 의 `setItems(...)` 로 들어간다.
 */
@Serializable
data class MapMarker(
    val id: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val menu: String = "",
    val airDate: String = "",
    val address: String = "",
    val broadcaster: String = "",
    val program: String = "",
    val region: String = "",
    val fav: Boolean = false,
    /** 좌표 정밀도(exact·street·dong·region·sido…). 팝업 카드의 "대략적 위치" 표시에 쓴다. */
    val coordPrecision: String = ""
)

/** 지도 화면 상단의 '지역 점프' 칩 하나. */
data class RegionJump(
    val name: String,
    val lat: Double,
    val lng: Double,
    val zoom: Int
)

/**
 * 방송 맛집 → 지도 마커 변환과 좌표 검증.
 *
 * 위경도는 대한민국 범위(위도 33~39, 경도 124~132) 안의 값만 인정한다.
 * 좌표가 없거나 범위를 벗어난 항목은 지도에서 조용히 빠지고, 목록 화면에는 그대로 보인다.
 */
object MapMarkers {

    const val MIN_LAT = 33.0
    const val MAX_LAT = 39.0
    const val MIN_LNG = 124.0
    const val MAX_LNG = 132.0

    /** 지도 상단 지역 점프 칩 순서. 전국 → 8개 권역(홈의 지역 필터와 같은 순서). */
    val REGION_JUMPS: List<RegionJump> = listOf(
        RegionJump("전국", 36.4, 127.8, 7),
        RegionJump("서울", 37.5665, 126.9780, 11),
        RegionJump("인천", 37.4563, 126.7052, 11),
        RegionJump("경기", 37.4138, 127.5183, 10),
        RegionJump("강원", 37.8228, 128.1555, 9),
        RegionJump("충청", 36.5184, 126.8000, 9),
        RegionJump("전라", 35.2000, 127.0000, 9),
        RegionJump("경상", 35.5000, 128.5000, 9),
        RegionJump("제주", 33.4996, 126.5312, 10)
    )

    fun hasValidCoord(lat: Double?, lng: Double?): Boolean {
        if (lat == null || lng == null) return false
        if (lat.isNaN() || lng.isNaN()) return false
        return lat in MIN_LAT..MAX_LAT && lng in MIN_LNG..MAX_LNG
    }

    fun hasValidCoord(item: BroadcastItem): Boolean = hasValidCoord(item.lat, item.lng)

    /**
     * 좌표가 정확한 번지·건물(`exact`)이 아니라 근사값인지 판단한다.
     * `dong`·`region`·`sido`(동·구·시 단위)와 `street`(도로 중심)는 실제 가게와 차이가 있을 수 있고,
     * 정밀도 값이 없거나 `none` 이면 모르는 값이므로 표시를 붙이지 않는다.
     */
    fun isApproximatePrecision(precision: String?): Boolean {
        val p = precision?.trim()?.lowercase().orEmpty()
        if (p.isEmpty()) return false
        return p != "exact" && p != "none" && p != "unknown"
    }

    const val APPROXIMATE_LABEL = "대략적 위치"
    const val APPROXIMATE_NOTICE = "📍 일부 위치는 동·구 단위 근사값이라 실제 가게와 차이가 있을 수 있어요"

    /** 좌표가 있는 항목만 마커로 바꾼다. 순서는 입력 순서를 유지한다. */
    fun fromItems(items: List<BroadcastItem>, favorites: Set<String> = emptySet()): List<MapMarker> =
        items.mapNotNull { item ->
            val lat = item.lat
            val lng = item.lng
            if (lat == null || lng == null || !hasValidCoord(lat, lng)) return@mapNotNull null
            MapMarker(
                id = item.id,
                name = item.restaurant,
                lat = lat,
                lng = lng,
                menu = item.mainMenu,
                airDate = item.airDate,
                address = item.address,
                broadcaster = item.broadcaster,
                program = item.program,
                region = item.region,
                fav = favorites.contains(item.id),
                coordPrecision = item.coordPrecision
            )
        }

    fun countWithCoords(items: List<BroadcastItem>): Int = items.count { hasValidCoord(it) }

    private val json = Json { encodeDefaults = true }

    /** `window.setItems(...)` 에 바로 넣을 수 있는 JSON 배열 문자열. */
    fun encode(markers: List<MapMarker>): String =
        json.encodeToString(ListSerializer(MapMarker.serializer()), markers)

    /** `window.syncFavorites(...)` 에 넣을 찜 id 목록의 JSON 배열 문자열. */
    fun encodeIds(ids: Iterable<String>): String =
        json.encodeToString(ListSerializer(String.serializer()), ids.toList())
}
