package com.alpa.galeriku.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoAlbum
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alpa.galeriku.data.thumbRequest
import coil.compose.AsyncImage
import com.alpa.galeriku.GalleryViewModel
import com.alpa.galeriku.albumKey
import com.alpa.galeriku.data.MediaItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsScreen(vm: GalleryViewModel, nav: PageNav? = null, onOpen: (AlbumRef) -> Unit) {
    var creating by remember { mutableStateOf(false) }
    var arranging by remember { mutableStateOf(false) }
    var coverTarget by remember { mutableStateOf<AlbumRef?>(null) }

    Column(Modifier.fillMaxSize()) {
        PagerFixedBar {
        TopAppBar(
            title = { if (nav != null) PageTitle("Album", nav) else Text("Album") },
            actions = {
                IconButton(onClick = { arranging = true }) {
                    Icon(Icons.Filled.SwapVert, "Atur urutan album")
                }
                IconButton(onClick = { creating = true }) {
                    Icon(Icons.Filled.Add, "Album baru")
                }
                if (nav != null) PageMoreMenu(nav)
            },
        )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(
                start = 12.dp,
                top = 12.dp,
                end = 12.dp,
                bottom = 12.dp + LocalBottomInset.current,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Tekan lama album untuk mengganti sampulnya. Ikon panah atas-bawah di pojok kanan atas untuk mengatur urutan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Album saya", style = MaterialTheme.typography.titleMedium)
            }
            if (vm.albums.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "Belum ada album. Tekan + untuk membuat album baru.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(vm.orderedAlbumNames, key = { "a:$it" }) { name ->
                val list = vm.albumItems(name)
                val key = albumKey(name, true)
                val bytes = remember(list) { list.sumOf { it.size } }
                AlbumCard(
                    name = name,
                    count = list.size,
                    bytes = bytes,
                    cover = vm.coverOf(list, key),
                    customCover = key in vm.albumCovers,
                    onClick = { onOpen(AlbumRef(name, true)) },
                    onPickCover = { coverTarget = AlbumRef(name, true) },
                    onResetCover = { vm.clearAlbumCover(key) },
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Folder di perangkat",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(vm.orderedFolders, key = { "f:${it.first}" }) { entry ->
                val key = albumKey(entry.first, false)
                val bytes = remember(entry.second) { entry.second.sumOf { it.size } }
                AlbumCard(
                    name = entry.first,
                    count = entry.second.size,
                    bytes = bytes,
                    cover = vm.coverOf(entry.second, key),
                    customCover = key in vm.albumCovers,
                    onClick = { onOpen(AlbumRef(entry.first, false)) },
                    onPickCover = { coverTarget = AlbumRef(entry.first, false) },
                    onResetCover = { vm.clearAlbumCover(key) },
                )
            }
        }
    }

    if (creating) {
        NameDialog(
            title = "Album baru",
            initial = "",
            confirmText = "Buat",
            onConfirm = { name ->
                vm.createAlbum(name)
                creating = false
            },
            onDismiss = { creating = false },
        )
    }

    if (arranging) {
        OrderDialog(vm) { arranging = false }
    }

    coverTarget?.let { ref ->
        val list = if (ref.custom) vm.albumItems(ref.name) else vm.folderItems(ref.name)
        val key = albumKey(ref.name, ref.custom)
        CoverPickerDialog(
            title = ref.name,
            media = list,
            currentId = vm.coverOf(list, key)?.id,
            onPick = {
                vm.setAlbumCover(key, it.id)
                coverTarget = null
            },
            onDismiss = { coverTarget = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumCard(
    name: String,
    count: Int,
    bytes: Long,
    cover: MediaItem?,
    customCover: Boolean,
    onClick: () -> Unit,
    onPickCover: () -> Unit,
    onResetCover: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menu = true
                    },
                )
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (cover != null) {
                    AsyncImage(
                        model = thumbRequest(LocalContext.current, cover, 256),
                        contentDescription = name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        Icons.Filled.PhotoAlbum,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                name,
                modifier = Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "$count item · ${fmtSize(LocalContext.current, bytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Ganti sampul") },
                onClick = {
                    menu = false
                    onPickCover()
                },
            )
            if (customCover) {
                DropdownMenuItem(
                    text = { Text("Kembalikan sampul otomatis") },
                    onClick = {
                        menu = false
                        onResetCover()
                    },
                )
            }
        }
    }
}

@Composable
private fun FullScreenDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            content()
        }
    }
}

