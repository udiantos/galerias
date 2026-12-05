package com.alpa.galeriku.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PhotoAlbum
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.alpa.galeriku.albumKey
import com.alpa.galeriku.GalleryViewModel
import com.alpa.galeriku.data.AlbumDelete
import com.alpa.galeriku.data.ExternalMedia
import com.alpa.galeriku.data.ExternalRequest
import com.alpa.galeriku.data.FileKinds
import com.alpa.galeriku.data.FileOps
import com.alpa.galeriku.data.WaChat
import com.alpa.galeriku.data.WaChatParser
import com.alpa.galeriku.data.WaChatStore
import com.alpa.galeriku.data.WaCleaner
import com.alpa.galeriku.data.WaFiles
import com.alpa.galeriku.data.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private fun mediaPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

private fun hasAccess(ctx: Context): Boolean =
    mediaPermissions().any {
        ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
    }

@Composable
fun GalleryRoot(
    vm: GalleryViewModel,
    external: ExternalRequest? = null,
    onExternalDone: () -> Unit = {},
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasAccess(context)) }
    // File dari "Buka dengan": ditampilkan sendiri, tanpa memuat seluruh galeri.
    val externalItem = remember(external) {
        external?.let { ExternalMedia.resolve(context, it.uri, it.mime) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        granted = hasAccess(context)
        if (granted) vm.refresh()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = hasAccess(context)
        if (granted && externalItem == null) vm.refresh()
    }

    val overlayHost = remember { OverlayHost() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        CompositionLocalProvider(LocalOverlayHost provides overlayHost) {
            Box(Modifier.fillMaxSize()) {
                when {
                    externalItem != null -> ExternalViewer(vm, externalItem, onExternalDone)
                    granted -> GalleryMain(vm)
                    else -> PermissionScreen(onGrant = { permissionLauncher.launch(mediaPermissions()) })
                }
                // Lapisan layar penuh (menu album) di atas semua halaman.
                val overlay = overlayHost.content
                if (overlay != null) overlay()
            }
        }
    }
}

@Composable
private fun ExternalViewer(vm: GalleryViewModel, item: MediaItem, onDone: () -> Unit) {
    val noop = remember {
        GalleryActions(
            open = { _, _, _ -> },
            delete = {},
            deleteForever = {},
            addToAlbum = {},
            move = {},
            copy = {},
            rename = {},
        )
    }
    val request = remember(item) { ViewerRequest(listOf(item), 0, false, external = true) }
    ViewerScreen(req = request, vm = vm, actions = noop, onClose = onDone)
}

@Composable
private fun PermissionScreen(onGrant: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.PhotoLibrary,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Izinkan akses foto dan video",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Galeri butuh izin untuk menampilkan foto dan video di perangkatmu. " +
                "Tidak ada data yang dikirim ke internet.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onGrant) { Text("Beri izin") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = {
            context.startActivity(
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", context.packageName, null))
            )
        }) { Text("Buka pengaturan aplikasi") }
    }
}

private class FolderOp(val items: List<MediaItem>, val move: Boolean)

private class PendingWrite(val items: List<MediaItem>, val dest: String?, val newName: String?)

