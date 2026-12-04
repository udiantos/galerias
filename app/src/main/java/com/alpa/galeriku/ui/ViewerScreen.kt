package com.alpa.galeriku.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.PhotoAlbum
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Canvas as GraphicsCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.alpa.galeriku.GalleryViewModel
import com.alpa.galeriku.data.MediaItem
import com.alpa.galeriku.data.thumbRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatDate(ms: Long): String =
    SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(ms))

private fun shareItem(ctx: Context, item: MediaItem) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = if (item.isVideo) "video/*" else "image/*"
        putExtra(Intent.EXTRA_STREAM, item.uri)
        clipData = ClipData.newRawUri(null, item.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, "Bagikan"))
}

@Composable
fun ViewerScreen(
    req: ViewerRequest,
    vm: GalleryViewModel,
    actions: GalleryActions,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val thresholdPx = with(LocalDensity.current) { 100.dp.toPx() }
    var list by remember { mutableStateOf(req.items) }
    // Seberapa jauh layar digeser vertikal (tutup / info).
    var dragY by remember { mutableFloatStateOf(0f) }
    val pager = rememberPagerState(
        initialPage = req.index.coerceIn(0, (req.items.size - 1).coerceAtLeast(0))
    ) { list.size }

    var showBars by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }

    BackHandler(onBack = onClose)

    // Sinkronkan daftar dengan keadaan terbaru (misal setelah dihapus / dibuang ke sampah / dipulihkan).
    LaunchedEffect(vm.media, vm.trash) {
        if (req.external) return@LaunchedEffect
        val media = vm.media
        val trash = vm.trash
        val current = list
        // Hitung di thread background, lalu ganti list sekali saja (bukan hapus satu-satu).
        val updated = withContext(Dispatchers.Default) {
            val existing = HashSet<Long>(media.size * 2)
            for (m in media) existing.add(m.id)
            current.filter { it.id in existing && (it.id in trash) == req.trash }
        }
        if (updated.size != current.size) list = updated
    }
    LaunchedEffect(list.size) { if (list.isEmpty()) onClose() }
    LaunchedEffect(pager.currentPage) { zoomed = false }

    if (list.isEmpty()) return

    val item = list[pager.currentPage.coerceIn(0, list.lastIndex)]

    // Aksi geser ke atas (disesuaikan dengan jenis penampil: sampah / file dari aplikasi lain).
    val upAction = when {
        vm.settings.viewerSwipeUp == 5 -> SwipeUp.NONE
        req.external -> if (vm.settings.viewerSwipeUp == 3) SwipeUp.SHARE else SwipeUp.INFO
        req.trash -> if (vm.settings.viewerSwipeUp == 1) SwipeUp.DELETE else SwipeUp.INFO
        else -> when (vm.settings.viewerSwipeUp) {
            1 -> SwipeUp.DELETE
            2 -> SwipeUp.FAVORITE
            3 -> SwipeUp.SHARE
            4 -> SwipeUp.ALBUM
            else -> SwipeUp.INFO
        }
    }
    val upLabel = when (upAction) {
        SwipeUp.INFO -> "Tampilkan info"
        SwipeUp.DELETE ->
            if (req.trash || req.permanent || vm.settings.permanentDelete) "Hapus permanen" else "Pindahkan ke sampah"
        SwipeUp.FAVORITE ->
            if (item.id in vm.favorites) "Hapus dari favorit" else "Tambahkan ke favorit"
        SwipeUp.SHARE -> "Bagikan"
        SwipeUp.ALBUM -> "Tambahkan ke album"
        SwipeUp.NONE -> ""
    }
    val upActionNow by rememberUpdatedState(upAction)

    fun runUpAction(m: MediaItem) {
        when (upActionNow) {
            SwipeUp.INFO -> showInfo = true
            SwipeUp.DELETE ->
                if (req.trash) actions.deleteForever(listOf(m)) else actions.delete(listOf(m))
            SwipeUp.FAVORITE -> {
                vm.toggleFavorite(m)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            SwipeUp.SHARE -> shareItem(ctx, m)
            SwipeUp.ALBUM -> actions.addToAlbum(listOf(m))
            SwipeUp.NONE -> {}
        }
    }

    // Gestur dibuat sekali per halaman, jadi panggil versi terbaru lewat state.
    val runUpNow by rememberUpdatedState({ m: MediaItem -> runUpAction(m) })
    val downCloseNow by rememberUpdatedState(vm.settings.viewerSwipeDownClose)

    val bgWhite = vm.settings.viewerBg == 1
    val bgBase = if (bgWhite) Color.White else Color.Black
    // Makin jauh digeser ke bawah, latar makin transparan.
    val bgAlpha = 1f - (dragY.coerceAtLeast(0f) / (thresholdPx * 6f)).coerceIn(0f, 0.7f)

    fun settle() {
        scope.launch { animate(dragY, 0f, animationSpec = tween(180)) { v, _ -> dragY = v } }
    }

    Box(Modifier.fillMaxSize().background(bgBase.copy(alpha = bgAlpha))) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize().graphicsLayer { translationY = dragY },
            userScrollEnabled = !zoomed,
            key = { index -> list.getOrNull(index)?.id ?: "x$index" },
        ) { page ->
            val m = list.getOrNull(page)
            if (m != null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .swipeVertical(
                            enabled = !zoomed && (vm.settings.viewerSwipeDownClose || upAction != SwipeUp.NONE),
                            // Ke atas digeser lebih berat supaya terasa "menarik"; tanpa aksi, tidak bergerak.
                            onDrag = { total ->
                                dragY = when {
                                    total >= 0f -> if (downCloseNow) total else 0f
                                    upActionNow == SwipeUp.NONE -> 0f
                                    else -> total * 0.4f
                                }
                            },
                            onEnd = { total ->
                                when {
                                    total > thresholdPx && downCloseNow -> onClose()
                                    total < -thresholdPx && upActionNow != SwipeUp.NONE -> {
                                        runUpNow(m)
                                        settle()
                                    }
                                    else -> settle()
                                }
                            },
                        ),
                ) {
                    if (m.isVideo) {
                        VideoPage(
                            m,
                            isCurrent = pager.settledPage == page,
                            showControls = showBars && abs(dragY) < 1f,
                            onTap = { showBars = !showBars },
                            setBars = { showBars = it },
                        )
                    } else {
                        ZoomableImage(
                            uri = m.uri,
                            lightBg = bgWhite,
                            onTap = { showBars = !showBars },
                            onZoomed = { zoomed = it },
                        )
                    }
                }
            }
        }

        // Saat digeser ke atas, tombol bawah diganti teks aksi.
        if (dragY < -4f && upAction != SwipeUp.NONE) {
            val progress = (-dragY / (thresholdPx * 0.4f)).coerceIn(0f, 1f)
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 32.dp)
                    .graphicsLayer { alpha = 0.5f + 0.5f * progress }
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Text(upLabel, color = Color.White, style = MaterialTheme.typography.titleSmall)
            }
        }

        AnimatedVisibility(
            visible = showBars && abs(dragY) < 1f,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .statusBarsPadding()
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (item.takenMs > 0) formatDate(item.takenMs) else item.name,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                    )
                    if (!req.external) {
                        Text(
                            "${pager.currentPage + 1} / ${list.size}",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                IconButton(onClick = {
                    vm.updateSettings { it.copy(viewerBg = if (it.viewerBg == 1) 0 else 1) }
                }) {
                    Icon(Icons.Filled.InvertColors, "Ganti latar hitam/putih", tint = Color.White)
                }
            }
        }

        AnimatedVisibility(
            visible = showBars && abs(dragY) < 1f,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    // Untuk video latarnya dipegang pemutar (gradien) supaya menyatu dengan kontrol.
                    .background(Color.Black.copy(alpha = if (item.isVideo) 0f else 0.55f))
                    .navigationBarsPadding()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                if (req.external) {
                    BarButton(Icons.Filled.Share, "Bagikan") { shareItem(ctx, item) }
                    BarButton(Icons.Filled.Info, "Info") { showInfo = true }
                } else if (req.trash) {
                    BarButton(Icons.Filled.Restore, "Pulihkan") { vm.restore(listOf(item)) }
                    BarButton(Icons.Filled.Info, "Info") { showInfo = true }
                    BarButton(Icons.Filled.DeleteForever, "Hapus") { actions.deleteForever(listOf(item)) }
                } else {
                    val fav = item.id in vm.favorites
                    BarButton(
                        if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        "Favorit",
                    ) { vm.toggleFavorite(item) }
                    BarButton(Icons.Filled.Share, "Bagikan") { shareItem(ctx, item) }
                    BarButton(Icons.Filled.PhotoAlbum, "Album") { actions.addToAlbum(listOf(item)) }
                    BarButton(Icons.Filled.Info, "Info") { showInfo = true }
                    BarButton(Icons.Filled.Delete, "Hapus") { actions.delete(listOf(item)) }
                }
            }
        }
    }

    if (showInfo) {
        InfoDialog(item = item, onDismiss = { showInfo = false })
    }
}

