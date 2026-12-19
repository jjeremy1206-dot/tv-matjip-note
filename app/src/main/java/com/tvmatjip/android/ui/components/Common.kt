package com.tvmatjip.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 방송사 배지 색. 방송사 이름으로 찾고, 모르는 곳은 회색 계열로 둔다. */
fun broadcasterColor(broadcaster: String): Color = when (broadcaster.uppercase()) {
    "SBS" -> Color(0xFF1B62C8)
    "KBS", "KBS2", "KBS1" -> Color(0xFF2E7D32)
    "MBC" -> Color(0xFFC62828)
    "MBN" -> Color(0xFF6A1B9A)
    "JTBC" -> Color(0xFF00695C)
    "TVN" -> Color(0xFF37474F)
    "채널A" -> Color(0xFFAD1457)
    "EBS" -> Color(0xFFEF6C00)
    "유튜브" -> Color(0xFFC4302B)
    "미쉐린" -> Color(0xFFB01E28)
    else -> Color(0xFF5D4037)
}

@Composable
fun BroadcasterBadge(broadcaster: String, modifier: Modifier = Modifier) {
    val color = broadcasterColor(broadcaster)
    Text(
        text = broadcaster,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
fun MetaChip(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 11.sp,
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
fun BadgeRow(vararg labels: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.filter { it.isNotBlank() }.forEach { MetaChip(it) }
    }
}
