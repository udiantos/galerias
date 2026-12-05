package com.alpa.galeriku.data

/** Satu aplikasi WhatsApp: nama dan awalan folder media-nya (RELATIVE_PATH di MediaStore). */
class WaSource(val label: String, val prefixes: List<String>, val chatsFile: String)

/** Satu kelompok: jenis media (Gambar, Video, ...) dan asalnya (Diterima, Terkirim, Private). */
class WaGroup(
    val categoryKey: String,
    /** Nama subfolder asli: "" = langsung di folder jenis (diterima), "Sent", "Private", dst. */
    val subKey: String,
    val subLabel: String,
    val items: List<MediaItem>,
) {
    val size: Long = items.sumOf { it.size }
    val count: Int get() = items.size
}

/** Satu jenis media, misalnya "Gambar", beserta kelompok di dalamnya. */
class WaCategory(val key: String, val label: String, val groups: List<WaGroup>) {
    val size: Long = groups.sumOf { it.size }
    val count: Int = groups.sumOf { it.items.size }
    val items: List<MediaItem> by lazy(LazyThreadSafetyMode.NONE) { groups.flatMap { it.items } }
}

/**
 * Mengelompokkan media WhatsApp dari daftar MediaStore berdasarkan struktur foldernya:
 * .../Media/WhatsApp Business Images/            -> Gambar, diterima
 * .../Media/WhatsApp Business Images/Sent/       -> Gambar, terkirim
 * .../Media/WhatsApp Business Images/Private/    -> Gambar, Private
 */
object WaCleaner {

    val BUSINESS = WaSource(
        "WhatsApp Business",
        listOf(
            "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/",
            // Lokasi lama (Android 10 ke bawah)
            "WhatsApp Business/Media/",
        ),
        // Nama file tetap seperti sebelum ada WhatsApp biasa supaya chat yang sudah diimpor tidak hilang.
        "wa_chats.json",
    )

    val REGULAR = WaSource(
        "WhatsApp",
        listOf(
            "Android/media/com.whatsapp/WhatsApp/Media/",
            // Lokasi lama (Android 10 ke bawah)
            "WhatsApp/Media/",
        ),
        "wa_chats_regular.json",
    )

    fun analyze(items: List<MediaItem>, source: WaSource): List<WaCategory> {
        val buckets = LinkedHashMap<String, LinkedHashMap<String, ArrayList<MediaItem>>>()
        for (m in items) {
            val rel = m.relativePath
            val prefix = source.prefixes.firstOrNull { rel.startsWith(it, ignoreCase = true) } ?: continue
            val parts = rel.substring(prefix.length).split('/').filter { it.isNotEmpty() }
            val cat = parts.getOrNull(0) ?: "Lainnya"
            val sub = parts.getOrNull(1) ?: ""
            buckets.getOrPut(cat) { LinkedHashMap() }.getOrPut(sub) { ArrayList() }.add(m)
        }
        return buckets
            .map { (cat, subs) ->
                val groups = subs
                    .map { (sub, list) -> WaGroup(cat, sub, subLabel(sub), list) }
                    .sortedByDescending { it.size }
                WaCategory(cat, categoryLabel(cat), groups)
            }
            .sortedByDescending { it.size }
    }

    private val weekFolder = Regex("""^(\d{4})(\d{2})$""")

    fun subLabel(sub: String): String {
        when (sub) {
            "" -> return "Diterima"
            "Sent" -> return "Terkirim"
        }
        // Pesan suara disimpan per minggu dengan nama folder tahun+minggu, misalnya 202646.
        weekFolder.matchEntire(sub)?.let { m ->
            val week = m.groupValues[2].toInt()
            if (week in 1..53) return "Minggu $week · ${m.groupValues[1]}"
        }
        return sub
    }

    fun categoryLabel(folder: String): String {
        val base = folder.removePrefix("WhatsApp Business ").removePrefix("WhatsApp ").trim()
        return when (base) {
            "Images" -> "Gambar"
            "Video" -> "Video"
            "Video Notes" -> "Catatan video"
            "Voice Notes" -> "Pesan suara"
            "Audio" -> "Audio"
            "Documents" -> "Dokumen"
            "Animated Gifs" -> "GIF animasi"
            "Stickers" -> "Stiker"
            "Sticker Packs" -> "Paket stiker"
            ".Statuses" -> "Status"
            "AI Media" -> "Media AI"
            "Ad Creation Media" -> "Media iklan"
            else -> base.trimStart('.').ifEmpty { folder }
        }
    }
}
