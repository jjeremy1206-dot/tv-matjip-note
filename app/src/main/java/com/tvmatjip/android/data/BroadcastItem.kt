package com.tvmatjip.android.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * TV 방송에 소개된 맛집 한 곳.
 *
 * 모든 항목은 "확인된 사실"만 담는다. 방송사·프로그램·방영일·상호·주소·메뉴·출처 링크가
 * 기본이고, 확인되지 않은 값은 빈 문자열로 둔다(지어내지 않는다).
 */
@Serializable
data class BroadcastItem(
    val id: String,
    /** 방영일. ISO 날짜 문자열(YYYY-MM-DD). */
    val airDate: String,
    /** 방송사. 예: SBS, KBS, MBN, 유튜브 */
    val broadcaster: String,
    /** 채널 표기. 예: KBS 2TV, KBS 1TV, MBN·채널S, 성시경 SUNG SI KYUNG (확인된 경우만) */
    val channel: String = "",
    val program: String,
    /** 회차. 예: 4146회 */
    val episode: String = "",
    /** 코너명. 예: 대식가, 맛불 작전 */
    val corner: String = "",
    val restaurant: String,
    /** 지역 표기. 예: 서울 영등포구 */
    val region: String,
    val address: String = "",
    val phone: String = "",
    /** 대표 메뉴(방송에 소개된 것). */
    val mainMenu: String = "",
    /** 방송에 나온 가격 메모. 예: 참나무 장작구이 한 판 58,000원 */
    val priceNote: String = "",
    /** 방송 내용 한 줄 요약. */
    val summary: String = "",
    val sourceUrl: String = "",
    val sourceName: String = "",
    /**
     * 확인된 후기·방송정리 블로그 글 주소. 없으면 빈 문자열이고,
     * 앱은 그때 네이버 블로그 모바일 검색으로 연결해 사진·메뉴를 바로 보여준다.
     */
    val blogUrl: String = "",
    /** 정보를 확인한 날짜(YYYY-MM-DD). */
    @SerialName("verifiedAt")
    val verifiedAt: String = "",
    /** 지도 표시용 위도. 주소 좌표를 찾지 못한 항목은 null(지도에 표시하지 않는다). */
    val lat: Double? = null,
    /** 지도 표시용 경도. */
    val lng: Double? = null,
    /**
     * 좌표 정밀도(v0.7.0, 선택). 수집기 지오코딩 결과로 `exact`(번지·건물) · `street`(도로 중심) ·
     * `dong`(동·읍·면) · `region`(시군구) · `sido`(시도) 등이 온다. 값이 없으면 빈 문자열.
     * `exact` 가 아니면 지도 카드와 상세 화면에 "대략적 위치" 표시를 붙인다.
     */
    val coordPrecision: String = ""
)

/**
 * 앱이 읽는 피드 전체. assets/broadcasts.json 과 원격 JSON 이 같은 형식을 쓴다.
 */
@Serializable
data class BroadcastFeed(
    val schemaVersion: Int = 1,
    /** 이 피드를 만든 시각(ISO 8601). */
    val updatedAt: String = "",
    /** 생성 경로. 예: manual-seed, github-actions-collector */
    val generatedBy: String = "",
    /** 수집에 사용한 자료 안내(선택). */
    val notes: String = "",
    val items: List<BroadcastItem> = emptyList()
)
