package com.alpa.galeriku.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alpa.galeriku.GalleryViewModel
import com.alpa.galeriku.data.WaCategory
import com.alpa.galeriku.data.WaExtCategory
import com.alpa.galeriku.data.WaFiles
import com.alpa.galeriku.data.WaSource
import java.text.NumberFormat

/** Yang dibuka dari pembersih: satu jenis media ([sub] = null berarti semua asal) atau satu kelompok. */
class WaRef(val category: String, val sub: String?)

/** Hasil pemindaian halaman tingkat lanjut, disimpan di luar layar supaya tidak hilang saat berpindah. */
class WaExtState {
    /** null = belum pernah dipindai. */
    var categories by mutableStateOf<List<WaExtCategory>?>(null)
    var scanning by mutableStateOf(false)
    /** Dinaikkan untuk memindai ulang (setelah hapus atau tombol segarkan). */
    var version by mutableIntStateOf(0)
    var measureDone by mutableIntStateOf(0)
    var measureTotal by mutableIntStateOf(0)
}

/**
 * Memperbarui [WaExtState]: hasil cache langsung tampil, lalu perubahan dibaca dan ukuran file
 * baru dihitung bertahap.
 */
suspend fun WaExtState.scan(ctx: Context, source: WaSource) {
    scanning = true
    try {
        WaFiles.refresh(ctx, source) { cats, done, total ->
            categories = cats
            measureDone = done
            measureTotal = total
        }
    } finally {
        scanning = false
    }
}

/** Warna tiap jenis media: cukup beda satu sama lain dan tetap enak dilihat di tema gelap maupun terang. */
private val WaPalette = listOf(
    Color(0xFF5B8DEF), // biru
    Color(0xFF2BB5A0), // teal
    Color(0xFFF2A93B), // kuning kunyit
    Color(0xFFE8618C), // merah muda
    Color(0xFF8E6CEF), // ungu
    Color(0xFF4CB963), // hijau
    Color(0xFF8A94A6), // abu kebiruan
)

internal fun fmtCount(n: Int): String = NumberFormat.getIntegerInstance().format(n)

private fun toL(n: Int): Long = n.toLong()

private class GroupRow(val key: String, val label: String, val count: Int, val size: Long, val hidden: Boolean)

private class CatRow(
    val key: String,
    val label: String,
    val count: Int,
    val size: Long,
    val hidden: Boolean,
    val groups: List<GroupRow>,
)

/** Pembersih WhatsApp: foto dan video yang dikenali galeri Android, per jenis dan asal. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaCleanerScreen(
    vm: GalleryViewModel,
    /** Nama aplikasi, misalnya "WhatsApp" atau "WhatsApp Business". */
    label: String,
    categories: List<WaCategory>,
    onBack: () -> Unit,
    onOpen: (WaRef) -> Unit,
    onAdvanced: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Pembersih WhatsApp")
                    Text(
                        label,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali")
                }
            },
        )

        val rows = categories.map { c ->
            CatRow(
                c.key, c.label, c.count, c.size, false,
                c.groups.map { GroupRow(it.subKey, it.subLabel, it.count, it.size, false) },
            )
        }
        when {
            !vm.loaded -> Column {
                Info("Memuat…")
                AdvancedLink(onAdvanced)
            }
            rows.isEmpty() -> Column {
                Info("Belum ada foto atau video $label yang ditemukan.")
                AdvancedLink(onAdvanced)
            }
            else -> CatList(
                rows = rows,
                unit = "foto dan video",
                footnote = "Halaman ini hanya menampilkan foto dan video yang dikenali galeri Android. " +
                    "Stiker, dokumen, pesan suara, dan folder yang disembunyikan WhatsApp (.nomedia) " +
                    "tidak ikut; untuk itu buka Tingkat lanjut di bawah.\n\n" +
                    "Menghapus dari sini menghapus file aslinya. Di chat WhatsApp, media itu akan " +
                    "tampil sebagai tidak tersedia lagi.",
                onOpen = onOpen,
                footer = { AdvancedLink(onAdvanced) },
            )
        }
    }
}

