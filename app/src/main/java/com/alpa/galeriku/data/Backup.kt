package com.alpa.galeriku.data

import org.json.JSONArray
import org.json.JSONObject

/** Isi cadangan: favorit, album, sampah, setelan, urutan dan sampul album. */
class BackupData(
    val favorites: Set<Long>,
    val albums: Map<String, List<Long>>,
    val trash: Map<Long, Long>,
    val settings: AppSettings?,
    val albumOrder: List<String>,
    val albumCovers: Map<String, Long>,
)

class ParsedBackup(val data: BackupData, val skipped: Int)

/**
 * Ekspor/impor ke JSON. Setiap item disimpan sebagai [id, "folder/nama file"] supaya tetap
 * bisa dicocokkan kalau id MediaStore berubah (misal pindah HP atau reset).
 */
object Backup {
    private const val VERSION = 1

    private fun keyOf(m: MediaItem): String = m.relativePath + m.name

    fun toJson(d: BackupData, media: List<MediaItem>): String {
        val keys = HashMap<Long, String>(media.size * 2)
        for (m in media) keys[m.id] = keyOf(m)

        fun ref(id: Long): JSONArray = JSONArray().put(id).put(keys[id] ?: "")

        val root = JSONObject()
        root.put("app", "galeriku")
        root.put("version", VERSION)

        val fav = JSONArray()
        for (id in d.favorites) fav.put(ref(id))
        root.put("favorites", fav)

        val albums = JSONObject()
        for ((name, ids) in d.albums) {
            val arr = JSONArray()
            for (id in ids) arr.put(ref(id))
            albums.put(name, arr)
        }
        root.put("albums", albums)

        val trash = JSONArray()
        for ((id, time) in d.trash) trash.put(ref(id).put(time))
        root.put("trash", trash)

        root.put("albumOrder", JSONArray(d.albumOrder))

        val covers = JSONObject()
        for ((k, id) in d.albumCovers) covers.put(k, ref(id))
        root.put("albumCovers", covers)

        d.settings?.let { s ->
            root.put(
                "settings",
                JSONObject()
                    .put("permanentDelete", s.permanentDelete)
                    .put("trashDays", s.trashDays)
                    .put("columns", s.columns)
                    .put("theme", s.theme)
                    .put("sortBy", s.sortBy)
                    .put("sortAsc", s.sortAsc)
                    .put("viewerBg", s.viewerBg)
                    .put("viewerSwipeUp", s.viewerSwipeUp)
                    .put("viewerSwipeDownClose", s.viewerSwipeDownClose)
                    .put("albumSortBy", s.albumSortBy)
                    .put("albumSortReverse", s.albumSortReverse)
            )
        }
        return root.toString()
    }

    fun fromJson(text: String, media: List<MediaItem>): ParsedBackup {
        val root = JSONObject(text)
        require(root.optString("app") == "galeriku") { "Bukan file cadangan Galeriku" }

        val byId = HashMap<Long, String>(media.size * 2)
        val byKey = HashMap<String, Long>(media.size * 2)
        for (m in media) {
            val k = keyOf(m)
            byId[m.id] = k
            byKey[k] = m.id
        }

        var skipped = 0

        fun resolve(id: Long, key: String): Long? {
            val own = byId[id]
            if (key.isEmpty()) return if (own != null) id else null
            if (own == key) return id
            byKey[key]?.let { return it }
            // File dipindah ke folder lain setelah cadangan dibuat: id dan nama masih sama.
            if (own != null && own.substringAfterLast('/') == key.substringAfterLast('/')) return id
            return null
        }

        fun resolveRef(a: JSONArray?): Long? =
            if (a == null) null else resolve(a.getLong(0), a.optString(1, ""))

        val favorites = LinkedHashSet<Long>()
        root.optJSONArray("favorites")?.let { arr ->
            for (i in 0 until arr.length()) {
                val id = resolveRef(arr.optJSONArray(i))
                if (id != null) favorites.add(id) else skipped++
            }
        }

        val albums = LinkedHashMap<String, List<Long>>()
        root.optJSONObject("albums")?.let { obj ->
            for (name in obj.keys()) {
                val arr = obj.getJSONArray(name)
                val ids = ArrayList<Long>()
                for (i in 0 until arr.length()) {
                    val id = resolveRef(arr.optJSONArray(i))
                    if (id != null) ids.add(id) else skipped++
                }
                albums[name] = ids.distinct()
            }
        }

        val trash = LinkedHashMap<Long, Long>()
        root.optJSONArray("trash")?.let { arr ->
            for (i in 0 until arr.length()) {
                val r = arr.optJSONArray(i)
                val id = resolveRef(r)
                if (id != null && r != null) {
                    trash[id] = r.optLong(2, System.currentTimeMillis())
                } else {
                    skipped++
                }
            }
        }

        val order = ArrayList<String>()
        root.optJSONArray("albumOrder")?.let { arr ->
            for (i in 0 until arr.length()) order.add(arr.getString(i))
        }

        val covers = LinkedHashMap<String, Long>()
        root.optJSONObject("albumCovers")?.let { obj ->
            for (k in obj.keys()) {
                val id = resolveRef(obj.optJSONArray(k))
                if (id != null) covers[k] = id
            }
        }

        val settings = root.optJSONObject("settings")?.let { o ->
            val def = AppSettings()
            AppSettings(
                permanentDelete = o.optBoolean("permanentDelete", def.permanentDelete),
                trashDays = o.optInt("trashDays", def.trashDays),
                columns = o.optInt("columns", def.columns).coerceIn(2, 5),
                theme = o.optInt("theme", def.theme).coerceIn(0, 3),
                sortBy = o.optInt("sortBy", def.sortBy).coerceIn(0, 2),
                sortAsc = o.optBoolean("sortAsc", def.sortAsc),
                viewerBg = o.optInt("viewerBg", def.viewerBg).coerceIn(0, 1),
                viewerSwipeUp = o.optInt("viewerSwipeUp", def.viewerSwipeUp).coerceIn(0, 5),
                viewerSwipeDownClose = o.optBoolean("viewerSwipeDownClose", def.viewerSwipeDownClose),
                albumSortBy = o.optInt("albumSortBy", def.albumSortBy).coerceIn(0, 5),
                albumSortReverse = o.optBoolean("albumSortReverse", def.albumSortReverse),
            )
        }

        return ParsedBackup(BackupData(favorites, albums, trash, settings, order, covers), skipped)
    }
}
