package com.tvmatjip.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tvmatjip.android.data.BroadcastFilters
import com.tvmatjip.android.data.BroadcastItem
import com.tvmatjip.android.data.MapMarkers
import com.tvmatjip.android.util.Links

/** 상세 보기 시트: 방송 정보 + 주소/전화 + 지도 3종 + 출처 + 찜. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailSheet(
    item: BroadcastItem,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val michelin = BroadcastFilters.isMichelin(item)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(Modifier.weight(1f))
                // 미쉐린은 "미쉐린 3스타 · 서울" / "빕 구르망 · 부산" 처럼 보여 주고, '방송' 문구를 붙이지 않는다.
                Text(
                    text = if (michelin) BroadcastFilters.headlineLabel(item)
                    else BroadcastFilters.dateChipLabel(item.airDate) + " 방송",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (michelin) FontWeight.Bold else null,
                    color = if (michelin) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = item.restaurant,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MetaChip(item.region)
                if (item.corner.isNotBlank()) MetaChip(item.corner)
                if (item.channel.isNotBlank()) MetaChip(item.channel)
            }

            Button(
                onClick = onToggleFavorite,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(if (isFavorite) "찜한 맛집 (눌러서 해제)" else "가보고 싶어요 · 찜하기")
            }

            if (item.mainMenu.isNotBlank() || item.priceNote.isNotBlank()) {
                HorizontalDivider()
                LabeledLine("대표 메뉴", item.mainMenu)
                if (item.priceNote.isNotBlank()) {
                    LabeledLine(if (michelin) "등급 · 요리" else "가격", item.priceNote)
                }
            }

            // 블로그 연동: 사진·메뉴판을 바로 볼 수 있게 상세 화면 위쪽에 눈에 띄게 둔다.
            HorizontalDivider()
            Text(
                text = "사진·메뉴 바로 보기",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = {
                    if (!Links.openBlog(context, item)) onMessage("블로그를 열지 못했습니다.")
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("📝 블로그 후기 (사진·메뉴)")
            }
            if (item.blogUrl.isBlank()) {
                Text(
                    text = "확인된 후기 글 주소가 없어 네이버 블로그 검색으로 연결됩니다. 검색 결과에서 사진과 메뉴판을 바로 볼 수 있습니다.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = {
                    if (!Links.openNaverBlogSearch(context, item)) {
                        onMessage("네이버 블로그 검색을 열지 못했습니다.")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("네이버 블로그 후기 검색") }

            if (item.address.isNotBlank()) {
                HorizontalDivider()
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Filled.Place,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("주소", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(item.address, style = MaterialTheme.typography.bodyMedium)
                        if (MapMarkers.isApproximatePrecision(item.coordPrecision)) {
                            Text(
                                text = "📍 ${MapMarkers.APPROXIMATE_LABEL} · 동·구 단위 근사 좌표라 실제 가게와 차이가 있을 수 있어요",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(onClick = {
                        val copied = Links.copy(context, item.address, "주소")
                        onMessage(if (copied) "주소를 복사했습니다." else "주소를 복사하지 못했습니다.")
                    }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("복사")
                    }
                }
            }

            if (item.phone.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Phone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("전화", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(item.phone, style = MaterialTheme.typography.bodyMedium)
                    }
                    TextButton(onClick = {
                        val opened = Links.dial(context, item.phone)
                        if (!opened) onMessage("전화 앱을 열지 못했습니다.")
                    }) {
                        Text("전화 걸기")
                    }
                }
            }

            Spacer(Modifier.size(2.dp))
            Text("지도에서 열기", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { if (!Links.openNaverMap(context, item)) onMessage("네이버 지도를 열지 못했습니다.") },
                    modifier = Modifier.weight(1f)
                ) { Text("네이버", style = MaterialTheme.typography.labelLarge) }
                OutlinedButton(
                    onClick = { if (!Links.openKakaoMap(context, item)) onMessage("카카오맵을 열지 못했습니다.") },
                    modifier = Modifier.weight(1f)
                ) { Text("카카오", style = MaterialTheme.typography.labelLarge) }
                OutlinedButton(
                    onClick = { if (!Links.openGoogleMap(context, item)) onMessage("구글 지도를 열지 못했습니다.") },
                    modifier = Modifier.weight(1f)
                ) { Text("구글", style = MaterialTheme.typography.labelLarge) }
            }

            if (item.summary.isNotBlank()) {
                HorizontalDivider()
                Text(if (michelin) "미쉐린 소개" else "방송 소개", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(item.summary, style = MaterialTheme.typography.bodyMedium)
            }

            val sourceUrl = item.sourceUrl
            if (sourceUrl.isNotBlank()) {
                TextButton(
                    onClick = { if (!Links.openUrl(context, sourceUrl)) onMessage("출처 링크를 열지 못했습니다.") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("출처 열기" + if (item.sourceName.isNotBlank()) " · ${item.sourceName}" else "")
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = (if (michelin) {
                        "미쉐린 가이드 공식 페이지와 카카오 장소 정보로 확인한 사실만 담았습니다"
                    } else {
                        "방영 정보는 방송사 공개 자료와 보도로 확인한 사실만 담았습니다"
                    }) +
                        if (item.verifiedAt.isNotBlank()) " (확인일 ${item.verifiedAt})" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 미쉐린 상세 비공식 면책 안내(v0.8.1): 미쉐린 가이드와 제휴·관계가 없음을 알린다.
            if (michelin) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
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
        }
    }
}

@Composable
private fun LabeledLine(label: String, value: String) {
    if (value.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
