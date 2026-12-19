package com.tvmatjip.android.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tvmatjip.android.data.BroadcastFilters
import com.tvmatjip.android.data.BroadcastItem
import com.tvmatjip.android.data.CalendarGrid
import com.tvmatjip.android.ui.AppViewModel
import com.tvmatjip.android.ui.FeedCategory
import com.tvmatjip.android.ui.components.AdBanner
import com.tvmatjip.android.ui.components.BroadcastCard
import com.tvmatjip.android.ui.components.DateCalendarSheet

/**
 * 홈(v0.8.0): 맨 위 대분류 탭 [방송·유튜브 | 미쉐린].
 * - 방송·유튜브: 날짜 선택(달력) + 지역 + 방송사 + 프로그램 칩 + 방송 맛집 목록(미쉐린 제외)
 * - 미쉐린: 등급 칩(전체·3스타·2스타·1스타·빕 구르망) + 지역 칩(전체·서울·부산) + 등급 순 목록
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

    Column(modifier = Modifier.fillMaxSize()) {
        // 대분류 전환 세그먼트: 방송·유튜브 | 미쉐린
        CategoryTabs(
            selected = viewModel.feedCategory,
            onSelect = { viewModel.feedCategory = it }
        )

        if (!michelinMode) {
            // 상단 날짜 선택: 누르면 월간 달력이 열린다.
            DateSelector(
                selectedDate = viewModel.selectedDate,
                counts = counts,
                totalCount = viewModel.broadcastTotalCount,
                onClick = { showCalendar = true }
            )

            // 지역 칩: 전국을 8개 권역(서울·인천·경기·강원·충청·전라·경상·제주)으로 묶어 거른다.
            // 날짜·방송사·프로그램 필터와 AND 로 함께 걸린다.
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "r:all") {
                    FilterChip(
                        selected = viewModel.selectedRegion == null,
                        onClick = { viewModel.selectedRegion = null },
                        label = { Text("전체") }
                    )
                }
                items(viewModel.regionOptions, key = { "r:$it" }) { region ->
                    FilterChip(
                        selected = viewModel.selectedRegion == region,
                        onClick = {
                            viewModel.selectedRegion =
                                if (viewModel.selectedRegion == region) null else region
                        },
                        label = { Text(region) }
                    )
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "b:all") {
                    FilterChip(
                        selected = viewModel.broadcaster == null,
                        onClick = { viewModel.broadcaster = null },
                        label = { Text("방송사 전체") }
                    )
                }
                items(viewModel.broadcasterOptions, key = { "b:$it" }) { name ->
                    FilterChip(
                        selected = viewModel.broadcaster == name,
                        onClick = {
                            viewModel.broadcaster = if (viewModel.broadcaster == name) null else name
                        },
                        label = { Text(name) }
                    )
                }
            }

            // 프로그램 칩: 데이터에 있는 맛집 프로그램이 빠짐없이 나온다.
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "p:all") {
                    FilterChip(
                        selected = viewModel.selectedProgram == null,
                        onClick = { viewModel.selectedProgram = null },
                        label = { Text("프로그램 전체") }
                    )
                }
                items(viewModel.programOptions, key = { "p:$it" }) { program ->
                    FilterChip(
                        selected = viewModel.selectedProgram == program,
                        onClick = {
                            viewModel.selectedProgram =
                                if (viewModel.selectedProgram == program) null else program
                        },
                        label = { Text(BroadcastFilters.programShortName(program)) }
                    )
                }
            }
        } else {
            // 미쉐린 등급 칩: 전체 · 미쉐린 3스타 · 미쉐린 2스타 · 미쉐린 1스타 · 빕 구르망
            LazyRow(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "g:all") {
                    FilterChip(
                        selected = viewModel.selectedGrade == null,
                        onClick = { viewModel.selectedGrade = null },
                        label = { Text("전체") }
                    )
                }
                items(BroadcastFilters.MICHELIN_GRADE_ORDER, key = { "g:$it" }) { grade ->
                    FilterChip(
                        selected = viewModel.selectedGrade == grade,
                        onClick = {
                            viewModel.selectedGrade =
                                if (viewModel.selectedGrade == grade) null else grade
                        },
                        label = { Text(grade) }
                    )
                }
            }

            // 미쉐린 지역 칩: 전체 · 서울 · 부산
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "mc:all") {
                    FilterChip(
                        selected = viewModel.selectedCity == null,
                        onClick = { viewModel.selectedCity = null },
                        label = { Text("전체") }
                    )
                }
                items(BroadcastFilters.MICHELIN_CITIES, key = { "mc:$it" }) { city ->
                    FilterChip(
                        selected = viewModel.selectedCity == city,
                        onClick = {
                            viewModel.selectedCity =
                                if (viewModel.selectedCity == city) null else city
                        },
                        label = { Text(city) }
                    )
                }
            }
        }

        if (viewModel.loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${items.size}곳",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (michelinMode) "미쉐린 가이드 서울 & 부산 2026" else viewModel.dataSourceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "갱신 " + viewModel.lastUpdatedLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 미쉐린 탭 상단 비공식 면책 안내(v0.8.1): 미쉐린 가이드와 제휴·관계가 없음을 알린다.
        if (michelinMode) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            ) {
                Text(
                    text = "본 앱은 미쉐린 가이드(MICHELIN Guide)와 제휴·관련 없는 비공식 정보 앱입니다.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        // 목록/빈 화면은 배너 위의 남은 공간만 차지한다(weight(1f)) → 배너가 콘텐츠를 가리지 않는다.
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (items.isEmpty()) {
                if (michelinMode) {
                    EmptyState(
                        title = "조건에 맞는 미쉐린 레스토랑이 없어요",
                        body = "등급·지역 칩을 '전체'로 바꿔 보세요. 2026 미쉐린 가이드 서울·부산 셀렉션에서 선정한 곳만 모았습니다."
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
                            "\n방송이 없는 날이거나 수집 전일 수 있습니다. 지역·방송사·프로그램 칩을 '전체'로 바꿔 보세요."
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items,
                        key = { (if (michelinMode) "m:" else "b:") + it.id },
                        contentType = { "broadcast-card" }
                    ) { item ->
                        BroadcastCard(
                            item = item,
                            isFavorite = viewModel.isFavorite(item.id),
                            onOpen = { onOpen(item) },
                            onToggleFavorite = { viewModel.toggleFavorite(item.id) }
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

/** 맨 위 대분류 세그먼트: 방송·유튜브 | 미쉐린 */
@Composable
private fun CategoryTabs(
    selected: FeedCategory,
    onSelect: (FeedCategory) -> Unit
) {
    val categories = listOf(FeedCategory.BROADCAST, FeedCategory.MICHELIN)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        categories.forEach { category ->
            val active = category == selected
            Surface(
                onClick = { onSelect(category) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                tonalElevation = 0.dp
            ) {
                Text(
                    text = category.label,
                    modifier = Modifier.padding(vertical = 10.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** 상단 날짜 선택 버튼. 현재 선택된 날짜(또는 전체 날짜)와 건수를 보여주고 누르면 달력을 연다. */
@Composable
private fun DateSelector(
    selectedDate: String?,
    counts: Map<String, Int>,
    totalCount: Int,
    onClick: () -> Unit
) {
    val selected = selectedDate != null
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colorScheme.primaryContainer.copy(alpha = 0.55f) else colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) colorScheme.primary.copy(alpha = 0.45f) else colorScheme.outlineVariant
        ),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = CalendarGrid.selectorTitle(selectedDate, counts),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = CalendarGrid.selectorSubtitle(selectedDate, counts, totalCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Filled.ArrowDropDown,
                contentDescription = "달력에서 날짜 선택",
                tint = colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun EmptyState(title: String, body: String) {
    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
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
