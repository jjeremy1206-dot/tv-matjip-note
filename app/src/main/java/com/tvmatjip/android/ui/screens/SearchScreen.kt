package com.tvmatjip.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.tvmatjip.android.data.BroadcastItem
import com.tvmatjip.android.ui.AppViewModel
import com.tvmatjip.android.ui.components.BroadcastCard

/** 검색: 가게명·지역·메뉴·프로그램명으로 찾기 */
@Composable
fun SearchScreen(
    viewModel: AppViewModel,
    onOpen: (BroadcastItem) -> Unit
) {
    val results = viewModel.searchResults

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = viewModel.query,
            onValueChange = { viewModel.query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            singleLine = true,
            label = { Text("가게명·지역·메뉴·프로그램 검색") },
            placeholder = { Text("예: 성수, 족발, 생방송 투데이") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (viewModel.query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.query = "" }) {
                        Icon(Icons.Filled.Clear, contentDescription = "검색어 지우기")
                    }
                }
            }
        )

        Text(
            text = if (viewModel.query.isBlank()) {
                "전체 ${viewModel.totalCount}곳에서 찾습니다"
            } else {
                "‘${viewModel.query}’ 검색 결과 ${results.size}곳"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )

        if (results.isEmpty()) {
            EmptyState(
                title = "찾는 맛집이 없어요",
                body = "가게 이름, 지역(예: 성동구), 메뉴, 프로그램 이름으로 다시 검색해 보세요."
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(results, key = { "search-" + it.id }) { item ->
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
