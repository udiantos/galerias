package com.alpa.galeriku.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoAlbum
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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

/** Nomor halaman. Foto, Video, dan Album dipilih lewat judul; sisanya lewat menu titik tiga. */
object Page {
    const val PHOTOS = 0
    const val ALBUMS = 1
    const val FAVORITES = 2
    const val TRASH = 3
    const val SETTINGS = 4
    const val VIDEOS = 5
}

/** current = halaman aktif; onSelect = pindah halaman utama; onOpen = buka halaman sekunder (ada tombol kembali). */
class PageNav(
    val current: Int,
    val onSelect: (Int) -> Unit,
    val onOpen: (Int) -> Unit,
)

/** Judul dengan siku ke bawah; diketuk membuka pilihan Foto / Video / Album. */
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
                Triple(Page.PHOTOS, "Foto", Icons.Filled.PhotoLibrary),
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

/** Menu titik tiga di pojok kanan atas: Favorit, Sampah, Setelan. */
@Composable
fun PageMoreMenu(nav: PageNav) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Menu")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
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
