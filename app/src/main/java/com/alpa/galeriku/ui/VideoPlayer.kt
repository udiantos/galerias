package com.alpa.galeriku.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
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

/** Default bisu. Kalau suara dinyalakan, pilihan itu diingat untuk video berikutnya selama aplikasi terbuka. */
private var sessionMuted = true

private val AUDIO_ATTRS = AudioAttributes.Builder()
    .setUsage(C.USAGE_MEDIA)
    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
    .build()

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
/** Perkiraan tinggi bar aksi penampil (tanpa inset navigasi). Cukup kira-kira: latarnya menyatu. */
private val ACTION_BAR_SPACE = 80.dp

/**
 * Latar gradien di dasar layar yang menyatu dengan bar aksi penampil (bar itu dibuat transparan
 * untuk video), jadi tidak ada garis pemisah. [content] ditaruh tepat di atas bar aksi.
 */
@Composable
private fun BoxScope.BottomScrim(visible: Boolean, content: @Composable ColumnScope.() -> Unit = {}) {
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.5f),
                            Color.Black.copy(alpha = 0.7f),
                        ),
                    ),
                )
                .padding(top = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = ACTION_BAR_SPACE)
                .padding(horizontal = 12.dp),
            content = content,
        )
    }
}

/**
 * Halaman video di penampil. Video langsung diputar saat halamannya jadi halaman aktif
 * ([isCurrent]); halaman tetangga yang baru terlihat saat menggeser hanya menampilkan thumbnail,
 * jadi tidak ada suara dari video yang belum dituju. Pemutar dilepas begitu halaman ditinggalkan.
 */
