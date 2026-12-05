package com.alpa.galeriku.data

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns

/** Permintaan membuka satu file dari aplikasi lain (Buka dengan). */
class ExternalRequest(val uri: Uri, val mime: String?)

object ExternalMedia {

    private fun Cursor.str(col: String): String? {
        val i = getColumnIndex(col)
        return if (i >= 0 && !isNull(i)) getString(i) else null
    }

    private fun Cursor.lng(col: String): Long {
        val i = getColumnIndex(col)
        if (i < 0 || isNull(i)) return 0L
        return try {
            getLong(i)
        } catch (e: Exception) {
            0L
        }
    }

    /** Membuat MediaItem sementara dari Uri. Null kalau bukan foto/video. */
    fun resolve(ctx: Context, uri: Uri, hint: String?): MediaItem? {
        val resolver = ctx.contentResolver
        val fromProvider = try {
            resolver.getType(uri)
        } catch (e: Exception) {
            null
        }
        val mime = listOfNotNull(fromProvider, hint)
            .firstOrNull { it.startsWith("image/") || it.startsWith("video/") }
            ?: return null
        val video = mime.startsWith("video/")

        var name = ""
        var size = 0L
        var taken = 0L
        var width = 0
        var height = 0
        var duration = 0L
        var rel = ""
        try {
            resolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    name = c.str(OpenableColumns.DISPLAY_NAME) ?: ""
                    size = c.lng(OpenableColumns.SIZE)
                    taken = c.lng(MediaStore.MediaColumns.DATE_TAKEN)
                    if (taken <= 0) taken = c.lng(MediaStore.MediaColumns.DATE_ADDED) * 1000L
                    if (taken <= 0) taken = c.lng(MediaStore.MediaColumns.DATE_MODIFIED) * 1000L
                    width = c.lng(MediaStore.MediaColumns.WIDTH).toInt()
                    height = c.lng(MediaStore.MediaColumns.HEIGHT).toInt()
                    duration = if (video) c.lng(MediaStore.MediaColumns.DURATION) else 0L
                    rel = c.str(MediaStore.MediaColumns.RELATIVE_PATH) ?: ""
                }
            }
        } catch (e: Exception) {
            // Penyedia file tidak mengizinkan query: pakai data seadanya.
        }
        if (name.isBlank()) name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"

        return MediaItem(
            id = -1L,
            uri = uri,
            name = name,
            isVideo = video,
            takenMs = taken,
            size = size,
            width = width,
            height = height,
            durationMs = duration,
            folder = "",
            relativePath = rel,
        )
    }
}
