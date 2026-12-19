package com.tvmatjip.android.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tvmatjip.android.R
import com.tvmatjip.android.data.BroadcastItem
import com.tvmatjip.android.notify.NewBroadcastNotifier
import com.tvmatjip.android.notify.NotificationPrefs
import com.tvmatjip.android.ui.components.DetailSheet
import com.tvmatjip.android.ui.screens.FavoritesScreen
import com.tvmatjip.android.ui.screens.HomeScreen
import com.tvmatjip.android.ui.screens.MapScreen
import com.tvmatjip.android.ui.screens.SearchScreen
import com.tvmatjip.android.ui.screens.SettingsScreen
import kotlinx.coroutines.launch

private data class TabItem(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvMatjipApp(
    viewModel: AppViewModel = viewModel(),
    openDate: String? = null,
    onOpenDateConsumed: () -> Unit = {}
) {
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var detailItem by remember { mutableStateOf<BroadcastItem?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Android 13+ 알림 권한: 기본 ON 인 '매일 밤 새 맛집 알림'이 바로 동작하도록 첫 실행에 한 번만 묻는다.
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* 거부해도 앱은 그대로 쓸 수 있다. 설정 화면에서 다시 요청할 수 있다. */ }
    LaunchedEffect(Unit) {
        if (NotificationPrefs.isEnabled(context) &&
            NewBroadcastNotifier.needsRuntimePermission(context) &&
            !NotificationPrefs.wasPermissionAsked(context)
        ) {
            NotificationPrefs.setPermissionAsked(context)
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // 알림을 탭해 열렸을 때: 홈 탭으로 가서 그 방영일 목록을 보여 준다.
    LaunchedEffect(openDate) {
        if (openDate != null) {
            tabIndex = 0
            viewModel.openDateFromNotification(openDate)
            onOpenDateConsumed()
        }
    }

    val pendingMessage = viewModel.message
    LaunchedEffect(pendingMessage) {
        if (pendingMessage != null) {
            snackbarHostState.showSnackbar(pendingMessage)
            viewModel.consumeMessage()
        }
    }

    val tabs = listOf(
        TabItem("홈", Icons.Filled.Home),
        TabItem("지도", Icons.Filled.Map),
        TabItem("검색", Icons.Filled.Search),
        TabItem("찜", Icons.Filled.Star),
        TabItem("설정", Icons.Filled.Settings)
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.ic_brand_logo),
                            contentDescription = "TV맛집노트 로고",
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "TV맛집노트",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "TV에 나온 맛집을 날짜별로",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "방송 데이터 새로고침")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = tabIndex == index,
                        onClick = { tabIndex = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (tabIndex) {
                0 -> HomeScreen(viewModel = viewModel, onOpen = { detailItem = it })
                1 -> MapScreen(
                    viewModel = viewModel,
                    onOpen = { detailItem = it },
                    onMessage = { text -> scope.launch { snackbarHostState.showSnackbar(text) } }
                )
                2 -> SearchScreen(viewModel = viewModel, onOpen = { detailItem = it })
                3 -> FavoritesScreen(viewModel = viewModel, onOpen = { detailItem = it })
                else -> SettingsScreen(viewModel = viewModel, onMessage = { text ->
                    scope.launch { snackbarHostState.showSnackbar(text) }
                })
            }
        }
    }

    detailItem?.let { item ->
        DetailSheet(
            item = item,
            isFavorite = viewModel.isFavorite(item.id),
            onToggleFavorite = { viewModel.toggleFavorite(item.id) },
            onDismiss = { detailItem = null },
            onMessage = { text -> scope.launch { snackbarHostState.showSnackbar(text) } }
        )
    }
}
