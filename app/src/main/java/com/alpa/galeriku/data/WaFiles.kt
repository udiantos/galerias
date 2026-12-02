package com.alpa.galeriku.data

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import androidx.core.content.FileProvider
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

/** Satu kelompok di mode lengkap: file langsung di folder jenis ([subKey] = "") atau satu subfolder. */
class WaExtGroup(
    val subKey: String,
    val subLabel: String,
    val count: Int,
    val size: Long,
    /** Ada file .nomedia sehingga galeri Android tidak menampilkannya. */
    val hidden: Boolean,
)

class WaExtCategory(val dir: String, val label: String, val hidden: Boolean, val groups: List<WaExtGroup>) {
    val size: Long = groups.sumOf { it.size }
    val count: Int = groups.sumOf { it.count }
}

class WaDeleteResult(val ok: Int, val failed: Int, val freed: Long)

/**
 * Mode lengkap pembersih WhatsApp: membaca folder langsung lewat File API sehingga file di folder
 * ber-.nomedia (stiker, status, dokumen, dll.) ikut terlihat. Butuh izin "Akses semua file".
 */
object WaFiles {

    private const val NOMEDIA = ".nomedia"

    fun hasAccess(): Boolean = Environment.isExternalStorageManager()

    private fun storageRoot(): File = Environment.getExternalStorageDirectory()

    /** Folder Media pertama yang ada untuk aplikasi WhatsApp ini. */
    private fun mediaRoot(source: WaSource): File? =
        source.prefixes
            .map { File(storageRoot(), it) }
            .firstOrNull { it.isDirectory }

    private class Tally {
        var count = 0
        var size = 0L
    }

    private fun tally(dir: File, t: Tally) {
        for (e in dir.listFiles().orEmpty()) {
            if (e.isDirectory) {
                tally(e, t)
            } else if (e.name != NOMEDIA) {
                t.count++
                t.size += e.length()
            }
        }
    }

    /** Memindai folder Media dan merangkum jumlah/ukuran per jenis dan asal. Jalankan di thread IO. */
    fun scan(source: WaSource): List<WaExtCategory> {
        val root = mediaRoot(source) ?: return emptyList()
        val out = ArrayList<WaExtCategory>()
        for (catDir in root.listFiles().orEmpty()) {
            if (!catDir.isDirectory) continue
            val catHidden = File(catDir, NOMEDIA).exists()
            var directCount = 0
            var directSize = 0L
            val groups = ArrayList<WaExtGroup>()
            for (e in catDir.listFiles().orEmpty()) {
                if (e.isDirectory) {
                    val t = Tally()
                    tally(e, t)
                    if (t.count > 0) {
                        groups.add(
                            WaExtGroup(
                                e.name,
                                WaCleaner.subLabel(e.name),
                                t.count,
                                t.size,
                                catHidden || File(e, NOMEDIA).exists(),
                            )
                        )
                    }
                } else if (e.name != NOMEDIA) {
                    directCount++
                    directSize += e.length()
                }
            }
            if (directCount > 0) {
                groups.add(WaExtGroup("", WaCleaner.subLabel(""), directCount, directSize, catHidden))
            }
            if (groups.isEmpty()) continue
            out.add(
                WaExtCategory(
                    dir = catDir.name,
                    label = WaCleaner.categoryLabel(catDir.name),
                    hidden = catHidden,
                    groups = groups.sortedByDescending { it.size },
                )
            )
        }
        return out.sortedByDescending { it.size }
    }

    private fun collect(dir: File, out: MutableList<File>) {
        for (e in dir.listFiles().orEmpty()) {
            if (e.isDirectory) collect(e, out) else if (e.name != NOMEDIA) out.add(e)
        }
    }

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
    fun list(ctx: Context, source: WaSource, catDir: String, sub: String?): List<MediaItem> {
        val root = mediaRoot(source) ?: return emptyList()
        val base = File(root, catDir)
        val files = ArrayList<File>()
        when {
            sub == null -> collect(base, files)
            sub.isEmpty() -> base.listFiles().orEmpty().filterTo(files) { it.isFile && it.name != NOMEDIA }
            else -> collect(File(base, sub), files)
        }

        val storage = storageRoot().absolutePath
        val authority = "${ctx.packageName}.files"
        val out = ArrayList<MediaItem>(files.size)
        for (f in files) {
            val uri = try {
                FileProvider.getUriForFile(ctx, authority, f)
            } catch (e: Exception) {
                continue
            }
            val parent = f.parentFile
            val rel = parent?.absolutePath.orEmpty().removePrefix(storage).trimStart('/') + "/"
            val modified = f.lastModified()
            out.add(
                MediaItem(
                    id = idFor(f.absolutePath),
                    uri = uri,
                    name = f.name,
                    isVideo = FileKinds.isVideo(f.name),
                    takenMs = modified,
                    size = f.length(),
                    width = 0,
                    height = 0,
                    durationMs = 0L,
                    folder = parent?.name.orEmpty(),
                    relativePath = rel,
                    addedMs = 0L,
                    modifiedMs = modified,
                )
            )
        }
        return out
    }

    /**
     * Menghapus file secara permanen. Foto/video yang terhapus juga dipindai ulang supaya hilang
     * dari galeri; [onScanned] dipanggil setelah itu selesai (di thread bebas).
     */
    fun delete(ctx: Context, items: List<MediaItem>, onScanned: () -> Unit): WaDeleteResult {
        val storage = storageRoot()
        var ok = 0
        var failed = 0
        var freed = 0L
        val scanPaths = ArrayList<String>()
        for (m in items) {
            val f = File(storage, m.relativePath + m.name)
            val size = f.length()
            if (f.delete() || !f.exists()) {
                ok++
                freed += size
                if (FileKinds.isMedia(m.name)) scanPaths.add(f.absolutePath)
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
