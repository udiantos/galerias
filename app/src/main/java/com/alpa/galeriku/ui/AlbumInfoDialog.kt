package com.alpa.galeriku.ui

import android.os.Environment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alpa.galeriku.data.InfoLine
import com.alpa.galeriku.data.MediaItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Menyusun daftar info sebuah album / folder dari isinya. Ringan, cukup dijalankan di komposisi. */
private fun buildAlbumInfo(
    ctx: android.content.Context,
    name: String,
    custom: Boolean,
    items: List<MediaItem>,
    favorites: Set<Long>,
    customCover: Boolean,
): List<InfoLine> {
    val out = ArrayList<InfoLine>()
    fun add(label: String, value: String?) {
        if (!value.isNullOrBlank()) out.add(InfoLine(label, value))
    }
    fun header(text: String) = out.add(InfoLine(text, "", header = true))
    fun size(b: Long) = "${fmtSize(ctx, b)} ($b byte)"

    val root = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
    val dateFmt = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())

    val photos = items.filter { !it.isVideo }
    val videos = items.filter { it.isVideo }
    val paths = items
        .groupingBy { it.relativePath.ifBlank { "(lokasi tidak diketahui)" } }
        .eachCount()
        .entries
        .sortedByDescending { it.value }

    header("Umum")
    add("Nama", name)
    add("Jenis", if (custom) "Album buatan sendiri" else "Folder di perangkat")
    add("Sampul", if (customCover) "Pilihan sendiri" else "Otomatis (item pertama)")

    header("Lokasi")
    if (custom) {
        add("Penyimpanan", "Album di dalam aplikasi. Hanya daftar pengelompokan, file aslinya tidak dipindahkan atau digandakan.")
        if (paths.isNotEmpty()) {
            add(
                if (paths.size == 1) "Folder asal file" else "Folder asal file (${paths.size} folder)",
                paths.take(6).joinToString("\n") { (p, n) -> "$root/$p  ·  $n item" } +
                    if (paths.size > 6) "\n… dan ${paths.size - 6} folder lain" else "",
            )
        }
    } else {
        if (paths.size == 1) {
            add("Path", "$root/${paths[0].key}")
        } else if (paths.isNotEmpty()) {
            add(
                "Path (${paths.size} lokasi dengan nama sama)",
                paths.take(6).joinToString("\n") { (p, n) -> "$root/$p  ·  $n item" } +
                    if (paths.size > 6) "\n… dan ${paths.size - 6} lokasi lain" else "",
            )
        }
        add("Penyimpanan", "Penyimpanan internal")
    }

    header("Isi")
    add("Total item", "${items.size}")
    add("Foto", "${photos.size}")
    add("Video", "${videos.size}")
    add("Favorit", items.count { it.id in favorites }.takeIf { it > 0 }?.toString())

    if (items.isNotEmpty()) {
        val total = items.sumOf { it.size }
        header("Ukuran")
        add("Total", size(total))
        if (photos.isNotEmpty() && videos.isNotEmpty()) {
            add("Foto", size(photos.sumOf { it.size }))
            add("Video", size(videos.sumOf { it.size }))
        }
        add("Rata-rata per item", fmtSize(ctx, total / items.size))
        items.maxByOrNull { it.size }?.let { add("Terbesar", "${it.name}\n${fmtSize(ctx, it.size)}") }

        header("Waktu")
        items.minByOrNull { it.takenMs }?.let { add("Item tertua", dateFmt.format(Date(it.takenMs))) }
        items.maxByOrNull { it.takenMs }?.let { add("Item terbaru", dateFmt.format(Date(it.takenMs))) }
        items.maxOfOrNull { it.modifiedMs }?.takeIf { it > 0 }?.let { add("Terakhir diubah", dateFmt.format(Date(it))) }
        if (videos.isNotEmpty()) add("Total durasi video", fmtDuration(videos.sumOf { it.durationMs }))
        items.filter { it.width > 0 && it.height > 0 }
            .maxByOrNull { it.width.toLong() * it.height }
            ?.let { add("Resolusi tertinggi", "${it.width} × ${it.height}") }
    }
    return out
}

/** Dialog info album: lokasi, jumlah isi, ukuran, dan rentang waktu. Teks bisa disalin dengan tekan lama. */
@Composable
fun AlbumInfoDialog(
    name: String,
    custom: Boolean,
    items: List<MediaItem>,
    favorites: Set<Long>,
    customCover: Boolean,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val lines = remember(name, custom, items, favorites, customCover) {
        buildAlbumInfo(ctx, name, custom, items, favorites, customCover)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Info album") },
        text = {
            SelectionContainer {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    lines.forEach { line ->
                        if (line.header) {
                            Text(
                                line.label,
                                modifier = Modifier.padding(top = 6.dp),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Column {
                                Text(
                                    line.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(line.value, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
    )
}
