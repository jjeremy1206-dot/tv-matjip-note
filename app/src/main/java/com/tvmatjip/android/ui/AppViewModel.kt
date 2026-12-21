package com.tvmatjip.android.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tvmatjip.android.data.BroadcastFeed
import com.tvmatjip.android.data.BroadcastFilters
import com.tvmatjip.android.data.BroadcastItem
import com.tvmatjip.android.data.BroadcastRepository
import com.tvmatjip.android.data.NearbyLogic
import com.tvmatjip.android.notify.NewBroadcastNotifier
import com.tvmatjip.android.notify.NewBroadcastScheduler
import com.tvmatjip.android.notify.NotificationFilter
import com.tvmatjip.android.notify.NotificationPrefs
import com.tvmatjip.android.widget.HomeWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 홈 맨 위 대분류(v0.8.0): 방송·유튜브 ↔ 미쉐린. */
enum class FeedCategory(val label: String) {
    BROADCAST("방송·유튜브"),
    MICHELIN("미쉐린")
}

class AppViewModel(application: Application) : AndroidViewModel(application) {

    enum class DataSource { ASSET, REMOTE_CACHE, REMOTE_FRESH }

    private val repository = BroadcastRepository(application)
    private val prefs = application.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var feed by mutableStateOf(BroadcastFeed(generatedBy = "empty"))
        private set

    var dataSource by mutableStateOf(DataSource.ASSET)
        private set

    var fetchedAtMillis by mutableStateOf(0L)
        private set

    var loading by mutableStateOf(false)
        private set

    /** 화면 하단 안내/오류 메시지. 소비하면 다시 null 로 둔다. */
    var message by mutableStateOf<String?>(null)

    var remoteUrl by mutableStateOf(prefs.getString(KEY_REMOTE_URL, null) ?: DEFAULT_REMOTE_URL)
        private set

    /** 홈 맨 위 대분류. 방송·유튜브와 미쉐린을 별도 목록·필터로 나눈다. */
    var feedCategory by mutableStateOf(FeedCategory.BROADCAST)

    /** 선택한 미쉐린 등급 칩("미쉐린 3스타" 등). null 이면 전체. */
    var selectedGrade by mutableStateOf<String?>(null)

    /** 선택한 미쉐린 지역 칩("서울"/"부산"). null 이면 전체. */
    var selectedCity by mutableStateOf<String?>(null)

    /** 선택한 방영일(YYYY-MM-DD). null 이면 전체. */
    var selectedDate by mutableStateOf<String?>(null)

    /** 선택한 방송사. null 이면 전체. */
    var broadcaster by mutableStateOf<String?>(null)

    /** 선택한 프로그램. null 이면 전체. */
    var selectedProgram by mutableStateOf<String?>(null)

    /** 선택한 지역 권역("서울", "경상" 등). null 이면 전체. */
    var selectedRegion by mutableStateOf<String?>(null)

    var query by mutableStateOf("")

    var favorites by mutableStateOf(prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet())
        private set

    // ── 새 맛집 알림 설정 (v0.7.0) ────────────────────────────────

    /** 매일 밤 새 맛집 알림 스위치(기본 ON). */
    var notificationsEnabled by mutableStateOf(NotificationPrefs.isEnabled(application))
        private set

    /** v0.9.0 관심 알림: 시도(권역) 다중선택. 비어 있으면 전체. */
    var notificationRegions by mutableStateOf(NotificationPrefs.regions(application))
        private set

    /** v0.9.0 관심 알림: 프로그램 다중선택. 비어 있으면 전체. */
    var notificationPrograms by mutableStateOf(NotificationPrefs.programs(application))
        private set

    /** 현재 저장된 관심 알림 조건(시도 + 프로그램). */
    val notificationFilter: NotificationFilter
        get() = NotificationFilter(notificationRegions, notificationPrograms)

    // ── 내 주변 거리순 정렬 (v0.9.0) ───────────────────────────────

    /** "내 주변" 거리순 정렬이 켜져 있는지. 위치는 기기 안에서만 쓰고 저장·전송하지 않는다. */
    var nearbyEnabled by mutableStateOf(false)
        private set
    private var nearbyLat: Double? = null
    private var nearbyLng: Double? = null

    val nearbyActive: Boolean
        get() = nearbyEnabled && nearbyLat != null && nearbyLng != null

