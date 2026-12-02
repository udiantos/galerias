package com.alpa.galeriku.ui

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
import androidx.compose.material3.FilterChip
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
import com.alpa.galeriku.data.WaExtCategory
import java.text.NumberFormat

/** Yang dibuka dari pembersih: satu jenis media ([sub] = null berarti semua asal) atau satu kelompok. */
class WaRef(val category: String, val sub: String?)

/** Hasil pemindaian mode lengkap, disimpan di luar layar supaya tidak dipindai ulang tiap kembali. */
class WaExtState {
    /** null = belum pernah dipindai. */
    var categories by mutableStateOf<List<WaExtCategory>?>(null)
    var scanning by mutableStateOf(false)
    /** Dinaikkan untuk memindai ulang (setelah hapus atau tombol segarkan). */
    var version by mutableIntStateOf(0)
}

private fun fmtCount(n: Int): String = NumberFormat.getIntegerInstance().format(n)

private class GroupRow(val key: String, val label: String, val count: Int, val size: Long, val hidden: Boolean)

private class CatRow(
    val key: String,
    val label: String,
    val count: Int,
    val size: Long,
    val hidden: Boolean,
    val groups: List<GroupRow>,
)

/**
 * Pembersih WhatsApp Business. Mode Cepat memakai data galeri (MediaStore, foto/video saja);
 * mode Lengkap membaca folder langsung dan mengabaikan .nomedia.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaCleanerScreen(
    vm: GalleryViewModel,
    ext: WaExtState,
    extended: Boolean,
    allFiles: Boolean,
    onExtendedChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpen: (WaRef) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Pembersih WhatsApp")
                    Text(
                        "WhatsApp Business",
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
                if (extended && allFiles) {
                    IconButton(onClick = { ext.version++ }) {
                        Icon(Icons.Filled.Refresh, "Pindai ulang")
                    }
                }
            },
        )

        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = !extended,
                onClick = { onExtendedChange(false) },
                label = { Text("Cepat") },
            )
            FilterChip(
                selected = extended,
                onClick = { onExtendedChange(true) },
                label = { Text("Lengkap") },
            )
        }

        if (!extended) {
            val rows = vm.waBusiness.map { c ->
                CatRow(
                    c.key, c.label, c.count, c.size, false,
                    c.groups.map { GroupRow(it.subKey, it.subLabel, it.count, it.size, false) },
                )
            }
            when {
                !vm.loaded -> Info("Memuat…")
                rows.isEmpty() -> Info("Belum ada foto atau video WhatsApp Business yang ditemukan.")
                else -> CatList(
                    rows = rows,
                    unit = "foto dan video",
                    footnote = "Mode Cepat hanya menampilkan foto dan video yang dikenali galeri Android. " +
                        "Stiker, dokumen, pesan suara, dan folder yang disembunyikan WhatsApp (.nomedia) " +
                        "tidak ikut. Pakai mode Lengkap untuk semuanya.\n\n" +
                        "Menghapus dari sini menghapus file aslinya. Di chat WhatsApp, media itu akan " +
                        "tampil sebagai tidak tersedia lagi.",
                    onOpen = onOpen,
                )
            }
        } else if (!allFiles) {
            AllFilesCard()
        } else {
            val cats = ext.categories
            when {
                cats == null || (ext.scanning && cats.isEmpty()) -> Column(Modifier.padding(16.dp)) {
                    Text("Memindai folder WhatsApp…", color = scheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                cats.isEmpty() -> Info("Folder Media WhatsApp Business tidak ditemukan atau kosong.")
                else -> {
                    val rows = cats.map { c ->
                        CatRow(
                            c.dir, c.label, c.count, c.size, c.hidden,
                            c.groups.map { GroupRow(it.subKey, it.subLabel, it.count, it.size, it.hidden) },
                        )
                    }
                    CatList(
                        rows = rows,
                        unit = "file",
                        busy = ext.scanning,
                        footnote = "Mode Lengkap membaca folder langsung, jadi stiker, dokumen, dan folder " +
                            "ber-.nomedia ikut terhitung. Yang bertanda tersembunyi tidak muncul di galeri " +
                            "biasa.\n\nMenghapus dari sini menghapus file aslinya dan tidak bisa dipulihkan. " +
                            "Di chat WhatsApp, media itu akan tampil sebagai tidak tersedia lagi.",
                        onOpen = onOpen,
                    )
                }
            }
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

/** Mode Lengkap butuh izin "Akses semua file" karena folder Android/media milik aplikasi lain. */
@Composable
private fun AllFilesCard() {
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
                "Mode Lengkap membaca folder WhatsApp langsung dari penyimpanan supaya file ber-.nomedia " +
                    "ikut terlihat. Untuk itu Android meminta izin \"Akses semua file\". Izin hanya dipakai " +
                    "di layar ini, dan tidak ada data yang dikirim ke internet.",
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
    busy: Boolean = false,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val palette = listOf(scheme.primary, scheme.tertiary, scheme.secondary, scheme.error, scheme.outline)
    val totalSize = rows.sumOf { it.size }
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
                    Text(fmtSize(ctx, totalSize), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "${fmtCount(totalCount)} $unit",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    // Porsi ukuran tiap jenis media.
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                    ) {
                        rows.forEachIndexed { i, c ->
                            Box(
                                Modifier
                                    .weight(c.size.coerceAtLeast(1L).toFloat())
                                    .fillMaxHeight()
                                    .background(palette[i % palette.size])
                            )
                        }
                    }
                    if (busy) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
        }
        itemsIndexed(rows, key = { _, c -> c.key }) { i, cat ->
            CategoryCard(cat, palette[i % palette.size], onOpen)
        }
        item {
            Text(
                footnote,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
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
                Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(cat.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${fmtCount(cat.count)} item" + if (cat.hidden) " · tersembunyi dari galeri" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(fmtSize(ctx, cat.size), style = MaterialTheme.typography.titleSmall)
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
                            .padding(start = 38.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            g.label + if (g.hidden && !cat.hidden) " (tersembunyi)" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${fmtCount(g.count)} item · ${fmtSize(ctx, g.size)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
