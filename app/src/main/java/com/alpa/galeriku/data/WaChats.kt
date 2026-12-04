package com.alpa.galeriku.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.util.zip.ZipInputStream

/** Satu chat yang diimpor dari ekspor chat WhatsApp: hanya nama dan daftar nama file media. */
class WaChat(val id: Long, val name: String, val importedAt: Long, val names: List<String>)

/** Jumlah dan ukuran media sebuah chat yang ditemukan di folder WhatsApp. */
class WaChatTotals(val count: Int, val size: Long)

/** Menyimpan daftar chat yang sudah diimpor di penyimpanan aplikasi (isi pesan tidak disimpan). */
object WaChatStore {

    private fun file(ctx: Context, source: WaSource) = File(ctx.filesDir, source.chatsFile)

    fun load(ctx: Context, source: WaSource): List<WaChat> {
        val f = file(ctx, source)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONObject(f.readText(Charsets.UTF_8)).getJSONArray("chats")
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val n = o.getJSONArray("names")
                WaChat(o.getLong("id"), o.getString("name"), o.optLong("at", 0L), List(n.length()) { n.getString(it) })
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(ctx: Context, source: WaSource, chats: List<WaChat>) {
        try {
            val arr = JSONArray()
            for (c in chats) {
                arr.put(
                    JSONObject()
                        .put("id", c.id)
                        .put("name", c.name)
                        .put("at", c.importedAt)
                        .put("names", JSONArray(c.names))
                )
            }
            val tmp = File(file(ctx, source).path + ".tmp")
            tmp.writeText(JSONObject().put("chats", arr).toString(), Charsets.UTF_8)
            tmp.renameTo(file(ctx, source))
        } catch (e: Exception) {
            // Gagal menyimpan: daftar tetap ada di memori sampai aplikasi ditutup.
        }
    }

    /** Menambah chat; kalau namanya sudah ada, daftar file digabung (misalnya ekspor ulang yang lebih baru). */
    fun merge(chats: List<WaChat>, name: String, names: List<String>): List<WaChat> {
        val now = System.currentTimeMillis()
        val existing = chats.firstOrNull { it.name.equals(name, ignoreCase = true) }
        return if (existing != null) {
            chats.map {
                if (it.id == existing.id) WaChat(it.id, it.name, now, (it.names + names).distinct()) else it
            }
        } else {
            chats + WaChat(now, name, now, names.distinct())
        }
    }

    /** Nama file -> id chat. Satu nama file hanya milik satu chat; kalau bentrok, yang terbaru dipakai. */
    fun indexOf(chats: List<WaChat>): Map<String, Long> {
        val out = HashMap<String, Long>()
        for (c in chats.sortedBy { it.importedAt }) for (n in c.names) out[n] = c.id
        return out
    }
}

/** Membaca berkas ekspor chat WhatsApp (.txt, atau .zip berisi .txt) dan mengambil nama file lampiran. */
object WaChatParser {

    private val invisible = Regex("[\\u200E\\u200F\\u202A-\\u202E]")
    private val messageStart = Regex("^\\[?\\d{1,4}[/.\\-]\\d{1,2}[/.\\-]\\d{1,4},?\\s+\\d{1,2}[.:]\\d{2}")
    private val androidMarker = Regex(
        "\\((?:file\\s+)?(?:terlampir|attached|adjunto|joint|anexado|angeh\\S*)\\)\\s*$",
        RegexOption.IGNORE_CASE,
    )
    private val iosMarker = Regex(
        "<(?:terlampir|attached|adjunto|pièce jointe|anexado|angehängt):\\s*(.+?)>\\s*$",
        RegexOption.IGNORE_CASE,
    )
    private val namePrefixes = listOf(
        "Chat WhatsApp dengan ", "WhatsApp Chat with ", "WhatsApp Chat - ", "Chat de WhatsApp con ",
        "Chat WhatsApp con ", "Conversa do WhatsApp com ", "WhatsApp-Chat mit ",
    )

    /** Daftar nama file lampiran (tanpa duplikat, urutan sesuai log). */
    fun parse(text: String): List<String> {
        val out = LinkedHashSet<String>()
        for (raw in text.split('\n')) {
            val line = raw.trimEnd('\r')
            if (!messageStart.containsMatchIn(invisible.replace(line, "").take(40))) continue
            val name = iosMarker.find(line)?.groupValues?.get(1)
                ?: androidMarker.find(line)?.let { m ->
                    line.substring(0, m.range.first).trimEnd().substringAfterLast(": ")
                }
                ?: continue
            val clean = invisible.replace(name, "").trim()
            if ('.' in clean && clean.length <= 200 && '/' !in clean) out.add(clean)
        }
        return out.toList()
    }

    fun defaultName(fileName: String): String {
        var n = fileName.substringBeforeLast('.').replace('_', ' ').trim()
        for (p in namePrefixes) {
            if (n.startsWith(p, ignoreCase = true)) {
                n = n.substring(p.length)
                break
            }
        }
        return n.ifBlank { fileName }
    }

    /** Membaca berkas pilihan pengguna. Mengembalikan (nama chat bawaan, daftar nama file) atau null. */
    fun read(ctx: Context, uri: Uri): Pair<String, List<String>>? {
        val resolver = ctx.contentResolver
        var display = "chat"
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.let { display = it }
            }
        } catch (e: Exception) {
            // Nama berkas tidak terbaca: pakai nama bawaan.
        }
        val input = resolver.openInputStream(uri) ?: return null
        val text: String = input.use { raw ->
            val buf = BufferedInputStream(raw)
            buf.mark(4)
            val b0 = buf.read()
            val b1 = buf.read()
            buf.reset()
            if (b0 == 0x50 && b1 == 0x4B) {
                // ZIP: ambil berkas .txt di dalamnya, media dilewati.
                var found: String? = null
                ZipInputStream(buf).use { zin ->
                    var e = zin.nextEntry
                    while (e != null) {
                        if (!e.isDirectory && e.name.endsWith(".txt", ignoreCase = true)) {
                            found = String(zin.readBytes(), Charsets.UTF_8)
                            display = e.name.substringAfterLast('/')
                            break
                        }
                        e = zin.nextEntry
                    }
                }
                found ?: return null
            } else {
                String(buf.readBytes(), Charsets.UTF_8)
            }
        }
        return defaultName(display) to parse(text)
    }
}
