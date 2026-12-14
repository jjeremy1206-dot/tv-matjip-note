package com.tvmatjip.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tvmatjip.android.data.BroadcastItem
import com.tvmatjip.android.ui.AppViewModel
import com.tvmatjip.android.ui.components.BroadcastCard

/** 찜: 가보고 싶은 맛집 모아보기 */
@Composable
fun FavoritesScreen(
    viewModel: AppViewModel,
    onOpen: (BroadcastItem) -> Unit
) {
    val favorites = viewModel.favoriteItems

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "찜한 맛집 ${favorites.size}곳",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
        )

        if (favorites.isEmpty()) {
            EmptyState(
                title = "아직 찜한 맛집이 없어요",
                body = "방송 맛집 카드나 상세 화면에서 별표를 누르면 여기에 모입니다."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(favorites, key = { "fav-" + it.id }) { item ->
                    BroadcastCard(
                        item = item,
                        isFavorite = true,
                        onOpen = { onOpen(item) },
                        onToggleFavorite = { viewModel.toggleFavorite(item.id) }
                    )
                }
            }
        }
    }
}
