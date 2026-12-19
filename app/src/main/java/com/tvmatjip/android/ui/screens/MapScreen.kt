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
 * - 상단 토글로 '전체 보기' ↔ '현재 필터 적용'(홈의 날짜·지역·방송사·프로그램 필터)을 바꾼다.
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

    // false = 전체 맛집, true = 홈 화면의 현재 필터(날짜·지역·방송사·프로그램) 적용
    var filterApplied by rememberSaveable { mutableStateOf(false) }

    val filteredItems = viewModel.homeItems
    val sourceItems = if (filterApplied) filteredItems else viewModel.feed.items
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
            FilterChip(
                selected = !filterApplied,
                onClick = { filterApplied = false },
                label = { Text("전체 보기") }
            )
            FilterChip(
                selected = filterApplied,
                onClick = { filterApplied = true },
                label = { Text("현재 필터 적용") }
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "지도 ${markers.size}곳",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (filterApplied) {
            val activeFilters = buildList {
                viewModel.selectedDate?.let { add(BroadcastFilters.dateChipLabel(it)) }
                viewModel.selectedRegion?.let { add(it) }
                viewModel.broadcaster?.let { add(it) }
                viewModel.selectedProgram?.let { add(BroadcastFilters.programShortName(it)) }
            }
            Text(
                text = if (activeFilters.isEmpty()) {
                    "홈의 필터가 '전체'라서 전체 맛집을 보여줍니다."
                } else {
                    "적용된 필터: " + activeFilters.joinToString(" · ")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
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
                        settings.userAgentString = settings.userAgentString + " TVMatjipNote/0.7.1"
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
                    body = if (filterApplied) {
                        "현재 필터에 좌표가 있는 맛집이 없습니다. '전체 보기'로 바꾸거나 홈에서 필터를 '전체'로 바꿔 보세요."
                    } else {
                        "아직 좌표가 채워진 맛집이 없습니다. 상단 새로고침으로 방송 데이터를 다시 받아 보세요."
                    }
                )
            }
        }
    }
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
