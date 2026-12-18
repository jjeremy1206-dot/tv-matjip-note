package com.tvmatjip.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvmatjip.android.data.CalendarDay
import com.tvmatjip.android.data.CalendarGrid
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 날짜 선택 달력 바텀시트.
 *
 * - 월 단위로 이동(데이터가 있는 가장 이른 달 ~ 늦은 달)
 * - 방영 데이터가 있는 날짜는 방영 건수 배지를 달고, 없는 날짜는 흐리게 비활성
 * - 날짜를 누르면 그 날짜로 필터링하고 바로 닫힌다
 * - 하단 '전체 날짜 보기' 로 날짜 필터를 해제한다
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateCalendarSheet(
    selectedDate: String?,
    counts: Map<String, Int>,
    onSelectDate: (String?) -> Unit,
    onDismiss: () -> Unit,
    today: LocalDate = LocalDate.now()
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val range = remember(counts) { CalendarGrid.monthRange(counts) }
    var month by remember { mutableStateOf(CalendarGrid.initialMonth(selectedDate, today, range)) }
    val cells = remember(month, counts) { CalendarGrid.monthCells(month, counts) }
    val daysWithData = remember(month, counts) { CalendarGrid.daysWithData(month, counts) }

    // 필터를 적용한 뒤 시트를 부드럽게 내린다.
    fun choose(dateIso: String?) {
        onSelectDate(dateIso)
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            // 제목 + 현재 선택 안내
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "날짜 선택",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = selectedDate?.let { CalendarGrid.fullDateLabel(it) } ?: "전체 날짜",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(6.dp))

            // 월 이동
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        month = CalendarGrid.shiftMonth(month, -1, range?.first, range?.second)
                    },
                    enabled = CalendarGrid.canGoPrev(month, range?.first)
                ) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = "이전 달")
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = CalendarGrid.monthTitle(month),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = if (daysWithData > 0) "방영 있는 날 $daysWithData 일" else "이 달에는 방영 정보가 없어요",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        month = CalendarGrid.shiftMonth(month, 1, range?.first, range?.second)
                    },
                    enabled = CalendarGrid.canGoNext(month, range?.second)
                ) {
                    Icon(Icons.Filled.ChevronRight, contentDescription = "다음 달")
                }
            }

            Spacer(Modifier.height(6.dp))

            // 요일 머리글 (일요일 시작)
            Row(modifier = Modifier.fillMaxWidth()) {
                CalendarGrid.WEEKDAYS.forEachIndexed { index, label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = when (index) {
                            0 -> MaterialTheme.colorScheme.primary
                            6 -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // 날짜 칸 (7열 × 주)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                cells.chunked(7).forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { cell ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (cell != null) {
                                    CalendarDayCell(
                                        cell = cell,
                                        selected = cell.iso == selectedDate,
                                        isToday = cell.date == today,
                                        onClick = { choose(cell.iso) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "날짜 아래 숫자는 그 날 방영한 맛집 수예요.\n흐린 날짜는 아직 방영 정보가 없어요.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { choose(null) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("전체 날짜 보기")
                }
                TextButton(onClick = onDismiss) {
                    Text("닫기")
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    cell: CalendarDay,
    selected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit
) {
    val hasData = cell.hasData
    val colorScheme = MaterialTheme.colorScheme
    val background = if (selected) colorScheme.primary else Color.Transparent
    val dayColor = when {
        selected -> colorScheme.onPrimary
        hasData -> colorScheme.onSurface
        else -> colorScheme.onSurface.copy(alpha = 0.28f)
    }
    val accent = if (selected) colorScheme.onPrimary else colorScheme.primary
    val border = if (isToday && !selected) BorderStroke(1.dp, colorScheme.primary) else null
    val description = if (hasData) {
        "${cell.date.monthValue}월 ${cell.dayOfMonth}일, 맛집 ${cell.count}곳"
    } else {
        "${cell.date.monthValue}월 ${cell.dayOfMonth}일, 방영 정보 없음"
    }

    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(background)
            .then(if (border != null) Modifier.border(border, CircleShape) else Modifier)
            .clickable(enabled = hasData, onClickLabel = "날짜 선택", onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = cell.dayOfMonth.toString(),
                fontSize = 14.sp,
                lineHeight = 16.sp,
                fontWeight = if (hasData || selected) FontWeight.SemiBold else FontWeight.Normal,
                color = dayColor
            )
            if (hasData) {
                Text(
                    text = cell.count.toString(),
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            } else {
                // 숫자가 없는 날도 요일 줄이 맞도록 빈 줄을 둔다.
                Spacer(Modifier.height(11.dp))
            }
        }
    }
}
