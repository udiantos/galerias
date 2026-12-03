package com.alpa.galeriku.data

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.system.Os
import android.system.OsConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Jenis file dari ekstensinya (untuk file yang dibaca langsung, bukan dari MediaStore). */
object FileKinds {
    private val images = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif")
    private val videos = setOf("mp4", "3gp", "mkv", "webm", "mov", "avi", "m4v")

    fun extOf(name: String): String = name.substringAfterLast('.', "").lowercase()
    fun isImage(name: String): Boolean = extOf(name) in images
    fun isVideo(name: String): Boolean = extOf(name) in videos
    fun isMedia(name: String): Boolean = isImage(name) || isVideo(name)
}

/**
 * Satu kelompok di mode lengkap: file langsung di folder jenis ([subKey] = "") atau satu subfolder.
 * [size] = -1 berarti ukuran belum dihitung.
 */
class WaExtGroup(
    val subKey: String,
    val subLabel: String,
    val count: Int,
    val size: Long,
    /** Ada file .nomedia sehingga galeri Android tidak menampilkannya. */
    val hidden: Boolean,
)

class WaExtCategory(val dir: String, val label: String, val hidden: Boolean, val groups: List<WaExtGroup>) {
    val count: Int = groups.sumOf { it.count }
    /** Total ukuran, atau -1 selama masih ada kelompok yang belum dihitung. */
    val size: Long = if (groups.all { it.size >= 0 }) groups.sumOf { it.size } else -1L
}

class WaDeleteResult(val ok: Int, val failed: Int, val freed: Long)

// ------------------------------------------------------------------ Dasar

private const val NOMEDIA = ".nomedia"

/** Banyak file per tugas paralel, dan jumlah tugas yang berjalan bersamaan. */
private const val CHUNK = 300
private const val PARALLEL = 8

private class Stat(val size: Long, val mtimeMs: Long, val isDir: Boolean)

/** Satu panggilan lstat. Membaca atribut di Android/media itu lambat (lewat FUSE), jadi hemat-hemat. */
private fun statOf(path: String): Stat? = try {
    val s = Os.lstat(path)
    Stat(s.st_size, s.st_mtime * 1000L, OsConstants.S_ISDIR(s.st_mode))
} catch (e: Exception) {
    null
}

/** Menjalankan [transform] untuk semua item, dibagi ke beberapa jalur paralel. */
private suspend fun <T, R> parallelMap(items: List<T>, transform: (T) -> R): List<R> {
    if (items.size <= CHUNK) return withContext(Dispatchers.IO) { items.map(transform) }
    val gate = Semaphore(PARALLEL)
    return coroutineScope {
        items.chunked(CHUNK)
            .map { part ->
                async(Dispatchers.IO) {
                    gate.withPermit { part.map { ensureActive(); transform(it) } }
                }
            }
            .awaitAll()
            .flatten()
    }
}

// ------------------------------------------------------------------ Pohon folder + cache

/** Satu file di dalam pohon: indeks [i] di [node]. */
private class Entry(val node: DirNode, val i: Int)

/** Isi satu folder: nama file beserta ukuran dan waktunya (ukuran -1 = belum dibaca). */
private class DirNode(val rel: String) {
    /** Waktu ubah folder saat terakhir dibaca; dipakai untuk tahu apakah isinya berubah. */
    @Volatile var mtime: Long = -1L
    var hasNomedia = false
    var subs: Array<String> = emptyArray()
    var names: Array<String> = emptyArray()
    var sizes: LongArray = LongArray(0)
    var times: LongArray = LongArray(0)
}

/**
 * Peta folder Media WhatsApp. Disimpan di memori dan di penyimpanan aplikasi. Saat dibuka lagi,
 * folder yang waktu ubahnya sama dipakai apa adanya (tanpa membaca isinya), dan untuk folder yang
 * berubah hanya file baru yang dibaca atributnya. File WhatsApp tidak berubah isinya setelah
 * diterima, jadi ukuran dan tanggal lama aman dipakai ulang.
 */
