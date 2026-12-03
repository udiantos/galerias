package com.alpa.galeriku.data

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.system.Os
import android.system.OsConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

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
) {
    fun withSize(s: Long) = WaExtGroup(subKey, subLabel, count, s, hidden)
}

class WaExtCategory(val dir: String, val label: String, val hidden: Boolean, val groups: List<WaExtGroup>) {
    val count: Int = groups.sumOf { it.count }
    /** Total ukuran, atau -1 selama masih ada kelompok yang belum dihitung. */
    val size: Long = if (groups.all { it.size >= 0 }) groups.sumOf { it.size } else -1L
}

class WaDeleteResult(val ok: Int, val failed: Int, val freed: Long)

/**
 * Mode lengkap pembersih WhatsApp: membaca folder langsung lewat sistem file sehingga file di folder
 * ber-.nomedia (stiker, status, dokumen, dll.) ikut terlihat. Butuh izin "Akses semua file".
 *
 * Membaca atribut file di Android/media itu lambat (tiap file lewat lapisan FUSE). Karena itu:
 *  - ringkasan awal hanya membaca nama file (cepat) untuk menghitung jumlah;
 *  - ukuran dihitung terpisah, per kelompok, dengan beberapa jalur paralel;
 *  - satu panggilan `lstat` per file (bukan beberapa).
 */
object WaFiles {

    private const val NOMEDIA = ".nomedia"

    /** Banyak file per tugas paralel, dan jumlah tugas yang berjalan bersamaan. */
    private const val CHUNK = 300
    private const val PARALLEL = 8

    fun hasAccess(): Boolean = Environment.isExternalStorageManager()

    private fun storageRoot(): File = Environment.getExternalStorageDirectory()

    /** Folder Media pertama yang ada untuk aplikasi WhatsApp ini. */
    private fun mediaRoot(source: WaSource): File? =
        source.prefixes
            .map { File(storageRoot(), it) }
            .firstOrNull { it.isDirectory }

    // ---------------------------------------------------------------- Dasar

    private class Stat(val size: Long, val mtimeMs: Long, val isDir: Boolean)

    private fun statOf(path: String): Stat? = try {
        val s = Os.lstat(path)
        Stat(s.st_size, s.st_mtime * 1000L, OsConstants.S_ISDIR(s.st_mode))
    } catch (e: Exception) {
        null
    }

    private fun isDirectory(path: String): Boolean = statOf(path)?.isDir == true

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

    /**
     * Menelusuri [dir] hanya dengan membaca nama (tanpa stat per file). Nama ber-ekstensi dianggap
     * file. Nama tanpa ekstensi dicek: folder atau bukan, kecuali jumlahnya banyak (dianggap file).
     */
    private fun walk(dir: File, recurse: Boolean, onFile: (File) -> Unit) {
        val names = dir.list() ?: return
        val candidates = ArrayList<String>()
        for (n in names) {
            if (n == NOMEDIA) continue
            if (n.lastIndexOf('.') > 0) onFile(File(dir, n)) else candidates.add(n)
        }
        val assumeFiles = candidates.size > 64
        for (n in candidates) {
            val f = File(dir, n)
            when {
                assumeFiles -> onFile(f)
                isDirectory(f.path) -> if (recurse) walk(f, true, onFile)
                else -> onFile(f)
            }
        }
    }

    private fun collect(source: WaSource, catDir: String, sub: String?): List<File> {
        val root = mediaRoot(source) ?: return emptyList()
        val base = File(root, catDir)
        val out = ArrayList<File>()
        when {
            sub == null -> walk(base, true) { out.add(it) }
            sub.isEmpty() -> walk(base, false) { out.add(it) }
            else -> walk(File(base, sub), true) { out.add(it) }
        }
        return out
    }

    // ---------------------------------------------------------------- Ringkasan

