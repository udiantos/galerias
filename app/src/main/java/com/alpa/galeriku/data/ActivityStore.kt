package com.alpa.galeriku.data

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Satu catatan penghapusan. Yang disimpan hanya metadata (nama, ukuran, folder), bukan isi file.
 * [n] > 1 untuk catatan gabungan ("37 file") saat rincian tidak diketahui.
 */
class DeletionEntry(
    val ts: Long,
    val id: Long,
    val name: String,
    val size: Long,
    val video: Boolean,
    val folder: String,
    val how: Int,
    val n: Int = 1,
) {
    companion object {
        const val TRASH = 0
        const val PERMANENT = 1
        const val EXTERNAL = 2
        const val CLEANER = 3

        fun of(m: MediaItem, how: Int, ts: Long) = DeletionEntry(
            ts = ts,
            id = m.id,
            name = m.name,
            size = m.size,
            video = m.isVideo,
            folder = m.folder.ifBlank { "Lainnya" },
            how = how,
        )

        fun label(how: Int): String = when (how) {
            TRASH -> "Dipindah ke sampah"
            PERMANENT -> "Dihapus permanen"
            EXTERNAL -> "Dihapus di luar Galeriku"
            else -> "Pembersih WhatsApp"
        }

        /** Dipindah ke sampah belum membebaskan ruang: file masih ada di HP. */
        fun freesSpace(how: Int): Boolean = how != TRASH
    }
}

private class SnapItem(val size: Long, val video: Boolean, val folder: String, val name: String)

/**
 * Riwayat penghapusan dan pencatat "hilang di luar aplikasi".
 *
 *  - Log (activity_log.json): 500 catatan terakhir atau paling lama 90 hari, plus penghitung abadi
 *    (jumlah dan ukuran) supaya total tidak ikut terpangkas.
 *  - Snapshot (media_snapshot.json): daftar id dan nama dari pemuatan terakhir. Saat aplikasi dibuka
 *    lagi, id yang hilang dan tidak tercatat sebagai hapusan dari dalam aplikasi dianggap dihapus
 *    di luar aplikasi.
 *
 * Semua metode aman dipanggil dari thread mana pun.
 */
class ActivityStore(context: Context) {
    private val logFile = File(context.filesDir, "activity_log.json")
    private val snapFile = File(context.filesDir, "media_snapshot.tsv")

    private var entries = ArrayList<DeletionEntry>() // terbaru dulu
    private var totalCount = 0L
    private var totalBytes = 0L
    private var snapshot: HashMap<Long, SnapItem>? = null

    init {
        loadLog()
    }

    // ---------------------------------------------------------------- Baca

    @Synchronized
    fun entries(): List<DeletionEntry> = ArrayList(entries)

    /** (jumlah file, ukuran) yang pernah dibebaskan sejak dicatat. */
    @Synchronized
    fun totals(): Pair<Long, Long> = totalCount to totalBytes

    // ---------------------------------------------------------------- Tulis

    @Synchronized
    fun record(items: List<MediaItem>, how: Int, now: Long) {
        if (items.isEmpty()) return
        add(items.map { DeletionEntry.of(it, how, now) })
        saveLog()
    }

    /** Satu catatan gabungan, dipakai kalau tidak jelas file mana yang berhasil dihapus. */
    @Synchronized
    fun recordAggregate(n: Int, bytes: Long, folder: String, how: Int, now: Long) {
        if (n <= 0) return
        add(listOf(DeletionEntry(now, 0L, "$n file", bytes, false, folder, how, n)))
        saveLog()
    }

    /** Item dipulihkan dari sampah: catatan "dipindah ke sampah"-nya dibuang. */
    @Synchronized
    fun removeTrash(ids: Set<Long>) {
        if (entries.removeAll { it.how == DeletionEntry.TRASH && it.id in ids }) saveLog()
    }