private class WaTree(val rootFile: File) {
    val nodes = ConcurrentHashMap<String, DirNode>()

    fun join(rel: String, name: String): String = if (rel.isEmpty()) name else "$rel/$name"
    fun fileOf(rel: String): File = if (rel.isEmpty()) rootFile else File(rootFile, rel)

    /** Membaca ulang satu folder kalau berubah. Null kalau folder tidak ada. */
    fun syncOne(rel: String): DirNode? {
        val dir = fileOf(rel)
        val st = statOf(dir.path)
        if (st == null || !st.isDir) {
            nodes.remove(rel)
            return null
        }
        val old = nodes[rel]
        if (old != null && old.mtime == st.mtimeMs) return old
        val listed = dir.list() ?: return old

        val oldIndex = HashMap<String, Int>()
        old?.names?.forEachIndexed { i, n -> oldIndex[n] = i }
        val oldSubs = HashSet<String>()
        old?.subs?.forEach { oldSubs.add(it) }

        val fn = ArrayList<String>(listed.size)
        val fs = LongArray(listed.size)
        val ft = LongArray(listed.size)
        val subs = ArrayList<String>()
        var nomedia = false

        fun addFile(name: String, size: Long, time: Long) {
            fs[fn.size] = size
            ft[fn.size] = time
            fn.add(name)
        }

        fun addKnownOrNew(name: String) {
            val oi = oldIndex[name]
            if (oi != null && old != null) addFile(name, old.sizes[oi], old.times[oi]) else addFile(name, -1L, 0L)
        }

        val candidates = ArrayList<String>()
        for (name in listed) {
            if (name == NOMEDIA) {
                nomedia = true
            } else if (name.lastIndexOf('.') > 0) {
                addKnownOrNew(name)
            } else {
                candidates.add(name)
            }
        }
        // Nama tanpa ekstensi: folder atau file? Kalau jumlahnya banyak, anggap file (hemat baca).
        val assumeFiles = candidates.size > 64
        for (name in candidates) {
            when {
                name in oldSubs -> subs.add(name)
                oldIndex.containsKey(name) || assumeFiles -> addKnownOrNew(name)
                else -> {
                    val s = statOf(File(dir, name).path)
                    if (s != null && s.isDir) subs.add(name) else if (s != null) addFile(name, s.size, s.mtimeMs)
                }
            }
        }

        val node = DirNode(rel)
        node.mtime = st.mtimeMs
        node.hasNomedia = nomedia
        node.subs = subs.toTypedArray()
        node.names = fn.toTypedArray()
        node.sizes = fs.copyOf(fn.size)
        node.times = ft.copyOf(fn.size)
        nodes[rel] = node
        return node
    }

    fun syncTree(rel: String) {
        val node = syncOne(rel) ?: return
        for (s in node.subs) syncTree(join(rel, s))
    }

    /** Menyinkronkan seluruh pohon; jenis media (folder tingkat pertama) dibaca paralel. */
    suspend fun syncAll() {
        val rootNode = syncOne("") ?: return
        val gate = Semaphore(6)
        coroutineScope {
            rootNode.subs
                .map { c -> async(Dispatchers.IO) { gate.withPermit { syncTree(c) } } }
                .awaitAll()
        }
    }

    fun subtree(rel: String, out: MutableList<DirNode>) {
        val n = nodes[rel] ?: return
        out.add(n)
        for (s in n.subs) subtree(join(rel, s), out)
    }

    /** [sub] null = semua di folder jenis, "" = langsung di folder jenis, selain itu satu subfolder. */
    fun nodesFor(catRel: String, sub: String?): List<DirNode> {
        val out = ArrayList<DirNode>()
        when {
            sub == null -> subtree(catRel, out)
            sub.isEmpty() -> nodes[catRel]?.let { out.add(it) }
            else -> subtree(join(catRel, sub), out)
        }
        return out
    }

