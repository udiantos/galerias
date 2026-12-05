package com.alpa.galeriku

import android.app.Application
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alpa.galeriku.data.ActivityStore
import com.alpa.galeriku.data.AppSettings
import com.alpa.galeriku.data.DeletionEntry
import com.alpa.galeriku.data.Backup
import com.alpa.galeriku.data.WaCategory
import com.alpa.galeriku.data.WaCleaner
import com.alpa.galeriku.data.BackupData
import com.alpa.galeriku.data.LocalStore
import com.alpa.galeriku.data.MediaItem
import com.alpa.galeriku.data.MediaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Kunci unik album untuk urutan dan sampul: "a:" = album buatan sendiri, "f:" = folder perangkat. */
fun albumKey(name: String, custom: Boolean): String = (if (custom) "a:" else "f:") + name

class GalleryViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = MediaRepository(app)
    private val store = LocalStore(app)
    private val activity = ActivityStore(app)

    // Satu thread khusus untuk menulis ke penyimpanan, supaya UI tidak ikut tertahan.
    private val ioScope = CoroutineScope(
        SupervisorJob() + Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    )
    private fun persist(block: () -> Unit) { ioScope.launch { block() } }
    private var refreshJob: Job? = null

    var media by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    var favorites by mutableStateOf<Set<Long>>(store.loadFavorites())
        private set
    var albums by mutableStateOf<Map<String, List<Long>>>(store.loadAlbums())
        private set
    var trash by mutableStateOf<Map<Long, Long>>(store.loadTrash())
        private set
    var settings by mutableStateOf(store.loadSettings())
        private set
    var albumOrder by mutableStateOf<List<String>>(store.loadAlbumOrder())
        private set
    var albumCovers by mutableStateOf<Map<String, Long>>(store.loadAlbumCovers())
        private set

    /** Riwayat penghapusan, terbaru dulu. */
    var deletions by mutableStateOf<List<DeletionEntry>>(activity.entries())
        private set

    /** (jumlah file, ukuran) yang pernah dibebaskan sejak dicatat. */
    var deletionTotals by mutableStateOf(activity.totals())
        private set

    private fun syncActivity() {
        deletions = activity.entries()
        deletionTotals = activity.totals()
    }

    /** id media yang sedang menunggu konfirmasi hapus permanen dari sistem Android. */
    var pendingDelete: List<Long> = emptyList()

    val visible: List<MediaItem> by derivedStateOf {
        media.filter { it.id !in trash }
    }

    val photoItems: List<MediaItem> by derivedStateOf {
        visible.filter { !it.isVideo }
    }

    val videoItems: List<MediaItem> by derivedStateOf {
        visible.filter { it.isVideo }
    }

    val favoriteItems: List<MediaItem> by derivedStateOf {
        visible.filter { it.id in favorites }
    }

    val trashItems: List<MediaItem> by derivedStateOf {
        if (trash.isEmpty()) return@derivedStateOf emptyList<MediaItem>()
        media.filter { it.id in trash }.sortedByDescending { trash[it.id] ?: 0L }
    }

    val folders: List<Pair<String, List<MediaItem>>> by derivedStateOf {
        visible
            .groupBy { it.folder.ifBlank { "Lainnya" } }
            .toList()
            .sortedByDescending { it.second.size }
    }

    /** Media WhatsApp Business per jenis dan asal. Baru dihitung saat pembersih dibuka. */
    val waBusiness: List<WaCategory> by derivedStateOf {
        WaCleaner.analyze(visible, WaCleaner.BUSINESS)
    }

    /** Media WhatsApp biasa per jenis dan asal. Baru dihitung saat pembersih dibuka. */
    val waRegular: List<WaCategory> by derivedStateOf {
        WaCleaner.analyze(visible, WaCleaner.REGULAR)
    }

    /** Urutan sesuai pilihan pengguna; yang belum pernah diatur ikut di belakang dengan urutan bawaan. */
    private fun <T> ordered(items: List<T>, prefix: String, nameOf: (T) -> String): List<T> {
        if (albumOrder.isEmpty()) return items
        val pos = HashMap<String, Int>()
        albumOrder.forEachIndexed { i, k -> pos[k] = i }
        return items.withIndex()
            .sortedWith(compareBy<IndexedValue<T>>({ pos[prefix + nameOf(it.value)] ?: Int.MAX_VALUE }, { it.index }))
            .map { it.value }
    }

    val orderedAlbumNames: List<String> by derivedStateOf {
        ordered(albums.keys.toList(), "a:") { it }
    }

    val orderedFolders: List<Pair<String, List<MediaItem>>> by derivedStateOf {
        ordered(folders, "f:") { it.first }
    }

    /**
     * Daftar yang ditampilkan di halaman Album: [orderedAlbumNames] / [orderedFolders] (urutan
     * default = hasil atur sendiri) lalu diurutkan sesuai pilihan di menu urut. Mode "default"
     * memakai urutan atur sendiri apa adanya; urutan atur sendiri tidak berubah oleh mode lain.
     */
    private fun <T> sortedForDisplay(
        list: List<T>,
        nameOf: (T) -> String,
        itemsOf: (T) -> List<MediaItem>,
    ): List<T> {
        val by = settings.albumSortBy
        val sorted = when (by) {
            1 -> list.sortedByDescending { e -> itemsOf(e).maxOfOrNull { it.modifiedMs } ?: 0L }
            2 -> list.sortedByDescending { e -> itemsOf(e).maxOfOrNull { it.addedMs } ?: 0L }
            3 -> list.sortedByDescending { e -> itemsOf(e).size }
            4 -> list.sortedByDescending { e -> itemsOf(e).sumOf { it.size } }
            5 -> list.sortedWith { a, b -> nameOf(a).compareTo(nameOf(b), ignoreCase = true) }
            else -> list
        }
        return if (settings.albumSortReverse) sorted.reversed() else sorted
    }

    val displayAlbumNames: List<String> by derivedStateOf {
        sortedForDisplay(orderedAlbumNames, { it }, { albumItems(it) })
    }

    val displayFolders: List<Pair<String, List<MediaItem>>> by derivedStateOf {
        sortedForDisplay(orderedFolders, { it.first }, { it.second })
    }

    // ---------------- Memuat ----------------

    /** True hanya saat pengguna menarik layar untuk refresh (supaya indikator tidak muncul di refresh otomatis). */
    var refreshing by mutableStateOf(false)
        private set
    private var refreshGen = 0

    fun refresh(manual: Boolean = false) {
        refreshJob?.cancel()
        val gen = ++refreshGen
        if (manual) refreshing = true
        refreshJob = viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) {
                    val l = repo.load()
                    // Id yang hilang sejak pemuatan terakhir dicatat sebagai "dihapus di luar Galeriku".
                    activity.detectAndRecord(l, System.currentTimeMillis())
                    l
                }
                media = list
                loaded = true
                syncActivity()
                prune(list)
            } finally {
                if (gen == refreshGen) refreshing = false
            }
        }
    }

    /** Buang jejak id yang filenya sudah tidak ada lagi. */
    private fun prune(list: List<MediaItem>) {
        if (list.isEmpty()) return
        val ids = HashSet<Long>(list.size * 2)
        for (m in list) ids.add(m.id)

        val f = favorites.filter { it in ids }.toSet()
        if (f.size != favorites.size) {
            favorites = f
            run { val v = f; persist { store.saveFavorites(v) } }
        }
        val t = trash.filterKeys { it in ids }
        if (t.size != trash.size) {
            trash = t
            run { val v = t; persist { store.saveTrash(v) } }
        }
        val a = albums.mapValues { (_, v) -> v.filter { it in ids } }
        if (a != albums) {
            albums = a
            run { val v = a; persist { store.saveAlbums(v) } }
        }
        val c = albumCovers.filterValues { it in ids }
        if (c.size != albumCovers.size) {
            albumCovers = c
            saveAlbumMeta()
        }
    }

    // ---------------- Favorit ----------------

    fun toggleFavorite(item: MediaItem) {
        favorites = if (item.id in favorites) favorites - item.id else favorites + item.id
        run { val v = favorites; persist { store.saveFavorites(v) } }
    }

    fun setFavorite(items: List<MediaItem>, value: Boolean) {
        val ids = items.map { it.id }
        favorites = if (value) favorites + ids else favorites - ids.toSet()
        run { val v = favorites; persist { store.saveFavorites(v) } }
    }

    // ---------------- Album ----------------

    fun albumItems(name: String): List<MediaItem> {
        val ids = albums[name]?.toSet() ?: return emptyList()
        return visible.filter { it.id in ids }
    }

    fun folderItems(name: String): List<MediaItem> =
        visible.filter { it.folder.ifBlank { "Lainnya" } == name }

    fun createAlbum(name: String): Boolean {
        if (name.isBlank() || name in albums) return false
        albums = albums + (name to emptyList<Long>())
        run { val v = albums; persist { store.saveAlbums(v) } }
        return true
    }

    fun addToAlbum(name: String, items: List<MediaItem>) {
        val current = albums[name] ?: emptyList()
        albums = albums + (name to (current + items.map { it.id }).distinct())
        run { val v = albums; persist { store.saveAlbums(v) } }
    }

    fun removeFromAlbum(name: String, items: List<MediaItem>) {
        val remove = items.map { it.id }.toSet()
        val current = albums[name] ?: return
        albums = albums + (name to current.filter { it !in remove })
        run { val v = albums; persist { store.saveAlbums(v) } }
    }

    fun renameAlbum(old: String, new: String): Boolean {
        if (new.isBlank()) return false
        if (new == old) return true
        if (new in albums) return false
        albums = albums.entries.associate { (if (it.key == old) new else it.key) to it.value }
        run { val v = albums; persist { store.saveAlbums(v) } }
        // Urutan dan sampul ikut pindah ke nama baru.
        albumOrder = albumOrder.map { if (it == "a:$old") "a:$new" else it }
        albumCovers[albumKey(old, true)]?.let { id ->
            albumCovers = (albumCovers - albumKey(old, true)) + (albumKey(new, true) to id)
        }
        saveAlbumMeta()
        return true
    }

    fun deleteAlbum(name: String) {
        albums = albums - name
        run { val v = albums; persist { store.saveAlbums(v) } }
        albumOrder = albumOrder - albumKey(name, true)
        albumCovers = albumCovers - albumKey(name, true)
        saveAlbumMeta()
    }

    // ---------------- Urutan dan sampul album ----------------

    private fun saveAlbumMeta() {
        val o = albumOrder
        val c = albumCovers
        persist {
            store.saveAlbumOrder(o)
            store.saveAlbumCovers(c)
        }
    }

    /** Geser satu album naik (delta -1) atau turun (delta +1) di dalam bagiannya. */
    fun moveAlbum(custom: Boolean, name: String, delta: Int) {
        val a = orderedAlbumNames.toMutableList()
        val f = orderedFolders.map { it.first }.toMutableList()
        val list = if (custom) a else f
        val i = list.indexOf(name)
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        val tmp = list[i]
        list[i] = list[j]
        list[j] = tmp
        albumOrder = a.map { "a:$it" } + f.map { "f:$it" }
        saveAlbumMeta()
    }

    fun resetAlbumOrder() {
        albumOrder = emptyList()
        saveAlbumMeta()
    }

    /** Menyimpan urutan hasil geser: album buatan sendiri dulu, lalu folder perangkat. */
    fun setAlbumOrder(albumNames: List<String>, folderNames: List<String>) {
        albumOrder = albumNames.map { "a:$it" } + folderNames.map { "f:$it" }
        saveAlbumMeta()
    }

    /** Melupakan urutan dan sampul sebuah album/folder (dipanggil setelah album dihapus). */
    fun forgetAlbumMeta(key: String) {
        albumOrder = albumOrder - key
        albumCovers = albumCovers - key
        saveAlbumMeta()
    }

    /** Sampul yang dipakai: pilihan pengguna (kalau masih ada di album), kalau tidak foto pertama. */
    fun coverOf(items: List<MediaItem>, key: String): MediaItem? {
        val id = albumCovers[key]
        if (id != null) items.firstOrNull { it.id == id }?.let { return it }
        return items.firstOrNull()
    }

    fun setAlbumCover(key: String, mediaId: Long) {
        albumCovers = albumCovers + (key to mediaId)
        saveAlbumMeta()
    }

    fun clearAlbumCover(key: String) {
        if (key !in albumCovers) return
        albumCovers = albumCovers - key
        saveAlbumMeta()
    }

    fun resetAlbumCovers() {
        albumCovers = emptyMap()
        saveAlbumMeta()
    }

    // ---------------- Sampah ----------------

    fun moveToTrash(items: List<MediaItem>) {
        val now = System.currentTimeMillis()
        activity.record(items, DeletionEntry.TRASH, now)
        syncActivity()
        trash = trash + items.associate { it.id to now }
        run { val v = trash; persist { store.saveTrash(v) } }
    }

    fun restore(items: List<MediaItem>) {
        activity.removeTrash(items.map { it.id }.toSet())
        syncActivity()
        trash = trash - items.map { it.id }.toSet()
        run { val v = trash; persist { store.saveTrash(v) } }
    }

    /** Item di sampah yang sudah melewati batas hari pada pengaturan. */
    fun expiredTrash(): List<MediaItem> {
        val days = settings.trashDays
        if (days <= 0) return emptyList()
        val limit = System.currentTimeMillis() - days * 86_400_000L
        return trashItems.filter { (trash[it.id] ?: Long.MAX_VALUE) < limit }
    }

    /** Dipanggil setelah pengguna menyetujui dialog hapus permanen dari Android. */
    fun onPermanentlyDeleted() {
        val gone = pendingDelete.toSet()
        pendingDelete = emptyList()
        if (gone.isEmpty()) return

        activity.record(media.filter { it.id in gone }, DeletionEntry.PERMANENT, System.currentTimeMillis())
        activity.forget(gone)
        syncActivity()

        media = media.filter { it.id !in gone }
        trash = trash - gone
        favorites = favorites - gone
        albums = albums.mapValues { (_, v) -> v.filter { it !in gone } }
        run { val v = trash; persist { store.saveTrash(v) } }
        run { val v = favorites; persist { store.saveFavorites(v) } }
        run { val v = albums; persist { store.saveAlbums(v) } }
        refresh()
    }

    // ---------------- Riwayat penghapusan ----------------

    /** Hapus permanen dari Pembersih WhatsApp (tingkat lanjut): file dihapus langsung, tanpa dialog sistem. */
    fun logCleanerDelete(items: List<MediaItem>, ok: Int, freed: Long) {
        if (ok <= 0) return
        val now = System.currentTimeMillis()
        activity.forget(items.map { it.id })
        if (ok == items.size) {
            activity.record(items, DeletionEntry.CLEANER, now)
        } else {
            // Tidak diketahui file mana yang gagal, jadi dicatat sebagai satu baris gabungan.
            activity.recordAggregate(ok, freed, "WhatsApp", DeletionEntry.CLEANER, now)
        }
        syncActivity()
    }

    fun clearDeletionLog() {
        activity.clear()
        syncActivity()
    }

    // ---------------- Pengaturan ----------------

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settings = transform(settings)
        run { val v = settings; persist { store.saveSettings(v) } }
    }

    // ---------------- Cadangan ----------------

    fun exportBackup(): String {
        val base = Backup.toJson(
            BackupData(favorites, albums, trash, settings, albumOrder, albumCovers),
            media,
        )
        // Riwayat penghapusan ikut disimpan supaya tidak hilang saat aplikasi dipasang ulang.
        return JSONObject(base).put("activity", activity.toJson()).toString()
    }

    /**
     * Menggabungkan isi file cadangan ke data sekarang (favorit, album, dan sampah digabung;
     * setelan, urutan, dan sampul dari file menggantikan). Mengembalikan jumlah item yang
     * tidak ditemukan di perangkat ini. Melempar exception kalau file tidak valid.
     */
    suspend fun importBackup(json: String): Int {
        val parsed = withContext(Dispatchers.Default) { Backup.fromJson(json, media) }
        val d = parsed.data

        favorites = favorites + d.favorites
        val merged = albums.toMutableMap()
        for ((name, ids) in d.albums) merged[name] = ((merged[name] ?: emptyList()) + ids).distinct()
        albums = merged
        trash = d.trash + trash
        try {
            JSONObject(json).optJSONObject("activity")?.let {
                activity.mergeFrom(it)
                syncActivity()
            }
        } catch (e: Exception) {
            // Riwayat rusak: bagian lain cadangan tetap dipulihkan.
        }
        d.settings?.let { settings = it }
        if (d.albumOrder.isNotEmpty()) albumOrder = d.albumOrder
        albumCovers = albumCovers + d.albumCovers

        run { val v = favorites; persist { store.saveFavorites(v) } }
        run { val v = albums; persist { store.saveAlbums(v) } }
        run { val v = trash; persist { store.saveTrash(v) } }
        run { val v = settings; persist { store.saveSettings(v) } }
        saveAlbumMeta()
        return parsed.skipped
    }
}