    /** Dipanggil saat item dihapus dari dalam aplikasi, supaya tidak dihitung lagi sebagai "di luar aplikasi". */
    @Synchronized
    fun forget(ids: Collection<Long>) {
        snapshot?.let { s -> ids.forEach { s.remove(it) } }
    }

    @Synchronized
    fun clear() {
        entries.clear()
        totalCount = 0
        totalBytes = 0
        saveLog()
    }

    /**
     * Membandingkan daftar sekarang dengan snapshot terakhir. Id yang hilang dicatat sebagai
     * [DeletionEntry.EXTERNAL]. Daftar kosong diabaikan (biasanya izin dicabut atau MediaStore belum siap).
     * Mengembalikan jumlah yang baru tercatat.
     */
    @Synchronized
    fun detectAndRecord(current: List<MediaItem>, now: Long): Int {
        if (current.isEmpty()) return 0
        val prev = snapshot ?: loadSnapshot().also { snapshot = it }
        val cur = HashMap<Long, SnapItem>(current.size * 2)
        for (m in current) cur[m.id] = SnapItem(m.size, m.isVideo, m.folder.ifBlank { "Lainnya" }, m.name)

        var gone = 0
        if (prev.isNotEmpty()) {
            val lost = prev.filterKeys { it !in cur }
            if (lost.isNotEmpty()) {
                add(lost.map { (id, s) -> DeletionEntry(now, id, s.name, s.size, s.video, s.folder, DeletionEntry.EXTERNAL) })
                saveLog()
                gone = lost.size
            }
        }
        // Tulis ulang hanya kalau isinya berubah, supaya tidak menulis ~1 MB setiap membuka aplikasi.
        val changed = gone > 0 || cur.size != prev.size
        snapshot = cur
        if (changed || !snapFile.exists()) saveSnapshot(cur)
        return gone
    }

    // ---------------------------------------------------------------- Cadangan

