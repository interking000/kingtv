package com.kingtv.app.ui.channels

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.kingtv.app.ui.components.*
import com.kingtv.app.ui.theme.TextPrimary
import com.kingtv.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun ChannelsScreen(
    onChannelClick: (Int) -> Unit,
    viewModel: ChannelsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val gridState = rememberLazyGridState()
    val context = LocalContext.current
    val viewModePrefs = remember { ViewModePreferences(context) }
    val viewMode by viewModePrefs.getViewMode(ScreenType.CHANNELS).collectAsState(initial = ViewMode.NORMAL)
    val scope = rememberCoroutineScope()
    val gridConfig = viewMode.gridConfig(ScreenType.CHANNELS)

    // Infinite scroll
    LaunchedEffect(gridState.canScrollForward) {
        if (!gridState.canScrollForward) {
            viewModel.loadMore()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header with title + view mode selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Canales",
                color = TextPrimary,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            ViewModeSelector(
                currentMode = viewMode,
                onModeSelected = { mode ->
                    scope.launch { viewModePrefs.setViewMode(ScreenType.CHANNELS, mode) }
                },
                modifier = Modifier
            )
        }

        var text by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(viewModel.query) }
        androidx.compose.material3.OutlinedTextField(
            value = text,
            onValueChange = { text = it; viewModel.search(it) },
            label = { Text("Buscar canal") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
        )

        // Category filter
        if (state.categories.isNotEmpty()) {
            CategoryChips(
                categories = state.categories,
                selectedId = state.selectedCategoryId,
                onSelect = viewModel::selectCategory,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        LoadingState(
            isLoading = state.isLoading && state.channels.isEmpty(),
            error = state.error,
            onRetry = { viewModel.loadChannels() },
            loadingContent = { SkeletonGrid(count = 6) }
        ) {
            if (state.channels.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No se encontraron canales", color = TextSecondary)
                }
            } else {
                LazyVerticalGrid(
                    columns = gridConfig.columns,
                    state = gridState,
                    contentPadding = PaddingValues(horizontal = gridConfig.contentPadding, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(gridConfig.itemSpacing),
                    verticalArrangement = Arrangement.spacedBy(gridConfig.itemSpacing)
                ) {
                    items(state.channels) { channel ->
                        if (viewMode == ViewMode.LIST) {
                            ChannelListItem(
                                name = channel.name,
                                logoUrl = channel.logoUrl,
                                isLive = channel.id in state.liveChannelIds,
                                onClick = { onChannelClick(channel.id) }
                            )
                        } else {
                            ChannelCard(
                                name = channel.name,
                                logoUrl = channel.logoUrl,
                                isLive = channel.id in state.liveChannelIds,
                                onClick = { onChannelClick(channel.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}
