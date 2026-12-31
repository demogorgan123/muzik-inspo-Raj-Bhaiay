package com.example

import android.app.ActivityManager
import android.content.ContentUris
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 100% offline, low-RAM album artwork loader and dominant accent color extractor.
 * Designed for Android 10 (API 29) Scoped Storage and 2 GB RAM devices:
 * - Uses RGB_565 bitmaps (50% less RAM than ARGB_8888).
 * - Strictly caps LruCache at 4 MB on low-RAM devices (8 MB otherwise).
 * - Buckets decoded dimensions to 160px (thumbs) and 480px (cards/share).
 * - Caches extracted accent colors in SharedPreferences for instant startup tinting.
 */
object LocalArtworkCache {

    const val BUCKET_THUMB_PX = 160
    const val BUCKET_CARD_PX = 480
    private const val ACCENT_PREF_PREFIX = "art_accent_"

    @Volatile
    private var memoryCache: LruCache<String, Bitmap>? = null

    private fun getCache(context: Context): LruCache<String, Bitmap> {
        memoryCache?.let { return it }
        synchronized(this) {
            memoryCache?.let { return it }
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val isLowRam = (am?.isLowRamDevice == true) || (memInfo.totalMem in 1L..3_200_000_000L)
            val maxBytes = if (isLowRam) 4 * 1024 * 1024 else 8 * 1024 * 1024
            val cache = object : LruCache<String, Bitmap>(maxBytes) {
                override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
            }
            memoryCache = cache
            return cache
        }
    }

    private fun normalizeBucket(sizePx: Int): Int {
        return if (sizePx <= 220) BUCKET_THUMB_PX else BUCKET_CARD_PX
    }

    private fun cacheKey(song: Song, bucketPx: Int): String = "${song.id}_$bucketPx"

    fun getCached(context: Context, song: Song, requestedSizePx: Int): Bitmap? {
        val bucket = normalizeBucket(requestedSizePx)
        val bmp = getCache(context).get(cacheKey(song, bucket))
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    suspend fun loadBitmap(context: Context, song: Song, requestedSizePx: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            loadBitmapBlocking(context, song, requestedSizePx)
        }

    fun loadBitmapBlocking(context: Context, song: Song, requestedSizePx: Int): Bitmap? {
        val appContext = context.applicationContext
        val bucket = normalizeBucket(requestedSizePx)
        val key = cacheKey(song, bucket)
        val cache = getCache(appContext)
        cache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        val decoded = decodeArtworkSafely(appContext, song, bucket) ?: return null
        cache.put(key, decoded)
        return decoded
    }

    private fun decodeArtworkSafely(context: Context, song: Song, targetPx: Int): Bitmap? {
        // 1. Android 10+ native thumbnail loader (Scoped Storage safe & fast)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && song.contentUri != null) {
            try {
                val thumb = context.contentResolver.loadThumbnail(
                    Uri.parse(song.contentUri),
                    Size(targetPx, targetPx),
                    null
                )
                return ensureRgb565IfOpaque(thumb)
            } catch (_: Exception) {
                // Fall through to albumart URI / embedded picture
            }
        }

        // 2. MediaStore albumart content URI fallback
        if (song.albumId != null && song.albumId > 0L) {
            try {
                val artUri = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"),
                    song.albumId
                )
                val decoded = decodeFromUri(context, artUri, targetPx)
                if (decoded != null) return decoded
            } catch (_: Exception) {
                // Fall through to MediaMetadataRetriever
            }
        }

        // 3. Direct embedded cover art from audio tags (works for untagged/SD files too)
        if (song.contentUri != null || song.path != null) {
            val retriever = MediaMetadataRetriever()
            try {
                if (song.contentUri != null) {
                    retriever.setDataSource(context, Uri.parse(song.contentUri))
                } else if (song.path != null) {
                    retriever.setDataSource(song.path)
                }
                val bytes = retriever.embeddedPicture
                if (bytes != null && bytes.isNotEmpty()) {
                    return decodeSampledBytes(bytes, targetPx)
                }
            } catch (_: Exception) {
                return null
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {}
            }
        }

