package dev.yclient.app.accent

import android.content.Context
import android.util.LruCache
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Акцент по URL обложки: уменьшенная копия через Coil → [ArtworkPaletteExtractor], с LRU-кэшем. */
class AccentResolver(private val context: Context) {
    private val cache = LruCache<String, Int>(CACHE_SIZE)

    /**
     * @return ARGB-цвет акцента; [ArtworkPaletteExtractor.DEFAULT_ACCENT], если обложка не загрузилась.
     */
    suspend fun accentFor(coverUrl: String): Int {
        cache.get(coverUrl)?.let { return it }
        val request =
            ImageRequest.Builder(context)
                .data(coverUrl)
                .size(SAMPLE_SIZE_PX)
                // Software-битмап: из hardware-битмапа нельзя прочитать пиксели.
                .allowHardware(false)
                .build()
        val result = SingletonImageLoader.get(context).execute(request)
        val success = result as? SuccessResult ?: return ArtworkPaletteExtractor.DEFAULT_ACCENT
        val accent =
            withContext(Dispatchers.Default) {
                val bitmap = success.image.toBitmap()
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                ArtworkPaletteExtractor.extractAccent(pixels)
            }
        cache.put(coverUrl, accent)
        return accent
    }

    private companion object {
        /** Сколько обложек помним. */
        const val CACHE_SIZE = 100

        /** Сторона уменьшенной копии для сэмплинга. */
        const val SAMPLE_SIZE_PX = 64
    }
}