    /** Membaca atribut file yang belum diketahui (paralel). */
    suspend fun statEntries(entries: List<Entry>) {
        val pending = entries.filter { it.node.sizes[it.i] < 0 }
        if (pending.isEmpty()) return
        val results = parallelMap(pending) { e ->
            statOf(File(fileOf(e.node.rel), e.node.names[e.i]).path)
        }
        for (k in pending.indices) {
            val p = pending[k]
            val s = results[k]
            p.node.sizes[p.i] = s?.size ?: 0L
            p.node.times[p.i] = s?.mtimeMs ?: 0L
        }
    }

    suspend fun statPending(list: List<DirNode>) {
        val entries = ArrayList<Entry>()
        for (node in list) for (i in node.names.indices) if (node.sizes[i] < 0) entries.add(Entry(node, i))
        statEntries(entries)
    }

    private fun sizeOf(list: List<DirNode>): Long {
        var total = 0L
        for (n in list) for (s in n.sizes) {
            if (s < 0) return -1L
            total += s
        }
        return total
    }

    /** Ringkasan per jenis dan asal dari isi pohon sekarang. */
    fun snapshot(): List<WaExtCategory> {
        val root = nodes[""] ?: return emptyList()
        val cats = ArrayList<WaExtCategory>()
        for (c in root.subs) {
            val cn = nodes[c] ?: continue
            val groups = ArrayList<WaExtGroup>()
            if (cn.names.isNotEmpty()) {
                groups.add(
                    WaExtGroup("", WaCleaner.subLabel(""), cn.names.size, sizeOf(listOf(cn)), cn.hasNomedia)
                )
            }
            for (s in cn.subs) {
                val list = ArrayList<DirNode>()
                subtree(join(c, s), list)
                val count = list.sumOf { it.names.size }
                if (count > 0) {
                    val hidden = cn.hasNomedia || (nodes[join(c, s)]?.hasNomedia == true)
                    groups.add(WaExtGroup(s, WaCleaner.subLabel(s), count, sizeOf(list), hidden))
                }
            }
            if (groups.isEmpty()) continue
            cats.add(WaExtCategory(c, WaCleaner.categoryLabel(c), cn.hasNomedia, groups))
        }
        return cats
    }

    // ---- Cache di penyimpanan aplikasi

    fun save(file: File) {
        try {
            val reach = ArrayList<DirNode>()
            subtree("", reach)
            val tmp = File(file.path + ".tmp")
            DataOutputStream(BufferedOutputStream(GZIPOutputStream(FileOutputStream(tmp)))).use { out ->
                out.writeInt(MAGIC)
                out.writeInt(VERSION)
                out.writeUTF(rootFile.path)
                out.writeInt(reach.size)
                for (n in reach) {
                    out.writeUTF(n.rel)
                    out.writeLong(n.mtime)
                    out.writeBoolean(n.hasNomedia)
                    out.writeInt(n.subs.size)
                    for (s in n.subs) out.writeUTF(s)
                    out.writeInt(n.names.size)
                    for (i in n.names.indices) {
                        out.writeUTF(n.names[i])
                        out.writeLong(n.sizes[i])
                        out.writeLong(n.times[i])
                    }
                }
            }
            tmp.renameTo(file)
        } catch (e: Exception) {
            // Cache gagal disimpan: tidak apa-apa, nanti dibaca ulang.
        }
    }

