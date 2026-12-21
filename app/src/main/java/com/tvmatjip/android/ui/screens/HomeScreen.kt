package com.tvmatjip.android.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tvmatjip.android.data.BroadcastFilters
import com.tvmatjip.android.data.BroadcastItem
import com.tvmatjip.android.data.CalendarGrid
import com.tvmatjip.android.data.MapMarkers
import com.tvmatjip.android.ui.AppViewModel
import com.tvmatjip.android.ui.FeedCategory
import com.tvmatjip.android.ui.components.AdBanner
import com.tvmatjip.android.ui.components.BroadcastCard
import com.tvmatjip.android.ui.components.DateCalendarSheet
import com.tvmatjip.android.util.NearbyLocation
import kotlinx.coroutines.launch

/**
 * 홈(v0.8.2 컴팩트 상단):
 * - 맨 위 대분류 탭 [방송·유튜브 | 미쉐린] 만 화면에 고정(슬림 34dp).
 * - 날짜 바(1줄)·지역/방송사/프로그램(또는 미쉐린 등급/지역) 칩·요약 줄은
 *   목록(LazyColumn) 머리말로 들어가 세로 높이를 크게 줄였다. 위로 스크롤하면
 *   필터가 접히고 카드가 화면을 넓게 쓴다. 대분류를 바꾸면 맨 위(필터)부터 다시 보인다.
 */
