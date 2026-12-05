package com.alpa.galeriku.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.alpa.galeriku.GalleryViewModel
import com.alpa.galeriku.data.DeletionEntry
import com.alpa.galeriku.data.MediaItem
import com.alpa.galeriku.data.thumbRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PAGE = 20

/**
 * Halaman Aktivitas: tab Masuk (item baru berdasarkan tanggal ditambahkan) dan tab Dihapus
 * (riwayat penghapusan yang dicatat aplikasi).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    vm: GalleryViewModel,
    tab: Int,
    onTab: (Int) -> Unit,
    onBack: () -> Unit,
    onOpenViewer: (List<MediaItem>, Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Aktivitas")
                    Text(
                        if (tab == 0) "Item yang baru masuk" else "Riwayat penghapusan",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
            },
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = tab == 0, onClick = { onTab(0) }, label = { Text("Masuk") })
            FilterChip(selected = tab == 1, onClick = { onTab(1) }, label = { Text("Dihapus") })
        }
        if (tab == 0) IncomingTab(vm, onOpenViewer) else DeletedTab(vm)
    }
}

// ---------------------------------------------------------------- Masuk

@Composable
private fun IncomingTab(vm: GalleryViewModel, onOpenViewer: (List<MediaItem>, Int) -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var period by rememberSaveable { mutableIntStateOf(0) } // 0 = hari ini, 1 = 7 hari, 2 = 30 hari
    var shown by rememberSaveable { mutableIntStateOf(PAGE) }
    val source = vm.visible

    val recent by produceState<List<MediaItem>>(emptyList(), source, period) {
        value = withContext(Dispatchers.Default) {
            val start = startOfDayMs(when (period) { 0 -> 0L; 1 -> 6L; else -> 29L })
            source.filter { it.addedMs >= start }.sortedByDescending { it.addedMs }
        }
    }
    val totalSize = remember(recent) { recent.sumOf { it.size } }
    val folders = remember(recent) {
        recent.groupBy { it.folder.ifBlank { "Lainnya" } }
            .map { (k, v) -> Triple(k, v.size, v.sumOf { it.size }) }
            .sortedByDescending { it.third }
            .take(4)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp + LocalBottomInset.current),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Hari ini", "7 hari", "30 hari").forEachIndexed { i, label ->
                    FilterChip(
                        selected = period == i,
                        onClick = {
                            period = i
                            shown = PAGE
                        },
                        label = { Text(label) },
                    )
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = scheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("${fmtCount(recent.size)} item", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        fmtSize(ctx, totalSize) + " · " +
                            "${fmtCount(recent.count { !it.isVideo })} foto, ${fmtCount(recent.count { it.isVideo })} video",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    if (folders.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        val max = folders.first().third.coerceAtLeast(1L)
                        folders.forEach { (name, count, size) ->
                            BarRow(
                                name, 96.dp, size.toFloat() / max, scheme.primary,
                                "${fmtCount(count)} · ${fmtSize(ctx, size)}", 104.dp,
                            )
                        }
                    }
                }
            }
        }
        if (recent.isEmpty()) {
            item {
                Text(
                    "Belum ada item baru pada rentang ini.",
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = scheme.onSurfaceVariant,
                )
            }
        } else {
            item {
                Text(
                    if (recent.size > shown) "$shown terbaru dari ${fmtCount(recent.size)}" else "Terbaru",
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.primary,
                )
            }
            val list = recent.take(shown)
            items(list.size) { i ->
                val m = list[i]
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenViewer(recent, i) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val request = remember(m.id) { thumbRequest(ctx, m, 128) }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${m.folder.ifBlank { "Lainnya" }} · ${fmtWhen(m.addedMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(fmtSize(ctx, m.size), style = MaterialTheme.typography.titleSmall)
                }
            }
            if (recent.size > shown) {
                item {
                    OutlinedButton(onClick = { shown += PAGE }, modifier = Modifier.fillMaxWidth()) {
                        Text("Tampilkan $PAGE lagi")
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Dihapus

@Composable
private fun SummaryTile(label: String, count: String, sub: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier = modifier, shape = RoundedCornerShape(16.dp), color = scheme.surfaceVariant.copy(alpha = 0.5f)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            Text(count, style = MaterialTheme.typography.titleLarge)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun DeletedTab(vm: GalleryViewModel) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var filter by rememberSaveable { mutableIntStateOf(0) } // 0 semua, 1 sampah, 2 permanen, 3 di luar aplikasi
    var shown by rememberSaveable { mutableIntStateOf(PAGE) }
    var confirmClear by remember { mutableStateOf(false) }
    val all = vm.deletions
    val (totalCount, totalBytes) = vm.deletionTotals

    val stats = remember(all) {
        val d0 = startOfDayMs(0)
        val d7 = startOfDayMs(6)
        var c0 = 0
        var b0 = 0L
        var c7 = 0
        var b7 = 0L
        for (e in all) {
            if (!DeletionEntry.freesSpace(e.how)) continue
            if (e.ts >= d7) {
                c7 += e.n
                b7 += e.size
                if (e.ts >= d0) {
                    c0 += e.n
                    b0 += e.size
                }
            }
        }
        listOf(c0.toLong(), b0, c7.toLong(), b7)
    }
    val list = remember(all, filter) {
        all.filter {
            when (filter) {
                1 -> it.how == DeletionEntry.TRASH
                2 -> it.how == DeletionEntry.PERMANENT || it.how == DeletionEntry.CLEANER
                3 -> it.how == DeletionEntry.EXTERNAL
                else -> true
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp + LocalBottomInset.current),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SummaryTile("Hari ini", fmtCount(stats[0].toInt()), fmtSize(ctx, stats[1]), Modifier.weight(1f))
                SummaryTile("7 hari", fmtCount(stats[2].toInt()), fmtSize(ctx, stats[3]), Modifier.weight(1f))
                SummaryTile("Sejak dicatat", fmtCount(totalCount.toInt()), fmtSize(ctx, totalBytes), Modifier.weight(1f))
            }
        }
        item {
            Text(
                "Angka di atas hanya menghitung file yang benar-benar hilang dari HP. " +
                    "Yang dipindah ke sampah belum dihitung.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Semua", "Sampah", "Permanen", "Di luar Galeriku").forEachIndexed { i, label ->
                    FilterChip(
                        selected = filter == i,
                        onClick = {
                            filter = i
                            shown = PAGE
                        },
                        label = { Text(label) },
                    )
                }
            }
        }
        if (list.isEmpty()) {
            item {
                Text(
                    "Belum ada catatan. Penghapusan lewat Galeriku dicatat otomatis; penghapusan di luar " +
                        "Galeriku terdeteksi saat aplikasi dibuka berikutnya.",
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = scheme.onSurfaceVariant,
                )
            }
        } else {
            items(list.take(shown).size) { i ->
                val e = list[i]
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(scheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (e.video) Icons.Filled.Videocam else Icons.Filled.Image,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${DeletionEntry.label(e.how)} · ${fmtWhen(e.ts)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            e.folder,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(fmtSize(ctx, e.size), style = MaterialTheme.typography.titleSmall)
                }
            }
            if (list.size > shown) {
                item {
                    OutlinedButton(onClick = { shown += PAGE }, modifier = Modifier.fillMaxWidth()) {
                        Text("Tampilkan $PAGE lagi")
                    }
                }
            }
        }
        item {
            Text(
                "Yang dicatat hanya nama, ukuran, dan folder, bukan isi file. Disimpan di aplikasi ini " +
                    "(maksimal 500 catatan atau 90 hari) dan ikut tersimpan di Cadangan (Setelan). " +
                    "Kalau aplikasi dihapus tanpa Cadangan, riwayat ikut hilang.",
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        if (all.isNotEmpty() || totalCount > 0) {
            item {
                TextButton(onClick = { confirmClear = true }) { Text("Hapus riwayat") }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Hapus riwayat?") },
            text = { Text("Semua catatan penghapusan dan totalnya dikosongkan. File di HP tidak terpengaruh.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    vm.clearDeletionLog()
                }) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Batal") } },
        )
    }
}