    /** Ringkasan cepat: jenis, asal, dan jumlah file (tanpa ukuran, [WaExtGroup.size] = -1). */
    suspend fun outline(source: WaSource): List<WaExtCategory> = withContext(Dispatchers.IO) {
        val root = mediaRoot(source) ?: return@withContext emptyList()
        val out = ArrayList<WaExtCategory>()
        for (name in root.list().orEmpty()) {
            ensureActive()
            val dir = File(root, name)
            if (!isDirectory(dir.path)) continue
            val names = dir.list() ?: continue
            val catHidden = NOMEDIA in names

            var direct = 0
            val candidates = ArrayList<String>()
            for (n in names) {
                if (n == NOMEDIA) continue
                if (n.lastIndexOf('.') > 0) direct++ else candidates.add(n)
            }
            val subdirs = ArrayList<String>()
            if (candidates.size > 64) {
                direct += candidates.size
            } else {
                for (n in candidates) {
                    if (isDirectory(File(dir, n).path)) subdirs.add(n) else direct++
                }
            }

            val groups = ArrayList<WaExtGroup>()
            for (s in subdirs) {
                ensureActive()
                val sub = File(dir, s)
                var count = 0
                walk(sub, true) { count++ }
                if (count > 0) {
                    val hidden = catHidden || statOf(File(sub, NOMEDIA).path) != null
                    groups.add(WaExtGroup(s, WaCleaner.subLabel(s), count, -1L, hidden))
                }
            }
            if (direct > 0) {
                groups.add(WaExtGroup("", WaCleaner.subLabel(""), direct, -1L, catHidden))
            }
            if (groups.isEmpty()) continue
            out.add(WaExtCategory(name, WaCleaner.categoryLabel(name), catHidden, groups))
        }
        out
    }

    /** Total ukuran satu kelompok ([sub] = "" untuk yang langsung di folder jenis). */
    suspend fun measure(source: WaSource, catDir: String, sub: String): Long {
        val files = withContext(Dispatchers.IO) { collect(source, catDir, sub) }
        val sizes = parallelMap(files) { statOf(it.path)?.size ?: 0L }
        return sizes.sum()
    }

    // ---------------------------------------------------------------- Daftar file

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
        val files = withContext(Dispatchers.IO) { collect(source, catDir, sub) }
        val storage = storageRoot().absolutePath
        val authority = "${ctx.packageName}.files"

        val items = parallelMap(files) { f ->
            val st = statOf(f.path) ?: return@parallelMap null
            val rel = f.path.removePrefix(storage).trimStart('/')
            val dirRel = rel.substringBeforeLast('/', "")
            MediaItem(
                id = idFor(f.path),
                uri = uriFor(authority, rel),
                name = f.name,
                isVideo = FileKinds.isVideo(f.name),
                takenMs = st.mtimeMs,
                size = st.size,
                width = 0,
                height = 0,
                durationMs = 0L,
                folder = dirRel.substringAfterLast('/'),
                relativePath = if (dirRel.isEmpty()) "" else "$dirRel/",
                addedMs = 0L,
                modifiedMs = st.mtimeMs,
            )
        }
        return items.filterNotNull()
    }

    // ---------------------------------------------------------------- Hapus

    /**
     * Menghapus file secara permanen (paralel). Foto/video yang terhapus juga dipindai ulang supaya
     * hilang dari galeri; [onScanned] dipanggil setelah itu selesai (di thread bebas).
     */
    suspend fun delete(ctx: Context, items: List<MediaItem>, onScanned: () -> Unit): WaDeleteResult {
        val storage = storageRoot()
        val results = parallelMap(items) { m ->
            val f = File(storage, m.relativePath + m.name)
            f.delete() || !f.exists()
        }
        var ok = 0
        var failed = 0
        var freed = 0L
        val scanPaths = ArrayList<String>()
        items.forEachIndexed { i, m ->
            if (results[i]) {
                ok++
                freed += m.size
                if (FileKinds.isMedia(m.name)) scanPaths.add(File(storage, m.relativePath + m.name).absolutePath)
            } else {
                failed++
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