@Composable
fun HomeScreen(
    viewModel: AppViewModel,
    onOpen: (BroadcastItem) -> Unit
) {
    val items = viewModel.homeItems
    // 피드가 바뀔 때만 다시 세도록 ViewModel 에 캐시해 둔 날짜별 건수(방송·유튜브만)
    val counts = viewModel.dateCounts
    var showCalendar by rememberSaveable { mutableStateOf(false) }
    val michelinMode = viewModel.feedCategory == FeedCategory.MICHELIN

    // ── 내 주변 거리순 정렬(v0.9.0) ───────────────────────────────
    // 권한은 "내 주변" 버튼을 눌렀을 때만 묻고, 대략적 위치(ACCESS_COARSE_LOCATION)만 쓴다.
    // 받은 위치는 기기 안에서 거리 계산에만 쓰고 저장·전송하지 않는다.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var nearbyNote by remember { mutableStateOf<String?>(null) }

    fun fetchNearbyLocation() {
        scope.launch {
            val location = NearbyLocation.current(context)
            if (location != null) {
                viewModel.enableNearby(location.latitude, location.longitude)
                nearbyNote = null
            } else {
                viewModel.disableNearby()
                nearbyNote = "현재 위치를 확인하지 못했어요. 바로 위 지역 칩에서 원하는 권역(인천·서울·경기 등)을 골라 보세요."
            }
        }
    }

    val nearbyPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            fetchNearbyLocation()
        } else {
            viewModel.disableNearby()
            nearbyNote = "위치 권한이 없어 '내 주변' 대신 지역 칩으로 찾아드려요. " +
                "위 지역 칩에서 원하는 권역(서울·인천·경기 등)을 골라 보세요."
        }
    }

    val onNearbyClick: () -> Unit = {
        if (viewModel.nearbyActive) {
            viewModel.disableNearby()
            nearbyNote = null
        } else if (NearbyLocation.hasPermission(context)) {
            fetchNearbyLocation()
        } else {
            nearbyPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 대분류 전환 세그먼트(슬림): 방송·유튜브 | 미쉐린
        CategoryTabs(
            selected = viewModel.feedCategory,
            onSelect = { viewModel.feedCategory = it }
        )

        // 새로고침 중에는 목록 위에 얇은 진행 막대만 띄운다.
        if (viewModel.loading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
        }

        // 대분류가 바뀌면 스크롤을 맨 위(필터부터)로 되돌린다.
        key(viewModel.feedCategory) {
            // 목록/빈 화면은 배너 위의 남은 공간만 차지한다(weight(1f)) → 배너가 콘텐츠를 가리지 않는다.
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                if (!michelinMode) {
                    // 컴팩트 날짜 바: 누르면 월간 달력이 열린다.
                    item(key = "date") {
                        CompactDateSelector(
                            label = CalendarGrid.selectorBarLabel(
                                viewModel.selectedDate,
                                counts,
                                viewModel.broadcastTotalCount
                            ),
                            selected = viewModel.selectedDate != null,
                            onClick = { showCalendar = true }
                        )
                    }

                    // 내 주변 거리순 정렬 토글(v0.9.0): 누를 때만 대략적 위치 권한을 묻는다.
                    item(key = "nearby") {
                        NearbySection(
                            active = viewModel.nearbyActive,
                            note = nearbyNote,
                            onClick = onNearbyClick
                        )
                    }

                    // 지역 칩: 전국을 8개 권역(서울·인천·경기·강원·충청·전라·경상·제주)으로 묶어 거른다.
                    // 날짜·방송사·프로그램 필터와 AND 로 함께 걸린다.
                    item(key = "filter-region") {
                        CompactChipRow(
                            options = viewModel.regionOptions,
                            allLabel = "전체",
                            selected = viewModel.selectedRegion,
                            label = { it },
                            keyPrefix = "r",
                            onSelect = { viewModel.selectedRegion = it }
                        )
                    }

                    item(key = "filter-broadcaster") {
                        CompactChipRow(
                            options = viewModel.broadcasterOptions,
                            allLabel = "방송사 전체",
                            selected = viewModel.broadcaster,
                            label = { it },
                            keyPrefix = "b",
                            onSelect = { viewModel.broadcaster = it }
                        )
                    }

                    // 프로그램 칩: 데이터에 있는 맛집 프로그램이 빠짐없이 나온다.
                    item(key = "filter-program") {
                        CompactChipRow(
                            options = viewModel.programOptions,
                            allLabel = "프로그램 전체",
                            selected = viewModel.selectedProgram,
                            label = { BroadcastFilters.programShortName(it) },
                            keyPrefix = "p",
                            onSelect = { viewModel.selectedProgram = it }
                        )
                    }
                } else {
                    // 미쉐린 등급 칩: 전체 · 미쉐린 3스타 · 미쉐린 2스타 · 미쉐린 1스타 · 빕 구르망
                    item(key = "filter-grade") {
                        CompactChipRow(
                            options = BroadcastFilters.MICHELIN_GRADE_ORDER,
                            allLabel = "전체",
                            selected = viewModel.selectedGrade,
                            label = { it },
                            keyPrefix = "g",
                            onSelect = { viewModel.selectedGrade = it }
                        )
                    }

                    // 미쉐린 지역 칩: 전체 · 서울 · 부산
                    item(key = "filter-city") {
                        CompactChipRow(
                            options = BroadcastFilters.MICHELIN_CITIES,
                            allLabel = "전체",
                            selected = viewModel.selectedCity,
                            label = { it },
                            keyPrefix = "mc",
                            onSelect = { viewModel.selectedCity = it }
                        )
                    }
                }

                // 건수·데이터 출처·갱신 시각 요약 줄(상하 여백 최소화)
                item(key = "summary") {
                    SummaryRow(
                        count = items.size,
                        sourceLabel = if (michelinMode) "미쉐린 가이드 서울 & 부산 2026" else viewModel.dataSourceLabel,
                        updatedLabel = viewModel.lastUpdatedLabel
                    )
                }

                // 미쉐린 탭 상단 비공식 면책 안내(v0.8.1 유지)
                if (michelinMode) {
                    item(key = "michelin-disclaimer") {
                        MichelinDisclaimer()
                    }
                }

                if (items.isEmpty()) {
                    item(key = "empty") {
                        if (michelinMode) {
                            EmptyState(
                                title = "조건에 맞는 미쉐린 레스토랑이 없어요",
                                body = "등급·지역 칩을 '전체'로 바꿔 보세요. 2026 미쉐린 가이드 서울·부산 셀렉션에서 선정한 곳만 모았습니다.",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            )
                        } else {
                            EmptyState(
                                title = "이 날짜에는 아직 정보가 없어요",
                                body = BroadcastFilters.emptyMessage(
                                    viewModel.selectedDate,
                                    viewModel.broadcaster,
                                    viewModel.selectedProgram,
                                    viewModel.selectedRegion
                                ) +
                                    "\n방송이 없는 날이거나 수집 전일 수 있습니다. 지역·방송사·프로그램 칩을 '전체'로 바꿔 보세요.",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            )
                        }
                    }
                } else {
                    items(
                        items,
                        key = { (if (michelinMode) "m:" else "b:") + it.id },
                        contentType = { "broadcast-card" }
                    ) { item ->
                        BroadcastCard(
                            item = item,
                            isFavorite = viewModel.isFavorite(item.id),
                            onOpen = { onOpen(item) },
                            onToggleFavorite = { viewModel.toggleFavorite(item.id) },
                            distanceLabel = if (michelinMode) null else viewModel.distanceLabelFor(item),
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 5.dp, bottom = 5.dp)
                        )
                    }
                }
            }
        }

        // 메인 화면 최하단 고정 AdMob 배너 (테스트 ID로 빌드되면 테스트 광고가 표시된다)
        AdBanner()
    }

    if (showCalendar && !michelinMode) {
        DateCalendarSheet(
            selectedDate = viewModel.selectedDate,
            counts = counts,
            onSelectDate = { viewModel.selectedDate = it },
            onDismiss = { showCalendar = false }
        )
    }
}

