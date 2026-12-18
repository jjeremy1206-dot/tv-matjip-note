package com.tvmatjip.android.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.tvmatjip.android.ui.AppViewModel
import com.tvmatjip.android.util.Links

/** 설정: 데이터 출처/갱신 시각 확인, 원격 JSON 피드 주소 관리 */
@Composable
fun SettingsScreen(
    viewModel: AppViewModel,
    onMessage: (String) -> Unit
) {
    var url by remember(viewModel.remoteUrl) { mutableStateOf(viewModel.remoteUrl) }
    val context = LocalContext.current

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
