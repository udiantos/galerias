package com.alpa.galeriku.data

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class MediaItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val isVideo: Boolean,
    val takenMs: Long,
    val size: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val folder: String,
    /** Contoh: "Pictures/Screenshots/" */
    val relativePath: String = "",
    /** Kapan file ditambahkan / terakhir diubah (ms). 0 kalau tidak diketahui. */
    val addedMs: Long = 0L,
    val modifiedMs: Long = 0L,
)

data class AppSettings(
    val permanentDelete: Boolean = false,
    val trashDays: Int = 30,
    val columns: Int = 3,
    /** 0 = ikut sistem, 1 = terang, 2 = gelap, 3 = AMOLED (hitam pekat) */
    val theme: Int = 0,
    /** 0 = tanggal, 1 = nama, 2 = ukuran */
    val sortBy: Int = 0,
    val sortAsc: Boolean = false,
    /** Latar penampil foto: 0 = hitam, 1 = putih */
    val viewerBg: Int = 0,
    /** Aksi geser ke atas di penampil: 0 = info, 1 = hapus, 2 = favorit, 3 = bagikan, 4 = album, 5 = tidak ada */
    val viewerSwipeUp: Int = 0,
    /** Geser ke bawah di penampil untuk menutup. */
    val viewerSwipeDownClose: Boolean = true,
    /** Urutan halaman Album: 0 = default (urutan atur sendiri), 1 = terakhir diubah, 2 = terakhir ditambahkan, 3 = jumlah item, 4 = ukuran, 5 = nama */
    val albumSortBy: Int = 0,
    /** True = urutan dibalik dari bentuk aslinya (terbaru -> terlama, terbanyak -> tersedikit, dst.) */
    val albumSortReverse: Boolean = false,
)
