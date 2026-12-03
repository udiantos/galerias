package com.alpa.galeriku.data

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

/** Penyimpanan lokal sederhana: favorit, album, sampah, dan pengaturan. */
class LocalStore(context: Context) {
    private val sp = context.getSharedPreferences("gallery_store", Context.MODE_PRIVATE)

    // ---- Favorit ----
    fun loadFavorites(): Set<Long> =
        (sp.getStringSet("favorites", emptySet()) ?: emptySet())
            .mapNotNull { it.toLongOrNull() }
            .toSet()

    fun saveFavorites(value: Set<Long>) {
        sp.edit().putStringSet("favorites", value.map { it.toString() }.toSet()).apply()
    }

    // ---- Album buatan sendiri (nama -> daftar id media) ----
    fun loadAlbums(): Map<String, List<Long>> {
        val out = LinkedHashMap<String, List<Long>>()
        try {
            val obj = JSONObject(sp.getString("albums", "{}") ?: "{}")
            for (key in obj.keys()) {
                val arr = obj.getJSONArray(key)
                out[key] = List(arr.length()) { arr.getLong(it) }
            }
        } catch (e: Exception) {
            Log.w("LocalStore", "Gagal membaca album", e)
        }
        return out
    }

    fun saveAlbums(value: Map<String, List<Long>>) {
        val obj = JSONObject()
        for ((name, ids) in value) obj.put(name, JSONArray(ids))
        sp.edit().putString("albums", obj.toString()).apply()
    }

    // ---- Sampah (id media -> waktu dibuang, ms) ----
    fun loadTrash(): Map<Long, Long> {
        val out = LinkedHashMap<Long, Long>()
        try {
            val obj = JSONObject(sp.getString("trash", "{}") ?: "{}")
            for (key in obj.keys()) {
                val id = key.toLongOrNull() ?: continue
                out[id] = obj.getLong(key)
            }
        } catch (e: Exception) {
            Log.w("LocalStore", "Gagal membaca sampah", e)
        }
        return out
    }

    fun saveTrash(value: Map<Long, Long>) {
        val obj = JSONObject()
        for ((id, time) in value) obj.put(id.toString(), time)
        sp.edit().putString("trash", obj.toString()).apply()
    }

    // ---- Urutan album (daftar kunci "a:nama" / "f:nama") ----
    fun loadAlbumOrder(): List<String> = try {
        val arr = JSONArray(sp.getString("album_order", "[]") ?: "[]")
        List(arr.length()) { arr.getString(it) }
    } catch (e: Exception) {
        Log.w("LocalStore", "Gagal membaca urutan album", e)
        emptyList()
    }

    fun saveAlbumOrder(value: List<String>) {
        sp.edit().putString("album_order", JSONArray(value).toString()).apply()
    }

    // ---- Sampul album (kunci album -> id media) ----
    fun loadAlbumCovers(): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        try {
            val obj = JSONObject(sp.getString("album_covers", "{}") ?: "{}")
            for (key in obj.keys()) out[key] = obj.getLong(key)
        } catch (e: Exception) {
            Log.w("LocalStore", "Gagal membaca sampul album", e)
        }
        return out
    }

    fun saveAlbumCovers(value: Map<String, Long>) {
        val obj = JSONObject()
        for ((k, id) in value) obj.put(k, id)
        sp.edit().putString("album_covers", obj.toString()).apply()
    }

    // ---- Pengaturan ----
    fun loadSettings(): AppSettings = AppSettings(
        permanentDelete = sp.getBoolean("perm_delete", false),
        trashDays = sp.getInt("trash_days", 30),
        columns = sp.getInt("columns", 3),
        theme = sp.getInt("theme", 0),
        sortBy = sp.getInt("sort_by", 0),
        sortAsc = sp.getBoolean("sort_asc", false),
        viewerBg = sp.getInt("viewer_bg", 0),
        viewerSwipeUp = sp.getInt("viewer_swipe_up", 0),
        viewerSwipeDownClose = sp.getBoolean("viewer_swipe_down_close", true),
        albumSortBy = sp.getInt("album_sort_by", 0),
        albumSortReverse = sp.getBoolean("album_sort_reverse", false),
    )

    fun saveSettings(s: AppSettings) {
        sp.edit()
            .putBoolean("perm_delete", s.permanentDelete)
            .putInt("trash_days", s.trashDays)
            .putInt("columns", s.columns)
            .putInt("theme", s.theme)
            .putInt("sort_by", s.sortBy)
            .putBoolean("sort_asc", s.sortAsc)
            .putInt("viewer_bg", s.viewerBg)
            .putInt("viewer_swipe_up", s.viewerSwipeUp)
            .putBoolean("viewer_swipe_down_close", s.viewerSwipeDownClose)
            .putInt("album_sort_by", s.albumSortBy)
            .putBoolean("album_sort_reverse", s.albumSortReverse)
            .apply()
    }
}