/** Aksi geser ke atas di penampil. */
private enum class SwipeUp { INFO, DELETE, FAVORITE, SHARE, ALBUM, NONE }

@Composable
private fun BarButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(24.dp))
        Text(label, color = Color.White, fontSize = 11.sp)
    }
}

/**
 * Geser vertikal satu jari. [onDrag] menerima total geseran sejak mulai (px, negatif = ke atas),
 * [onEnd] dipanggil saat jari diangkat (total geseran) atau 0 kalau dibatalkan.
 * Geseran horizontal dan multi-touch dibiarkan untuk pager dan zoom.
 */
private fun Modifier.swipeVertical(
    enabled: Boolean,
    onDrag: (Float) -> Unit,
    onEnd: (Float) -> Unit,
): Modifier = if (!enabled) this else pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val slop = viewConfiguration.touchSlop
        var dx = 0f
        var dy = 0f
        var active = false
        var released = false
        while (true) {
            val event = awaitPointerEvent()
            if (event.changes.size > 1) break
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                released = true
                break
            }
            if (change.isConsumed && !active) break
            val d = change.positionChange()
            dx += d.x
            dy += d.y
            if (!active) {
                if (abs(dx) > slop && abs(dx) > abs(dy)) break
                if (abs(dy) > slop && abs(dy) > abs(dx)) active = true
            }
            if (active) {
                change.consume()
                onDrag(dy)
            }
        }
        if (active) onEnd(if (released) dy else 0f)
    }
}

