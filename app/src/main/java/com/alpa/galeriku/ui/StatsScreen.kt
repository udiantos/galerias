package com.alpa.galeriku.ui

import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.alpa.galeriku.GalleryViewModel
import com.alpa.galeriku.data.FolderStat
import com.alpa.galeriku.data.FormatStat
import com.alpa.galeriku.data.MediaItem
import com.alpa.galeriku.data.MediaStats
import com.alpa.galeriku.data.thumbRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

/** Warna segmen: Foto, Screenshot, GIF, Video. Sama dengan palet Pembersih WhatsApp supaya terasa satu keluarga. */
private val SegmentColors = listOf(
    Color(0xFF5B8DEF), // biru
    Color(0xFF2BB5A0), // teal
    Color(0xFFF2A93B), // kuning kunyit
    Color(0xFFE8618C), // merah muda
)
internal val PhotoColor = Color(0xFF5B8DEF)
internal val VideoColor = Color(0xFFE8618C)
private val DeviceColor = Color(0xFF8E6CEF)

internal val MonthNames = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

/** Daftar yang bisa dibuka dari kartu saran: video besar atau screenshot. */
object StatsList {
    const val BIG_VIDEOS = "big"
    const val SCREENSHOTS = "shots"
    fun title(key: String): String = if (key == BIG_VIDEOS) "Video lebih dari 100 MB" else "Screenshot"
    fun items(key: String, all: List<MediaItem>): List<MediaItem> =
        if (key == BIG_VIDEOS) MediaStats.bigVideos(all) else MediaStats.screenshots(all)
}

internal fun pct(part: Long, total: Long): String {
    if (total <= 0 || part <= 0) return "0%"
    val p = part * 100.0 / total
    return if (p < 0.1) "<0,1%" else String.format(Locale.getDefault(), "%.1f%%", p)
}

private fun fmtLongDuration(ms: Long): String {
    val totalMin = ms / 60_000
    val d = totalMin / (60 * 24)
    val h = (totalMin / 60) % 24
    val m = totalMin % 60
    return when {
        d > 0 -> "$d hari $h j"
        h > 0 -> "$h j $m m"
        else -> "$m m"
    }
}

/**
 * Batang bertumpuk. Segmen kecil diberi lebar minimum supaya tetap terlihat; [parts] = (nilai, warna).
 * Dipakai di halaman Ringkasan dan di baris ringkas halaman Semua.
 */
@Composable
internal fun StackBar(parts: List<Pair<Long, Color>>, height: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val total = parts.sumOf { it.first }
    val shown = parts.filter { it.first > 0 }
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(Color.White.copy(alpha = 0.08f)),
        horizontalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        if (total > 0) {
            val minShare = total * 0.012f
            shown.forEach { (v, c) ->
                Box(
                    Modifier
                        .weight(maxOf(v.toFloat(), minShare))
                        .fillMaxHeight()
                        .background(c)
                )
            }
        }
    }
}

