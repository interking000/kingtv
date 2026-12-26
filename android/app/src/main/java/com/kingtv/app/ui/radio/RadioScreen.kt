package com.kingtv.app.ui.radio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.kingtv.app.data.api.ChannelData
import com.kingtv.app.data.api.KingTVApi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RadioViewModel @Inject constructor(private val api: KingTVApi) : ViewModel() {
    var radios by mutableStateOf<List<ChannelData>>(emptyList())
        private set
    var message by mutableStateOf("Cargando radios…")

    init {
        viewModelScope.launch {
            try {
                val cat = api.getCategories("live").data?.firstOrNull { it.name == "Radio" }
                if (cat != null) {
                    var page = 1
                    do {
                        val r = api.getChannels(page, 50, cat.id)
                        radios = radios + (r.data ?: emptyList())
                        page++
                    } while (page <= r.meta.pages)
                }
                message = if (radios.isEmpty()) "No hay radios cargadas" else "Elige una radio"
            } catch (e: Exception) {
                message = "No se pudieron cargar las radios"
            }
        }
    }

    fun play(channel: ChannelData, player: ExoPlayer) {
        message = channel.name
        viewModelScope.launch {
            try {
                val url = api.getChannel(channel.id).data?.streams
                    ?.firstOrNull { it.isActive }?.url
                if (url == null) {
                    player.stop()
                    message = "${channel.name}: sin enlace"
                } else {
                    player.setMediaItem(MediaItem.fromUri(url))
                    player.prepare()
                    player.play()
                }
            } catch (e: Exception) {
                message = "Error al abrir ${channel.name}"
            }
        }
    }
}

@Composable
fun RadioScreen(vm: RadioViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    var current by remember { mutableStateOf(-1) }
    var playing by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlayerError(error: PlaybackException) {
                vm.message = "Esta radio no responde"
            }
        })
        onDispose { player.release() }
    }

    fun select(i: Int) {
        val list = vm.radios
        if (list.isEmpty()) return
        current = (i + list.size) % list.size
        vm.play(list[current], player)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
        Text(vm.message, style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { select(current - 1) }) { Text("Anterior") }
            Button(
                onClick = { if (playing) player.pause() else player.play() },
                enabled = current >= 0
            ) { Text(if (playing) "Pausa" else "Play") }
            Button(onClick = { select(current + 1) }) { Text("Siguiente") }
        }
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(vm.radios) { i, radio ->
                Text(
                    radio.name,
                    color = if (i == current) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().clickable { select(i) }.padding(14.dp)
                )
            }
        }
    }
}