    @Synchronized
    fun toJson(): JSONObject {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONArray().put(e.ts).put(e.id).put(e.name).put(e.size)
                    .put(if (e.video) 1 else 0).put(e.folder).put(e.how).put(e.n)
            )
        }
        return JSONObject().put("count", totalCount).put("bytes", totalBytes).put("entries", arr)
    }

    /** Menggabungkan catatan dari file cadangan; catatan yang sama tidak dobel. */
    @Synchronized
    fun mergeFrom(obj: JSONObject) {
        val arr = obj.optJSONArray("entries")
        val incoming = ArrayList<DeletionEntry>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val a = arr.optJSONArray(i) ?: continue
                try {
                    incoming.add(
                        DeletionEntry(
                            ts = a.getLong(0), id = a.getLong(1), name = a.getString(2), size = a.getLong(3),
                            video = a.getInt(4) == 1, folder = a.getString(5), how = a.getInt(6), n = a.optInt(7, 1),
                        )
                    )
                } catch (e: Exception) {
                    // Baris rusak dilewati.
                }
            }
        }
        val seen = HashSet<String>()
        for (e in entries) seen.add("${e.ts}/${e.id}/${e.how}")
        val merged = ArrayList(entries)
        for (e in incoming) if (seen.add("${e.ts}/${e.id}/${e.how}")) merged.add(e)
        merged.sortByDescending { it.ts }
        entries = merged
        trim()
        totalCount = maxOf(totalCount, obj.optLong("count", 0L))
        totalBytes = maxOf(totalBytes, obj.optLong("bytes", 0L))
        saveLog()
    }

    // ---------------------------------------------------------------- Dalam

    private fun add(list: List<DeletionEntry>) {
        val ids = list.filter { it.how != DeletionEntry.TRASH }.map { it.id }.toHashSet()
        // Item yang akhirnya dihapus permanen tidak perlu lagi tampil sebagai "dipindah ke sampah".
        if (ids.isNotEmpty()) entries.removeAll { it.how == DeletionEntry.TRASH && it.id in ids }
        // Pembersih WhatsApp menghapus file langsung: pemuatan ulang bisa lebih dulu mencatatnya sebagai
        // "di luar Galeriku". Catatan itu diganti yang lebih tepat, dan totalnya dikoreksi.
        val fromApp = list.filter { it.how == DeletionEntry.CLEANER || it.how == DeletionEntry.PERMANENT }
            .map { it.id }.toHashSet()
        if (fromApp.isNotEmpty()) {
            val dup = entries.filter { it.how == DeletionEntry.EXTERNAL && it.id in fromApp }
            if (dup.isNotEmpty()) {
                entries.removeAll(dup.toSet())
                for (e in dup) {
                    totalCount -= e.n
                    totalBytes -= e.size
                }
            }
        }
        entries.addAll(0, list)
        for (e in list) {
            if (DeletionEntry.freesSpace(e.how)) {
                totalCount += e.n
                totalBytes += e.size
            }
        }
        trim()
    }

    private fun trim() {
        val limit = System.currentTimeMillis() - MAX_AGE_MS
        var keep = entries.filter { it.ts >= limit }
        if (keep.size > MAX_ENTRIES) keep = keep.take(MAX_ENTRIES)
        if (keep.size != entries.size) entries = ArrayList(keep)
    }

    private fun loadLog() {
        try {
            if (!logFile.exists()) return
            val root = JSONObject(logFile.readText())
            totalCount = root.optLong("count", 0L)
            totalBytes = root.optLong("bytes", 0L)
            val arr = root.optJSONArray("entries") ?: return
            val out = ArrayList<DeletionEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val a = arr.optJSONArray(i) ?: continue
                out.add(
                    DeletionEntry(
                        ts = a.getLong(0), id = a.getLong(1), name = a.getString(2), size = a.getLong(3),
                        video = a.getInt(4) == 1, folder = a.getString(5), how = a.getInt(6), n = a.optInt(7, 1),
                    )
                )
            }
            entries = out
        } catch (e: Exception) {
            Log.w("ActivityStore", "Gagal membaca riwayat", e)
        }
    }

    private fun saveLog() {
        try {
            val tmp = File(logFile.parentFile, logFile.name + ".tmp")
            tmp.writeText(toJson().toString())
            if (!tmp.renameTo(logFile)) {
                logFile.delete()
                tmp.renameTo(logFile)
            }
        } catch (e: Exception) {
            Log.w("ActivityStore", "Gagal menyimpan riwayat", e)
        }
    }

    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    private fun loadSnapshot(): HashMap<Long, SnapItem> {
        val out = HashMap<Long, SnapItem>()
        try {
            if (!snapFile.exists()) return out
            snapFile.bufferedReader().useLines { lines ->
                for (line in lines) {
                    val p = line.split('\t', limit = 5)
                    if (p.size < 5) continue
                    val id = p[0].toLongOrNull() ?: continue
                    out[id] = SnapItem(p[1].toLongOrNull() ?: 0L, p[2] == "1", p[3], p[4])
                }
            }
        } catch (e: Exception) {
            Log.w("ActivityStore", "Gagal membaca snapshot", e)
            out.clear()
        }
        return out
    }

    private fun saveSnapshot(map: Map<Long, SnapItem>) {
        try {
            val tmp = File(snapFile.parentFile, snapFile.name + ".tmp")
            tmp.bufferedWriter().use { w ->
                for ((id, s) in map) {
                    w.write("$id\t${s.size}\t${if (s.video) 1 else 0}\t${clean(s.folder)}\t${clean(s.name)}\n")
                }
            }
            if (!tmp.renameTo(snapFile)) {
                snapFile.delete()
                tmp.renameTo(snapFile)
            }
        } catch (e: Exception) {
            Log.w("ActivityStore", "Gagal menyimpan snapshot", e)
        }
    }

    private companion object {
        const val MAX_ENTRIES = 500
        const val MAX_AGE_MS = 90L * 24 * 60 * 60 * 1000
    }
}