/** Baris ringkas di halaman Semua: jumlah, ukuran, dan batang foto/video. Diketuk membuka halaman Ringkasan. */
@Composable
fun StatsStrip(items: List<MediaItem>, sizeText: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val parts = remember(items) {
        var pc = 0
        var vc = 0
        var ps = 0L
        var vs = 0L
        for (m in items) {
            if (m.isVideo) {
                vc++
                vs += m.size
            } else {
                pc++
                ps += m.size
            }
        }
        longArrayOf(pc.toLong(), vc.toLong(), ps, vs)
    }
    val totalSize = parts[2] + parts[3]
    Surface(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = scheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${fmtCount(items.size)} item",
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    " · $sizeText",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text("Ringkasan", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            StackBar(listOf(parts[2] to PhotoColor, parts[3] to VideoColor), 6.dp, Modifier.padding(end = 4.dp))
            Spacer(Modifier.height(6.dp))
            Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendDot(PhotoColor)
                Text(
                    " Foto ${fmtCount(parts[0].toInt())}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                LegendDot(VideoColor)
                Text(
                    " Video ${fmtCount(parts[1].toInt())}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (totalSize > 0 && parts[3] > 0) {
                    Text(
                        "${pct(parts[3], totalSize)} ukuran = video",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun LegendDot(color: Color, size: androidx.compose.ui.unit.Dp = 8.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

/**
 * Halaman Ringkasan media: total, porsi foto/video/screenshot/GIF, ruang perangkat, saran pembersihan,
 * format, folder, tren bulanan, file terbesar, dan rekor waktu. Semua dihitung dari daftar media yang sudah dimuat.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    vm: GalleryViewModel,
    onBack: () -> Unit,
    onOpenList: (String) -> Unit,
    onOpenAlbum: (AlbumRef) -> Unit,
    onOpenViewer: (List<MediaItem>, Int) -> Unit,
    onOpenPage: (Int) -> Unit,
    /** Buka halaman Aktivitas; 0 = tab Masuk, 1 = tab Dihapus. */
    onOpenActivity: (Int) -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val items = vm.visible
    val albums = vm.albums

    val stats by produceState<MediaStats?>(null, items, albums) {
        value = withContext(Dispatchers.Default) {
            MediaStats.compute(items, albums.values.flatMapTo(HashSet<Long>()) { it })
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Ringkasan media")
                    Text(
                        "Tidak termasuk sampah",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
            },
        )

        val s = stats
        when {
            !vm.loaded || (s == null && items.isNotEmpty()) -> Text(
                "Menghitung…",
                modifier = Modifier.padding(16.dp),
                color = scheme.onSurfaceVariant,
            )
            s == null || s.count == 0 -> Text(
                "Belum ada foto atau video.",
                modifier = Modifier.padding(16.dp),
                color = scheme.onSurfaceVariant,
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 24.dp + LocalBottomInset.current,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { HeroCard(s) }
                item { NewItemsCard(items, onOpenActivity) }
                item { DeletedCard(vm, onOpenActivity) }
                item { TilesRow(s, vm, onOpenPage) }
                item { DeviceCard(s) }
                item { SuggestionCard(s, onOpenList, onOpenPage) }
                item { FormatCard(s) }
                item { FolderCard(s, onOpenAlbum) }
                item { MonthCard(s) }
                item { LargestCard(s, onOpenViewer) }
                item { RecordsCard(s) }
            }
        }
    }
}

// ---------------------------------------------------------------- Kartu

@Composable
internal fun CardBox(
    title: String,
    trailing: String? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceVariant.copy(alpha = 0.5f)) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (trailing != null) {
                    Text(trailing, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun HeroCard(s: MediaStats) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    // Ukuran dan jumlah bercerita beda (video sedikit tapi besar), jadi pengguna boleh memilih.
    var bySize by rememberSaveable { mutableStateOf(true) }
    val shown = s.segments.filter { it.count > 0 }
    val total = if (bySize) s.size else s.count.toLong()

    Surface(shape = RoundedCornerShape(20.dp), color = scheme.surfaceVariant) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(fmtSize(ctx, s.size), style = MaterialTheme.typography.headlineMedium)
            Text(
                "${fmtCount(s.count)} foto dan video",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = bySize, onClick = { bySize = true }, label = { Text("Ukuran") })
                FilterChip(selected = !bySize, onClick = { bySize = false }, label = { Text("Jumlah") })
            }
            Spacer(Modifier.height(12.dp))
            StackBar(
                s.segments.mapIndexed { i, g -> (if (bySize) g.size else g.count.toLong()) to SegmentColors[i] },
                12.dp,
            )
            Spacer(Modifier.height(8.dp))
            shown.forEach { g ->
                val i = s.segments.indexOf(g)
                val value = if (bySize) g.size else g.count.toLong()
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendDot(SegmentColors[i], 12.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            buildString {
                                append(if (bySize) "${fmtCount(g.count)} item" else fmtSize(ctx, g.size))
                                if (g.key == "video" && s.videoDurationMs > 0) {
                                    append(" · ").append(fmtLongDuration(s.videoDurationMs))
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        if (bySize) fmtSize(ctx, g.size) else fmtCount(g.count),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        pct(value, total),
                        modifier = Modifier.width(56.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    )
                }
            }
        }
    }
}

@Composable
private fun Tile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier = modifier, shape = RoundedCornerShape(16.dp), color = scheme.surfaceVariant.copy(alpha = 0.5f)) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(
                sub,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TilesRow(s: MediaStats, vm: GalleryViewModel, onOpenPage: (Int) -> Unit) {
    val ctx = LocalContext.current
    val trash = vm.trashItems
    val trashSize = remember(trash) { trash.sumOf { it.size } }
    val favCount = vm.favoriteItems.size
    val avgPhoto = if (s.photoCount > 0) s.photoSize / s.photoCount else 0L
    val avgVideo = if (s.videoCount > 0) s.videoSize / s.videoCount else 0L

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(
                "Sampah",
                if (trash.isEmpty()) "Kosong" else fmtSize(ctx, trashSize),
                if (trash.isEmpty()) "tidak ada yang disembunyikan" else "${fmtCount(trash.size)} item · bisa dibebaskan",
                Modifier.weight(1f).fillMaxHeight(),
                onClick = { onOpenPage(Page.TRASH) },
            )
            Tile(
                "Favorit",
                fmtCount(favCount),
                if (favCount == 0) "belum ada" else "${pct(favCount.toLong(), s.count.toLong())} dari semua",
                Modifier.weight(1f).fillMaxHeight(),
                onClick = { onOpenPage(Page.FAVORITES) },
            )
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(
                "Rata-rata per item",
                fmtSize(ctx, s.size / s.count),
                "foto ${fmtSize(ctx, avgPhoto)} · video ${fmtSize(ctx, avgVideo)}",
                Modifier.weight(1f).fillMaxHeight(),
            )
            Tile(
                "Belum masuk album",
                fmtCount(s.notInAlbum),
                "${pct(s.notInAlbum.toLong(), s.count.toLong())} belum dikelompokkan",
                Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun DeviceCard(s: MediaStats) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    // Penyimpanan utama perangkat. Gagal dibaca = kartu disembunyikan.
    val space = remember {
        try {
            val st = StatFs(Environment.getExternalStorageDirectory().path)
            longArrayOf(st.totalBytes, st.availableBytes)
        } catch (e: Exception) {
            null
        }
    } ?: return
    val total = space[0]
    val free = space[1]
    val used = (total - free).coerceAtLeast(0L)
    if (total <= 0) return
    val media = s.size.coerceAtMost(used)
    val other = (used - media).coerceAtLeast(0L)

    CardBox("Penyimpanan perangkat", "sisa ${fmtSize(ctx, free)}") {
        StackBar(
            listOf(media to DeviceColor, other to Color(0xFF8A94A6), free to Color.Transparent),
            10.dp,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegendDot(DeviceColor)
            Text(
                " Foto dan video ${fmtSize(ctx, s.size)}",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(14.dp))
            LegendDot(Color(0xFF8A94A6))
            Text(
                " Lainnya ${fmtSize(ctx, other)}",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Foto dan video memakai ${pct(media, used)} dari ruang yang terpakai " +
                "(${fmtSize(ctx, used)} dari ${fmtSize(ctx, total)}).",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SuggestRow(title: String, sub: String, size: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Text(size, style = MaterialTheme.typography.titleSmall)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
    }
}

@Composable
private fun SuggestionCard(s: MediaStats, onOpenList: (String) -> Unit, onOpenPage: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    CardBox("Saran pembersihan") {
        var any = false
        if (s.bigVideoCount > 0) {
            any = true
            SuggestRow(
                "${fmtCount(s.bigVideoCount)} video lebih dari 100 MB",
                "Video besar paling cepat membebaskan ruang",
                fmtSize(ctx, s.bigVideoSize),
            ) { onOpenList(StatsList.BIG_VIDEOS) }
        }
        if (s.screenshotCount > 0) {
            any = true
            SuggestRow(
                "${fmtCount(s.screenshotCount)} screenshot",
                "Biasanya hanya dipakai sekali",
                fmtSize(ctx, s.screenshotSize),
            ) { onOpenList(StatsList.SCREENSHOTS) }
        }
        if (s.waCount > 0) {
            any = true
            SuggestRow(
                "Media WhatsApp",
                "${fmtCount(s.waCount)} foto dan video dari chat · buka Pembersih",
                fmtSize(ctx, s.waSize),
            ) { onOpenPage(Page.WA_CLEANER) }
        }
        if (!any) {
            Text(
                "Tidak ada yang perlu dibersihkan. Galerimu sudah rapi.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun BarRow(label: String, labelWidth: androidx.compose.ui.unit.Dp, fraction: Float, color: Color, value: String, valueWidth: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            modifier = Modifier.width(labelWidth),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.08f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0.015f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(color)
            )
        }
        Text(
            value,
            modifier = Modifier.width(valueWidth),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            maxLines = 1,
        )
    }
}

@Composable
private fun FormatCard(s: MediaStats) {
    val ctx = LocalContext.current
    val top: List<FormatStat> = s.formats.take(5)
    val max = top.firstOrNull()?.size?.coerceAtLeast(1L) ?: 1L
    val rest = s.formats.drop(5)
    CardBox("Per format", "urut ukuran") {
        top.forEach { f ->
            BarRow(
                f.ext.uppercase(), 56.dp, f.size.toFloat() / max, if (f.video) VideoColor else PhotoColor,
                "${fmtSize(ctx, f.size)} · ${fmtCount(f.count)}", 108.dp,
            )
        }
        if (rest.isNotEmpty()) {
            val size = rest.sumOf { it.size }
            BarRow(
                "Lainnya", 56.dp, size.toFloat() / max, Color(0xFF8A94A6),
                "${fmtSize(ctx, size)} · ${fmtCount(rest.sumOf { it.count })}", 108.dp,
            )
        }
    }
}

@Composable
private fun FolderCard(s: MediaStats, onOpen: (AlbumRef) -> Unit) {
    val ctx = LocalContext.current
    val top: List<FolderStat> = s.folders.take(5)
    val max = top.firstOrNull()?.size?.coerceAtLeast(1L) ?: 1L
    CardBox("Folder terbesar", "ketuk untuk membuka") {
        top.forEach { f ->
            BarRow(
                f.name, 96.dp, f.size.toFloat() / max, MaterialTheme.colorScheme.primary,
                fmtSize(ctx, f.size), 64.dp,
                Modifier.clickable { onOpen(AlbumRef(f.name, false)) },
            )
        }
    }
}

@Composable
private fun MonthCard(s: MediaStats) {
    val scheme = MaterialTheme.colorScheme
    val peak = s.months.maxByOrNull { it.count }
    val max = (peak?.count ?: 0).coerceAtLeast(1)
    CardBox(
        "Item per bulan",
        if (peak != null && peak.count > 0) {
            "puncak ${MonthNames[peak.month - 1]} ${peak.year}: ${fmtCount(peak.count)}"
        } else {
            "12 bulan terakhir"
        },
    ) {
        Row(
            Modifier.fillMaxWidth().height(88.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            s.months.forEach { m ->
                val isPeak = m === peak && m.count > 0
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight((m.count.toFloat() / max).coerceIn(0.03f, 1f))
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(if (isPeak) scheme.primary else scheme.primary.copy(alpha = 0.45f))
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            s.months.forEach { m ->
                Text(
                    MonthNames[m.month - 1].take(1),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        Text(
            "12 bulan terakhir, berdasarkan tanggal pengambilan.",
            modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LargestCard(s: MediaStats, onOpenViewer: (List<MediaItem>, Int) -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    if (s.largest.isEmpty()) return
    CardBox("File terbesar") {
        s.largest.forEachIndexed { i, m ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenViewer(s.largest, i) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val request = remember(m.id) { thumbRequest(ctx, m, 128) }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        m.folder.ifBlank { "Lainnya" },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(fmtSize(ctx, m.size), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun RecordsCard(s: MediaStats) {
    val scheme = MaterialTheme.colorScheme
    val dateFmt = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    val rows = ArrayList<Pair<String, String>>()
    if (s.oldestMs > 0) rows.add("Item tertua" to dateFmt.format(Date(s.oldestMs)))
    if (s.newestMs > 0) rows.add("Item terbaru" to dateFmt.format(Date(s.newestMs)))
    s.busiestDay?.let { d: LocalDate ->
        rows.add(
            "Hari tersibuk" to
                "${d.dayOfMonth} ${MonthNames[d.monthValue - 1]} ${d.year} · ${fmtCount(s.busiestDayCount)} item",
        )
    }
    if (s.videoDurationMs > 0) rows.add("Total durasi video" to fmtLongDuration(s.videoDurationMs))
    s.topResolution?.takeIf { it != "0 × 0" }?.let { rows.add("Resolusi tertinggi" to it) }
    if (rows.isEmpty()) return
    CardBox("Rekor") {
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(k, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(v, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// ---------------------------------------------------------------- Aktivitas

internal fun startOfDayMs(daysAgo: Long): Long =
    LocalDate.now().minusDays(daysAgo).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

/** "Hari ini 14:05", "Kemarin 20:03", atau "3 Des 09:41". */
internal fun fmtWhen(ms: Long): String {
    val zone = java.time.ZoneId.systemDefault()
    val t = java.time.Instant.ofEpochMilli(ms).atZone(zone)
    val today = LocalDate.now(zone)
    val time = String.format(Locale.getDefault(), "%02d:%02d", t.hour, t.minute)
    return when (t.toLocalDate()) {
        today -> "Hari ini $time"
        today.minusDays(1) -> "Kemarin $time"
        else -> "${t.dayOfMonth} ${MonthNames[t.monthValue - 1]} $time"
    }
}

/** Foto dan video yang baru masuk (berdasarkan tanggal ditambahkan, bukan tanggal ambil). */
@Composable
private fun NewItemsCard(items: List<MediaItem>, onOpenActivity: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val info = remember(items) {
        val today = startOfDayMs(0)
        val week = startOfDayMs(6)
        var tc = 0
        var ts = 0L
        var wc = 0
        val latest = ArrayList<MediaItem>()
        for (m in items) {
            if (m.addedMs >= week) {
                wc++
                if (m.addedMs >= today) {
                    tc++
                    ts += m.size
                }
            }
        }
        // 6 terbaru untuk pratinjau: urut tanggal masuk.
        items.asSequence().filter { it.addedMs >= week }.sortedByDescending { it.addedMs }.take(6).forEach { latest.add(it) }
        Triple(tc to ts, wc, latest)
    }
    val (today, weekCount, latest) = info
    CardBox("Baru masuk", "lihat semua", onClick = { onOpenActivity(0) }) {
        Text(
            if (today.first == 0) "Belum ada item baru hari ini" else "${fmtCount(today.first)} item hari ini · ${fmtSize(ctx, today.second)}",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            "${fmtCount(weekCount)} item dalam 7 hari terakhir",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        if (latest.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                latest.forEach { m ->
                    val request = remember(m.id) { thumbRequest(ctx, m, 128) }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp)),
                    )
                }
                // Jaga lebar tiap thumbnail tetap saat item kurang dari 6.
                repeat(6 - latest.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Ringkasan riwayat penghapusan; rinciannya ada di halaman Aktivitas. */
@Composable
private fun DeletedCard(vm: GalleryViewModel, onOpenActivity: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val entries = vm.deletions
    val (totalCount, totalBytes) = vm.deletionTotals
    val today = remember(entries) {
        val start = startOfDayMs(0)
        var n = 0
        var b = 0L
        for (e in entries) {
            if (e.ts >= start && com.alpa.galeriku.data.DeletionEntry.freesSpace(e.how)) {
                n += e.n
                b += e.size
            }
        }
        n to b
    }
    CardBox("Riwayat penghapusan", "lihat semua", onClick = { onOpenActivity(1) }) {
        if (entries.isEmpty() && totalCount == 0L) {
            Text(
                "Belum ada penghapusan yang tercatat.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        } else {
            Text(
                if (today.first == 0) "Tidak ada yang dihapus hari ini" else
                    "${fmtCount(today.first)} file dihapus hari ini · ${fmtSize(ctx, today.second)} dibebaskan",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "Sejak dicatat: ${fmtCount(totalCount.toInt())} file · ${fmtSize(ctx, totalBytes)} dibebaskan",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}