    fun load(file: File) {
        if (!file.exists()) return
        try {
            DataInputStream(BufferedInputStream(GZIPInputStream(FileInputStream(file)))).use { inp ->
                if (inp.readInt() != MAGIC || inp.readInt() != VERSION || inp.readUTF() != rootFile.path) return
                val count = inp.readInt()
                repeat(count) {
                    val node = DirNode(inp.readUTF())
                    node.mtime = inp.readLong()
                    node.hasNomedia = inp.readBoolean()
                    node.subs = Array(inp.readInt()) { inp.readUTF() }
                    val n = inp.readInt()
                    val names = Array(n) { "" }
                    val sizes = LongArray(n)
                    val times = LongArray(n)
                    for (i in 0 until n) {
                        names[i] = inp.readUTF()
                        sizes[i] = inp.readLong()
                        times[i] = inp.readLong()
                    }
                    node.names = names
                    node.sizes = sizes
                    node.times = times
                    nodes[node.rel] = node
                }
            }
        } catch (e: Exception) {
            nodes.clear()
        }
    }

    private companion object {
        const val MAGIC = 0x57414331 // "WAC1"
        const val VERSION = 1
    }
}

// ------------------------------------------------------------------ Antarmuka

/**
 * Mode lengkap pembersih WhatsApp: membaca folder langsung lewat sistem file sehingga file di folder
 * ber-.nomedia (stiker, status, dokumen, dll.) ikut terlihat. Butuh izin "Akses semua file".
 */
object WaFiles {

    private val trees = HashMap<String, WaTree>()

    fun hasAccess(): Boolean = Environment.isExternalStorageManager()

    private fun storageRoot(): File = Environment.getExternalStorageDirectory()

    /** Folder Media pertama yang ada untuk aplikasi WhatsApp ini. */
    private fun mediaRoot(source: WaSource): File? =
        source.prefixes
            .map { File(storageRoot(), it) }
            .firstOrNull { it.isDirectory }

    private fun cacheKey(source: WaSource): String = source.label.filter { it.isLetterOrDigit() }.lowercase()

    private fun cacheFile(ctx: Context, source: WaSource): File =
        File(ctx.filesDir, "wa_${cacheKey(source)}.bin")

    private suspend fun treeFor(ctx: Context, source: WaSource): WaTree? = withContext(Dispatchers.IO) {
        val root = mediaRoot(source) ?: return@withContext null
        synchronized(trees) {
            val key = cacheKey(source)
            val existing = trees[key]
            if (existing != null && existing.rootFile.path == root.path) {
                existing
            } else {
                val t = WaTree(root)
                t.load(cacheFile(ctx, source))
                trees[key] = t
                t
            }
        }
    }

    /**
     * Memperbarui ringkasan. Hasil cache langsung ditampilkan, lalu folder yang berubah dibaca ulang
     * dan ukuran file baru dihitung satu kelompok demi satu kelompok (yang kecil dulu).
     * [onUpdate] menerima ringkasan terbaru, jumlah kelompok selesai, dan totalnya.
     */
    suspend fun refresh(
        ctx: Context,
        source: WaSource,
        onUpdate: (List<WaExtCategory>, Int, Int) -> Unit,
    ) {
        val tree = treeFor(ctx, source) ?: run {
            onUpdate(emptyList(), 0, 0)
            return
        }
        val cached = tree.snapshot()
        if (cached.isNotEmpty()) onUpdate(cached, 0, 0)

        withContext(Dispatchers.IO) { tree.syncAll() }

        var snap = tree.snapshot()
        val todo = snap
            .flatMap { c -> c.groups.filter { it.size < 0 }.map { g -> c.dir to g } }
            .sortedBy { it.second.count }
        onUpdate(snap, 0, todo.size)
        try {
            todo.forEachIndexed { i, (dir, g) ->
                tree.statPending(tree.nodesFor(dir, g.subKey))
                snap = tree.snapshot()
                onUpdate(snap, i + 1, todo.size)
            }
        } finally {
            // Simpan juga kalau dibatalkan di tengah jalan, supaya kerja yang sudah selesai terpakai.
            withContext(NonCancellable + Dispatchers.IO) { tree.save(cacheFile(ctx, source)) }
        }
    }

    // ---- Daftar file

