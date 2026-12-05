package com.alpa.galeriku.ui

import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.delay
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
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
fun AlbumsScreen(
    vm: GalleryViewModel,
    nav: PageNav? = null,
    onDeleteAlbum: (AlbumRef) -> Unit = {},
    onOpen: (AlbumRef) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var coverTarget by remember { mutableStateOf<AlbumRef?>(null) }
    var menuTarget by remember { mutableStateOf<AlbumMenuTarget?>(null) }
    var infoTarget by remember { mutableStateOf<AlbumRef?>(null) }
    var sortMenu by remember { mutableStateOf(false) }

    // ---- Atur urutan: menu Urut > Atur urutan, lalu tekan sebentar dan geser album. Tekan lama di luar mode ini = menu aksi.
    val haptic = LocalHapticFeedback.current
    val gridState = rememberLazyGridState()
    var gridOrigin by remember { mutableStateOf(Offset.Zero) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }       // posisi jari di dalam grid
    var grab by remember { mutableStateOf(Offset.Zero) }          // posisi jari terhadap pojok kartu saat ditekan
    var startPointer by remember { mutableStateOf(Offset.Zero) }
    var dragMoved by remember { mutableStateOf(false) }
    // Mode atur urutan: dibuka dari menu urut. Di mode ini album bisa digeser; ketuk dan tekan lama (menu) dimatikan.
    var reorderMode by remember { mutableStateOf(false) }
    BackHandler(enabled = reorderMode) { reorderMode = false }
    var liveAlbums by remember { mutableStateOf<List<String>?>(null) }   // urutan sementara selama menggeser
    var liveFolders by remember { mutableStateOf<List<String>?>(null) }
    var startAlbums by remember { mutableStateOf<List<String>>(emptyList()) }
    var startFolders by remember { mutableStateOf<List<String>>(emptyList()) }

    val shownAlbumNames = vm.displayAlbumNames
    val shownFolders = vm.displayFolders
    val albumNames = liveAlbums ?: shownAlbumNames
    val folderNames = liveFolders ?: shownFolders.map { it.first }
    val folderItemsByName = remember(shownFolders) { shownFolders.toMap() }
    val currentAlbums by rememberUpdatedState(shownAlbumNames)
    val currentFolders by rememberUpdatedState(shownFolders.map { it.first })

    fun openMenu(key: String, bounds: Rect) {
        val custom = key.startsWith("a:")
        val name = key.drop(2)
        val list = if (custom) vm.albumItems(name) else vm.folderItems(name)
        menuTarget = AlbumMenuTarget(
            AlbumRef(name, custom), name, list.size, list.sumOf { it.size },
            vm.coverOf(list, key), key in vm.albumCovers, bounds,
        )
    }

    fun updateTarget() {
        val key = dragKey ?: return
        val visible = gridState.layoutInfo.visibleItemsInfo
        val me = visible.firstOrNull { it.key == key } ?: return
        val center = pointer - grab + Offset(me.size.width / 2f, me.size.height / 2f)
        val target = visible.firstOrNull {
            it.key != key && (it.key as? String)?.take(2) == key.take(2) &&
                center.x >= it.offset.x && center.x < it.offset.x + it.size.width &&
                center.y >= it.offset.y && center.y < it.offset.y + it.size.height
        } ?: return
        val name = key.drop(2)
        val targetName = (target.key as String).drop(2)
        val current = (if (key.startsWith("a:")) liveAlbums else liveFolders) ?: return
        val from = current.indexOf(name)
        val to = current.indexOf(targetName)
        if (from < 0 || to < 0) return
        val moved = current.toMutableList().apply { add(to, removeAt(from)) }
        if (key.startsWith("a:")) liveAlbums = moved else liveFolders = moved
    }

    fun endDrag(cancel: Boolean) {
        val key = dragKey ?: return
        val al = liveAlbums
        val fo = liveFolders
        if (!cancel) {
            if (dragMoved && al != null && fo != null && (al != startAlbums || fo != startFolders)) {
                vm.setAlbumOrder(al, fo)
                // Menggeser berarti mengatur urutan sendiri: kembali ke mode Default.
                if (vm.settings.albumSortBy != 0 || vm.settings.albumSortReverse) {
                    vm.updateSettings { it.copy(albumSortBy = 0, albumSortReverse = false) }
                }
            }
        }
        dragKey = null
        liveAlbums = null
        liveFolders = null
        dragMoved = false
    }

    // Layar ikut bergulir saat jari berada di dekat tepi atas/bawah.
    LaunchedEffect(dragKey) {
        if (dragKey == null) return@LaunchedEffect
        while (true) {
            val h = gridState.layoutInfo.viewportSize.height
            val edge = 160f
            val dy = when {
                pointer.y < edge -> -((edge - pointer.y) / edge * 28f)
                pointer.y > h - edge -> (pointer.y - (h - edge)) / edge * 28f
                else -> 0f
            }
            if (dy != 0f) {
                gridState.scrollBy(dy)
                updateTarget()
            }
            delay(16)
        }
    }

    fun dragVisual(key: String): Modifier = Modifier
        .zIndex(if (dragKey == key) 1f else 0f)
        .graphicsLayer {
            if (dragKey == key) {
                val info = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
                if (info != null) {
                    translationX = pointer.x - grab.x - info.offset.x
                    translationY = pointer.y - grab.y - info.offset.y
                }
                scaleX = 1.06f
                scaleY = 1.06f
                alpha = 0.92f
            }
        }

    Column(Modifier.fillMaxSize()) {
        PagerFixedBar {
        if (reorderMode) {
            TopAppBar(
                title = { Text("Atur urutan") },
                actions = {
                    if (vm.albumOrder.isNotEmpty()) {
                        TextButton(onClick = { vm.resetAlbumOrder() }) { Text("Reset") }
                    }
                    TextButton(onClick = { reorderMode = false }) { Text("Selesai") }
                },
            )
        } else TopAppBar(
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
                        onReorder = {
                            sortMenu = false
                            reorderMode = true
                        },
                        canResetOrder = vm.albumOrder.isNotEmpty(),
                        onResetOrder = {
                            sortMenu = false
                            vm.resetAlbumOrder()
                        },
                    )
                }
                IconButton(onClick = { creating = true }) {
                    Icon(Icons.Filled.Add, "Album baru")
                }
                if (nav != null) PageMoreMenu(nav)
            },
        )
        }

        val gridContent: @Composable () -> Unit = {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(
                start = 12.dp,
                top = 12.dp,
                end = 12.dp,
                bottom = 12.dp + LocalBottomInset.current,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            userScrollEnabled = dragKey == null,
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { gridOrigin = it.positionOnScreen() }
                .pointerInput(reorderMode) {
                    if (!reorderMode) return@pointerInput
                    detectDragGesturesAfterLongPress(
                        onDragStart = { pos ->
                            val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                val k = info.key as? String
                                k != null && (k.startsWith("a:") || k.startsWith("f:")) &&
                                    pos.x >= info.offset.x && pos.x < info.offset.x + info.size.width &&
                                    pos.y >= info.offset.y && pos.y < info.offset.y + info.size.height
                            }
                            if (hit != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragKey = hit.key as String
                                grab = pos - Offset(hit.offset.x.toFloat(), hit.offset.y.toFloat())
                                pointer = pos
                                startPointer = pos
                                dragMoved = false
                                startAlbums = currentAlbums
                                startFolders = currentFolders
                                liveAlbums = currentAlbums
                                liveFolders = currentFolders
                            }
                        },
                        onDrag = { change, amount ->
                            if (dragKey != null) {
                                change.consume()
                                pointer += amount
                                if (!dragMoved && (pointer - startPointer).getDistance() > viewConfiguration.touchSlop) {
                                    dragMoved = true
                                }
                                if (dragMoved) updateTarget()
                            }
                        },
                        onDragEnd = { endDrag(false) },
                        onDragCancel = { endDrag(true) },
                    )
                },
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    if (reorderMode) {
                        "Tekan sebentar album lalu geser ke posisi baru. Ketuk Selesai kalau sudah."
                    } else {
                        "Tekan lama album untuk menu (ganti sampul, info, hapus). Untuk memindahkan album, pilih Atur urutan di ikon urut pojok kanan atas."
                    },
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
            items(albumNames, key = { "a:$it" }) { name ->
                val list = vm.albumItems(name)
                val key = albumKey(name, true)
                val bytes = remember(list) { list.sumOf { it.size } }
                AlbumCard(
                    name = name,
                    count = list.size,
                    bytes = bytes,
                    cover = vm.coverOf(list, key),
                    onClick = { onOpen(AlbumRef(name, true)) },
                    onLongPress = { openMenu(key, it) },
                    reorder = reorderMode,
                    modifier = dragVisual(key).then(
                        if (dragKey == key) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                    ),
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Folder di perangkat",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(folderNames, key = { "f:$it" }) { name ->
                val list = folderItemsByName[name].orEmpty()
                val key = albumKey(name, false)
                val bytes = remember(list) { list.sumOf { it.size } }
                AlbumCard(
                    name = name,
                    count = list.size,
                    bytes = bytes,
                    cover = vm.coverOf(list, key),
                    onClick = { onOpen(AlbumRef(name, false)) },
                    onLongPress = { openMenu(key, it) },
                    reorder = reorderMode,
                    modifier = dragVisual(key).then(
                        if (dragKey == key) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                    ),
                )
            }
        }
        }
        if (reorderMode) {
            gridContent()
        } else {
            PullToRefreshBox(
                isRefreshing = vm.refreshing,
                onRefresh = { vm.refresh(manual = true) },
                modifier = Modifier.fillMaxSize(),
            ) { gridContent() }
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

    // Menu album digambar di lapisan akar (GalleryRoot) supaya redupnya menutup seluruh layar.
    val overlayHost = LocalOverlayHost.current
    val menuNow = menuTarget
    val menuOverlay: (@Composable () -> Unit)? = if (menuNow == null) {
        null
    } else {
        @Composable {
            AlbumActionOverlay(
                target = menuNow,
                onDismiss = { menuTarget = null },
                onPickCover = {
                    menuTarget = null
                    coverTarget = menuNow.ref
                },
                onResetCover = {
                    menuTarget = null
                    vm.clearAlbumCover(albumKey(menuNow.ref.name, menuNow.ref.custom))
                },
                onInfo = {
                    menuTarget = null
                    infoTarget = menuNow.ref
                },
                onDelete = {
                    menuTarget = null
                    onDeleteAlbum(menuNow.ref)
                },
            )
        }
    }
    SideEffect { overlayHost?.content = menuOverlay }
    DisposableEffect(Unit) { onDispose { overlayHost?.content = null } }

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
    reorder: Boolean,
    modifier: Modifier = Modifier,
) {
    // Ketuk = buka album, tekan lama = menu. Di mode atur urutan keduanya mati; geser ditangani oleh grid.
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box(modifier.fillMaxWidth().onGloballyPositioned { coords = it }) {
        AlbumCardBody(
            name = name,
            count = count,
            bytes = bytes,
            cover = cover,
            highlighted = pressed && !reorder,
            // Tanpa clip di sini: sudut membulat hanya untuk sampul (sudah di AlbumCardBody),
            // kalau seluruh kartu di-clip, huruf di pojok kiri bawah teks ikut terpotong.
            modifier = Modifier
                .then(
                    if (reorder) {
                        Modifier
                    } else {
                        Modifier.combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = onClick,
                            onLongClick = {
                                val c = coords
                                if (c != null && c.isAttached) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onLongPress(
                                        Rect(c.positionOnScreen(), Size(c.size.width.toFloat(), c.size.height.toFloat())),
                                    )
                                }
                            },
                        )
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
    highlighted: Boolean = false,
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
            // Sorotan saat ditekan: hanya di sampul, tidak sampai ke teks.
            if (highlighted) {
                Box(Modifier.matchParentSize().background(Color.White.copy(alpha = 0.22f)))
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
    onDelete: () -> Unit,
) {
    val density = LocalDensity.current
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var menuSize by remember { mutableStateOf(IntSize.Zero) }

    // Animasi masuk: redup perlahan, kartu sedikit "terangkat", menu membesar dari kecil.
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val progress by animateFloatAsState(if (shown) 1f else 0f, tween(180), label = "albumOverlay")

    // Digambar di dalam jendela aplikasi (bukan Dialog) supaya redupnya menutup sampai dasar layar.
    BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize()) {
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
                    ActionRow(Icons.Filled.Delete, "Hapus album", onDelete, danger = true)
                }
            }
        }
    }
}

/** Menu pilihan urutan halaman Album. Mode "Default" = urutan yang diatur sendiri lewat menu Atur urutan. */
@Composable
private fun AlbumSortMenu(
    expanded: Boolean,
    sortBy: Int,
    reverse: Boolean,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
    onToggleReverse: () -> Unit,
    onReorder: () -> Unit,
    canResetOrder: Boolean,
    onResetOrder: () -> Unit,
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
            text = { Text("Atur urutan") },
            onClick = onReorder,
        )
        DropdownMenuItem(
            text = { Text("Balik urutan") },
            trailingIcon = { if (reverse) Icon(Icons.Filled.Check, null) },
            onClick = onToggleReverse,
        )
        if (canResetOrder) {
            DropdownMenuItem(
                text = { Text("Reset urutan saya") },
                onClick = onResetOrder,
            )
        }
    }
}

@Composable
private fun ActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (danger) MaterialTheme.colorScheme.error else Color.Unspecified,
        )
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
