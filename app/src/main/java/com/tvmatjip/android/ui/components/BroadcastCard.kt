package com.tvmatjip.android.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tvmatjip.android.data.BroadcastFilters
import com.tvmatjip.android.data.BroadcastItem

/** 홈/검색/찜 목록에서 쓰는 카드. 방송사·프로그램·상호·지역·메뉴·요약을 한눈에. */
@Composable
fun BroadcastCard(
    item: BroadcastItem,
    isFavorite: Boolean,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    /** "내 주변" 거리순 정렬(v0.9.0)일 때의 거리 라벨. 예: "약 1.2km" */
    distanceLabel: String? = null
) {
    val michelin = BroadcastFilters.isMichelin(item)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpen() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BroadcasterBadge(item.broadcaster)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (michelin) {
                        item.channel
                    } else {
                        buildString {
                            append(item.program)
                            if (item.episode.isNotBlank()) append(" ").append(item.episode)
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                // 미쉐린은 방영일 날짜 대신 "미쉐린 3스타 · 서울" / "빕 구르망 · 부산" 라벨을 보여 준다.
                Text(
                    text = BroadcastFilters.headlineLabel(item),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (michelin) FontWeight.Bold else null,
                    color = if (michelin) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(onClick = onToggleFavorite, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isFavorite) "찜 해제" else "찜하기",
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = item.restaurant,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = if (michelin) {
                    item.address.ifBlank { item.region }
                } else {
                    buildString {
                        if (!distanceLabel.isNullOrBlank()) append("📍 ").append(distanceLabel).append(" · ")
                        append(item.region)
                        if (item.corner.isNotBlank()) append(" · ").append(item.corner)
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (michelin) 2 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis
            )

            if (item.mainMenu.isNotBlank()) {
                Text(
                    text = "🍽 " + item.mainMenu,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.summary.isNotBlank()) {
                Text(
                    text = item.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
