package com.tvmatjip.android.data

import java.time.LocalDate
import java.util.Locale

/**
 * "내 주변" 거리순 정렬(v0.9.0)에 쓰는 순수 계산 로직.
 *
 * 위치는 기기 안에서만 받아 여기서 거리 계산에 쓰고, 어디에도 전송·저장하지 않는다.
 * 데이터의 좌표는 동네 중심 등 근사값이 많으므로 거리 표시는 \"약 1.2km\",
 * 1km 미만은 \"약 500m 이내\"처럼 뭉뚱그려 보여 준다(100m 단위 정확도 주장 금지).
 */
object NearbyLogic {

    /** 지구 평균 반지름(km). 하버사인 공식에 쓴다. */
    const val EARTH_RADIUS_KM = 6371.0

    /** 1km 미만 거리의 뭉뚱그린 표기. */
    const val UNDER_1KM_LABEL = "약 500m 이내"

    /** 거리순 정렬 결과 한 줄: 항목과 내 위치에서의 거리(km). 좌표가 없으면 null(뒤로 보낸다). */
    data class NearbyEntry(
        val item: BroadcastItem,
        val distanceKm: Double?
    )

    /** 위경도 두 점 사이의 하버사인 거리(km). */
    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
            Math.sin(dLng / 2) * Math.sin(dLng / 2)
        val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    /** 항목의 좌표가 유효할 때만 내 위치와의 거리(km)를 계산한다. 좌표가 없으면 null. */
    fun distanceKm(item: BroadcastItem, userLat: Double, userLng: Double): Double? {
        if (!MapMarkers.hasValidCoord(item)) return null
        return haversineKm(userLat, userLng, item.lat!!, item.lng!!)
    }

    /**
     * 거리 라벨. 좌표가 없으면 빈 문자열.
     * - 1km 미만: \"약 500m 이내\" (정확한 미터 단위를 주장하지 않는다)
     * - 1km 이상: \"약 1.2km\" (소수점 한 자리)
     */
    fun formatDistance(km: Double?): String {
        if (km == null || km.isNaN() || km.isInfinite() || km < 0.0) return ""
        if (km < 1.0) return UNDER_1KM_LABEL
        return String.format(Locale.KOREA, "약 %.1fkm", km)
    }

    /** 항목의 거리 라벨(내 위치 기준). 좌표가 없으면 null. */
    fun distanceLabel(item: BroadcastItem, userLat: Double, userLng: Double): String? =
        formatDistance(distanceKm(item, userLat, userLng)).takeIf { it.isNotEmpty() }

    /**
     * 거리순 정렬. 가까운 순서로 올리고, 같은 좌표(같은 거리)끼리는 최근 방송일순으로 2차 정렬한다.
     * 좌표가 없거나 범위를 벗어난 항목은 거리 라벨 없이 맨 뒤로 보낸다.
     */
    fun rank(items: List<BroadcastItem>, userLat: Double, userLng: Double): List<NearbyEntry> {
        if (items.isEmpty()) return emptyList()
        return items
            .map { item ->
                NearbyEntry(
                    item = item,
                    distanceKm = distanceKm(item, userLat, userLng)
                )
            }
            .sortedWith(
                compareBy<NearbyEntry> { it.distanceKm == null }
                    .thenBy { it.distanceKm ?: Double.MAX_VALUE }
                    .thenByDescending { BroadcastFilters.parseDate(it.item.airDate) ?: LocalDate.MIN }
                    .thenBy { it.item.restaurant }
                    .thenBy { it.item.broadcaster }
                    .thenBy { it.item.program }
            )
    }
}