    fun enableNearby(lat: Double, lng: Double) {
        nearbyLat = lat
        nearbyLng = lng
        nearbyEnabled = true
        message = "내 주변 거리순으로 정렬했어요. 거리는 대략적 위치 기준이라 실제와 다를 수 있어요."
    }

    fun disableNearby() {
        nearbyEnabled = false
        nearbyLat = null
        nearbyLng = null
    }

    /** 카드에 보여 줄 거리 라벨(예: "약 1.2km"). 내 주변이 꺼져 있거나 좌표가 없으면 null. */
    fun distanceLabelFor(item: BroadcastItem): String? {
        if (!nearbyEnabled) return null
        val lat = nearbyLat ?: return null
        val lng = nearbyLng ?: return null
        return NearbyLogic.distanceLabel(item, lat, lng)
    }

    /** 설정의 '지금 새 맛집 확인 / 테스트 알림' 진행 중 여부. */
    var notificationChecking by mutableStateOf(false)
        private set

    /** 알림을 탭해 열었을 때 이동할 방영일. 피드가 아직 안 읽혔으면 읽힌 뒤로 미룬다. */
    private var pendingOpenDate: String? = null

    init {
        // 1,687곳(약 1.8MB JSON)을 첫 화면에서 바로 읽으면 멈칫할 수 있어 읽기·파싱은 IO 스레드에서 한다.
        viewModelScope.launch {
            loading = true
            loadInitial()
            loading = false
            // 기본 원격 피드(또는 사용자가 넣은 주소)가 있으면 앱을 열 때 조용히 최신 데이터를 확인한다.
            if (remoteUrl.isNotBlank()) refresh(showResultMessage = false)
        }
    }

    // ── 데이터 불러오기 ─────────────────────────────────────────────

    private suspend fun loadInitial() {
        if (remoteUrl.isNotBlank()) {
            val cached = withContext(Dispatchers.IO) {
                val raw = repository.readCache() ?: return@withContext null
                runCatching { repository.parseFeed(raw) }.getOrNull()
            }
            if (cached != null) {
                feed = cached
                dataSource = DataSource.REMOTE_CACHE
                fetchedAtMillis = prefs.getLong(KEY_FETCHED_AT, 0L)
                applyPendingOpenDate()
                syncHomeWidget(cached.items)
                return
            }
        }
        val fromAssets = withContext(Dispatchers.IO) { runCatching { repository.loadFromAssets() } }
        fromAssets
            .onSuccess {
                feed = it
                dataSource = DataSource.ASSET
                applyPendingOpenDate()
                syncHomeWidget(it.items)
            }
            .onFailure {
                message = "내장 방송 데이터를 읽지 못했습니다: ${it.message}"
            }
    }

    /** 설정/상단 새로고침: 원격 JSON 피드를 받아 최신 데이터로 교체한다. */
    fun refresh(showResultMessage: Boolean = true) {
        val url = remoteUrl.trim()
        if (url.isBlank()) {
            if (showResultMessage) {
                message = "원격 JSON 주소가 비어 있어 내장 데이터를 보여주고 있습니다. 설정에서 주소를 넣으면 자동 갱신을 쓸 수 있습니다."
            }
            return
        }
        if (loading) return
        loading = true
        viewModelScope.launch {
            repository.fetchRemote(url)
                .onSuccess { fetched ->
                    feed = fetched
                    dataSource = DataSource.REMOTE_FRESH
                    fetchedAtMillis = System.currentTimeMillis()
                    prefs.edit()
                        .putLong(KEY_FETCHED_AT, fetchedAtMillis)
                        .apply()
                    val fetchedTv = BroadcastFilters.tvOnly(fetched.items)
                    selectedDate = selectedDate?.takeIf { date -> fetchedTv.any { it.airDate == date } }
                    broadcaster = broadcaster?.takeIf { label ->
                        fetchedTv.any { it.broadcaster.equals(label, ignoreCase = true) }
                    }
                    selectedProgram = selectedProgram?.takeIf { name ->
                        fetchedTv.any { it.program.equals(name, ignoreCase = true) }
                    }
                    selectedRegion = selectedRegion?.takeIf { label ->
                        BroadcastFilters.availableRegions(fetchedTv).contains(label)
                    }
                    applyPendingOpenDate()
                    syncHomeWidget(fetched.items)
                    message = "최신 방송 데이터 ${fetched.items.size}곳을 받았습니다.".takeIf { showResultMessage }
                }
                .onFailure { error ->
                    message = ("원격 데이터를 받지 못했습니다(${error.message}). 내장 데이터로 계속 보여드립니다.")
                        .takeIf { showResultMessage }
                }
            loading = false
        }
    }

