package com.tvmatjip.android.ui.screens

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.tvmatjip.android.data.BroadcastFilters
import com.tvmatjip.android.data.BroadcastItem
import com.tvmatjip.android.data.MapMarkers
import com.tvmatjip.android.ui.AppViewModel
import com.tvmatjip.android.util.Links
import org.json.JSONObject

/**
 * 지도 탭: 전국 방송 맛집 지도.
 *
 * API 키·유료 결제 없이 동작하도록, 앱에 함께 넣은 Leaflet + MarkerCluster 자산
 * (`assets/map.html`, `assets/map/` 폴더의 js·css)을 WebView 로 띄우고 OpenStreetMap France(osmfr) 타일을 쓴다.
 * - 상단 대분류로 `전체` | `방송·유튜브` | `미쉐린`을 바로 고른다(v0.8.0).
 *   방송·유튜브는 홈의 날짜·지역·방송사·프로그램 필터를 따르고, 미쉐린은 지도 안의 등급·지역 칩으로 거른다.
 * - 지역 칩(전국·서울·…)을 누르면 해당 권역으로 지도를 옮긴다.
 * - 마커를 누르면 이름·메뉴·방영일·주소 요약 카드가 뜨고, 상세 보기 / 네이버 지도 / 찜하기가 연결된다.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MapScreen(
    viewModel: AppViewModel,
    onOpen: (BroadcastItem) -> Unit,
    onMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    // 지도 대분류(v0.8.0): 전체 | 방송·유튜브 | 미쉐린
    var scopeName by rememberSaveable { mutableStateOf(MapScope.ALL.name) }
    val scope = MapScope.entries.firstOrNull { it.name == scopeName } ?: MapScope.ALL
    // 미쉐린일 때만 쓰는 등급·지역 칩
    var michelinGrade by rememberSaveable { mutableStateOf<String?>(null) }
    var michelinCity by rememberSaveable { mutableStateOf<String?>(null) }

    val sourceItems = when (scope) {
        MapScope.ALL -> viewModel.feed.items
        MapScope.BROADCAST -> viewModel.broadcastFilteredItems
        MapScope.MICHELIN -> BroadcastFilters.sortedMichelin(
            BroadcastFilters.byMichelinCity(
                BroadcastFilters.byMichelinGrade(viewModel.michelinItems, michelinGrade),
                michelinCity
            )
        )
    }
    val markers = remember(sourceItems, viewModel.favorites) {
        MapMarkers.fromItems(sourceItems, viewModel.favorites)
    }
    val missingCoords = remember(sourceItems) {
        sourceItems.size - MapMarkers.countWithCoords(sourceItems)
    }

    var webView by remember { mutableStateOf<WebView?>(null) }
    var mapReady by remember { mutableStateOf(false) }

    val currentOnOpen by rememberUpdatedState(onOpen)
    val currentOnMessage by rememberUpdatedState(onMessage)

    DisposableEffect(Unit) {
        onDispose {
            webView?.let { view ->
                runCatching {
                    view.removeJavascriptInterface("AndroidBridge")
                    view.stopLoading()
                    view.destroy()
                }
            }
            webView = null
        }
    }

    // 목록(전체/필터 결과)이 바뀔 때만 마커를 다시 채우고 지도 범위를 맞춘다.
    LaunchedEffect(mapReady, sourceItems) {
        if (!mapReady) return@LaunchedEffect
        val view = webView ?: return@LaunchedEffect
        val payload = MapMarkers.encode(MapMarkers.fromItems(sourceItems, viewModel.favorites))
        view.evaluateJavascript("window.setItems($payload);", null)
    }

    // 찜 상태만 바뀌면 마커 모양과 팝업 버튼만 갱신한다(지도 위치·열린 카드 유지).
    LaunchedEffect(mapReady, viewModel.favorites) {
        if (!mapReady) return@LaunchedEffect
        val view = webView ?: return@LaunchedEffect
        val ids = MapMarkers.encodeIds(viewModel.favorites)
        view.evaluateJavascript("window.syncFavorites($ids);", null)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MapScope.entries.forEach { option ->
                FilterChip(
                    selected = scope == option,
                    onClick = { scopeName = option.name },
                    label = { Text(option.label) }
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "지도 ${markers.size}곳",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (scope == MapScope.BROADCAST) {
            val activeFilters = buildList {
                viewModel.selectedDate?.let { add(BroadcastFilters.dateChipLabel(it)) }
                viewModel.selectedRegion?.let { add(it) }
                viewModel.broadcaster?.let { add(it) }
                viewModel.selectedProgram?.let { add(BroadcastFilters.programShortName(it)) }
            }
            Text(
                text = if (activeFilters.isEmpty()) {
                    "홈의 방송·유튜브 필터가 '전체'라서 방송·유튜브 맛집 전체를 보여줍니다."
                } else {
                    "적용된 방송 필터: " + activeFilters.joinToString(" · ")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        if (scope == MapScope.MICHELIN) {
            // 미쉐린 등급 칩: 전체 · 미쉐린 3스타 · 미쉐린 2스타 · 미쉐린 1스타 · 빕 구르망
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "mg:all") {
                    FilterChip(
                        selected = michelinGrade == null,
                        onClick = { michelinGrade = null },
                        label = { Text("전체") }
                    )
                }
                items(BroadcastFilters.MICHELIN_GRADE_ORDER, key = { "mg:$it" }) { grade ->
                    FilterChip(
                        selected = michelinGrade == grade,
                        onClick = { michelinGrade = if (michelinGrade == grade) null else grade },
                        label = { Text(grade) }
                    )
                }
            }
            // 미쉐린 지역 칩: 전체 · 서울 · 부산
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "mc:all") {
                    FilterChip(
                        selected = michelinCity == null,
                        onClick = { michelinCity = null },
                        label = { Text("전체") }
                    )
                }
                items(BroadcastFilters.MICHELIN_CITIES, key = { "mc:$it" }) { city ->
                    FilterChip(
                        selected = michelinCity == city,
                        onClick = { michelinCity = if (michelinCity == city) null else city },
                        label = { Text(city) }
                    )
                }
            }
        }

        // 지역 점프 칩: 전국 · 서울 · 인천 · 경기 · 강원 · 충청 · 전라 · 경상 · 제주
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(MapMarkers.REGION_JUMPS, key = { "jump:${it.name}" }) { region ->
                AssistChip(
                    onClick = {
                        webView?.evaluateJavascript(
                            "window.jumpToRegion(${JSONObject.quote(region.name)});",
                            null
                        )
                    },
                    label = { Text(region.name) }
                )
            }
        }

        if (missingCoords > 0) {
            Text(
                text = "주소 좌표를 찾지 못한 ${missingCoords}곳은 지도에 표시되지 않습니다(목록에는 그대로 보입니다).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }

        // 위치 근사값 안내(v0.7.0): 동·구·시 단위 폴백 좌표가 섞여 있어 지도만 보고 정확한 위치로 오해하지 않게 한다.
        if (markers.isNotEmpty()) {
            val approxCount = sourceItems.count {
                MapMarkers.hasValidCoord(it) && MapMarkers.isApproximatePrecision(it.coordPrecision)
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
            ) {
                Text(
                    text = MapMarkers.APPROXIMATE_NOTICE +
                        if (approxCount > 0) " (${approxCount}곳 대략적 위치)" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = true
                        settings.loadsImagesAutomatically = true
                        settings.builtInZoomControls = false
                        settings.displayZoomControls = false
                        settings.setSupportZoom(false)
                        settings.mediaPlaybackRequiresUserGesture = true
                        // 타일 캐시: 서버의 HTTP 캐시 헤더(Cache-Control/Expires)를 따르는 기본 모드.
                        // (OSM France 타일은 max-age 10일이라 한 번 본 지역은 다시 불러오지 않는다.)
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        // 지도 타일 서버가 앱을 식별할 수 있도록 우리 앱 이름·버전을 덧붙인다.
                        settings.userAgentString = settings.userAgentString + " TVMatjipNote/0.8.0"
                        setBackgroundColor(Color.rgb(253, 248, 244))
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val url = request?.url?.toString() ?: return false
                                if (url.startsWith("file:///android_asset/")) return false
                                // 저작권 링크 등 외부 주소는 기본 브라우저로 넘긴다.
                                Links.openUrl(ctx, url)
                                return true
                            }
                        }
                        addJavascriptInterface(
                            MapBridge(
                                mainHandler = mainHandler,
                                onReady = { mapReady = true },
                                onDetail = { id ->
                                    viewModel.itemById(id)?.let { item -> currentOnOpen(item) }
                                },
                                onNaverMap = { id ->
                                    viewModel.itemById(id)?.let { item ->
                                        if (!Links.openNaverMap(ctx, item)) {
                                            currentOnMessage("네이버 지도를 열지 못했습니다.")
                                        }
                                    }
                                },
                                onToggleFavorite = { id -> viewModel.toggleFavorite(id) }
                            ),
                            "AndroidBridge"
                        )
                        loadUrl("file:///android_asset/map.html")
                        webView = this
                    }
                }
            )

            if (markers.isEmpty()) {
                EmptyState(
                    title = "지도에 표시할 맛집이 없어요",
                    body = when (scope) {
                        MapScope.MICHELIN ->
                            "선택한 등급·지역에 좌표가 있는 미쉐린 레스토랑이 없습니다. 필터를 '전체'로 바꿔 보세요."
                        MapScope.BROADCAST ->
                            "방송·유튜브 필터에 좌표가 있는 맛집이 없습니다. '전체'로 바꾸거나 홈의 방송 필터를 '전체'로 바꿔 보세요."
                        MapScope.ALL ->
                            "아직 좌표가 채워진 맛집이 없습니다. 상단 새로고침으로 방송 데이터를 다시 받아 보세요."
                    }
                )
            }
        }
    }
}

/** 지도 대분류(v0.8.0): 전체 | 방송·유튜브 | 미쉐린 */
private enum class MapScope(val label: String) {
    ALL("전체"),
    BROADCAST("방송·유튜브"),
    MICHELIN("미쉐린")
}

/** map.js → Kotlin 콜백. JavascriptInterface 메서드는 브리지 스레드에서 불리므로 메인 스레드로 넘긴다. */
private class MapBridge(
    private val mainHandler: Handler,
    private val onReady: () -> Unit,
    private val onDetail: (String) -> Unit,
    private val onNaverMap: (String) -> Unit,
    private val onToggleFavorite: (String) -> Unit
) {
    @JavascriptInterface
    fun onMapReady() {
        mainHandler.post { onReady() }
    }

    @JavascriptInterface
    fun onDetail(id: String) {
        mainHandler.post { onDetail(id) }
    }

    @JavascriptInterface
    fun onNaverMap(id: String) {
        mainHandler.post { onNaverMap(id) }
    }

    @JavascriptInterface
    fun onToggleFavorite(id: String) {
        mainHandler.post { onToggleFavorite(id) }
    }
}
