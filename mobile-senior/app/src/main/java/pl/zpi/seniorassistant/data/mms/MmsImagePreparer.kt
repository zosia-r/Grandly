package pl.zpi.seniorassistant.data.mms

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream

class MmsImagePreparer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun prepare(uri: Uri, maxBytes: Int = MAX_BYTES): ByteArray? =
        withContext(Dispatchers.IO) {
            val bitmap = try {
                decode(uri)
            } catch (e: Exception) {
                null
            } ?: return@withContext null
            try {
                compress(bitmap, maxBytes)
            } finally {
                bitmap.recycle()
            }
        }

    private fun decode(uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
        }

        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null
        return scaleTo(decoded, MAX_SIDE_PX)
    }

    private fun sampleSize(width: Int, height: Int): Int {
        var sample = 1
        while (max(width, height) / (sample * 2) >= MAX_SIDE_PX) sample *= 2
        return sample
    }

    private fun scaleTo(bitmap: Bitmap, side: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= side) return bitmap

        val ratio = side.toFloat() / longest
        val scaled =
            bitmap.scale((bitmap.width * ratio).roundToInt(), (bitmap.height * ratio).roundToInt())
        if (scaled != bitmap) bitmap.recycle()
        return scaled
    }

    private fun compress(bitmap: Bitmap, maxBytes: Int): ByteArray? {
        var side = max(bitmap.width, bitmap.height)
        while (true) {
            val candidate = if (side < max(bitmap.width, bitmap.height)) {
                val ratio = side.toFloat() / max(bitmap.width, bitmap.height)
                bitmap.scale((bitmap.width * ratio).roundToInt(), (bitmap.height * ratio).roundToInt())
            } else {
                bitmap
            }
            try {
                var quality = START_QUALITY
                while (quality >= MIN_QUALITY) {
                    val output = ByteArrayOutputStream()
                    candidate.compress(Bitmap.CompressFormat.JPEG, quality, output)
                    if (output.size() <= maxBytes) return output.toByteArray()
                    quality -= QUALITY_STEP
                }
            } finally {
                if (candidate !== bitmap) candidate.recycle()
            }
            if (side <= MIN_SIDE_PX) return null
            side = max(MIN_SIDE_PX, (side * SIDE_STEP).roundToInt())
        }
    }

    private companion object {
        const val MAX_SIDE_PX = 1024
        const val MIN_SIDE_PX = 320
        const val SIDE_STEP = 0.75f
        const val MAX_BYTES = 300 * 1024
        const val START_QUALITY = 85
        const val MIN_QUALITY = 40
        const val QUALITY_STEP = 10
    }
}
