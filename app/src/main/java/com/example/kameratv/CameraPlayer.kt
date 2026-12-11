package com.example.kameratv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun CameraPlayer(url: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var error by remember(url) { mutableStateOf(false) }
    var attempt by remember(url) { mutableIntStateOf(0) }

    val player = remember(url) {
        ExoPlayer.Builder(ctx).build().apply {
            volume = 0f
            setMediaSource(
                RtspMediaSource.Factory()
                    .setForceUseRtpTcp(true) // TCP: kayıp/bozuk görüntüyü azaltır
                    .createMediaSource(MediaItem.fromUri(url))
            )
            addListener(object : Player.Listener {
                override fun onPlayerError(e: PlaybackException) { error = true; attempt++ }
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY) error = false
                }
            })
            prepare()
            playWhenReady = true
        }
    }

    // Bağlanamazsa 5 sn sonra tekrar dene
    LaunchedEffect(attempt) {
        if (attempt > 0) { delay(5000); player.prepare(); player.playWhenReady = true }
    }

    // Uygulama arka plana gidince yayını durdur
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, player) {
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_STOP) player.pause()
            if (ev == Lifecycle.Event.ON_START) player.play()
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); player.release() }
    }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { PlayerView(it).apply { useController = false; isFocusable = false } },
            update = { it.player = player }
        )
        if (error) Text("Bağlanamadı, tekrar deneniyor…", color = Color.White, modifier = Modifier.align(Alignment.Center))
    }
}
