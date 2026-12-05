package com.alpa.galeriku.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoAlbum
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** Nomor halaman. Semua, Foto, Video, dan Album dipilih lewat judul (atau geser kiri/kanan); Favorit, Sampah, dan Setelan lewat menu titik tiga. */
object Page {
    const val PHOTOS = 0
    const val ALBUMS = 1
    const val FAVORITES = 2
    const val TRASH = 3
    const val SETTINGS = 4
    const val VIDEOS = 5
    const val ALL = 6
    const val WA_CLEANER = 7
    /** Pembersih WhatsApp Business (memakai layar yang sama dengan WA_CLEANER). */
    const val WA_BIZ = 8
    /** Ringkasan media: total, porsi foto/video, format, folder, dan saran pembersihan. */
    const val STATS = 9
    /** Aktivitas: item yang baru masuk dan riwayat penghapusan. */
    const val ACTIVITY = 10
}

/** current = halaman aktif; onSelect = pindah halaman utama; onOpen = buka halaman sekunder (ada tombol kembali). */
class PageNav(
    val current: Int,
    val onSelect: (Int) -> Unit,
    val onOpen: (Int) -> Unit,
)

/** Halaman utama yang bisa dipindah dengan geser kiri/kanan, sesuai urutan di menu judul. */
val MainPages = listOf(Page.ALL, Page.PHOTOS, Page.VIDEOS, Page.ALBUMS)

/** Judul dengan siku ke bawah; diketuk membuka pilihan Semua / Foto / Video / Album. */
@Composable
fun PageTitle(title: String, nav: PageNav) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable { open = true }
                .padding(start = 4.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title)
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Pilih halaman")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(
                Triple(Page.ALL, "Semua", Icons.Filled.PhotoLibrary),
                Triple(Page.PHOTOS, "Foto", Icons.Filled.Image),
                Triple(Page.VIDEOS, "Video", Icons.Filled.Videocam),
                Triple(Page.ALBUMS, "Album", Icons.Filled.PhotoAlbum),
            ).forEach { (page, label, icon) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    leadingIcon = { Icon(icon, contentDescription = null) },
                    trailingIcon = {
                        if (nav.current == page) Icon(Icons.Filled.Check, contentDescription = null)
                    },
                    onClick = {
                        open = false
                        nav.onSelect(page)
                    },
                )
            }
        }
    }
}

/** Menu titik tiga di pojok kanan atas: pilihan kolom (kalau diberi), Favorit, Sampah, dan Setelan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageMoreMenu(
    nav: PageNav,
    /** Jumlah kolom grid saat ini. Kalau null (misalnya di halaman Album), baris "Kolom" disembunyikan. */
    columns: Int? = null,
    onColumns: (Int) -> Unit = {},
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Menu")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (columns != null) {
                Text(
                    "Kolom",
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Menu tetap terbuka supaya perubahan grid langsung terlihat.
                    (2..5).forEach { n ->
                        FilterChip(
                            selected = columns == n,
                            onClick = { onColumns(n) },
                            label = { Text("$n") },
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
            }
            listOf(
                Triple(Page.FAVORITES, "Favorit", Icons.Filled.Favorite),
                Triple(Page.TRASH, "Sampah", Icons.Filled.Delete),
                Triple(Page.STATS, "Ringkasan media", Icons.Filled.BarChart),
                Triple(Page.WA_CLEANER, "Pembersih WhatsApp", Icons.Filled.CleaningServices),
                Triple(Page.WA_BIZ, "Pembersih WA Bisnis", Icons.Filled.CleaningServices),
                Triple(Page.SETTINGS, "Setelan", Icons.Filled.Settings),
            ).forEach { (page, label, icon) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    leadingIcon = { Icon(icon, contentDescription = null) },
                    onClick = {
                        open = false
                        nav.onOpen(page)
                    },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Geser antar halaman

/*
 * Pengaturan "berat" geser halaman. Ubah angka di sini kalau mau lebih ringan / lebih berat.
 *  - SWIPE_RESISTANCE: 1.0 = halaman mengikuti jari persis; makin kecil makin berat.
 *  - SWIPE_SNAP_THRESHOLD: seberapa jauh (0..1 lebar layar) halaman harus tergeser agar pindah
 *    kalau jari dilepas pelan. Bawaan pager 0.5.
 *  - SWIPE_MIN_FLING_DP: kecepatan sentil minimum (dp/detik) agar pindah walau gesernya pendek.
 */
private const val SWIPE_RESISTANCE = 0.8f
private const val SWIPE_SNAP_THRESHOLD = 0.55f
private const val SWIPE_MIN_FLING_DP = 800f

/** Kunci geser: dipasang halaman yang sedang memilih item / mencari, supaya tidak ikut pindah halaman. */
class SwipeLock {
    var locked by mutableStateOf(false)
}

/** Posisi halaman di dalam pager; dipakai [PagerFixedBar] agar top bar diam saat isi halaman bergeser. */
class PagerBarInfo(val state: PagerState, val index: Int, val lock: SwipeLock)

val LocalPagerBar = compositionLocalOf<PagerBarInfo?> { null }

/**
 * Bungkus top bar sebuah halaman. Di dalam pager, bar ini dilawan geserannya sehingga tetap diam
 * di tempat (isinya langsung berganti di pertengahan geseran, tanpa memudar), sementara bagian bawahnya yang bergeser.
 * Di luar pager (Favorit, Sampah, isi album, dll.) isinya ditampilkan apa adanya.
 */
@Composable
fun PagerFixedBar(content: @Composable () -> Unit) {
    val info = LocalPagerBar.current
    if (info == null) {
        content()
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                // Jarak halaman ini dari posisi pager saat ini (0 = tepat di layar, +-1 = satu halaman).
                val d = info.index - (info.state.currentPage + info.state.currentPageOffsetFraction)
                translationX = -d * size.width
                // Tanpa animasi pudar: bar milik halaman terdekat langsung tampil penuh, sisanya hilang.
                alpha = if (d > -0.5f && d <= 0.5f) 1f else 0f
            },
    ) { content() }
}

private class SettleJob {
    var job: Job? = null
}

/**
 * Geser kiri/kanan antar halaman yang lebih berat dari bawaan: halaman bergerak lebih sedikit
 * dari jari, harus digeser lebih jauh (atau disentil lebih cepat) baru pindah. Pager sendiri
 * dipasang userScrollEnabled = false; semua gerakan diatur di sini.
 */
@Composable
fun Modifier.heavyPagerSwipe(
    state: PagerState,
    enabled: Boolean,
    onSettled: (Int) -> Unit,
): Modifier {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val settled by rememberUpdatedState(onSettled)
    val holder = remember { SettleJob() }
    val dragState = rememberDraggableState { delta ->
        state.dispatchRawDelta(-delta * SWIPE_RESISTANCE)
    }
    return this.draggable(
        state = dragState,
        orientation = Orientation.Horizontal,
        enabled = enabled,
        onDragStarted = { holder.job?.cancel() },
        onDragStopped = { velocity ->
            val minFling = with(density) { SWIPE_MIN_FLING_DP.dp.toPx() }
            val pos = state.currentPage + state.currentPageOffsetFraction
            val base = floor(pos).toInt()
            val target = when {
                velocity < -minFling -> base + 1
                velocity > minFling -> base
                pos - base >= SWIPE_SNAP_THRESHOLD -> base + 1
                else -> base
            }.coerceIn(0, state.pageCount - 1)
            holder.job = scope.launch {
                state.animateScrollToPage(target)
                settled(state.currentPage)
            }
        },
    )
}
