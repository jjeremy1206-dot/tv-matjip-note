package com.tvmatjip.android.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tvmatjip.android.data.BroadcastFeed
import com.tvmatjip.android.data.BroadcastFilters
import com.tvmatjip.android.data.BroadcastItem
import com.tvmatjip.android.data.BroadcastRepository
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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

    /** 선택한 방영일(YYYY-MM-DD). null 이면 전체. */
    var selectedDate by mutableStateOf<String?>(null)

    /** 선택한 방송사. null 이면 전체. */
    var broadcaster by mutableStateOf<String?>(null)

    /** 선택한 프로그램. null 이면 전체. */
    var selectedProgram by mutableStateOf<String?>(null)

    var query by mutableStateOf("")

    var favorites by mutableStateOf(prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet())
        private set

    init {
        loadInitial()
        // 기본 원격 피드(또는 사용자가 넣은 주소)가 있으면 앱을 열 때 조용히 최신 데이터를 확인한다.
        if (remoteUrl.isNotBlank()) refresh(showResultMessage = false)
    }

    // ── 데이터 불러오기 ─────────────────────────────────────────────

    private fun loadInitial() {
        val cached = repository.readCache()
        if (remoteUrl.isNotBlank() && cached != null) {
            val parsed = runCatching { repository.parseFeed(cached) }
            if (parsed.isSuccess) {
                feed = parsed.getOrThrow()
                dataSource = DataSource.REMOTE_CACHE
                fetchedAtMillis = prefs.getLong(KEY_FETCHED_AT, 0L)
                return
            }
        }
        runCatching { repository.loadFromAssets() }
            .onSuccess {
                feed = it
                dataSource = DataSource.ASSET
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
                    selectedDate = selectedDate?.takeIf { date -> fetched.items.any { it.airDate == date } }
                    broadcaster = broadcaster?.takeIf { label ->
                        fetched.items.any { it.broadcaster.equals(label, ignoreCase = true) }
                    }
                    selectedProgram = selectedProgram?.takeIf { name ->
                        fetched.items.any { it.program.equals(name, ignoreCase = true) }
                    }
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
        repository.clearCache()
        prefs.edit().remove(KEY_FETCHED_AT).apply()
        runCatching { repository.loadFromAssets() }
            .onSuccess {
                feed = it
                dataSource = DataSource.ASSET
                fetchedAtMillis = 0L
                message = "내장 데이터로 되돌렸습니다."
            }
            .onFailure { message = "내장 데이터를 읽지 못했습니다: ${it.message}" }
    }

    // ── 필터/목록 ──────────────────────────────────────────────────

    val dateOptions: List<String>
        get() = BroadcastFilters.availableDates(feed.items)

    val broadcasterOptions: List<String>
        get() = BroadcastFilters.availableBroadcasters(feed.items)

    val programOptions: List<String>
        get() = BroadcastFilters.availablePrograms(feed.items)

    val homeItems: List<BroadcastItem>
        get() = BroadcastFilters.sortedForDisplay(
            BroadcastFilters.byProgram(
                BroadcastFilters.byBroadcaster(
                    BroadcastFilters.byDate(feed.items, selectedDate),
                    broadcaster
                ),
                selectedProgram
            )
        )

    val searchResults: List<BroadcastItem>
        get() = BroadcastFilters.sortedForDisplay(
            BroadcastFilters.byProgram(
                BroadcastFilters.byBroadcaster(
                    BroadcastFilters.search(feed.items, query),
                    broadcaster
                ),
                selectedProgram
            )
        )

    val favoriteItems: List<BroadcastItem>
        get() = BroadcastFilters.sortedForDisplay(feed.items.filter { favorites.contains(it.id) })

    val totalCount: Int get() = feed.items.size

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