        return null
    }

    private fun decodeFromUri(context: Context, uri: Uri, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
    }

    private fun decodeSampledBytes(bytes: ByteArray, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun ensureRgb565IfOpaque(bitmap: Bitmap): Bitmap {
        if (bitmap.config == Bitmap.Config.RGB_565 || bitmap.hasAlpha()) return bitmap
        return try {
            val converted = bitmap.copy(Bitmap.Config.RGB_565, false)
            if (converted != null) {
                if (converted !== bitmap && !bitmap.isRecycled) bitmap.recycle()
                converted
            } else {
                bitmap
            }
        } catch (_: Exception) {
            bitmap
        }
    }

    internal fun calculateInSampleSize(width: Int, height: Int, targetPx: Int): Int {
        var inSampleSize = 1
        if (height > targetPx || width > targetPx) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= targetPx && (halfWidth / inSampleSize) >= targetPx) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    fun getCachedAccentInt(prefs: SharedPreferences, songId: String): Int? {
        val key = "$ACCENT_PREF_PREFIX$songId"
        return if (prefs.contains(key)) prefs.getInt(key, 0).takeIf { it != 0 } else null
    }

    fun hasCheckedAccent(prefs: SharedPreferences, songId: String): Boolean {
        return prefs.contains("$ACCENT_PREF_PREFIX$songId")
    }

    suspend fun extractAndCacheAccent(
        context: Context,
        prefs: SharedPreferences,
        song: Song
    ): Int? = withContext(Dispatchers.IO) {
        val key = "$ACCENT_PREF_PREFIX${song.id}"
        if (prefs.contains(key)) {
            return@withContext prefs.getInt(key, 0).takeIf { it != 0 }
        }
        val bmp = loadBitmapBlocking(context, song, BUCKET_THUMB_PX)
        val accent = if (bmp != null) extractAccentColor(bmp) else null
        // Store 0 sentinel when no artwork exists so repeat scans skip slow SD card I/O
        prefs.edit().putInt(key, accent ?: 0).apply()
        accent
    }

    /**
     * Samples pixels directly with zero extra bitmap allocations, preferring vibrant,
     * well-balanced hues suitable for UI capsules and ambient gradients.
     */
    internal fun extractAccentColor(bitmap: Bitmap): Int? {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
        val stepX = (bitmap.width / 16).coerceAtLeast(1)
        val stepY = (bitmap.height / 16).coerceAtLeast(1)
        val hsv = FloatArray(3)

        var bestScore = -1f
        var bestColor: Int? = null
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0

        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val r = AndroidColor.red(pixel)
                val g = AndroidColor.green(pixel)
                val b = AndroidColor.blue(pixel)
                sumR += r
                sumG += g
                sumB += b
                count++

                AndroidColor.RGBToHSV(r, g, b, hsv)
                val sat = hsv[1]
                val value = hsv[2]
                // Prefer colorful, readable midtones over washed-out whites or crushed blacks
                if (value in 0.22f..0.92f && sat >= 0.22f) {
                    val valueBalance = 1f - kotlin.math.abs(value - 0.62f)
                    val score = (sat * 1.4f) + valueBalance
                    if (score > bestScore) {
                        bestScore = score
                        bestColor = AndroidColor.rgb(r, g, b)
                    }
                }
                x += stepX
            }
            y += stepY
        }

        if (bestColor != null) return bestColor
        if (count == 0) return null
        return AndroidColor.rgb(
            (sumR / count).toInt().coerceIn(0, 255),
            (sumG / count).toInt().coerceIn(0, 255),
            (sumB / count).toInt().coerceIn(0, 255)
        )
    }

    fun clearMemory() {
        memoryCache?.evictAll()
    }
}