/**
 * Halaman tingkat lanjut: membaca folder langsung dan mengabaikan .nomedia, jadi stiker, dokumen,
 * dan folder tersembunyi ikut terlihat.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaAdvancedScreen(
    label: String,
    ext: WaExtState,
    allFiles: Boolean,
    chatCount: Int,
    onBack: () -> Unit,
    onOpen: (WaRef) -> Unit,
    onChats: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Tingkat lanjut")
                    Text(
                        "$label · semua file",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali")
                }
            },
            actions = {
                if (allFiles) {
                    IconButton(onClick = { ext.version++ }) {
                        Icon(Icons.Filled.Refresh, "Pindai ulang")
                    }
                }
            },
        )

        if (!allFiles) {
            AllFilesCard()
            return@Column
        }

        val cats = ext.categories
        when {
            cats == null -> Column(Modifier.padding(16.dp)) {
                Text("Membaca folder WhatsApp…", color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            cats.isEmpty() -> Info("Folder Media $label tidak ditemukan atau kosong.")
            else -> {
                // Selama ukuran dihitung urutan mengikuti jumlah file (supaya tidak melompat-lompat);
                // setelah selesai, urut dari yang terbesar.
                val measuring = ext.scanning
                val rows = cats
                    .sortedByDescending { if (measuring) toL(it.count) else it.size }
                    .map { c ->
                        CatRow(
                            c.dir, c.label, c.count, c.size, c.hidden,
                            c.groups
                                .sortedByDescending { if (measuring) toL(it.count) else it.size }
                                .map { GroupRow(it.subKey, it.subLabel, it.count, it.size, it.hidden) },
                        )
                    }
                CatList(
                    rows = rows,
                    unit = "file",
                    progress = if (measuring && ext.measureTotal > 0) ext.measureDone to ext.measureTotal else null,
                    footnote = "Halaman ini membaca folder langsung, jadi stiker, dokumen, dan folder " +
                        "ber-.nomedia ikut terhitung. Yang bertanda tersembunyi tidak muncul di galeri " +
                        "biasa. Hasil pemindaian disimpan, jadi pembukaan berikutnya lebih cepat.\n\n" +
                        "Menghapus dari sini menghapus file aslinya dan tidak bisa dipulihkan. " +
                        "Di chat WhatsApp, media itu akan tampil sebagai tidak tersedia lagi.",
                    onOpen = onOpen,
                    header = { ChatsLink(chatCount, onChats) },
                )
            }
        }
    }
}

/** Tautan ke halaman media per chat. */
@Composable
private fun ChatsLink(chatCount: Int, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceVariant.copy(alpha = 0.5f)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Media per chat", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (chatCount == 0) {
                        "Impor ekspor chat untuk tahu media mana milik chat siapa."
                    } else {
                        "$chatCount chat diimpor"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Info(text: String) {
    Text(
        text,
        modifier = Modifier.padding(16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Tautan ke halaman tingkat lanjut, di bawah isi halaman utama. */
@Composable
private fun AdvancedLink(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Tingkat lanjut", style = MaterialTheme.typography.titleSmall, color = scheme.primary)
            Text(
                "Lihat semua file, termasuk stiker, dokumen, dan folder yang disembunyikan dari galeri.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = scheme.primary,
        )
    }
}

/** Halaman tingkat lanjut butuh izin "Akses semua file" karena folder Android/media milik aplikasi lain. */
@Composable
internal fun AllFilesCard() {
    val ctx = LocalContext.current
    Surface(
        modifier = Modifier.padding(16.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Butuh izin akses semua file", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                "Halaman ini membaca folder WhatsApp langsung dari penyimpanan supaya file ber-.nomedia " +
                    "ikut terlihat. Untuk itu Android meminta izin \"Akses semua file\". Izin hanya dipakai " +
                    "di halaman ini, dan tidak ada data yang dikirim ke internet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                val uri = Uri.fromParts("package", ctx.packageName, null)
                try {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, uri))
                } catch (e: Exception) {
                    try {
                        ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    } catch (e2: Exception) {
                        // Pengaturan tidak bisa dibuka: biarkan.
                    }
                }
            }) { Text("Buka pengaturan izin") }
        }
    }
}

@Composable
private fun CatList(
    rows: List<CatRow>,
    unit: String,
    footnote: String,
    onOpen: (WaRef) -> Unit,
    /** (selesai, total) selama ukuran masih dihitung; null kalau sudah selesai. */
    progress: Pair<Int, Int>? = null,
    footer: (@Composable () -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val sizeKnown = rows.all { it.size >= 0 }
    val totalSize = if (sizeKnown) rows.sumOf { it.size } else -1L
    val totalCount = rows.sumOf { it.count }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = 16.dp + LocalBottomInset.current,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = scheme.surfaceVariant) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        if (sizeKnown) fmtSize(ctx, totalSize) else "Menghitung…",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        "${fmtCount(totalCount)} $unit",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    if (sizeKnown) {
                        // Porsi ukuran tiap jenis media: satu batang utuh, segmen kecil diberi lebar minimum.
                        val minShare = totalSize * 0.012f
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp)),
                        ) {
                            rows.forEachIndexed { i, c ->
                                Box(
                                    Modifier
                                        .weight(maxOf(c.size.toFloat(), minShare, 1f))
                                        .fillMaxHeight()
                                        .background(WaPalette[i % WaPalette.size])
                                )
                            }
                        }
                    } else if (progress != null) {
                        val (done, total) = progress
                        Text(
                            "Menghitung ukuran: $done dari $total",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { if (total > 0) done.toFloat() / total else 0f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        if (header != null) {
            item { header() }
        }
        itemsIndexed(rows, key = { _, c -> c.key }) { i, cat ->
            CategoryCard(cat, WaPalette[i % WaPalette.size], onOpen)
        }
        item {
            Text(
                footnote,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
        if (footer != null) {
            item { footer() }
        }
    }
}

@Composable
private fun CategoryCard(cat: CatRow, dot: Color, onOpen: (WaRef) -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceVariant.copy(alpha = 0.5f)) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(WaRef(cat.key, null)) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(cat.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${fmtCount(cat.count)} item" + if (cat.hidden) " · tersembunyi dari galeri" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(
                    if (cat.size >= 0) fmtSize(ctx, cat.size) else "…",
                    style = MaterialTheme.typography.titleSmall,
                )
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                )
            }
            // Rincian asal hanya kalau ada lebih dari satu (misalnya Diterima dan Terkirim).
            if (cat.groups.size > 1) {
                cat.groups.forEach { g ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onOpen(WaRef(cat.key, g.key)) }
                            .padding(start = 40.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            g.label + if (g.hidden && !cat.hidden) " (tersembunyi)" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${fmtCount(g.count)} item" + if (g.size >= 0) " · ${fmtSize(ctx, g.size)}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
