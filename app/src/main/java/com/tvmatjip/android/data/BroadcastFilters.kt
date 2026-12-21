package com.tvmatjip.android.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * 방송 데이터 필터링/정렬 로직. 화면(Compose)과 분리해 단위 테스트로 검증한다.
 */
object BroadcastFilters {

    private val KOREAN = Locale.KOREAN

    /** ISO 날짜 문자열을 LocalDate 로. 형식이 틀리면 null(예외를 화면으로 던지지 않는다). */
    fun parseDate(iso: String?): LocalDate? {
        if (iso.isNullOrBlank()) return null
        return try {
            LocalDate.parse(iso.trim())
        } catch (e: Exception) {
            null
        }
    }

    fun toIso(date: LocalDate): String = date.format(DateTimeFormatter.ISO_LOCAL_DATE)

    /** 날짜 칩 라벨: "12.14 (월)" */
    fun dateChipLabel(iso: String): String {
        val date = parseDate(iso) ?: return iso
        val monthDay = String.format(KOREAN, "%02d.%02d", date.monthValue, date.dayOfMonth)
        val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, KOREAN)
        return "$monthDay ($weekday)"
    }

    /**
     * 날짜 선택 없이 보여줄 때의 정렬: 최근 방영일 → 방송사 → 프로그램 → 상호.
     * 1,600곳이 넘어도 빠르도록 비교할 때마다 날짜를 다시 파싱하지 않고 항목마다 한 번만 파싱한다.
     */
    fun sortedForDisplay(items: List<BroadcastItem>): List<BroadcastItem> {
        if (items.size <= 1) return items
        return items
            .map { it to (parseDate(it.airDate) ?: LocalDate.MIN) }
            .sortedWith(
                compareByDescending<Pair<BroadcastItem, LocalDate>> { it.second }
                    .thenBy { it.first.broadcaster }
                    .thenBy { it.first.program }
                    .thenBy { it.first.restaurant }
            )
            .map { it.first }
    }

    /** 특정 날짜(YYYY-MM-DD)에 방영된 항목. dateIso 가 null 이면 전체. */
    fun byDate(items: List<BroadcastItem>, dateIso: String?): List<BroadcastItem> {
        val target = parseDate(dateIso) ?: return items
        return items.filter { parseDate(it.airDate) == target }
    }

    /** 방송사 필터. null 또는 "전체" 면 전체. */
    fun byBroadcaster(items: List<BroadcastItem>, broadcaster: String?): List<BroadcastItem> {
        if (broadcaster.isNullOrBlank() || broadcaster == "전체") return items
        return items.filter { it.broadcaster.equals(broadcaster, ignoreCase = true) }
    }

    /** 프로그램 필터. null 또는 "전체" 면 전체. */
    fun byProgram(items: List<BroadcastItem>, program: String?): List<BroadcastItem> {
        if (program.isNullOrBlank() || program == "전체") return items
        return items.filter { it.program.equals(program, ignoreCase = true) }
    }

    /**
     * 지역 필터 칩 순서. 시·도를 8개 권역으로 묶는다.
     * 예: 대전·세종·충북·충남 → 충청, 광주·전북·전남(전남광주 포함) → 전라,
     * 부산·울산·대구·경북·경남 → 경상.
     */
    val REGION_ORDER: List<String> = listOf("서울", "인천", "경기", "강원", "충청", "전라", "경상", "제주")

    /** 위 8개 권역 어디에도 속하지 않는 지역 표기(데이터에 있을 때만 칩으로 보인다). */
    const val REGION_OTHER = "기타"

    /**
     * 항목의 지역을 8개 권역 중 하나로 분류한다.
     * `region`("서울 종로구", "전남광주 목포시" 등)을 먼저 보고, 비어 있으면 `address` 앞부분을 본다.
     * 어디에도 맞지 않으면 null(→ 기타).
     */
    fun regionOf(item: BroadcastItem): String? =
        regionOfText(item.region) ?: regionOfText(item.address)

    /** 지역 표기 문자열을 권역으로. 시·도 이름이 맨 앞에 오는지로 판단한다. */
    fun regionOfText(text: String): String? {
        val t = text.trim()
        if (t.isEmpty()) return null
        return when {
            t.startsWith("서울") -> "서울"
            t.startsWith("인천") -> "인천"
            // 화성특례시는 경기도 화성시의 새 명칭(주소에만 시·도 접두어 없이 쓰임)
            t.startsWith("경기") || t.startsWith("화성특례") -> "경기"
            t.startsWith("강원") -> "강원"
            t.startsWith("충북") || t.startsWith("충남") || t.startsWith("충청") ||
                t.startsWith("대전") || t.startsWith("세종") -> "충청"
            // 전남광주통합특별시·전남광주·전라북도·전북특별자치도 포함
            t.startsWith("전북") || t.startsWith("전남") || t.startsWith("전라") ||
                t.startsWith("광주") -> "전라"
            t.startsWith("경북") || t.startsWith("경남") || t.startsWith("경상") ||
                t.startsWith("대구") || t.startsWith("부산") || t.startsWith("울산") -> "경상"
            t.startsWith("제주") || t.startsWith("서귀포") -> "제주"
            else -> null
        }
    }

    /**
     * 지역 필터. null·"전체" 면 전체. 권역 이름("서울", "경상" 등)과 `기타`를 받는다.
     * 날짜·방송사·프로그램 필터와 함수를 겹쳐 쓰면 AND 조합이 된다.
     */
    fun byRegion(items: List<BroadcastItem>, region: String?): List<BroadcastItem> {
        if (region.isNullOrBlank() || region == "전체") return items
        if (region == REGION_OTHER) return items.filter { regionOf(it) == null }
        return items.filter { regionOf(it) == region }
    }

    /** 데이터에 있는 권역 목록(서울·인천·경기·강원·충청·전라·경상·제주 순). 분류 안 되는 항목이 있으면 끝에 기타. */
    fun availableRegions(items: List<BroadcastItem>): List<String> {
        val found = HashSet<String>()
        var hasOther = false
        for (item in items) {
            val region = regionOf(item)
            if (region == null) hasOther = true else found.add(region)
        }
        val ordered = REGION_ORDER.filter { it in found }
        return if (hasOther) ordered + REGION_OTHER else ordered
    }

    // ── 미쉐린 가이드(v0.8.0) ────────────────────────────────────

    /** 미쉐린 가이드 항목의 방송사 표기. 방송·유튜브 목록에서는 이 값을 뺀다. */
    const val MICHELIN_BROADCASTER = "미쉐린"

    /** 미쉐린 등급 칩·정렬 순서. 3스타 → 2스타 → 1스타 → 빕 구르망. */
    val MICHELIN_GRADE_ORDER: List<String> = listOf("미쉐린 3스타", "미쉐린 2스타", "미쉐린 1스타", "빕 구르망")

    /** 미쉐린 지역 칩 순서. */
    val MICHELIN_CITIES: List<String> = listOf("서울", "부산")

    fun isMichelinBroadcaster(broadcaster: String?): Boolean =
        broadcaster?.trim().equals(MICHELIN_BROADCASTER, ignoreCase = true)

    fun isMichelin(item: BroadcastItem): Boolean = isMichelinBroadcaster(item.broadcaster)

    /** 방송·유튜브 목록용: 미쉐린 항목을 제외한다. */
    fun tvOnly(items: List<BroadcastItem>): List<BroadcastItem> = items.filterNot { isMichelin(it) }

    /** 미쉐린 카테고리용: 미쉐린 항목만 남긴다. */
    fun michelinOnly(items: List<BroadcastItem>): List<BroadcastItem> = items.filter { isMichelin(it) }

    /** 미쉐린 항목의 도시("서울"/"부산"). region("서울" 등)을 먼저 보고, 비면 address 앞부분을 본다. */
    fun michelinCity(item: BroadcastItem): String {
        val region = item.region.trim()
        val address = item.address.trim()
        return when {
            region.startsWith("서울") || (region.isEmpty() && address.startsWith("서울")) -> "서울"
            region.startsWith("부산") || (region.isEmpty() && address.startsWith("부산")) -> "부산"
            region.isNotEmpty() -> region.substringBefore(' ')
            address.isNotEmpty() -> address.substringBefore(' ')
            else -> ""
        }
    }

    /** 미쉐린 등급 필터. null·"전체" 면 전체. */
    fun byMichelinGrade(items: List<BroadcastItem>, grade: String?): List<BroadcastItem> {
        if (grade.isNullOrBlank() || grade == "전체") return items
        return items.filter { it.program.equals(grade, ignoreCase = true) }
    }

    /** 미쉐린 지역 필터. null·"전체" 면 전체. 서울/부산만 받는다. */
    fun byMichelinCity(items: List<BroadcastItem>, city: String?): List<BroadcastItem> {
        if (city.isNullOrBlank() || city == "전체") return items
        return items.filter { michelinCity(it) == city }
    }

    /** 미쉐린 정렬: 3스타 → 2스타 → 1스타 → 빕 구르망, 같은 등급 안에서는 가나다순. */
    fun sortedMichelin(items: List<BroadcastItem>): List<BroadcastItem> {
        if (items.size <= 1) return items
        return items.sortedWith(
            compareBy<BroadcastItem> {
                val index = MICHELIN_GRADE_ORDER.indexOf(it.program)
                if (index < 0) MICHELIN_GRADE_ORDER.size else index
            }.thenBy { it.restaurant }
        )
    }

    /** 미쉐린 한 줄 라벨. 예: "미쉐린 3스타 · 서울", "빕 구르망 · 부산" */
    fun michelinLabel(item: BroadcastItem): String {
        val city = michelinCity(item)
        return if (city.isBlank()) item.program else "${item.program} · $city"
    }

    /** 카드·상세 오른쪽 라벨: 미쉐린은 등급·지역, 방송은 방영일 날짜 칩. */
    fun headlineLabel(item: BroadcastItem): String =
        if (isMichelin(item)) michelinLabel(item) else dateChipLabel(item.airDate)

    /** 칩에 보여 줄 짧은 프로그램 이름. 예: "2TV 생생정보" → "생생정보" */
    fun programShortName(program: String): String = when {
        program.startsWith("2TV ") -> program.removePrefix("2TV ")
        program == "THE 맛있는 녀석들" -> "맛있는 녀석들"
        program == "성시경의 먹을텐데" -> "먹을텐데"
        program == "풍자 또간집" -> "또간집"
        else -> program
    }

    /** 가게명·지역·메뉴·프로그램·코너·주소를 대상으로 하는 대소문자 무시 부분 일치 검색. */
    fun search(items: List<BroadcastItem>, query: String): List<BroadcastItem> {
        val q = query.trim()
        if (q.isEmpty()) return items
        return items.filter { item ->
            listOf(
                item.restaurant,
                item.region,
                item.mainMenu,
                item.program,
                item.corner,
                item.broadcaster,
                item.address,
                item.summary
            ).any { it.contains(q, ignoreCase = true) }
        }
    }

    /** 데이터에 있는 방영일 목록(최근 순). */
    fun availableDates(items: List<BroadcastItem>): List<String> =
        items.mapNotNull { parseDate(it.airDate) }
            .distinct()
            .sortedDescending()
            .map { toIso(it) }

    /** 데이터에 있는 방송사 목록. 표시 순서는 SBS·KBS·MBC·MBN·기타 가나다. */
    fun availableBroadcasters(items: List<BroadcastItem>): List<String> {
        val preferred = listOf("SBS", "KBS", "MBC", "MBN", "TV조선", "tvN", "코미디TV", "채널A", "EBS", "JTBC", "유튜브")
        val found = items.map { it.broadcaster }.filter { it.isNotBlank() }.distinct()
        val ordered = preferred.filter { p -> found.any { it.equals(p, ignoreCase = true) } }
        val rest = found.filter { f -> ordered.none { it.equals(f, ignoreCase = true) } }.sorted()
        return ordered + rest
    }

    /** 주요 맛집 프로그램 선호 순서. 필터 칩·알림 조건 라벨의 순서로 쓴다. */
    val PREFERRED_PROGRAMS: List<String> = listOf(
        "2TV 생생정보", "생방송 투데이", "풍자 또간집", "오늘N", "6시 내고향", "동네 한 바퀴",
        "생활의 달인", "전현무계획4", "1박 2일 시즌4", "THE 맛있는 녀석들", "성시경의 먹을텐데", "쯔양"
    )

    /** 데이터에 있는 프로그램 목록. 주요 맛집 프로그램을 앞에 두고 나머지는 가나다. */
    fun availablePrograms(items: List<BroadcastItem>): List<String> {
        val found = items.map { it.program }.filter { it.isNotBlank() }.distinct()
        val ordered = PREFERRED_PROGRAMS.filter { p -> found.any { it.equals(p, ignoreCase = true) } }
        val rest = found.filter { f -> ordered.none { it.equals(f, ignoreCase = true) } }.sorted()
        return ordered + rest
    }

    /** 날짜별 건수(최근 날짜 순). 예: {"2026-12-14": 7} */
    fun countByDate(items: List<BroadcastItem>): Map<String, Int> {
        // 날짜 수 × 전체 항목(예: 265일 × 1,687곳)의 이중 순회를 피하고 항목을 한 번만 센다.
        val counts = HashMap<LocalDate, Int>(256)
        for (item in items) {
            val date = parseDate(item.airDate) ?: continue
            counts[date] = (counts[date] ?: 0) + 1
        }
        val result = LinkedHashMap<String, Int>(counts.size)
        for (date in counts.keys.sortedDescending()) {
            result[toIso(date)] = counts.getValue(date)
        }
        return result
    }

    /** 검색/필터 결과가 비었을 때 보여줄 안내 문구를 정한다. */
    fun emptyMessage(
        dateIso: String?,
        broadcaster: String?,
        program: String? = null,
        region: String? = null
    ): String {
        val dateLabel = dateIso?.let { dateChipLabel(it) }
        val programLabel = program?.takeIf { it.isNotBlank() && it != "전체" }
        val regionLabel = region?.takeIf { it.isNotBlank() && it != "전체" }
        return when {
            dateLabel != null && programLabel != null ->
                "$dateLabel 에 $programLabel 방영분으로 수집된 맛집이 없습니다."
            dateLabel != null && regionLabel != null ->
                "$dateLabel 에 $regionLabel 지역 방영분으로 수집된 맛집이 없습니다."
            dateLabel != null && broadcaster != null && broadcaster != "전체" ->
                "$dateLabel 에 $broadcaster 방송으로 수집된 맛집이 없습니다."
            dateLabel != null -> "$dateLabel 에는 아직 수집된 방송 맛집이 없습니다."
            regionLabel != null -> "$regionLabel 지역으로 수집된 방송 맛집이 없습니다."
            else -> "조건에 맞는 방송 맛집이 없습니다."
        }
    }
}
