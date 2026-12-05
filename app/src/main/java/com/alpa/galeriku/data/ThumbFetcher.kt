package com.alpa.galeriku.data

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Environment
import android.util.Size as AndroidSize
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.ImageRequest
import coil.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Model untuk thumbnail grid. Memakai thumbnail yang sudah di-cache sistem Android (jauh lebih cepat dari decode file asli). */
data class ThumbModel(
    val id: Long,
    val uri: Uri,
    val px: Int,
    /** Untuk file yang dibaca langsung (id negatif): path relatif dari penyimpanan utama. */
    val path: String? = null,
    val video: Boolean = false,
)

class ThumbFetcher(
    private val context: Context,
    private val model: ThumbModel,
) : Fetcher {
    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        try {
            val size = AndroidSize(model.px, model.px)
            val bmp = if (model.path != null) {
                val file = File(Environment.getExternalStorageDirectory(), model.path)
                if (model.video) {
                    ThumbnailUtils.createVideoThumbnail(file, size, null)
                } else {
                    ThumbnailUtils.createImageThumbnail(file, size, null)
                }
            } else {
                context.contentResolver.loadThumbnail(model.uri, size, null)
            }
            DrawableResult(
                drawable = BitmapDrawable(context.resources, bmp),
                isSampled = true,
                dataSource = DataSource.DISK,
            )
        } catch (e: Exception) {
            null
        }
    }

    class Factory(private val context: Context) : Fetcher.Factory<ThumbModel> {
        override fun create(data: ThumbModel, options: Options, imageLoader: ImageLoader): Fetcher =
            ThumbFetcher(context, data)
    }
}

/** Permintaan thumbnail dengan kunci cache memori yang stabil. */
fun thumbRequest(context: Context, item: MediaItem, px: Int = 256): ImageRequest =
    ImageRequest.Builder(context)
        .data(
            ThumbModel(
                id = item.id,
                uri = item.uri,
                px = px,
                path = if (item.id < 0) item.relativePath + item.name else null,
                video = item.isVideo,
            )
        )
        .memoryCacheKey("thumb:${item.id}:$px")
        .build()
