package com.alpa.galeriku.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoAlbum
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.DialogWindowProvider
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
    var menuTarget by remember { mutableStateOf<AlbumMenuTarget?>(null) }
    var infoTarget by remember { mutableStateOf<AlbumRef?>(null) }
    var sortMenu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        PagerFixedBar {
        TopAppBar(
            title = { if (nav != null) PageTitle("Album", nav) else Text("Album") },
            actions = {
                Box {
                    IconButton(onClick = { sortMenu = true }) {
                        Icon(Icons.AutoMirrored.Filled.Sort, "Urutkan album")
                    }
                    AlbumSortMenu(
                        expanded = sortMenu,
                        sortBy = vm.settings.albumSortBy,
                        reverse = vm.settings.albumSortReverse,
                        onDismiss = { sortMenu = false },
                        onPick = { v ->
                            sortMenu = false
                            vm.updateSettings { it.copy(albumSortBy = v) }
                        },
                        onToggleReverse = {
                            sortMenu = false
                            vm.updateSettings { it.copy(albumSortReverse = !it.albumSortReverse) }
                        },
                    )
                }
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
                    "Tekan lama album untuk ganti sampul atau melihat info album. Ikon urut di pojok kanan atas untuk memilih cara mengurutkan, ikon panah atas-bawah untuk mengatur urutan sendiri.",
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
            items(vm.displayAlbumNames, key = { "a:$it" }) { name ->
                val list = vm.albumItems(name)
                val key = albumKey(name, true)
                val bytes = remember(list) { list.sumOf { it.size } }
                AlbumCard(
                    name = name,
                    count = list.size,
                    bytes = bytes,
                    cover = vm.coverOf(list, key),
                    onClick = { onOpen(AlbumRef(name, true)) },
                    onLongPress = { bounds ->
                        menuTarget = AlbumMenuTarget(
                            AlbumRef(name, true), name, list.size, bytes,
                            vm.coverOf(list, key), key in vm.albumCovers, bounds,
                        )
                    },
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Folder di perangkat",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(vm.displayFolders, key = { "f:${it.first}" }) { entry ->
                val key = albumKey(entry.first, false)
                val bytes = remember(entry.second) { entry.second.sumOf { it.size } }
                AlbumCard(
                    name = entry.first,
                    count = entry.second.size,
                    bytes = bytes,
                    cover = vm.coverOf(entry.second, key),
                    onClick = { onOpen(AlbumRef(entry.first, false)) },
                    onLongPress = { bounds ->
                        menuTarget = AlbumMenuTarget(
                            AlbumRef(entry.first, false), entry.first, entry.second.size, bytes,
                            vm.coverOf(entry.second, key), key in vm.albumCovers, bounds,
                        )
                    },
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

    menuTarget?.let { t ->
        AlbumActionOverlay(
            target = t,
            onDismiss = { menuTarget = null },
            onPickCover = {
                menuTarget = null
                coverTarget = t.ref
            },
            onResetCover = {
                menuTarget = null
                vm.clearAlbumCover(albumKey(t.ref.name, t.ref.custom))
            },
            onInfo = {
                menuTarget = null
                infoTarget = t.ref
            },
        )
    }

    infoTarget?.let { ref ->
        val list = if (ref.custom) vm.albumItems(ref.name) else vm.folderItems(ref.name)
        AlbumInfoDialog(
            name = ref.name,
            custom = ref.custom,
            items = list,
            favorites = vm.favorites,
            customCover = albumKey(ref.name, ref.custom) in vm.albumCovers,
            onDismiss = { infoTarget = null },
        )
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

/** Data album yang sedang ditekan lama, termasuk posisinya di layar supaya bisa disorot. */
private class AlbumMenuTarget(
    val ref: AlbumRef,
    val name: String,
    val count: Int,
    val bytes: Long,
    val cover: MediaItem?,
    val customCover: Boolean,
    val bounds: Rect,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumCard(
    name: String,
    count: Int,
    bytes: Long,
    cover: MediaItem?,
    onClick: () -> Unit,
    onLongPress: (Rect) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var bounds by remember { mutableStateOf(Rect.Zero) }

    Box(Modifier.fillMaxWidth()) {
        AlbumCardBody(
            name = name,
            count = count,
            bytes = bytes,
            cover = cover,
            modifier = Modifier
                .onGloballyPositioned { bounds = Rect(it.positionOnScreen(), it.size.toSize()) }
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPress(bounds)
                    },
                ),
        )
    }
}

/** Tampilan kartu album (sampul + nama + jumlah). Dipakai di grid dan di lapisan sorotan. */
@Composable
private fun AlbumCardBody(
    name: String,
    count: Int,
    bytes: Long,
    cover: MediaItem?,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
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
}

/**
 * Lapisan layar penuh saat album ditekan lama: seluruh layar (termasuk status bar dan
 * navigasi bawah) diredupkan, hanya kartu album terpilih dan menu aksinya yang tetap terang.
 */
@Composable
private fun AlbumActionOverlay(
    target: AlbumMenuTarget,
    onDismiss: () -> Unit,
    onPickCover: () -> Unit,
    onResetCover: () -> Unit,
    onInfo: () -> Unit,
) {
    val density = LocalDensity.current
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var menuSize by remember { mutableStateOf(IntSize.Zero) }

    // Animasi masuk: redup perlahan, kartu sedikit "terangkat", menu membesar dari kecil.
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val progress by animateFloatAsState(if (shown) 1f else 0f, tween(180), label = "albumOverlay")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        // Redupnya kita gambar sendiri (animasi), jadi redup bawaan dialog dimatikan.
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.apply {
                setDimAmount(0f)
                setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned {
                    rootOrigin = it.positionOnScreen()
                    rootSize = it.size
                }
                .background(Color.Black.copy(alpha = 0.72f * progress))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        ) {
            val margin = with(density) { 12.dp.roundToPx() }
            val gap = with(density) { 10.dp.roundToPx() }
            val cardX = (target.bounds.left - rootOrigin.x).toInt()
            val cardY = (target.bounds.top - rootOrigin.y).toInt()
            val cardW = target.bounds.width.toInt()
            val cardH = target.bounds.height.toInt()

            // Kartu album yang disorot, tepat di atas posisi aslinya.
            Box(
                Modifier
                    .offset { IntOffset(cardX, cardY) }
                    .width(with(density) { cardW.toDp() })
                    .graphicsLayer {
                        val s = 1f + 0.04f * progress
                        scaleX = s
                        scaleY = s
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            ) {
                AlbumCardBody(
                    name = target.name,
                    count = target.count,
                    bytes = target.bytes,
                    cover = target.cover,
                )
            }

            // Menu: di bawah kartu, atau di atasnya kalau tidak muat.
            val menuW = menuSize.width
            val menuH = menuSize.height
            val fitsBelow = cardY + cardH + gap + menuH <= rootSize.height - margin
            val menuY = (if (fitsBelow) cardY + cardH + gap else cardY - gap - menuH)
                .coerceIn(margin, (rootSize.height - menuH - margin).coerceAtLeast(margin))
            val menuX = (if (cardX + menuW + margin <= rootSize.width) cardX else cardX + cardW - menuW)
                .coerceIn(margin, (rootSize.width - menuW - margin).coerceAtLeast(margin))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset { IntOffset(menuX, menuY) }
                    .graphicsLayer {
                        // Tersembunyi sampai ukurannya terukur, supaya tidak "loncat".
                        alpha = if (menuW == 0) 0f else progress
                        val s = 0.9f + 0.1f * progress
                        scaleX = s
                        scaleY = s
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                            if (menuX == cardX) 0f else 1f,
                            if (fitsBelow) 0f else 1f,
                        )
                    }
                    .onGloballyPositioned { menuSize = it.size }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    Modifier.widthIn(min = 220.dp).width(IntrinsicSize.Max).padding(vertical = 6.dp),
                ) {
                    ActionRow(Icons.Filled.Image, "Ganti sampul", onPickCover)
                    if (target.customCover) {
                        ActionRow(Icons.Filled.Restore, "Kembalikan sampul otomatis", onResetCover)
                    }
                    ActionRow(Icons.Outlined.Info, "Info album", onInfo)
                }
            }
        }
    }
}

/** Menu pilihan urutan halaman Album. Mode "Default" = urutan yang diatur sendiri lewat ikon panah atas-bawah. */
@Composable
private fun AlbumSortMenu(
    expanded: Boolean,
    sortBy: Int,
    reverse: Boolean,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
    onToggleReverse: () -> Unit,
) {
    // Pasangan label: (bentuk asli, bentuk dibalik)
    val options = listOf(
        "Default (urutan saya)" to "Default, dibalik",
        "Terbaru diubah" to "Terlama diubah",
        "Terbaru ditambahkan" to "Terlama ditambahkan",
        "Terbanyak" to "Tersedikit",
        "Terbesar" to "Terkecil",
        "Nama A–Z" to "Nama Z–A",
    )
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        options.forEachIndexed { i, (normal, flipped) ->
            val selected = i == sortBy
            DropdownMenuItem(
                text = { Text(if (selected && reverse) flipped else normal) },
                trailingIcon = { if (selected) Icon(Icons.Filled.Check, null) },
                onClick = { onPick(i) },
            )
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text("Balik urutan") },
            trailingIcon = { if (reverse) Icon(Icons.Filled.Check, null) },
            onClick = onToggleReverse,
        )
    }
}

@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, style = MaterialTheme.typography.bodyLarge)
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
                        "Ketuk panah untuk menaikkan atau menurunkan album. Urutan ini dipakai saat pilihan urut di halaman Album adalah \"Default\".",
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
