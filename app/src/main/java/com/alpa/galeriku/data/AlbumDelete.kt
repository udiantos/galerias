package com.alpa.galeriku.data

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Hasil hapus album. [dirsRemoved] = folder yang ikut terhapus, [dirsKept] = folder yang tersisa
 * (masih berisi file lain, yang bukan milik album ini).
 */
class AlbumDeleteResult(
    val ok: Int,
    val failed: Int,
    val freed: Long,
    val dirsRemoved: Int,
    val dirsKept: List<String>,
    /** Id item yang benar-benar terhapus (supaya tampilan dan favorit/album ikut dibersihkan). */
    val deletedIds: List<Long>,
)

/** Hapus isi album langsung dari penyimpanan, lalu folder yang sudah kosong. Butuh izin akses semua file. */
object AlbumDelete {

    private const val NOMEDIA = ".nomedia"
    private const val CHUNK = 300
    private const val PARALLEL = 8

    /** Jalur relatif yang boleh dihapus sebagai folder: minimal dua tingkat, jadi "DCIM/" atau "Pictures/" tidak pernah disentuh. */
    private fun removable(rel: String): Boolean = rel.trim('/').contains('/')

    suspend fun withAccess(
        ctx: Context,
        items: List<MediaItem>,
        removeDirs: Boolean,
        onScanned: () -> Unit,
    ): AlbumDeleteResult = withContext(Dispatchers.IO) {
        val storage = Environment.getExternalStorageDirectory()
        val gate = Semaphore(PARALLEL)

        // File dihapus per bagian, beberapa bagian sekaligus.
        val results: List<Boolean> = coroutineScope {
            items.chunked(CHUNK)
                .map { part ->
                    async {
                        gate.withPermit {
                            part.map { m ->
                                ensureActive()
                                val f = File(storage, m.relativePath + m.name)
                                f.delete() || !f.exists()
                            }
                        }
                    }
                }
                .awaitAll()
                .flatten()
        }

        var ok = 0
        var failed = 0
        var freed = 0L
        val scanPaths = ArrayList<String>()
        val deletedIds = ArrayList<Long>()
        items.forEachIndexed { i, m ->
            if (results[i]) {
                ok++
                deletedIds.add(m.id)
                freed += m.size
                scanPaths.add(File(storage, m.relativePath + m.name).absolutePath)
            } else {
                failed++
            }
        }

        // Folder ikut dihapus kalau sudah kosong (hanya .nomedia yang boleh tersisa). Tidak pernah menghapus isi folder secara paksa.
        var removed = 0
        val kept = ArrayList<String>()
        if (removeDirs) {
            for (rel in items.map { it.relativePath }.distinct()) {
                if (!removable(rel)) continue
                val dir = File(storage, rel)
                if (!dir.isDirectory) continue
                val rest = dir.listFiles().orEmpty().filter { it.name != NOMEDIA }
                if (rest.isEmpty()) {
                    File(dir, NOMEDIA).delete()
                    if (dir.delete()) removed++ else kept.add(rel)
                } else {
                    kept.add(rel)
                }
            }
        }

        // Perbarui indeks galeri milik sistem, lalu beri tahu pemanggil.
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
        AlbumDeleteResult(ok, failed, freed, removed, kept, deletedIds)
    }
}