/**
 * Pola kotak catur untuk di belakang gambar transparan. Latar Hitam memakai dua abu gelap,
 * latar Putih memakai putih dan abu sangat muda, supaya gambar hitam/putih tetap terbaca.
 */
private fun checkerBrush(light: Boolean, squarePx: Int): ShaderBrush {
    val a = if (light) Color(0xFFFFFFFF) else Color(0xFF3A3A3A)
    val b = if (light) Color(0xFFDCDCDC) else Color(0xFF555555)
    val s = squarePx.toFloat()
    val bmp = ImageBitmap(squarePx * 2, squarePx * 2)
    val c = GraphicsCanvas(bmp)
    val pa = Paint().apply { color = a }
    val pb = Paint().apply { color = b }
    c.drawRect(0f, 0f, s * 2, s * 2, pa)
    c.drawRect(s, 0f, s * 2, s, pb)
    c.drawRect(0f, s, s, s * 2, pb)
    return ShaderBrush(ImageShader(bmp, TileMode.Repeated, TileMode.Repeated))
}

/** Gambar dengan cubit-untuk-zoom (mengikuti titik jari), geser saat di-zoom, dan ketuk dua kali di titik ketukan. */
@Composable
private fun ZoomableImage(uri: Uri, lightBg: Boolean, onTap: () -> Unit, onZoomed: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    // Perbandingan lebar/tinggi gambar yang sudah dimuat (0 = belum tahu). Dipakai untuk kotak catur.
    var aspect by remember(uri) { mutableFloatStateOf(0f) }
    val squarePx = with(LocalDensity.current) { 8.dp.toPx() }.coerceAtLeast(4f).toInt()
    val checker = remember(lightBg, squarePx) { checkerBrush(lightBg, squarePx) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    // Terisi kalau gambarnya animasi (GIF / WebP animasi): ketuk di tengah untuk jeda/lanjut.
    var animatable by remember { mutableStateOf<android.graphics.drawable.Animatable?>(null) }
    var paused by remember { mutableStateOf(false) }
    // Naik setiap animasi dijeda; label "Animasi dijeda" hanya tampil sebentar lalu hilang.
    var pauseTick by remember { mutableStateOf(0) }
    var pauseHint by remember { mutableStateOf(false) }
    LaunchedEffect(pauseTick) {
        if (pauseTick > 0) {
            pauseHint = true
            kotlinx.coroutines.delay(1_200)
            pauseHint = false
        }
    }

    // Batasi geseran supaya tepi gambar tidak lepas dari layar.
    fun clampOffset(o: Offset, s: Float): Offset {
        val maxX = box.width * (s - 1f) / 2f
        val maxY = box.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { box = it }
            .drawBehind {
                // Kotak catur hanya di area gambar, mengikuti zoom dan geser. Ukuran kotak tetap.
                if (aspect > 0f && size.width > 0f && size.height > 0f) {
                    val fitW = if (size.width / size.height > aspect) size.height * aspect else size.width
                    val fitH = fitW / aspect
                    val w = fitW * scale
                    val h = fitH * scale
                    val left = size.width / 2f + offset.x - w / 2f
                    val top = size.height / 2f + offset.y - h / 2f
                    translate(left, top) { drawRect(brush = checker, size = Size(w, h)) }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { tap ->
                        val a = animatable
                        val inCenter = tap.x in box.width * 0.3f..box.width * 0.7f &&
                            tap.y in box.height * 0.35f..box.height * 0.65f
                        if (a != null && inCenter) {
                            if (paused) {
                                a.start()
                            } else {
                                a.stop()
                                pauseTick++
                            }
                            paused = !paused
                        } else {
                            onTap()
                        }
                    },
                    onDoubleTap = { tap ->
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val target = 2.5f
                            val center = Offset(box.width / 2f, box.height / 2f)
                            // Titik yang diketuk tetap berada di bawah jari setelah di-zoom.
                            offset = clampOffset((center - tap) * (target - 1f), target)
                            scale = target
                        }
                        onZoomed(scale > 1f)
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1 || scale > 1f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val center = Offset(box.width / 2f, box.height / 2f)
                            val centroid = event.calculateCentroid(useCurrent = false)
                                .let { if (it.isSpecified) it else center }
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            val ratio = newScale / scale
                            // Zoom berpusat di antara dua jari, lalu ikuti geseran.
                            val zoomed = (centroid - center) - ((centroid - center) - offset) * ratio
                            offset = clampOffset(zoomed + pan, newScale)
                            scale = newScale
                            onZoomed(scale > 1f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = ImageRequest.Builder(ctx).data(uri).size(2048).build(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            onSuccess = { state ->
                val d = state.result.drawable
                if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                    aspect = d.intrinsicWidth.toFloat() / d.intrinsicHeight
                }
                animatable = d as? android.graphics.drawable.Animatable
                paused = false
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
        AnimatedVisibility(
            visible = pauseHint,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            // Hanya teks dengan sedikit bayangan, tanpa latar.
            androidx.compose.material3.Text(
                "Animasi dijeda",
                color = androidx.compose.ui.graphics.Color.White,
                style = androidx.compose.ui.text.TextStyle(
                    fontSize = 15.sp,
                    shadow = androidx.compose.ui.graphics.Shadow(
                        color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.8f),
                        offset = Offset(0f, 2f),
                        blurRadius = 6f,
                    ),
                ),
            )
        }
    }
}
