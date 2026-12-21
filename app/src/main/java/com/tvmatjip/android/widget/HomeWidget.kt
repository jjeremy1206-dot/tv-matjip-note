package com.tvmatjip.android.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.tvmatjip.android.MainActivity

/**
 * 홈 위젯(v0.9.0, Jetpack Glance).
 *
 * 최근 방송일 맛집 3곳과 실제 방송일을 보여 주고, 탭하면 앱 홈(MainActivity)으로 연다.
 * 원격 JSON 을 위젯에서 직접 받지 않고 앱이 저장해 둔 로컬 캐시([HomeWidgetCache])만 읽는다.
 * 데이터가 갱신되면 [HomeWidgetUpdater.sync] 가 캐시를 다시 쓰고 이 위젯을 갱신한다.
 */
class HomeWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = HomeWidgetCache.read(context)
        provideContent {
            HomeWidgetContent(snapshot)
        }
    }
}

class HomeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HomeWidget()
}

private val BRAND = Color(0xFFE8462F)
private val BACKGROUND = Color(0xFFFFFBF8)
private val TEXT_MAIN = Color(0xFF221A17)
private val TEXT_MUTED = Color(0xFF52443F)

@Composable
private fun HomeWidgetContent(snapshot: WidgetSnapshot?) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(BACKGROUND))
            .appWidgetBackground()
            .cornerRadius(20.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Vertical.Top,
        horizontalAlignment = Alignment.Horizontal.Start
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Text(
                text = "TV맛집노트",
                style = TextStyle(
                    color = ColorProvider(BRAND),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            Text(
                text = snapshot?.header ?: WidgetLogic.HEADER_PREFIX,
                style = TextStyle(
                    color = ColorProvider(TEXT_MAIN),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
        Spacer(modifier = GlanceModifier.height(6.dp))

        if (snapshot == null || snapshot.items.isEmpty()) {
            Text(
                text = "앱을 열어 맛집 데이터를 불러와 주세요",
                style = TextStyle(color = ColorProvider(TEXT_MUTED), fontSize = 12.sp),
                maxLines = 2
            )
        } else {
            snapshot.items.forEach { item ->
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.Vertical.Top,
                    horizontalAlignment = Alignment.Horizontal.Start
                ) {
                    Text(
                        text = item.name,
                        style = TextStyle(
                            color = ColorProvider(TEXT_MAIN),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    val sub = listOf(item.region, item.program, item.dateChip)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (sub.isNotBlank()) {
                        Text(
                            text = sub,
                            style = TextStyle(color = ColorProvider(TEXT_MUTED), fontSize = 11.sp),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