@Composable
fun VideoPage(
    item: MediaItem,
    isCurrent: Boolean,
    showControls: Boolean,
    onTap: () -> Unit,
    setBars: (Boolean) -> Unit,
) {
    val ctx = LocalContext.current
    var started by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id, isCurrent) { if (isCurrent) started = true }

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
            // Ketuk di tengah untuk memutar (dipakai kalau pemutaran otomatis gagal).
            Box(
                Modifier
                    .fillMaxWidth(0.4f)
                    .fillMaxHeight(0.3f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { started = true },
            )
            BottomScrim(visible = showControls)
        }
    } else {
        PlayingVideo(
            item = item,
            showControls = showControls,
            onTap = onTap,
            setBars = setBars,
            onError = {
                // Format tidak didukung pemutar bawaan: serahkan ke aplikasi lain seperti dulu.
                started = false
                openExternal(ctx, item)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayingVideo(
    item: MediaItem,
    showControls: Boolean,
    onTap: () -> Unit,
    setBars: (Boolean) -> Unit,
    onError: () -> Unit,
) {
    val ctx = LocalContext.current
    val onErrorNow by rememberUpdatedState(onError)
    val setBarsNow by rememberUpdatedState(setBars)

    val player = remember(item.id) {
        ExoPlayer.Builder(ctx)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                // Saat bisu tidak meminta fokus audio, supaya musik dari aplikasi lain tidak terhenti.
                setAudioAttributes(AUDIO_ATTRS, !sessionMuted)
                volume = if (sessionMuted) 0f else 1f
                setMediaItem(PlayerMediaItem.fromUri(item.uri))
                val saved = resumePositions[item.id] ?: 0L
                val nearEnd = item.durationMs > 0 && saved >= item.durationMs - 3_000
                if (saved > 3_000 && !nearEnd) seekTo(saved)
                repeatMode = Player.REPEAT_MODE_OFF
                prepare()
                playWhenReady = true
            }
    }

    var playWhenReady by remember { mutableStateOf(true) }
    var ended by remember { mutableStateOf(false) }
    var firstFrame by remember { mutableStateOf(false) }
    var videoSize by remember { mutableStateOf(VideoSize.UNKNOWN) }
    var loop by remember { mutableStateOf(player.repeatMode == Player.REPEAT_MODE_ONE) }
    var muted by remember { mutableStateOf(sessionMuted) }
    var speed by remember { mutableFloatStateOf(1f) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(item.durationMs.coerceAtLeast(0L)) }
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableLongStateOf(0L) }
    // Petunjuk "+10 dtk" / "-10 dtk"; angka kedua supaya ketukan berulang memulai ulang timer.
    var hint by remember { mutableStateOf<Pair<String, Int>?>(null) }
    // Naik setiap pengguna menyentuh kontrol, supaya hitung mundur sembunyi-otomatis mulai ulang.
    var tick by remember { mutableIntStateOf(0) }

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
    LaunchedEffect(muted) {
        player.volume = if (muted) 0f else 1f
        player.setAudioAttributes(AUDIO_ATTRS, !muted)
    }
    LaunchedEffect(loop) {
        player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }
    LaunchedEffect(hint) {
        if (hint != null) {
            delay(700)
            hint = null
        }
    }

    // Kontrol dan bar disembunyikan 3 detik setelah video diputar; muncul lagi saat dijeda/selesai.
    val playing = playWhenReady && !ended
    LaunchedEffect(playing) { if (!playing) setBarsNow(true) }
    LaunchedEffect(showControls, playing, dragging, tick) {
        if (showControls && playing && !dragging) {
            delay(3_000)
            setBarsNow(false)
        }
    }

    fun seekBy(deltaMs: Long) {
        val limit = if (player.duration > 0) player.duration else Long.MAX_VALUE
        player.seekTo((player.currentPosition + deltaMs).coerceIn(0L, limit))
        positionMs = player.currentPosition
        tick++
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
        tick++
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
            update = { it.keepScreenOn = playing },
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

        // Area ketuk di tengah: play/pause (tanpa tombol, tanpa jeda tunggu ketukan ganda).
        Box(
            Modifier
                .fillMaxWidth(0.4f)
                .fillMaxHeight(0.3f)
                .pointerInput(player) { detectTapGestures(onTap = { togglePlay() }) },
        )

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

        BottomScrim(visible = showControls) {
            val shown = (if (dragging) dragPos else positionMs).coerceIn(0L, durationMs)
            val seekFraction = if (durationMs > 0) shown.toFloat() / durationMs else 0f
            // Baris atas: putar/jeda + volume di kiri | waktu di tengah | kecepatan + ulang di kanan.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { togglePlay() }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            if (playing) "Jeda" else "Putar",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            muted = !muted
                            sessionMuted = muted
                            tick++
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            if (muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                            if (muted) "Nyalakan suara" else "Matikan suara",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Text(
                    "${fmtDuration(shown)} / ${fmtDuration(durationMs)}",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = {
                            speed = SPEEDS[(SPEEDS.indexOf(speed) + 1) % SPEEDS.size]
                            tick++
                        },
                        modifier = Modifier.height(40.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text("${speed}×".replace(".0×", "×"), color = Color.White)
                    }
                    IconButton(
                        onClick = {
                            loop = !loop
                            tick++
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Filled.Repeat,
                            if (loop) "Ulang: nyala" else "Ulang: mati",
                            tint = if (loop) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.6f),
                        )
                    }
                }
            }
            // Slider paling bawah, tepat di atas bar aksi.
            SeekBar(
                fraction = seekFraction,
                onChange = { f ->
                    dragging = true
                    dragPos = (f * durationMs).toLong()
                },
                onFinish = {
                    player.seekTo(dragPos)
                    positionMs = dragPos
                    dragging = false
                    tick++
                },
                modifier = Modifier.fillMaxWidth().height(24.dp),
            )
        }
    }
}

/**
 * Bar durasi buatan sendiri (bukan Slider bawaan) supaya garis dan bulatannya selalu pas:
 * pusat bulatan = ujung garis yang terisi, dan di kedua ujung bulatan tidak keluar dari bar.
 */
@Composable
private fun SeekBar(
    fraction: Float,
    onChange: (Float) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onChangeNow by rememberUpdatedState(onChange)
    val onFinishNow by rememberUpdatedState(onFinish)
    Canvas(
        modifier.pointerInput(Unit) {
            val r = 5.dp.toPx()
            fun fractionAt(x: Float): Float =
                ((x - r) / (size.width - 2 * r).coerceAtLeast(1f)).coerceIn(0f, 1f)
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                onChangeNow(fractionAt(down.position.x))
                drag(down.id) { change ->
                    change.consume()
                    onChangeNow(fractionAt(change.position.x))
                }
                onFinishNow()
            }
        },
    ) {
        val r = 5.dp.toPx()
        val cy = size.height / 2f
        val left = r
        val right = size.width - r
        val x = left + fraction.coerceIn(0f, 1f) * (right - left)
        val stroke = 3.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.3f), Offset(left, cy), Offset(right, cy), stroke, StrokeCap.Round)
        drawLine(Color.White, Offset(left, cy), Offset(x, cy), stroke, StrokeCap.Round)
        drawCircle(Color.White, r, Offset(x, cy))
    }
}
