package com.tvmatjip.android.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tvmatjip.android.data.BroadcastFilters
import com.tvmatjip.android.data.BroadcastItem
import com.tvmatjip.android.ui.AppViewModel
import com.tvmatjip.android.ui.components.BroadcastCard

/** 홈: 날짜 칩 + 방송사 칩 + 방송 맛집 목록 */
@Composable
fun HomeScreen(
    viewModel: AppViewModel,
    onOpen: (BroadcastItem) -> Unit
) {
    val items = viewModel.homeItems
    val counts = BroadcastFilters.countByDate(viewModel.feed.items)

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = viewModel.selectedDate == null,
                    onClick = { viewModel.selectedDate = null },
                    label = { Text("전체") }
                )
            }
            items(viewModel.dateOptions) { date ->
                FilterChip(
                    selected = viewModel.selectedDate == date,
                    onClick = {
                        viewModel.selectedDate = if (viewModel.selectedDate == date) null else date
                    },
                    label = {
                        Text(
                            BroadcastFilters.dateChipLabel(date) +
                                (counts[date]?.let { " · $it" } ?: "")
                        )
                    }
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = viewModel.broadcaster == null,
                    onClick = { viewModel.broadcaster = null },
                    label = { Text("방송사 전체") }
                )
            }
            items(viewModel.broadcasterOptions) { name ->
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
            item {
                FilterChip(
                    selected = viewModel.selectedProgram == null,
                    onClick = { viewModel.selectedProgram = null },
                    label = { Text("프로그램 전체") }
                )
            }
            items(viewModel.programOptions) { program ->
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
                text = viewModel.dataSourceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "갱신 " + viewModel.lastUpdatedLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (items.isEmpty()) {
            EmptyState(
                title = "이 날짜에는 아직 정보가 없어요",
                body = BroadcastFilters.emptyMessage(
                    viewModel.selectedDate,
                    viewModel.broadcaster,
                    viewModel.selectedProgram
                ) +
                    "\n방송이 없는 날이거나 수집 전일 수 있습니다. 방송사·프로그램 칩을 '전체'로 바꿔 보세요."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { item ->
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
