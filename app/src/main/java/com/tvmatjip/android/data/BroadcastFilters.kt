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

    /** 칩에 보여 줄 짧은 프로그램 이름. 예: "2TV 생생정보" → "생생정보" */
    fun programShortName(program: String): String = when {
        program.startsWith("2TV ") -> program.removePrefix("2TV ")
        program == "THE 맛있는 녀석들" -> "맛있는 녀석들"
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
        val preferred = listOf("SBS", "KBS", "MBC", "MBN", "TV조선", "tvN", "코미디TV", "채널A", "EBS", "JTBC")
        val found = items.map { it.broadcaster }.filter { it.isNotBlank() }.distinct()
        val ordered = preferred.filter { p -> found.any { it.equals(p, ignoreCase = true) } }
        val rest = found.filter { f -> ordered.none { it.equals(f, ignoreCase = true) } }.sorted()
        return ordered + rest
    }

    /** 데이터에 있는 프로그램 목록. 주요 맛집 프로그램을 앞에 두고 나머지는 가나다. */
    fun availablePrograms(items: List<BroadcastItem>): List<String> {
        val preferred = listOf(
            "2TV 생생정보", "생방송 투데이", "오늘N", "6시 내고향", "동네 한 바퀴",
            "생활의 달인", "전현무계획4", "1박 2일 시즌4", "THE 맛있는 녀석들"
        )
        val found = items.map { it.program }.filter { it.isNotBlank() }.distinct()
        val ordered = preferred.filter { p -> found.any { it.equals(p, ignoreCase = true) } }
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
    fun emptyMessage(dateIso: String?, broadcaster: String?, program: String? = null): String {
        val dateLabel = dateIso?.let { dateChipLabel(it) }
        val programLabel = program?.takeIf { it.isNotBlank() && it != "전체" }
        return when {
            dateLabel != null && programLabel != null ->
                "$dateLabel 에 $programLabel 방영분으로 수집된 맛집이 없습니다."
            dateLabel != null && broadcaster != null && broadcaster != "전체" ->
                "$dateLabel 에 $broadcaster 방송으로 수집된 맛집이 없습니다."
            dateLabel != null -> "$dateLabel 에는 아직 수집된 방송 맛집이 없습니다."
            else -> "조건에 맞는 방송 맛집이 없습니다."
        }
    }
}
