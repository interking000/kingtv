package com.kingtv.app.ui.radio

import android.content.ComponentName
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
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

    fun play(channel: ChannelData, player: Player) {
        message = channel.name
        viewModelScope.launch {
            try {
                val url = api.getChannel(channel.id).data?.streams
                    ?.firstOrNull { it.isActive }?.url
                if (url == null) {
                    player.stop()
                    message = "${channel.name}: sin enlace"
                } else {
                    player.setMediaItem(
                        MediaItem.Builder()
                            .setMediaId(channel.id.toString())
                            .setRequestMetadata(
                                MediaItem.RequestMetadata.Builder().setMediaUri(Uri.parse(url)).build()
                            )
                            .setMediaMetadata(MediaMetadata.Builder().setTitle(channel.name).build())
                            .build()
                    )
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
    var player by remember { mutableStateOf<MediaController?>(null) }
    var playing by remember { mutableStateOf(false) }
    var currentId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val token = SessionToken(context, ComponentName(context, RadioService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentId = mediaItem?.mediaId
            }
            override fun onPlayerError(error: PlaybackException) {
                vm.message = "Esta radio no responde"
            }
        }
        future.addListener({
            if (!future.isCancelled) {
                val c = future.get()
                c.addListener(listener)
                player = c
                playing = c.isPlaying
                currentId = c.currentMediaItem?.mediaId
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            player?.removeListener(listener)
            MediaController.releaseFuture(future)
        }
    }

    val current = vm.radios.indexOfFirst { it.id.toString() == currentId }

    var query by remember { mutableStateOf("") }

    fun select(i: Int) {
        val list = vm.radios
        val p = player ?: return
        if (list.isEmpty()) return
        val next = list[(i + list.size) % list.size]
        currentId = next.id.toString()
        vm.play(next, p)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
        Text(vm.message, style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { select(current - 1) }) { Text("Anterior") }
            Button(
                onClick = { player?.let { if (playing) it.pause() else it.play() } },
                enabled = current >= 0
            ) { Text(if (playing) "Pausa" else "Play") }
            Button(onClick = { select(current + 1) }) { Text("Siguiente") }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Buscar radio") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(vm.radios.filter { it.name.contains(query, ignoreCase = true) }) { _, radio ->
                val i = vm.radios.indexOf(radio)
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