/**
 * "내 주변" 거리순 정렬 토글(v0.9.0).
 * 켜져 있으면 좌표 근사 안내(지도 탭과 같은 문구)와 위치 미전송 안내를 함께 보여 준다.
 * 권한을 거부하거나 위치를 못 찾았을 때는 [note] 로 지역 칩 사용을 안내한다(막다른 길 없음).
 */
@Composable
private fun NearbySection(
    active: Boolean,
    note: String?,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 3.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(shape)
                .background(if (active) colorScheme.primaryContainer.copy(alpha = 0.75f) else colorScheme.surface)
                .border(
                    1.dp,
                    if (active) colorScheme.primary.copy(alpha = 0.45f) else colorScheme.outlineVariant,
                    shape
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.MyLocation,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (active) "내 주변 거리순 정렬 중 · 끄려면 누르세요" else "내 주변 거리순으로 보기",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        if (active || note != null) {
            Spacer(Modifier.height(4.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = colorScheme.tertiaryContainer.copy(alpha = 0.7f)
            ) {
                Text(
                    text = note ?: (MapMarkers.APPROXIMATE_NOTICE +
                        " · 거리는 대략적 위치 기준이라 실제와 다를 수 있고, 위치는 기기 밖으로 보내지 않아요."),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

/** 맨 위 대분류 세그먼트(슬림 34dp): 방송·유튜브 | 미쉐린 */
@Composable
private fun CategoryTabs(
    selected: FeedCategory,
    onSelect: (FeedCategory) -> Unit
) {
    val categories = listOf(FeedCategory.BROADCAST, FeedCategory.MICHELIN)
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        categories.forEach { category ->
            val active = category == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(shape)
                    .background(if (active) colorScheme.primary else colorScheme.surface)
                    .border(
                        1.dp,
                        if (active) colorScheme.primary else colorScheme.outlineVariant,
                        shape
                    )
                    .clickable { onSelect(category) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = category.label,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (active) colorScheme.onPrimary else colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * 컴팩트 1줄 날짜 바(v0.8.2): "전체 날짜 · 총 2,135곳" 처럼 한 줄로 보여주고
 * 누르면 달력 바텀시트를 연다. 높이 36dp.
 */
@Composable
private fun CompactDateSelector(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 3.dp)
            .height(36.dp)
            .clip(shape)
            .background(if (selected) colorScheme.primaryContainer.copy(alpha = 0.55f) else colorScheme.surface)
            .border(
                1.dp,
                if (selected) colorScheme.primary.copy(alpha = 0.45f) else colorScheme.outlineVariant,
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.CalendarMonth,
            contentDescription = null,
            tint = colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Filled.ArrowDropDown,
            contentDescription = "달력에서 날짜 선택",
            tint = colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

/** 칩 한 줄(가로 스크롤). 맨 앞에 '전체' 칩을 두고, 선택된 칩을 다시 누르면 해제한다. */
@Composable
private fun <T> CompactChipRow(
    options: List<T>,
    allLabel: String,
    selected: T?,
    label: (T) -> String,
    keyPrefix: String,
    onSelect: (T?) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 3.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        item(key = "$keyPrefix:all") {
            CompactFilterChip(
                label = allLabel,
                selected = selected == null,
                onClick = { onSelect(null) }
            )
        }
        items(options, key = { "$keyPrefix:$it" }) { option ->
            CompactFilterChip(
                label = label(option),
                selected = selected == option,
                onClick = { onSelect(if (selected == option) null else option) }
            )
        }
    }
}

/** 슬림 필터 칩(높이 28dp). Material 기본 FilterChip 보다 세로 여백을 크게 줄였다. */
@Composable
private fun CompactFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(shape)
            .background(if (selected) colorScheme.primaryContainer.copy(alpha = 0.75f) else colorScheme.surface)
            .border(
                1.dp,
                if (selected) colorScheme.primary.copy(alpha = 0.35f) else colorScheme.outlineVariant,
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
            maxLines = 1
        )
    }
}

/** 건수 · 데이터 출처 · 갱신 시각 한 줄 요약 */
@Composable
private fun SummaryRow(
    count: Int,
    sourceLabel: String,
    updatedLabel: String
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${count}곳",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = sourceLabel,
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "갱신 $updatedLabel",
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/** 미쉐린 탭 비공식 면책 안내(v0.8.1 유지, 여백만 컴팩트하게) */
@Composable
private fun MichelinDisclaimer() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 1.dp),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Text(
            text = "본 앱은 미쉐린 가이드(MICHELIN Guide)와 제휴·관련 없는 비공식 정보 앱입니다.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Outlined.LiveTv,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.size(48.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
