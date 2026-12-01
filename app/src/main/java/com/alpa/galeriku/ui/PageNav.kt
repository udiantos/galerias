package com.alpa.galeriku.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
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