@Composable
private fun GalleryMain(vm: GalleryViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // Halaman aktif, dan halaman utama terakhir (Semua/Foto/Video/Album/Sampah) untuk tombol kembali dari Favorit/Setelan.
    var tab by rememberSaveable { mutableIntStateOf(Page.ALL) }
    var mainTab by rememberSaveable { mutableIntStateOf(Page.ALL) }
    var expiredAsked by rememberSaveable { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<ViewerRequest?>(null) }
    var openAlbum by remember { mutableStateOf<AlbumRef?>(null) }
    // Daftar yang dibuka dari halaman Ringkasan (StatsList.BIG_VIDEOS / SCREENSHOTS); null = halaman Ringkasan sendiri.
    var statsList by remember { mutableStateOf<String?>(null) }
    // Tab halaman Aktivitas: 0 = Masuk, 1 = Dihapus.
    var activityTab by rememberSaveable { mutableIntStateOf(0) }
    var pickerItems by remember { mutableStateOf<List<MediaItem>?>(null) }
    var waOpen by remember { mutableStateOf<WaRef?>(null) }
    // Pembersih WhatsApp mode Lengkap (baca folder langsung, abaikan .nomedia).
    var waExtended by rememberSaveable { mutableStateOf(false) }
    var allFiles by remember { mutableStateOf(WaFiles.hasAccess()) }
    // Pembersih untuk WhatsApp biasa atau WhatsApp Business; masing-masing punya hasil pindai dan daftar chat sendiri.
    var waBiz by rememberSaveable { mutableStateOf(false) }
    val waSource = if (waBiz) WaCleaner.BUSINESS else WaCleaner.REGULAR
    val waExtReg = remember { WaExtState() }
    val waExtBiz = remember { WaExtState() }
    val waExt = if (waBiz) waExtBiz else waExtReg
    var extDeleteTarget by remember { mutableStateOf<List<MediaItem>?>(null) }
    // Media per chat (dari ekspor chat WhatsApp).
    val waChatsReg = remember { WaChatsState() }
    val waChatsBiz = remember { WaChatsState() }
    val waChats = if (waBiz) waChatsBiz else waChatsReg
    var waChatsPage by rememberSaveable { mutableStateOf(false) }
    /** Chat yang dibuka: id chat, -1 = belum terkait chat manapun, null = daftar chat. */
    var waChatSel by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingImport by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var chatRemove by remember { mutableStateOf<WaChat?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allFiles = WaFiles.hasAccess() }

    // Pindai folder WhatsApp saat mode Lengkap dibuka (dan setiap kali diminta ulang).
    LaunchedEffect(tab, waBiz, waExtended, waChatsPage, allFiles, waExt.version) {
        if (tab == Page.WA_CLEANER && waExtended && !waChatsPage && allFiles) {
            try {
                waExt.scan(context, waSource)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (waExt.categories == null) waExt.categories = emptyList()
            }
        }
    }

    // ---- Hapus album (isi + folder) ----
    var albumDeleteTarget by remember { mutableStateOf<AlbumRef?>(null) }
    var albumQueue by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var albumJob by remember { mutableStateOf<AlbumRef?>(null) }
    var albumJobTotal by remember { mutableStateOf(0) }
    // Dipanggil dari hasil dialog hapus sistem, supaya penghapusan album bisa lanjut ke kelompok berikutnya.
    val albumResultRef = remember { arrayOf<(Boolean) -> Unit>({}) }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val ok = result.resultCode == Activity.RESULT_OK
        if (ok) {
            vm.onPermanentlyDeleted()
        } else {
            vm.pendingDelete = emptyList()
        }
        albumResultRef[0](ok)
    }

    // Hapus permanen: Android menampilkan dialog konfirmasi bawaan sistem.
    fun doDeleteForever(items: List<MediaItem>) {
        if (items.isEmpty()) return
        // Satu permintaan ke sistem dibatasi supaya tidak macet / error kalau jumlahnya ribuan.
        val batch = items.take(500)
        if (batch.size < items.size) {
            scope.launch {
                snackbar.showSnackbar("Menghapus ${batch.size} dari ${items.size}. Ulangi untuk sisanya.")
            }
        }
        vm.pendingDelete = batch.map { it.id }
        val request = MediaStore.createDeleteRequest(context.contentResolver, batch.map { it.uri })
        deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
    }

    var deleteToastJob by remember { mutableStateOf<Job?>(null) }

    // Hapus sesuai pengaturan: ke sampah (bisa diurungkan) atau permanen.
    fun doDelete(items: List<MediaItem>) {
        if (items.isEmpty()) return
        if (vm.settings.permanentDelete) {
            doDeleteForever(items)
        } else {
            vm.moveToTrash(items)
            // Notifikasi lama diganti yang baru (bukan antre), supaya tidak menumpuk saat menghapus berturut-turut.
            deleteToastJob?.cancel()
            deleteToastJob = scope.launch {
                val result = snackbar.showSnackbar(
                    message = "${items.size} item dipindah ke sampah",
                    actionLabel = "Urungkan",
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) vm.restore(items)
            }
        }
    }

    // ---- Pindah / salin / ganti nama ----
    var folderOp by remember { mutableStateOf<FolderOp?>(null) }
    var renameTarget by remember { mutableStateOf<MediaItem?>(null) }
    var pendingWrite by remember { mutableStateOf<PendingWrite?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }

    fun openAllFilesSettings() {
        val uri = Uri.fromParts("package", context.packageName, null)
        try {
            context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, uri))
        } catch (e: Exception) {
            try {
                context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            } catch (e2: Exception) {
                // Pengaturan tidak bisa dibuka: biarkan.
            }
        }
    }

    fun forgetAlbum(ref: AlbumRef) {
        if (ref.custom) vm.deleteAlbum(ref.name) else vm.forgetAlbumMeta(albumKey(ref.name, false))
    }

    fun finishAlbumDelete(ref: AlbumRef, total: Int) {
        forgetAlbum(ref)
        albumJob = null
        val noAccess = !ref.custom && !WaFiles.hasAccess()
        scope.launch {
            val note = if (noAccess) {
                " Folder kosong masih ada; beri izin “Akses semua file” agar folder ikut terhapus."
            } else {
                ""
            }
            val r = snackbar.showSnackbar(
                message = "Album “${ref.name}” dihapus ($total file).$note",
                actionLabel = if (noAccess) "Beri izin" else null,
                duration = if (noAccess) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (r == SnackbarResult.ActionPerformed) openAllFilesSettings()
        }
    }

    // Tanpa izin akses semua file: hapus lewat dialog sistem, maksimal 500 item per dialog, dilanjutkan otomatis.
    fun nextAlbumChunk() {
        val ref = albumJob ?: return
        if (albumQueue.isEmpty()) {
            finishAlbumDelete(ref, albumJobTotal)
            return
        }
        val batch = albumQueue.take(500)
        albumQueue = albumQueue.drop(500)
        vm.pendingDelete = batch.map { it.id }
        val request = MediaStore.createDeleteRequest(context.contentResolver, batch.map { it.uri })
        deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
    }

    albumResultRef[0] = { ok ->
        if (albumJob != null) {
            if (ok) {
                nextAlbumChunk()
            } else {
                albumQueue = emptyList()
                albumJob = null
                scope.launch { snackbar.showSnackbar("Penghapusan album dihentikan") }
            }
        }
    }

    fun startAlbumDelete(ref: AlbumRef, items: List<MediaItem>) {
        if (items.isEmpty()) {
            forgetAlbum(ref)
            return
        }
        if (WaFiles.hasAccess()) {
            scope.launch {
                busy = "Menghapus ${items.size} file…"
                val r = AlbumDelete.withAccess(context, items, removeDirs = !ref.custom) {
                    Handler(Looper.getMainLooper()).post { vm.refresh() }
                }
                vm.pendingDelete = r.deletedIds
                vm.onPermanentlyDeleted()
                busy = null
                if (r.failed == 0) forgetAlbum(ref)
                val msg = buildString {
                    append("Album “${ref.name}”: ${r.ok} file dihapus (${fmtSize(context, r.freed)})")
                    if (!ref.custom && r.dirsRemoved > 0) append(", folder ikut terhapus")
                    if (!ref.custom && r.dirsKept.isNotEmpty()) append(", folder tersisa karena masih berisi file lain")
                    if (r.failed > 0) append(", ${r.failed} gagal")
                }
                snackbar.showSnackbar(msg)
            }
        } else {
            albumJob = ref
            albumJobTotal = items.size
            albumQueue = items
            nextAlbumChunk()
        }
    }

    // Daftar chat yang pernah diimpor dimuat sekali.
    LaunchedEffect(Unit) {
        waChatsBiz.chats = withContext(Dispatchers.IO) { WaChatStore.load(context, WaCleaner.BUSINESS) }
        waChatsBiz.loaded = true
        waChatsReg.chats = withContext(Dispatchers.IO) { WaChatStore.load(context, WaCleaner.REGULAR) }
        waChatsReg.loaded = true
    }

    // Cocokkan nama file di log chat dengan folder WhatsApp saat halaman media per chat dibuka.
    LaunchedEffect(tab, waBiz, waExtended, waChatsPage, allFiles, waChats.chats, waExt.version) {
        if (tab == Page.WA_CLEANER && waExtended && waChatsPage && allFiles &&
            waChats.loaded && waChats.chats.isNotEmpty()
        ) {
            waChats.computing = true
            try {
                val (totals, unknown) = WaFiles.chatTotals(
                    context,
                    waSource,
                    WaChatStore.indexOf(waChats.chats),
                )
                waChats.totals = totals
                waChats.unknown = unknown
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            } finally {
                waChats.computing = false
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) scope.launch {
            busy = "Membaca ekspor chat…"
            val result = try {
                withContext(Dispatchers.IO) { WaChatParser.read(context, uri) }
            } catch (e: Exception) {
                null
            }
            busy = null
            if (result == null || result.second.isEmpty()) {
                snackbar.showSnackbar(
                    "Tidak ada nama file media di berkas ini. Pastikan chat diekspor dengan media."
                )
            } else {
                pendingImport = result
            }
        }
    }

    val writeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val p = pendingWrite
        pendingWrite = null
        if (result.resultCode == Activity.RESULT_OK && p != null) {
            scope.launch {
                val newName = p.newName
                busy = if (newName != null) "Mengganti nama…" else "Memindahkan ${p.items.size} item…"
                val msg = withContext(Dispatchers.IO) {
                    if (newName != null) {
                        if (FileOps.rename(context, p.items.first(), newName)) {
                            "Nama file diganti"
                        } else {
                            "Gagal mengganti nama (mungkin nama itu sudah dipakai)"
                        }
                    } else {
                        val r = FileOps.move(context, p.items, p.dest ?: "")
                        "${r.ok} item dipindahkan" + if (r.failed > 0) ", ${r.failed} gagal" else ""
                    }
                }
                busy = null
                vm.refresh()
                snackbar.showSnackbar(msg)
            }
        }
    }

    // Pindah dan ganti nama butuh izin tulis dari sistem Android.
    fun requestWrite(items: List<MediaItem>, dest: String?, newName: String?) {
        if (items.isEmpty()) return
        val batch = items.take(500)
        pendingWrite = PendingWrite(batch, dest, newName)
        val pi = MediaStore.createWriteRequest(context.contentResolver, batch.map { it.uri })
        writeLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        if (batch.size < items.size) {
            scope.launch {
                snackbar.showSnackbar("Memproses ${batch.size} dari ${items.size}. Ulangi untuk sisanya.")
            }
        }
    }

    fun doCopy(items: List<MediaItem>, dest: String) {
        if (items.isEmpty()) return
        scope.launch {
            busy = "Menyalin ${items.size} item…"
            val r = withContext(Dispatchers.IO) { FileOps.copy(context, items, dest) }
            busy = null
            vm.refresh()
            snackbar.showSnackbar("${r.ok} item disalin" + if (r.failed > 0) ", ${r.failed} gagal" else "")
        }
    }

    val actions = GalleryActions(
        open = { items, index, trash -> viewer = ViewerRequest(items, index, trash) },
        delete = { doDelete(it) },
        deleteForever = { doDeleteForever(it) },
        addToAlbum = { pickerItems = it },
        move = { folderOp = FolderOp(it, true) },
        copy = { folderOp = FolderOp(it, false) },
        rename = { renameTarget = it },
    )

    // Mode Lengkap: file dibaca langsung. Foto/video dibuka di penampil; file lain lewat aplikasi lain.
    fun openExt(items: List<MediaItem>, index: Int) {
        val item = items.getOrNull(index) ?: return
        if (FileKinds.isMedia(item.name)) {
            val media = items.filter { FileKinds.isMedia(it.name) }
            val at = media.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
            viewer = ViewerRequest(media, at, false, external = true)
        } else {
            try {
                val view = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(item.uri, context.contentResolver.getType(item.uri) ?: "*/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(view, null))
            } catch (e: Exception) {
                scope.launch { snackbar.showSnackbar("Tidak ada aplikasi untuk membuka file ini") }
            }
        }
    }

    val extActions = GalleryActions(
        open = { items, index, _ -> openExt(items, index) },
        delete = { extDeleteTarget = it },
        deleteForever = { extDeleteTarget = it },
        addToAlbum = {},
        move = {},
        copy = {},
        rename = {},
    )

    // Pembersih: hapus selalu permanen (ruang benar-benar bebas); penampil dari pembersih ikut aturan ini.
    val cleanerActions = GalleryActions(
        open = { items, index, trash -> viewer = ViewerRequest(items, index, trash, permanent = true) },
        delete = { doDeleteForever(it) },
        deleteForever = { doDeleteForever(it) },
        addToAlbum = actions.addToAlbum,
        move = actions.move,
        copy = actions.copy,
        rename = actions.rename,
    )

    BackHandler(enabled = openAlbum != null) {
        openAlbum = null
    }
    // Di dalam pembersih: dari daftar isi kembali ke ringkasan.
    BackHandler(enabled = openAlbum == null && tab == Page.WA_CLEANER && waOpen != null) {
        waOpen = null
    }
    // Halaman tingkat lanjut: kembali ke halaman utama pembersih.
    BackHandler(
        enabled = openAlbum == null && tab == Page.WA_CLEANER && waOpen == null && waExtended && !waChatsPage,
    ) {
        waExtended = false
    }
    // Media per chat: dari isi sebuah chat ke daftar chat, lalu ke halaman tingkat lanjut.
    BackHandler(
        enabled = openAlbum == null && tab == Page.WA_CLEANER && waExtended && waChatsPage && waChatSel != null,
    ) {
        waChatSel = null
    }
    BackHandler(
        enabled = openAlbum == null && tab == Page.WA_CLEANER && waExtended && waChatsPage && waChatSel == null,
    ) {
        waChatsPage = false
    }
    // Aktivitas: kembali ke Ringkasan.
    BackHandler(enabled = openAlbum == null && tab == Page.ACTIVITY) {
        tab = Page.STATS
    }
    // Ringkasan media: dari daftar (video besar / screenshot) kembali ke ringkasan.
    BackHandler(enabled = openAlbum == null && tab == Page.STATS && statsList != null) {
        statsList = null
    }
    // Dari Favorit/Sampah/Setelan kembali ke halaman utama; dari Foto/Video/Album kembali ke Semua.
    BackHandler(
        enabled = openAlbum == null &&
            (
                tab == Page.FAVORITES || tab == Page.TRASH || tab == Page.SETTINGS ||
                    (tab == Page.STATS && statsList == null) ||
                    (tab == Page.WA_CLEANER && waOpen == null && !waExtended)
                ),
    ) { tab = mainTab }
    BackHandler(
        enabled = openAlbum == null &&
            (tab == Page.PHOTOS || tab == Page.VIDEOS || tab == Page.ALBUMS),
    ) {
        tab = Page.ALL
        mainTab = Page.ALL
    }

    val pageNav = PageNav(
        current = tab,
        onSelect = { page ->
            mainTab = page
            tab = page
        },
        onOpen = { page ->
            if (page == Page.WA_CLEANER || page == Page.WA_BIZ) {
                waBiz = page == Page.WA_BIZ
                waOpen = null
                waExtended = false
                waChatsPage = false
                waChatSel = null
            }
            tab = if (page == Page.WA_BIZ) Page.WA_CLEANER else page
        },
    )

    // Saat sebuah album dibuka, halaman utama (pager) dicopot dari layar. Holder ini menyimpan posisi
    // scroll tiap halaman dan mengembalikannya saat kembali, jadi tidak lompat ke paling atas.
    val saveableHolder = rememberSaveableStateHolder()

    // Geser kiri/kanan untuk pindah antara Semua, Foto, Video, dan Album.
    val pagerState = rememberPagerState(
        initialPage = MainPages.indexOf(mainTab).coerceAtLeast(0),
        pageCount = { MainPages.size },
    )
    val swipeLock = remember { SwipeLock() }
    // Geser selesai -> halaman aktif ikut berubah.
    val onSwipeSettled = { index: Int ->
        val page = MainPages[index.coerceIn(0, MainPages.lastIndex)]
        if (tab in MainPages && tab != page) {
            tab = page
            mainTab = page
        }
    }
    // Pindah lewat menu judul / tombol kembali -> pager ikut bergeser.
    LaunchedEffect(tab) {
        val index = MainPages.indexOf(tab)
        if (index >= 0 && pagerState.currentPage != index) pagerState.animateScrollToPage(index)
    }

    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize()) {
      CompositionLocalProvider(LocalBottomInset provides bottomInset) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                val album = openAlbum
                when {
                    album != null -> AlbumDetailScreen(
                        ref = album,
                        vm = vm,
                        actions = actions,
                        onBack = { openAlbum = null },
                        onRenamed = { openAlbum = AlbumRef(it, true) },
                    )
                    tab in MainPages -> saveableHolder.SaveableStateProvider("main-pages") {
                      HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .heavyPagerSwipe(
                                state = pagerState,
                                enabled = !swipeLock.locked,
                                onSettled = onSwipeSettled,
                            ),
                        userScrollEnabled = false,
                        key = { MainPages[it] },
                    ) { index ->
                      CompositionLocalProvider(
                        LocalPagerBar provides remember(index) { PagerBarInfo(pagerState, index, swipeLock) },
                      ) {
                        when (MainPages[index]) {
                            Page.ALL -> MediaScreen(
                                title = "Galeriku",
                                items = vm.visible,
                                vm = vm,
                                actions = actions,
                                nav = pageNav,
                                subtitle = if (vm.loaded) "${vm.visible.size} item" else null,
                                emptyText = if (vm.loaded) "Belum ada foto atau video" else "Memuat…",
                                onStats = { pageNav.onOpen(Page.STATS) },
                            )
                            Page.PHOTOS -> MediaScreen(
                                title = "Foto",
                                items = vm.photoItems,
                                vm = vm,
                                actions = actions,
                                nav = pageNav,
                                subtitle = if (vm.loaded) "${vm.photoItems.size} foto" else null,
                                emptyText = if (vm.loaded) "Belum ada foto" else "Memuat…",
                            )
                            Page.VIDEOS -> MediaScreen(
                                title = "Video",
                                items = vm.videoItems,
                                vm = vm,
                                actions = actions,
                                nav = pageNav,
                                subtitle = if (vm.loaded) "${vm.videoItems.size} video" else null,
                                emptyText = if (vm.loaded) "Belum ada video" else "Memuat…",
                            )
                            else -> AlbumsScreen(vm, nav = pageNav, onDeleteAlbum = { albumDeleteTarget = it }) { openAlbum = it }
                        }
                      }
                    }
                    }
                    tab == Page.FAVORITES -> MediaScreen(
                        title = "Favorit",
                        items = vm.favoriteItems,
                        vm = vm,
                        actions = actions,
                        onBack = { tab = mainTab },
                        emptyText = "Belum ada favorit. Buka foto lalu ketuk ikon hati.",
                    )
                    tab == Page.TRASH -> MediaScreen(
                        title = "Sampah",
                        items = vm.trashItems,
                        vm = vm,
                        actions = actions,
                        trashMode = true,
                        onBack = { tab = mainTab },
                        subtitle = if (vm.trashItems.isNotEmpty()) {
                            "Item di sini hanya disembunyikan. Pulihkan atau hapus permanen."
                        } else {
                            null
                        },
                        emptyText = "Sampah kosong",
                        topActions = {
                            if (vm.trashItems.isNotEmpty()) {
                                TextButton(onClick = { doDeleteForever(vm.trashItems) }) {
                                    Text("Kosongkan")
                                }
                            }
                        },
                    )
                    tab == Page.WA_CLEANER -> {
                        val ref = waOpen
                        if (waExtended && waChatsPage) {
                            val sel = waChatSel
                            if (sel == null) {
                                WaChatsScreen(
                                    label = waSource.label,
                                    state = waChats,
                                    allFiles = allFiles,
                                    onBack = { waChatsPage = false },
                                    onImport = { importLauncher.launch(arrayOf("*/*")) },
                                    onOpen = { waChatSel = it },
                                    onRemove = { chatRemove = it },
                                )
                            } else {
                                val index = remember(waChats.chats) { WaChatStore.indexOf(waChats.chats) }
                                val loaded by produceState<List<MediaItem>?>(null, sel, waExt.version, index) {
                                    value = try {
                                        WaFiles.chatItems(
                                            context,
                                            waSource,
                                            index,
                                            if (sel < 0) null else sel,
                                        )
                                    } catch (e: Exception) {
                                        if (e is kotlinx.coroutines.CancellationException) throw e
                                        emptyList()
                                    }
                                }
                                val snapshot = loaded
                                // Semua sudah terhapus: kembali ke daftar chat.
                                LaunchedEffect(snapshot) {
                                    if (snapshot != null && snapshot.isEmpty()) waChatSel = null
                                }
                                MediaScreen(
                                    title = if (sel < 0) {
                                        "Belum terkait chat manapun"
                                    } else {
                                        waChats.chats.firstOrNull { it.id == sel }?.name ?: "Chat"
                                    },
                                    items = snapshot.orEmpty(),
                                    vm = vm,
                                    actions = extActions,
                                    cleaner = true,
                                    onBack = { waChatSel = null },
                                    emptyText = if (snapshot == null) "Memuat…" else "Kosong",
                                )
                            }
                        } else if (ref == null) {
                            if (waExtended) {
                                WaAdvancedScreen(
                                    label = waSource.label,
                                    ext = waExt,
                                    allFiles = allFiles,
                                    chatCount = waChats.chats.size,
                                    onBack = { waExtended = false },
                                    onOpen = { waOpen = it },
                                    onChats = { waChatsPage = true },
                                )
                            } else {
                                WaCleanerScreen(
                                    vm = vm,
                                    label = waSource.label,
                                    categories = if (waBiz) vm.waBusiness else vm.waRegular,
                                    onBack = { tab = mainTab },
                                    onOpen = { waOpen = it },
                                    onAdvanced = { waExtended = true },
                                )
                            }
                        } else if (waExtended) {
                            val loaded by produceState<List<MediaItem>?>(null, ref, waExt.version) {
                                value = try {
                                    WaFiles.list(context, waSource, ref.category, ref.sub)
                                } catch (e: Exception) {
                                    if (e is kotlinx.coroutines.CancellationException) throw e
                                    emptyList()
                                }
                            }
                            val cat = waExt.categories?.firstOrNull { it.dir == ref.category }
                            val group = ref.sub?.let { s -> cat?.groups?.firstOrNull { it.subKey == s } }
                            val catLabel = cat?.label ?: WaCleaner.categoryLabel(ref.category)
                            val snapshot = loaded
                            // Semua sudah terhapus: kembali ke ringkasan.
                            LaunchedEffect(snapshot) {
                                if (snapshot != null && snapshot.isEmpty()) waOpen = null
                            }
                            MediaScreen(
                                title = if (ref.sub != null) {
                                    "$catLabel · ${group?.subLabel ?: WaCleaner.subLabel(ref.sub)}"
                                } else {
                                    catLabel
                                },
                                items = snapshot.orEmpty(),
                                vm = vm,
                                actions = extActions,
                                cleaner = true,
                                onBack = { waOpen = null },
                                emptyText = if (snapshot == null) "Memuat…" else "Kosong",
                            )
                        } else {
                            val cat = (if (waBiz) vm.waBusiness else vm.waRegular).firstOrNull { it.key == ref.category }
                            val group = ref.sub?.let { s -> cat?.groups?.firstOrNull { it.subKey == s } }
                            val list = if (ref.sub != null) group?.items.orEmpty() else cat?.items.orEmpty()
                            // Semua sudah terhapus: kembali ke ringkasan.
                            LaunchedEffect(list.isEmpty(), vm.loaded) {
                                if (vm.loaded && list.isEmpty()) waOpen = null
                            }
                            MediaScreen(
                                title = if (group != null) "${cat?.label} · ${group.subLabel}" else cat?.label.orEmpty(),
                                items = list,
                                vm = vm,
                                actions = cleanerActions,
                                cleaner = true,
                                onBack = { waOpen = null },
                                emptyText = "Kosong",
                            )
                        }
                    }
                    tab == Page.ACTIVITY -> ActivityScreen(
                        vm = vm,
                        tab = activityTab,
                        onTab = { activityTab = it },
                        onBack = { tab = Page.STATS },
                        onOpenViewer = { list, index -> viewer = ViewerRequest(list, index, false) },
                    )
                    tab == Page.STATS -> {
                        val key = statsList
                        if (key == null) {
                            StatsScreen(
                                vm = vm,
                                onBack = { tab = mainTab },
                                onOpenList = { statsList = it },
                                onOpenAlbum = { openAlbum = it },
                                onOpenViewer = { list, index -> viewer = ViewerRequest(list, index, false) },
                                onOpenPage = { pageNav.onOpen(it) },
                                onOpenActivity = {
                                    activityTab = it
                                    pageNav.onOpen(Page.ACTIVITY)
                                },
                            )
                        } else {
                            val source = vm.visible
                            val list = remember(source, key) { StatsList.items(key, source) }
                            // Semua sudah dihapus: kembali ke ringkasan.
                            LaunchedEffect(list.isEmpty(), vm.loaded) {
                                if (vm.loaded && list.isEmpty()) statsList = null
                            }
                            MediaScreen(
                                title = StatsList.title(key),
                                items = list,
                                vm = vm,
                                actions = cleanerActions,
                                cleaner = true,
                                onBack = { statsList = null },
                                emptyText = "Kosong",
                            )
                        }
                    }
                    else -> SettingsScreen(vm, onBack = { tab = mainTab })
                }
            }
        }
      }

        viewer?.let { request ->
            ViewerScreen(
                req = request,
                vm = vm,
                actions = if (request.permanent) cleanerActions else actions,
                onClose = { viewer = null },
            )
        }

        // Di atas penampil supaya notifikasi (mis. "Urungkan") terlihat saat menghapus dari penampil.
        PillSnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (viewer != null) 96.dp else 24.dp),
        )
    }

    pickerItems?.let { items ->
        AlbumPickerDialog(vm, items) { message ->
            pickerItems = null
            if (message != null) scope.launch { snackbar.showSnackbar(message) }
        }
    }

    folderOp?.let { op ->
        val targets = remember(vm.folders) {
            vm.folders.mapNotNull { (name, list) ->
                val path = list.firstOrNull()?.relativePath.orEmpty()
                if (path.startsWith("DCIM/") || path.startsWith("Pictures/") || path.startsWith("Movies/")) {
                    FolderTarget(name, path)
                } else {
                    null
                }
            }.distinctBy { it.path }
        }
        FolderPickerDialog(
            title = if (op.move) "Pindahkan ke folder" else "Salin ke folder",
            targets = targets,
            onPick = { path ->
                folderOp = null
                if (op.move) requestWrite(op.items, path, null) else doCopy(op.items, path)
            },
            onDismiss = { folderOp = null },
        )
    }

    renameTarget?.let { item ->
        val dot = item.name.lastIndexOf('.')
        val base = if (dot > 0) item.name.substring(0, dot) else item.name
        val ext = if (dot > 0) item.name.substring(dot) else ""
        NameDialog(
            title = "Ganti nama",
            initial = base,
            confirmText = "Ganti",
            label = "Nama file",
            onConfirm = { n ->
                renameTarget = null
                val clean = FileOps.cleanName(n)
                if (clean.isNotBlank()) requestWrite(listOf(item), null, clean + ext)
            },
            onDismiss = { renameTarget = null },
        )
    }

    pendingImport?.let { (defaultName, names) ->
        NameDialog(
            title = "Nama chat",
            initial = defaultName,
            confirmText = "Simpan",
            label = "Nama chat",
            onConfirm = { input ->
                val name = input.trim().ifEmpty { defaultName }
                waChats.chats = WaChatStore.merge(waChats.chats, name, names)
                val snapshot = waChats.chats
                pendingImport = null
                scope.launch {
                    withContext(Dispatchers.IO) { WaChatStore.save(context, waSource, snapshot) }
                    snackbar.showSnackbar("${names.size} file media tercatat untuk \"$name\"")
                }
            },
            onDismiss = { pendingImport = null },
        )
    }

    chatRemove?.let { chat ->
        AlertDialog(
            onDismissRequest = { chatRemove = null },
            title = { Text("Hapus \"${chat.name}\" dari daftar?") },
            text = { Text("Hanya daftar chat ini yang dihapus. File media di HP tidak ikut terhapus.") },
            confirmButton = {
                TextButton(onClick = {
                    waChats.chats = waChats.chats.filter { it.id != chat.id }
                    val snapshot = waChats.chats
                    chatRemove = null
                    scope.launch { withContext(Dispatchers.IO) { WaChatStore.save(context, waSource, snapshot) } }
                }) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { chatRemove = null }) { Text("Batal") } },
        )
    }

    extDeleteTarget?.let { targets ->
        AlertDialog(
            onDismissRequest = { extDeleteTarget = null },
            title = { Text("Hapus ${targets.size} file?") },
            text = {
                Text(
                    "${fmtSize(context, targets.sumOf { it.size })} akan dihapus permanen dari penyimpanan " +
                        "dan tidak bisa dipulihkan. Di chat WhatsApp, media itu akan tampil sebagai " +
                        "tidak tersedia lagi."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    extDeleteTarget = null
                    scope.launch {
                        busy = "Menghapus ${targets.size} file…"
                        val r = WaFiles.delete(context, waSource, targets) {
                            // Galeri dimuat ulang setelah pemindaian ulang selesai.
                            Handler(Looper.getMainLooper()).post { vm.refresh() }
                        }
                        busy = null
                        vm.logCleanerDelete(targets, r.ok, r.freed)
                        waExt.version++
                        snackbar.showSnackbar(
                            "${r.ok} file dihapus (${fmtSize(context, r.freed)})" +
                                if (r.failed > 0) ", ${r.failed} gagal" else ""
                        )
                    }
                }) { Text("Hapus permanen") }
            },
            dismissButton = { TextButton(onClick = { extDeleteTarget = null }) { Text("Batal") } },
        )
    }

    albumDeleteTarget?.let { ref ->
        val list = if (ref.custom) vm.albumItems(ref.name) else vm.folderItems(ref.name)
        val bytes = list.sumOf { it.size }
        val paths = list.map { it.relativePath }.filter { it.isNotBlank() }.distinct()
        AlertDialog(
            onDismissRequest = { albumDeleteTarget = null },
            title = { Text(if (ref.custom) "Hapus album “${ref.name}”?" else "Hapus folder “${ref.name}”?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ref.custom) {
                        Text(
                            "Album berisi ${list.size} item (${fmtSize(context, bytes)}). “Hapus album saja” membuang album ini " +
                                "dan membiarkan foto/videonya. “Hapus album + isinya” juga menghapus semua file-nya " +
                                "permanen dari perangkat."
                        )
                    } else {
                        Text(
                            "${list.size} item (${fmtSize(context, bytes)}) akan dihapus permanen dari penyimpanan, " +
                                "dan foldernya ikut dihapus. Tidak bisa dipulihkan."
                        )
                        if (paths.isNotEmpty()) {
                            Text(
                                paths.take(3).joinToString("\n") +
                                    if (paths.size > 3) "\n+${paths.size - 3} lainnya" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!allFiles) {
                            Text(
                                "Izin “Akses semua file” belum diberikan, jadi Android hanya bisa menghapus isinya. " +
                                    "Folder kosong akan tersisa.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    if (ref.custom) {
                        TextButton(onClick = {
                            albumDeleteTarget = null
                            vm.deleteAlbum(ref.name)
                        }) { Text("Hapus album saja") }
                        TextButton(onClick = {
                            albumDeleteTarget = null
                            startAlbumDelete(ref, list)
                        }) { Text("Hapus album + isinya") }
                    } else {
                        if (!allFiles) {
                            TextButton(onClick = { openAllFilesSettings() }) { Text("Beri izin akses") }
                        }
                        TextButton(onClick = {
                            albumDeleteTarget = null
                            startAlbumDelete(ref, list)
                        }) { Text("Hapus permanen") }
                    }
                    TextButton(onClick = { albumDeleteTarget = null }) { Text("Batal") }
                }
            },
        )
    }

    busy?.let { msg ->
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text(msg) },
            text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
        )
    }

    // Tawarkan hapus permanen untuk item sampah yang sudah melewati batas hari.
    val expired = remember(vm.trashItems, vm.settings.trashDays) { vm.expiredTrash() }
    if (vm.loaded && !expiredAsked && expired.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { expiredAsked = true },
            title = { Text("Bersihkan sampah?") },
            text = {
                Text(
                    "${expired.size} item sudah lebih dari ${vm.settings.trashDays} hari di sampah. " +
                        "Hapus permanen sekarang? Android akan meminta konfirmasi."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    expiredAsked = true
                    doDeleteForever(expired)
                }) { Text("Hapus permanen") }
            },
            dismissButton = {
                TextButton(onClick = { expiredAsked = true }) { Text("Nanti saja") }
            },
        )
    }
}
