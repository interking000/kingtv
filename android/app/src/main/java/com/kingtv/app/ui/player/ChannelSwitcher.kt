package com.kingtv.app.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kingtv.app.data.api.ChannelData
import com.kingtv.app.data.api.KingTVApi
import com.kingtv.app.ui.components.tvFocusable
import com.kingtv.app.ui.theme.Primary600
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChannelSwitcherViewModel @Inject constructor(
    private val api: KingTVApi
) : ViewModel() {
    var channels by mutableStateOf<List<ChannelData>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set

    fun load() {
        if (loading || channels.isNotEmpty()) return
        loading = true
        viewModelScope.launch {
            val all = mutableListOf<ChannelData>()
            try {
                var page = 1
                do {
                    val response = api.getChannels(page = page, perPage = 100)
                    all += response.data ?: emptyList()
                    page++
                } while (page <= response.meta.pages)
            } catch (_: Exception) {
            }
            channels = all
            loading = false
        }
    }
}

@Composable
fun BoxScope.ChannelSwitcher(
    open: Boolean,
    showButton: Boolean,
    currentName: String,
    onOpenChange: (Boolean) -> Unit,
    onSelect: (Int) -> Unit,
    viewModel: ChannelSwitcherViewModel = hiltViewModel()
) {
    LaunchedEffect(open) { if (open) viewModel.load() }
    BackHandler(enabled = open) { onOpenChange(false) }

    if (showButton && !open) {
        Button(
            onClick = { onOpenChange(true) },
            colors = ButtonDefaults.buttonColors(containerColor = Primary600),
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 24.dp)
        ) {
            Text("Cambiar")
        }
    }

    if (open) {
        Box(Modifier.fillMaxSize().clickable { onOpenChange(false) })
    }

    AnimatedVisibility(
        visible = open,
        enter = slideInHorizontally { it },
        exit = slideOutHorizontally { it },
        modifier = Modifier.align(Alignment.CenterEnd)
    ) {
        Box(
            modifier = Modifier
                .width(300.dp)
                .fillMaxHeight()
                .background(Color.Black.copy(alpha = 0.85f))
        ) {
            if (viewModel.loading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else if (viewModel.channels.isEmpty()) {
                Text("No se pudo cargar la lista", color = Color.White, modifier = Modifier.align(Alignment.Center))
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(viewModel.channels) { channel ->
                        val current = channel.name == currentName
                        Text(
                            text = channel.name,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (current) Primary600 else Color.Transparent)
                                .tvFocusable()
                                .clickable { onSelect(channel.id) }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    }
                }
            }
        }
    }
}
