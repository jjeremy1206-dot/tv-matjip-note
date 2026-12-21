package com.tvmatjip.android.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tvmatjip.android.BuildConfig
import com.tvmatjip.android.R
import com.tvmatjip.android.data.BroadcastFilters
import com.tvmatjip.android.notify.NewBroadcastNotifier
import com.tvmatjip.android.notify.NotificationLogic
import com.tvmatjip.android.ui.AppViewModel
import com.tvmatjip.android.util.Links

/** 설정: 데이터 출처/갱신 시각 확인, 원격 JSON 피드 주소, 새 맛집 알림 관리 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: AppViewModel,
    onMessage: (String) -> Unit
) {
    var url by remember(viewModel.remoteUrl) { mutableStateOf(viewModel.remoteUrl) }
    val context = LocalContext.current
    var hasNotifPermission by remember { mutableStateOf(NewBroadcastNotifier.hasPermission(context)) }

    // 설정을 열 때 알림 권한 허용 상태를 다시 읽는다.
    LaunchedEffect(Unit) {
        hasNotifPermission = NewBroadcastNotifier.hasPermission(context)
    }

    // 알림 스위치를 켜다가 권한이 없으면 Android 13+ 런타임 권한을 요청한다.
    val enablePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = NewBroadcastNotifier.hasPermission(context)
        if (granted) {
            viewModel.updateNotificationsEnabled(true)
            onMessage("매일 밤 새 맛집 알림을 켰습니다.")
        } else {
            onMessage("알림 권한이 없어 알림을 켜지 못했어요. 기기 설정에서 알림을 허용해 주세요.")
        }
    }

    // 테스트 알림 버튼을 누르다가 권한이 없으면 먼저 권한을 묻는다.
    val testPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = NewBroadcastNotifier.hasPermission(context)
        if (granted) {
            viewModel.runNotificationCheck { message -> onMessage(message) }
        } else {
            onMessage("알림 권한을 허용해야 테스트 알림을 띄울 수 있어요.")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsCard(title = "데이터 상태") {
            StatusLine("출처", viewModel.dataSourceLabel)
            StatusLine("마지막 갱신", viewModel.lastUpdatedLabel)
            StatusLine("수집된 맛집", "${viewModel.totalCount}곳")
            StatusLine("방영일", viewModel.dateRangeLabel)
        }

        // ── 매일 밤 새 맛집 알림 (v0.7.0) ────────────────────────────────
        SettingsCard(title = "매일 밤 새 맛집 알림") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "매일 밤 새 맛집 알림",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "매일 밤 9시 40분(KST) 이후 새 방영분이 올라오면 알려드려요. " +
                            "서버·푸시 비용 없이 기기에서 직접 확인합니다.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = viewModel.notificationsEnabled,
                    onCheckedChange = { checked ->
                        if (!checked) {
                            viewModel.updateNotificationsEnabled(false)
                            onMessage("매일 밤 새 맛집 알림을 껐습니다.")
                        } else if (NewBroadcastNotifier.needsRuntimePermission(context)) {
                            enablePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.updateNotificationsEnabled(true)
                            hasNotifPermission = NewBroadcastNotifier.hasPermission(context)
                            onMessage("매일 밤 새 맛집 알림을 켰습니다.")
                        }
                    }
                )
            }

            if (viewModel.notificationsEnabled && !hasNotifPermission) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "알림 권한이 허용되지 않아 알림이 표시되지 않아요. 알림을 받으려면 권한을 허용해 주세요.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
                if (NewBroadcastNotifier.needsRuntimePermission(context)) {
                    TextButton(onClick = {
                        enablePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }) { Text("알림 권한 허용") }
                } else {
                    TextButton(onClick = { openAppNotificationSettings(context) }) {
                        Text("기기 알림 설정 열기")
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "관심 알림 조건 (여러 개 선택 가능)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                "아무것도 고르지 않으면 모든 새 맛집을 알려드려요. 시도나 프로그램을 고르면 그 조건에 맞는 새 맛집만 알려드려요. " +
                    "시도와 프로그램을 함께 고르면 둘 다 맞는 곳만 알려드려요.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(8.dp))
            Text(
                "시도 (관심 지역)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BroadcastFilters.REGION_ORDER.forEach { region ->
                    val selected = region in viewModel.notificationRegions
                    FilterChip(
                        selected = selected,
                        onClick = {
                            viewModel.toggleNotificationRegion(region)
                            onMessage(
                                if (selected) "알림 관심 지역에서 $region 뺐어요"
                                else "알림 관심 지역에 $region 추가했어요"
                            )
                        },
                        label = { Text(region) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "프로그램",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                viewModel.programOptions.forEach { program ->
                    val selected = program in viewModel.notificationPrograms
                    val shortName = BroadcastFilters.programShortName(program)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            viewModel.toggleNotificationProgram(program)
                            onMessage(
                                if (selected) "알림 관심 프로그램에서 $shortName 뺐어요"
                                else "알림 관심 프로그램에 $shortName 추가했어요"
                            )
                        },
                        label = { Text(shortName) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            val filter = viewModel.notificationFilter
            Text(
                text = if (filter.isEmpty) {
                    "현재 조건: 없음 — 모든 새 맛집 알림"
                } else {
                    "현재 조건: ${NotificationLogic.conditionLabel(filter)}" +
                        " (해당 맛집 ${NotificationLogic.countForFilter(viewModel.broadcastItems, filter)}곳)"
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            if (!filter.isEmpty) {
                TextButton(onClick = {
                    viewModel.clearNotificationFilter()
                    onMessage("알림 관심 조건을 모두 풀었어요. 이제 모든 새 맛집을 알려드려요.")
                }) {
                    Text("관심 조건 모두 해제 (전체 알림)")
                }
            }

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    if (NewBroadcastNotifier.needsRuntimePermission(context)) {
                        testPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.runNotificationCheck { message -> onMessage(message) }
                    }
                },
                enabled = !viewModel.notificationChecking,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (viewModel.notificationChecking) "최신 방송 확인 중..." else "지금 새 맛집 확인 / 테스트 알림")
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "지금 원격 피드를 확인해 알림을 바로 한 번 띄워 보여 드려요. " +
                    "새 방영분이 없으면 최신 방영일 기준 테스트 알림을 보냅니다.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SettingsCard(title = "원격 JSON 피드") {
            Text(
                text = "GitHub Actions 수집기가 매일 저녁 갱신하는 broadcasts.json 주소입니다. " +
                    "기본 주소가 미리 들어 있어 앱을 열면 최신 방송 데이터를 자동으로 확인하고, " +
                    "오프라인이거나 주소가 비어 있으면 내장 데이터로 안전하게 돌아갑니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("피드 URL") },
                placeholder = { Text(AppViewModel.DEFAULT_FEED_URL) }
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        viewModel.updateRemoteUrl(url)
                        viewModel.refresh()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (url.isBlank()) "주소 저장" else "저장 후 새로고침")
                }
                OutlinedButton(
                    onClick = { viewModel.refresh() },
                    enabled = !viewModel.loading,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("새로고침")
                }
            }
            TextButton(onClick = {
                viewModel.restoreDefaultRemoteUrl()
                url = AppViewModel.DEFAULT_FEED_URL
                onMessage("기본 피드 주소로 되돌리고 새로고침했습니다.")
            }) {
                Text("기본 피드 주소로 되돌리기")
            }
            TextButton(onClick = {
                viewModel.updateRemoteUrl("")
                url = ""
                viewModel.resetToAsset()
                onMessage("원격 주소를 지우고 내장 데이터로 되돌렸습니다.")
            }) {
                Text("원격 주소 지우고 내장 데이터로 되돌리기")
            }
        }

        SettingsCard(title = "자동 수집 파이프라인") {
            Text(
                text = "서버 비용 없이 GitHub Actions(매일 저녁 실행) + GitHub Pages 로 " +
                    "broadcasts.json 을 갱신하는 수집기 초안이 프로젝트의 collector/ 폴더에 들어 있습니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "· collector/fetch_broadcasts.py — 방송사 공개 자료/보도에서 사실 정보만 추출\n" +
                    "· collector/update-broadcasts.yml — GitHub Actions 워크플로 예시\n" +
                    "· collector/README.md — 저작권 안전 원칙과 운영 방법",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SettingsCard(title = "개인정보처리방침") {
            Text(
                text = "TV맛집노트는 회원가입·로그인 없이 이름·전화번호 같은 개인정보를 수집하지 않습니다. " +
                    "찜·설정값은 기기에만 저장되고, 방송 맛집 목록(broadcasts.json)을 불러옵니다. " +
                    "'내 주변'을 눌렀을 때만 대략적 위치(ACCESS_COARSE_LOCATION)를 허용해 거리를 기기 안에서 계산하며, " +
                    "위치는 저장하거나 서버로 보내지 않습니다. 홈 위젯은 기기에 저장된 최신 목록을 보여줍니다. " +
                    "하단 배너 광고는 Google AdMob 이 게재하며, 광고 식별자(ADID)가 맞춤형 광고에 사용될 수 있습니다. " +
                    "자세한 내용과 맞춤형 광고 거부 방법은 방침에서 확인하세요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    if (!Links.openPrivacyPolicy(context)) {
                        onMessage("브라우저를 열지 못했습니다.")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("개인정보처리방침 보기")
            }
        }

        SettingsCard(title = "미쉐린 가이드 안내") {
            Text(
                text = "본 앱은 미쉐린 가이드(MICHELIN Guide)와 제휴·관련 없는 비공식 정보 앱입니다. " +
                    "미쉐린 등급·선정 정보는 2026 미쉐린 가이드 서울·부산 공개 발표를 사실대로 정리한 것이며, " +
                    "가이드의 공식 설명·사진·평가는 사용하지 않습니다. 선정·영업 정보는 달라질 수 있으니 방문 전 확인하세요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SettingsCard(title = "정보 원칙") {
            Text(
                text = "방송사·프로그램·방영일·상호·주소·대표 메뉴 같은 사실 정보만 담고, " +
                    "방송사 보도 화면·원문을 복제하지 않습니다. 각 항목에는 확인한 출처 링크가 붙습니다. " +
                    "방송 직후에는 가게 사정으로 영업시간·메뉴가 달라질 수 있으니 방문 전 전화 확인을 권합니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.ic_brand_logo),
                    contentDescription = "TV맛집노트 로고",
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "TV맛집노트 ${BuildConfig.VERSION_NAME} · com.tvmatjip.android",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String) {
    Row(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp)
        )
        Text(text = value, style = MaterialTheme.typography.bodySmall)
    }
}

/** 기기 설정의 이 앱 알림 화면을 연다(시스템에서 알림이 꺼져 있을 때). */
private fun openAppNotificationSettings(context: Context) {
    runCatching {
        val intent = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