    fun updateRemoteUrl(newUrl: String) {
        remoteUrl = newUrl
        prefs.edit().putString(KEY_REMOTE_URL, newUrl.trim()).apply()
    }

    /** 기본 피드 주소로 되돌리고 바로 새로고침한다. */
    fun restoreDefaultRemoteUrl() {
        updateRemoteUrl(DEFAULT_REMOTE_URL)
        refresh()
    }

    fun resetToAsset() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                repository.clearCache()
                runCatching { repository.loadFromAssets() }
            }
            prefs.edit().remove(KEY_FETCHED_AT).apply()
            result
                .onSuccess {
                    feed = it
                    dataSource = DataSource.ASSET
                    fetchedAtMillis = 0L
                    syncHomeWidget(it.items)
                    message = "내장 데이터로 되돌렸습니다."
                }
                .onFailure { message = "내장 데이터를 읽지 못했습니다: ${it.message}" }
        }
    }

    // ── 필터/목록 ──────────────────────────────────────────────────

    /** 방송·유튜브 항목만(미쉐린 제외). 날짜·방송사·프로그램·지역 필터와 달력은 이 목록을 본다. */
    private val broadcastItemsState = derivedStateOf { BroadcastFilters.tvOnly(feed.items) }
    val broadcastItems: List<BroadcastItem> get() = broadcastItemsState.value
    val broadcastTotalCount: Int get() = broadcastItemsState.value.size

    /** 미쉐린 항목만. */
    private val michelinItemsState = derivedStateOf { BroadcastFilters.michelinOnly(feed.items) }
    val michelinItems: List<BroadcastItem> get() = michelinItemsState.value
    val michelinTotalCount: Int get() = michelinItemsState.value.size

    /** 날짜별 방영 건수. 피드가 바뀔 때만 다시 센다(예: 265일 × 2,135곳). 미쉐린 날짜는 제외한다. */
    private val dateCountsState = derivedStateOf { BroadcastFilters.countByDate(broadcastItemsState.value) }
    val dateCounts: Map<String, Int> get() = dateCountsState.value

    /** 날짜별 건수(최근 순). 화면·설정이 읽을 때마다 다시 만들지 않고 피드가 바뀔 때만 만든다. */
    private val dateOptionsState = derivedStateOf { dateCountsState.value.keys.toList() }
    val dateOptions: List<String> get() = dateOptionsState.value

    private val broadcasterOptionsState = derivedStateOf { BroadcastFilters.availableBroadcasters(broadcastItemsState.value) }
    val broadcasterOptions: List<String> get() = broadcasterOptionsState.value

    private val programOptionsState = derivedStateOf { BroadcastFilters.availablePrograms(broadcastItemsState.value) }
    val programOptions: List<String> get() = programOptionsState.value

    private val regionOptionsState = derivedStateOf { BroadcastFilters.availableRegions(broadcastItemsState.value) }
    val regionOptions: List<String> get() = regionOptionsState.value

    /**
     * 방송·유튜브 홈 목록. 필터 조건(feed·날짜·방송사·프로그램·지역)이 바뀔 때만 다시 계산하고,
     * 같은 조건에서 재구성될 때는 캐시된 목록을 돌려준다. 모든 필터는 AND 로 함께 걸린다.
     */
    private val broadcastBaseItemsState = derivedStateOf {
        BroadcastFilters.sortedForDisplay(
            BroadcastFilters.byRegion(
                BroadcastFilters.byProgram(
                    BroadcastFilters.byBroadcaster(
                        BroadcastFilters.byDate(broadcastItemsState.value, selectedDate),
                        broadcaster
                    ),
                    selectedProgram
                ),
                selectedRegion
            )
        )
    }

    /** "내 주변"이 켜져 있으면 필터 결과를 거리순으로 다시 정렬한다(같은 좌표는 최근 방영일순). */
    private val broadcastHomeItemsState = derivedStateOf {
        val base = broadcastBaseItemsState.value
        val lat = nearbyLat
        val lng = nearbyLng
        if (nearbyEnabled && lat != null && lng != null) {
            NearbyLogic.rank(base, lat, lng).map { it.item }
        } else {
            base
        }
    }
    val broadcastFilteredItems: List<BroadcastItem> get() = broadcastHomeItemsState.value

    /** 미쉐린 홈 목록: 등급 필터 → 지역 필터 → 3스타→2스타→1스타→빕 구르망, 같은 등급은 가나다순. */
    private val michelinHomeItemsState = derivedStateOf {
        BroadcastFilters.sortedMichelin(
            BroadcastFilters.byMichelinCity(
                BroadcastFilters.byMichelinGrade(michelinItemsState.value, selectedGrade),
                selectedCity
            )
        )
    }
    val michelinFilteredItems: List<BroadcastItem> get() = michelinHomeItemsState.value

    /** 홈 목록: 현재 대분류(방송·유튜브 / 미쉐린)에 맞는 목록을 돌려준다. */
    val homeItems: List<BroadcastItem>
        get() = when (feedCategory) {
            FeedCategory.BROADCAST -> broadcastHomeItemsState.value
            FeedCategory.MICHELIN -> michelinHomeItemsState.value
        }

    private val searchResultsState = derivedStateOf {
        val tv = BroadcastFilters.sortedForDisplay(
            BroadcastFilters.byRegion(
                BroadcastFilters.byProgram(
                    BroadcastFilters.byBroadcaster(
                        BroadcastFilters.search(broadcastItemsState.value, query),
                        broadcaster
                    ),
                    selectedProgram
                ),
                selectedRegion
            )
        )
        val michelin = BroadcastFilters.sortedMichelin(
            BroadcastFilters.byMichelinCity(
                BroadcastFilters.byMichelinGrade(
                    BroadcastFilters.search(michelinItemsState.value, query),
                    selectedGrade
                ),
                selectedCity
            )
        )
        tv + michelin
    }
    val searchResults: List<BroadcastItem> get() = searchResultsState.value

    private val favoriteItemsState = derivedStateOf {
        BroadcastFilters.sortedForDisplay(feed.items.filter { favorites.contains(it.id) })
    }
    val favoriteItems: List<BroadcastItem> get() = favoriteItemsState.value

    /** id → 항목 빠른 조회(지도 WebView 마커 탭에서 상세·지도 연결에 쓴다). 피드가 바뀔 때만 만든다. */
    private val itemIndexState = derivedStateOf { feed.items.associateBy { it.id } }
    fun itemById(id: String): BroadcastItem? = itemIndexState.value[id]

    /** 설정 화면에 보여 줄 전체 수집 수(방송·유튜브 + 미쉐린). */
    val totalCount: Int get() = feed.items.size

    /** 설정 화면용 방영일 요약: "2026-01-02 ~ 2026-12-18 · 265일" (없으면 "없음"). */
    val dateRangeLabel: String
        get() {
            val options = dateOptions
            if (options.isEmpty()) return "없음"
            val latest = options.first()
            val earliest = options.last()
            return if (options.size == 1) latest else "$earliest ~ $latest · ${options.size}일"
        }

    // ── 찜 ────────────────────────────────────────────────────────

    fun isFavorite(id: String): Boolean = favorites.contains(id)

    fun toggleFavorite(id: String) {
        val next = favorites.toMutableSet()
        if (!next.add(id)) next.remove(id)
        favorites = next
        prefs.edit().putStringSet(KEY_FAVORITES, next).apply()
    }

    // ── 화면 표시용 문구 ───────────────────────────────────────────

    val dataSourceLabel: String
        get() = when (dataSource) {
            DataSource.ASSET -> "내장 데이터 (assets/broadcasts.json)"
            DataSource.REMOTE_CACHE -> "원격 피드 · 캐시됨"
            DataSource.REMOTE_FRESH -> "원격 피드 · 방금 갱신"
        }

    /** 마지막 갱신 시각. 원격은 받은 시각, 내장은 파일이 만들어진 시각을 쓴다. */
    val lastUpdatedLabel: String
        get() {
            if (fetchedAtMillis > 0L) {
                val formatter = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm")
                val time = Instant.ofEpochMilli(fetchedAtMillis).atZone(ZoneId.systemDefault())
                return time.format(formatter)
            }
            val raw = feed.updatedAt
            if (raw.isBlank()) return "기록 없음"
            return runCatching {
                val time = java.time.OffsetDateTime.parse(raw)
                time.atZoneSameInstant(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm"))
            }.getOrDefault(raw)
        }

    fun consumeMessage(): String? {
        val current = message
        message = null
        return current
    }

    // ── 새 맛집 알림 (v0.7.0) ──────────────────────────────────────

    /**
     * 알림을 탭해 들어왔을 때 그 방영일 목록으로 이동한다.
     * 피드가 아직 읽히지 않았으면 읽힌 뒤에 적용한다. 다른 필터는 풀어 그 날짜 맛집을 모두 보여 준다.
     */
    fun openDateFromNotification(dateIso: String) {
        pendingOpenDate = dateIso
        applyPendingOpenDate()
    }

    private fun applyPendingOpenDate() {
        val requested = pendingOpenDate ?: return
        if (feed.items.isEmpty()) return
        val dates = dateOptions
        val target = if (dates.contains(requested)) requested else dates.firstOrNull()
        pendingOpenDate = null
        if (target == null) return
        selectedRegion = null
        broadcaster = null
        selectedProgram = null
        feedCategory = FeedCategory.BROADCAST
        selectedDate = target
        message = "${BroadcastFilters.dateChipLabel(target)} 방영 맛집 ${dateCounts[target] ?: 0}곳을 열었습니다."
    }

    fun updateNotificationsEnabled(enabled: Boolean) {
        notificationsEnabled = enabled
        NotificationPrefs.setEnabled(getApplication(), enabled)
        if (enabled) NewBroadcastScheduler.schedule(getApplication())
        else NewBroadcastScheduler.cancel(getApplication())
    }

    /** 설정 화면의 알림 관심 시도(권역) 다중선택 토글. */
    fun toggleNotificationRegion(region: String) {
        val next = notificationRegions.toMutableSet()
        if (!next.add(region)) next.remove(region)
        notificationRegions = next
        NotificationPrefs.setRegions(getApplication(), next)
    }

    /** 설정 화면의 알림 관심 프로그램 다중선택 토글. */
    fun toggleNotificationProgram(program: String) {
        val next = notificationPrograms.toMutableSet()
        if (!next.add(program)) next.remove(program)
        notificationPrograms = next
        NotificationPrefs.setPrograms(getApplication(), next)
    }

    /** 알림 관심 조건을 모두 풀고 전체 새 맛집 알림으로 되돌린다. */
    fun clearNotificationFilter() {
        notificationRegions = emptySet()
        notificationPrograms = emptySet()
        NotificationPrefs.setRegions(getApplication(), emptySet())
        NotificationPrefs.setPrograms(getApplication(), emptySet())
    }

    /** 홈 위젯 캐시를 다시 쓰고 위젯을 갱신한다(원격 통신 없음). */
    private fun syncHomeWidget(items: List<BroadcastItem>) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            runCatching { HomeWidgetUpdater.sync(app, items) }
        }
    }

    /** 설정의 '지금 새 맛집 확인 / 테스트 알림' 버튼: 지금 원격 피드를 확인하고 알림을 한 번 띄워 본다. */
    fun runNotificationCheck(onResult: (String) -> Unit) {
        if (notificationChecking) return
        notificationChecking = true
        viewModelScope.launch {
            val result = runCatching {
                NewBroadcastNotifier.check(getApplication(), forceTest = true)
            }.getOrElse { error ->
                NewBroadcastNotifier.CheckResult(
                    notified = false,
                    networkError = true,
                    isNewDate = false,
                    date = null,
                    title = null,
                    message = "새 맛집 확인 중 오류가 발생했어요(${error.message ?: "알 수 없음"})."
                )
            }
            notificationChecking = false
            // 새 방영일이 있었다면 화면 피드도 최신으로 맞춘다.
            if (result.isNewDate && result.date != null) refresh(showResultMessage = false)
            onResult(result.message)
        }
    }

    companion object {
        /** 설정 화면에서 안내하는 기본 피드 주소. */
        const val DEFAULT_FEED_URL = BroadcastRepository.DEFAULT_REMOTE_URL

        private const val DEFAULT_REMOTE_URL = DEFAULT_FEED_URL
        private const val PREFS = "tvmatjip_prefs"
        private const val KEY_REMOTE_URL = "remote_url"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_FETCHED_AT = "remote_fetched_at"
    }
}