@Composable
private fun DialogHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali")
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Pilih foto dari dalam album untuk dijadikan sampul. */
@Composable
private fun CoverPickerDialog(
    title: String,
    media: List<MediaItem>,
    currentId: Long?,
    onPick: (MediaItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    FullScreenDialog(onDismiss) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            DialogHeader("Pilih sampul: $title", onDismiss)
            if (media.isEmpty()) {
                Text(
                    "Album ini masih kosong, belum ada foto untuk dijadikan sampul.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(media, key = { it.id }) { m ->
                        val selected = m.id == currentId
                        Box(
                            Modifier
                                .aspectRatio(1f)
                                .clickable { onPick(m) }
                                .then(
                                    if (selected) {
                                        Modifier.border(3.dp, MaterialTheme.colorScheme.primary)
                                    } else {
                                        Modifier
                                    }
                                ),
                        ) {
                            AsyncImage(
                                model = thumbRequest(ctx, m, 256),
                                contentDescription = m.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (selected) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = "Sampul sekarang",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Atur urutan album (tombol naik/turun) dan kembalikan ke bawaan. */
@Composable
private fun OrderDialog(vm: GalleryViewModel, onDismiss: () -> Unit) {
    FullScreenDialog(onDismiss) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            DialogHeader("Atur album", onDismiss)
            val names = vm.orderedAlbumNames
            val folders = vm.orderedFolders
            LazyColumn(Modifier.weight(1f)) {
                item {
                    Text(
                        "Ketuk panah untuk menaikkan atau menurunkan album.",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item {
                    Text(
                        "Album saya",
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (names.isEmpty()) {
                    item {
                        Text(
                            "Belum ada album buatan sendiri.",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                itemsIndexed(names, key = { _, n -> "a:$n" }) { i, n ->
                    OrderRow(
                        label = n,
                        detail = "",
                        canUp = i > 0,
                        canDown = i < names.lastIndex,
                        onUp = { vm.moveAlbum(true, n, -1) },
                        onDown = { vm.moveAlbum(true, n, 1) },
                    )
                }
                item {
                    Text(
                        "Folder di perangkat",
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                itemsIndexed(folders, key = { _, e -> "f:${e.first}" }) { i, e ->
                    OrderRow(
                        label = e.first,
                        detail = "${e.second.size} item",
                        canUp = i > 0,
                        canDown = i < folders.lastIndex,
                        onUp = { vm.moveAlbum(false, e.first, -1) },
                        onDown = { vm.moveAlbum(false, e.first, 1) },
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { vm.resetAlbumOrder() },
                    enabled = vm.albumOrder.isNotEmpty(),
                ) { Text("Reset urutan") }
                TextButton(
                    onClick = { vm.resetAlbumCovers() },
                    enabled = vm.albumCovers.isNotEmpty(),
                ) { Text("Reset sampul") }
                Spacer(Modifier.weight(1f))
                Button(onClick = onDismiss) { Text("Selesai") }
            }
        }
    }
}

@Composable
private fun OrderRow(
    label: String,
    detail: String,
    canUp: Boolean,
    canDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotEmpty()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onUp, enabled = canUp) {
            Icon(Icons.Filled.KeyboardArrowUp, "Naikkan")
        }
        IconButton(onClick = onDown, enabled = canDown) {
            Icon(Icons.Filled.KeyboardArrowDown, "Turunkan")
        }
    }
}

/** Isi sebuah album (buatan sendiri atau folder perangkat). */
@Composable
fun AlbumDetailScreen(
    ref: AlbumRef,
    vm: GalleryViewModel,
    actions: GalleryActions,
    onBack: () -> Unit,
    onRenamed: (String) -> Unit,
) {
    val items = if (ref.custom) vm.albumItems(ref.name) else vm.folderItems(ref.name)
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    MediaScreen(
        title = ref.name,
        items = items,
        vm = vm,
        actions = actions,
        customAlbum = if (ref.custom) ref.name else null,
        emptyText = if (ref.custom) {
            "Album masih kosong. Tekan lama foto di tab Foto, lalu tambahkan ke album ini."
        } else {
            "Folder kosong"
        },
        onBack = onBack,
        topActions = {
            if (ref.custom) {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Filled.MoreVert, "Menu")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Ganti nama") },
                        onClick = {
                            menu = false
                            renaming = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Hapus album") },
                        onClick = {
                            menu = false
                            confirmDelete = true
                        },
                    )
                }
            }
        },
    )

    if (renaming) {
        NameDialog(
            title = "Ganti nama album",
            initial = ref.name,
            onConfirm = { newName ->
                if (vm.renameAlbum(ref.name, newName)) {
                    renaming = false
                    onRenamed(newName)
                }
            },
            onDismiss = { renaming = false },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus album \"${ref.name}\"?") },
            text = { Text("Hanya albumnya yang dihapus. Foto dan video di dalamnya tetap aman.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteAlbum(ref.name)
                    onBack()
                }) { Text("Hapus album") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal") } },
        )
    }
}
