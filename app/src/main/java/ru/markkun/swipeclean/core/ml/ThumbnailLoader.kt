package ru.markkun.swipeclean.core.ml

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Size
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ThumbnailLoader {

    suspend fun loadThumbnail(
        contentResolver: ContentResolver,
        uri: Uri,
        maxDimensionPx: Int = 512,
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (maxDimensionPx <= 0) return@withContext null

        val primary = tryLoadViaContentResolver(contentResolver, uri, maxDimensionPx)
        if (primary != null) {
            return@withContext primary
        }

        tryLoadDownsampledStream(contentResolver, uri, maxDimensionPx)
    }

    private fun tryLoadViaContentResolver(
        contentResolver: ContentResolver,
        uri: Uri,
        maxDimensionPx: Int,
    ): Bitmap? {
        return try {
            val bitmap = contentResolver.loadThumbnail(
                uri,
                Size(maxDimensionPx, maxDimensionPx),
                null,
            )
            ensureArgb8888(bitmap)
        } catch (e: CancellationException) {
            throw e
        } catch (_: SecurityException) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun tryLoadDownsampledStream(
        contentResolver: ContentResolver,
        uri: Uri,
        maxDimensionPx: Int,
    ): Bitmap? {
        return try {
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            val boundsOpened = contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
                true
            } ?: false

            if (!boundsOpened || boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                return null
            }

            val sampleSize = calculateInSampleSize(
                width = boundsOptions.outWidth,
                height = boundsOptions.outHeight,
                maxDimensionPx = maxDimensionPx,
            )

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val decoded = contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            ensureArgb8888(decoded)
        } catch (e: CancellationException) {
            throw e
        } catch (_: SecurityException) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    internal fun calculateInSampleSize(
        width: Int,
        height: Int,
        maxDimensionPx: Int,
    ): Int {
        if (width <= 0 || height <= 0 || maxDimensionPx <= 0) return 1
        var sampleSize = 1
        while (maxOf(width / sampleSize, height / sampleSize) > maxDimensionPx) {
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun ensureArgb8888(bitmap: Bitmap): Bitmap? {
        if (bitmap.isRecycled) return null
        if (bitmap.config == Bitmap.Config.ARGB_8888) return bitmap

        val copy = try {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        }
        if (!bitmap.isRecycled) {
            bitmap.recycle()
        }
        return copy
    }
}