    /** URI FileProvider (sesuai res/xml/file_paths.xml) tanpa memanggil getCanonicalPath yang lambat. */
    private fun uriFor(authority: String, relPath: String): Uri =
        Uri.Builder()
            .scheme("content")
            .authority(authority)
            .encodedPath("/external/" + Uri.encode(relPath, "/"))
            .build()

    /** ID negatif yang stabil dari path, supaya tidak bentrok dengan id MediaStore. */
    private fun idFor(path: String): Long {
        var h = -3750763034362895579L // basis FNV-1a 64-bit
        for (c in path) {
            h = h xor c.code.toLong()
            h *= 1099511628211L
        }
        return -(h ushr 1) - 2
    }

    /**
     * Daftar file sebagai MediaItem (id negatif). [sub] null = semua di folder jenis,
     * "" = hanya yang langsung di folder jenis (diterima), selain itu = satu subfolder.
     */
    suspend fun list(ctx: Context, source: WaSource, catDir: String, sub: String?): List<MediaItem> {
        val tree = treeFor(ctx, source) ?: return emptyList()
        val nodes = withContext(Dispatchers.IO) {
            // Murah kalau folder tidak berubah (hanya membaca waktu ubah folder).
            when {
                sub == null -> tree.syncTree(catDir)
                sub.isEmpty() -> tree.syncOne(catDir)
                else -> tree.syncTree(tree.join(catDir, sub))
            }
            tree.nodesFor(catDir, sub)
        }
        tree.statPending(nodes)
        val entries = nodes.flatMap { node -> node.names.indices.map { Entry(node, it) } }
        return withContext(Dispatchers.IO) { buildItems(ctx, tree, entries) }
    }

    private fun buildItems(ctx: Context, tree: WaTree, entries: List<Entry>): List<MediaItem> {
        val storage = storageRoot().absolutePath
        val baseRel = tree.rootFile.path.removePrefix(storage).trim('/')
        val authority = "${ctx.packageName}.files"
        val out = ArrayList<MediaItem>(entries.size)
        for (e in entries) {
            val node = e.node
            val name = node.names[e.i]
            val dirRel = tree.join(baseRel, node.rel)
            val rel = "$dirRel/$name"
            val time = node.times[e.i]
            out.add(
                MediaItem(
                    id = idFor(rel),
                    uri = uriFor(authority, rel),
                    name = name,
                    isVideo = FileKinds.isVideo(name),
                    takenMs = time,
                    size = node.sizes[e.i].coerceAtLeast(0L),
                    width = 0,
                    height = 0,
                    durationMs = 0L,
                    folder = dirRel.substringAfterLast('/'),
                    relativePath = "$dirRel/",
                    addedMs = 0L,
                    modifiedMs = time,
                )
            )
        }
        return out
    }

    // ---- Media per chat (dicocokkan dari nama file di ekspor chat)

    private val chatCategories = setOf(
        "Images", "Video", "Video Notes", "Voice Notes", "Audio", "Documents", "Animated Gifs", "Stickers",
    )

    /** Hanya jenis media yang memang bisa muncul di chat (bukan cache tautan, status, dll.). */
    private fun isChatCategory(dir: String): Boolean =
        dir.removePrefix("WhatsApp Business ").removePrefix("WhatsApp ").trim() in chatCategories

    private fun chatEntries(tree: WaTree): List<Entry> {
        val out = ArrayList<Entry>()
        val root = tree.nodes[""] ?: return out
        for (c in root.subs) {
            if (!isChatCategory(c)) continue
            val list = ArrayList<DirNode>()
            tree.subtree(c, list)
            for (node in list) for (i in node.names.indices) out.add(Entry(node, i))
        }
        return out
    }

