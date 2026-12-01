package com.alpa.galeriku.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.alpa.galeriku.data.MediaItem
import com.alpa.galeriku.data.thumbRequest
import kotlinx.coroutines.delay
import androidx.media3.common.MediaItem as PlayerMediaItem

/** Posisi terakhir tiap video (id -> ms) selama aplikasi hidup, supaya bisa lanjut dari titik terakhir. */
private val resumePositions = HashMap<Long, Long>()

private val SPEEDS = listOf(0.5f, 1f, 1.5f, 2f)

/** Video pendek (meme dll.) otomatis diulang. */
private const val AUTO_LOOP_MAX_MS = 30_000L

private fun openExternal(ctx: Context, item: MediaItem) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(item.uri, "video/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        ctx.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        // tidak ada pemutar video
    }
}

/**
 * Halaman video di penampil. Awalnya hanya thumbnail + tombol putar (tanpa membuat pemutar,
 * jadi menggeser antar item tetap ringan). Pemutar baru dibuat saat tombol putar diketuk dan
 * dilepas lagi begitu halaman ditinggalkan.
 */
@Composable
fun VideoPage(item: MediaItem, showControls: Boolean, onTap: () -> Unit) {
    val ctx = LocalContext.current
    var started by remember(item.id) { mutableStateOf(false) }

    if (!started) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTap,
                ),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = thumbRequest(ctx, item, 1024),
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { started = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, "Putar", tint = Color.White, modifier = Modifier.size(44.dp))
            }
        }
    } else {
        PlayingVideo(
            item = item,
            showControls = showControls,
            onTap = onTap,
            onError = {
                // Format tidak didukung pemutar bawaan: serahkan ke aplikasi lain seperti dulu.
                started = false
                openExternal(ctx, item)
            },
        )
    }
}

@Composable
private fun PlayingVideo(
    item: MediaItem,
    showControls: Boolean,
    onTap: () -> Unit,
    onError: () -> Unit,
) {
    val ctx = LocalContext.current
    val onErrorNow by rememberUpdatedState(onError)

    val player = remember(item.id) {
        ExoPlayer.Builder(ctx)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    true,
                )
                setMediaItem(PlayerMediaItem.fromUri(item.uri))
                val saved = resumePositions[item.id] ?: 0L
                val nearEnd = item.durationMs > 0 && saved >= item.durationMs - 3_000
                if (saved > 3_000 && !nearEnd) seekTo(saved)
                repeatMode = if (item.durationMs in 1..AUTO_LOOP_MAX_MS) {
                    Player.REPEAT_MODE_ONE
                } else {
                    Player.REPEAT_MODE_OFF
                }
                prepare()
                playWhenReady = true
            }
    }

    var playWhenReady by remember { mutableStateOf(true) }
    var ended by remember { mutableStateOf(false) }
    var firstFrame by remember { mutableStateOf(false) }
    var videoSize by remember { mutableStateOf(VideoSize.UNKNOWN) }
    var loop by remember { mutableStateOf(player.repeatMode == Player.REPEAT_MODE_ONE) }
    var speed by remember { mutableFloatStateOf(1f) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(item.durationMs.coerceAtLeast(0L)) }
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableLongStateOf(0L) }
    // Petunjuk "+10 dtk" / "-10 dtk"; angka kedua supaya ketukan berulang memulai ulang timer.
    var hint by remember { mutableStateOf<Pair<String, Int>?>(null) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady2: Boolean, reason: Int) {
                playWhenReady = playWhenReady2
            }

            override fun onPlaybackStateChanged(state: Int) {
                ended = state == Player.STATE_ENDED
            }

            override fun onRenderedFirstFrame() {
                firstFrame = true
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                videoSize = size
            }

            override fun onPlayerError(error: PlaybackException) {
                onErrorNow()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            resumePositions[item.id] =
                if (player.playbackState == Player.STATE_ENDED) 0L else player.currentPosition
            player.release()
        }
    }

    // Jeda saat aplikasi masuk latar belakang.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Efek di bawah ini sengaja dideklarasikan setelah DisposableEffect: saat keluar dari komposisi
    // coroutine-nya dibatalkan lebih dulu, baru pemutar dilepas.
    LaunchedEffect(player) {
        while (true) {
            if (!dragging) positionMs = player.currentPosition
            val d = player.duration
            if (d > 0) durationMs = d
            delay(250)
        }
    }
    LaunchedEffect(speed) { player.setPlaybackSpeed(speed) }
    LaunchedEffect(loop) {
        player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }
    LaunchedEffect(hint) {
        if (hint != null) {
            delay(700)
            hint = null
        }
    }

    fun seekBy(deltaMs: Long) {
        val limit = if (player.duration > 0) player.duration else Long.MAX_VALUE
        player.seekTo((player.currentPosition + deltaMs).coerceIn(0L, limit))
        positionMs = player.currentPosition
    }

    fun togglePlay() {
        when {
            ended -> {
                player.seekTo(0L)
                player.play()
            }
            playWhenReady -> player.pause()
            else -> player.play()
        }
    }

    val ratio = if (videoSize.width > 0 && videoSize.height > 0) {
        videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
    } else {
        16f / 9f
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(player) {
                detectTapGestures(
                    onTap = { onTap() },
                    // Ketuk dua kali: sisi kiri mundur 10 dtk, sisi kanan maju 10 dtk.
                    onDoubleTap = { offset ->
                        val left = offset.x < size.width / 2f
                        seekBy(if (left) -10_000L else 10_000L)
                        hint = (if (left) "-10 dtk" else "+10 dtk") to ((hint?.second ?: 0) + 1)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { c -> TextureView(c).also { player.setVideoTextureView(it) } },
            update = { it.keepScreenOn = playWhenReady && !ended },
            modifier = Modifier.aspectRatio(ratio),
        )

        // Thumbnail menutupi layar hitam sampai frame pertama tampil.
        if (!firstFrame) {
            AsyncImage(
                model = thumbRequest(ctx, item, 1024),
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        hint?.let { (text, _) ->
            Text(
                text,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        AnimatedVisibility(
            visible = showControls,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            // Bar aksi penampil ada di paling bawah, jadi kontrol ditaruh di atasnya.
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp)
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                val shown = (if (dragging) dragPos else positionMs).coerceIn(0L, durationMs)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(fmtDuration(shown), color = Color.White, style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = shown.toFloat(),
                        onValueChange = {
                            dragging = true
                            dragPos = it.toLong()
                        },
                        onValueChangeFinished = {
                            player.seekTo(dragPos)
                            positionMs = dragPos
                            dragging = false
                        },
                        valueRange = 0f..durationMs.coerceAtLeast(1L).toFloat(),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                    )
                    Text(fmtDuration(durationMs), color = Color.White, style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = {
                        speed = SPEEDS[(SPEEDS.indexOf(speed) + 1) % SPEEDS.size]
                    }) {
                        Text("${speed}×".replace(".0×", "×"), color = Color.White)
                    }
                    IconButton(onClick = { togglePlay() }) {
                        Icon(
                            if (playWhenReady && !ended) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            if (playWhenReady && !ended) "Jeda" else "Putar",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    IconButton(onClick = { loop = !loop }) {
                        Icon(
                            Icons.Filled.Repeat,
                            if (loop) "Ulang: nyala" else "Ulang: mati",
                            tint = if (loop) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.6f),
                        )
                    }
                }
            }
        }
    }
}
