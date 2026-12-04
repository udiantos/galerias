package com.alpa.galeriku

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.ImageDecoderDecoder
import coil.memory.MemoryCache
import com.alpa.galeriku.data.ThumbFetcher

class GalleryApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components {
                add(ThumbFetcher.Factory(this@GalleryApplication))
                // GIF dan WebP animasi bergerak di penampil. Thumbnail di grid tetap diam
                // karena dibuat oleh ThumbFetcher, bukan lewat dekoder ini.
                add(ImageDecoderDecoder.Factory())
            }
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.25).build() }
            .crossfade(false)
            .build()
}