    /**
     * Total file dan ukuran per chat, serta yang belum terkait chat manapun ([index]: nama file -> id chat).
     * Ukuran semua file media dibaca (sekali; berikutnya dari cache).
     */
    suspend fun chatTotals(
        ctx: Context,
        source: WaSource,
        index: Map<String, Long>,
    ): Pair<Map<Long, WaChatTotals>, WaChatTotals> {
        val tree = treeFor(ctx, source) ?: return emptyMap<Long, WaChatTotals>() to WaChatTotals(0, 0L)
        withContext(Dispatchers.IO) { tree.syncAll() }
        val entries = chatEntries(tree)
        try {
            tree.statEntries(entries)
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { tree.save(cacheFile(ctx, source)) }
        }

        val counts = HashMap<Long, Int>()
        val sizes = HashMap<Long, Long>()
        var unknownCount = 0
        var unknownSize = 0L
        for (e in entries) {
            val id = index[e.node.names[e.i]]
            val size = e.node.sizes[e.i].coerceAtLeast(0L)
            if (id == null) {
                unknownCount++
                unknownSize += size
            } else {
                counts[id] = (counts[id] ?: 0) + 1
                sizes[id] = (sizes[id] ?: 0L) + size
            }
        }
        val totals = HashMap<Long, WaChatTotals>()
        for (id in counts.keys) totals[id] = WaChatTotals(counts[id] ?: 0, sizes[id] ?: 0L)
        return totals to WaChatTotals(unknownCount, unknownSize)
    }

    /** File milik satu chat ([chatId]), atau yang belum terkait chat manapun kalau [chatId] null. */
    suspend fun chatItems(
        ctx: Context,
        source: WaSource,
        index: Map<String, Long>,
        chatId: Long?,
    ): List<MediaItem> {
        val tree = treeFor(ctx, source) ?: return emptyList()
        withContext(Dispatchers.IO) { tree.syncAll() }
        val entries = chatEntries(tree).filter { e ->
            val id = index[e.node.names[e.i]]
            if (chatId == null) id == null else id == chatId
        }
        tree.statEntries(entries)
        return withContext(Dispatchers.IO) { buildItems(ctx, tree, entries) }
    }

    // ---- Hapus

    /**
     * Menghapus file secara permanen (paralel). Foto/video yang terhapus juga dipindai ulang supaya
     * hilang dari galeri; [onScanned] dipanggil setelah itu selesai (di thread bebas).
     */
    suspend fun delete(
        ctx: Context,
        source: WaSource,
        items: List<MediaItem>,
        onScanned: () -> Unit,
    ): WaDeleteResult {
        val storage = storageRoot()
        val results = parallelMap(items) { m ->
            val f = File(storage, m.relativePath + m.name)
            f.delete() || !f.exists()
        }
        var ok = 0
        var failed = 0
        var freed = 0L
        val scanPaths = ArrayList<String>()
        val touchedDirs = HashSet<String>()
        items.forEachIndexed { i, m ->
            if (results[i]) {
                ok++
                freed += m.size
                touchedDirs.add(m.relativePath)
                if (FileKinds.isMedia(m.name)) {
                    scanPaths.add(File(storage, m.relativePath + m.name).absolutePath)
                }
            } else {
                failed++
            }
        }

        // Tandai folder yang berubah supaya dibaca ulang pada pemindaian berikutnya.
        treeFor(ctx, source)?.let { tree ->
            val baseRel = tree.rootFile.path.removePrefix(storage.absolutePath).trim('/')
            for (p in touchedDirs) {
                val rel = p.trim('/').removePrefix(baseRel).trim('/')
                tree.nodes[rel]?.mtime = -1L
            }
        }

        if (scanPaths.isEmpty()) {
            onScanned()
        } else {
            val left = AtomicInteger(scanPaths.size)
            try {
                MediaScannerConnection.scanFile(ctx, scanPaths.toTypedArray(), null) { _, _ ->
                    if (left.decrementAndGet() == 0) onScanned()
                }
            } catch (e: Exception) {
                onScanned()
            }
        }
        return WaDeleteResult(ok, failed, freed)
    }
}
