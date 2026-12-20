package com.example.ui.components

import android.content.Context
import android.content.res.Resources
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Downsampled in-memory ImageBitmap cache for large drawable assets (hero banners & icon previews).
 * Prevents main-thread JPEG/PNG decoding stalls during bottom-tab switches.
 */
object AppImageCache {
    private val cache = LruCache<Long, ImageBitmap>(16)

    private fun cacheKey(@DrawableRes resId: Int, reqMaxPx: Int): Long {
        return (resId.toLong() shl 20) xor reqMaxPx.toLong()
    }

    fun peek(@DrawableRes resId: Int, reqMaxPx: Int): ImageBitmap? {
        return cache.get(cacheKey(resId, reqMaxPx))
    }

    fun decodeAndCache(resources: Resources, @DrawableRes resId: Int, reqMaxPx: Int): ImageBitmap? {
        val key = cacheKey(resId, reqMaxPx)
        cache.get(key)?.let { return it }

        val decoded = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(resources, resId, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return@runCatching null

            var sample = 1
            val maxDim = maxOf(srcW, srcH)
            while (maxDim / (sample * 2) >= reqMaxPx) {
                sample *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inMutable = false
            }
            BitmapFactory.decodeResource(resources, resId, opts)?.asImageBitmap()
        }.getOrNull()

        if (decoded != null) {
            cache.put(key, decoded)
        }
        return decoded
    }

    /**
     * Prewarms all key tab banners & icon previews off the main thread during cold-start splash.
     */
    suspend fun prewarmCoreAssets(context: Context) {
        val res = context.applicationContext.resources
        withContext(Dispatchers.IO) {
            decodeAndCache(res, R.drawable.img_app_icon_shicheng, 256)
            decodeAndCache(res, R.drawable.img_hero_morning, 900)
            decodeAndCache(res, R.drawable.img_focus_zen, 900)
            decodeAndCache(res, R.drawable.img_app_icon_teal, 220)
            decodeAndCache(res, R.drawable.img_app_icon_amber, 220)
        }
    }
}

@Composable
fun rememberCachedDrawableBitmap(
    @DrawableRes resId: Int,
    reqMaxPx: Int = 900
): ImageBitmap? {
    val context = LocalContext.current
    val state = remember(resId, reqMaxPx) {
        mutableStateOf(AppImageCache.peek(resId, reqMaxPx))
    }
    if (state.value == null) {
        LaunchedEffect(resId, reqMaxPx) {
            state.value = withContext(Dispatchers.IO) {
                AppImageCache.decodeAndCache(context.applicationContext.resources, resId, reqMaxPx)
            }
        }
    }
    return state.value
}
