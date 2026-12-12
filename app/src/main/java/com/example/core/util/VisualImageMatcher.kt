package com.example.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.core.model.ProductDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

data class VisualMatchResult(
    val product: ProductDto,
    val scorePercent: Int
)

object VisualImageMatcher {
    private data class ImageSignature(
        val dHashBits: Long,
        val rgbGrid: FloatArray // 4x4x3 = 48 normalized RGB values
    )

    private val urlSignatureCache = ConcurrentHashMap<String, ImageSignature>()

    private fun computeSignature(bitmap: Bitmap): ImageSignature {
        // 1. 9x8 grayscale for 64-bit dHash
        val smallGray = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val left = luminance(smallGray.getPixel(x, y))
                val right = luminance(smallGray.getPixel(x + 1, y))
                if (left > right) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        if (smallGray != bitmap) smallGray.recycle()

        // 2. 4x4 normalized RGB grid
        val smallColor = Bitmap.createScaledBitmap(bitmap, 4, 4, true)
        val grid = FloatArray(48)
        var idx = 0
        for (y in 0 until 4) {
            for (x in 0 until 4) {
                val px = smallColor.getPixel(x, y)
                grid[idx++] = ((px shr 16) and 0xFF) / 255f
                grid[idx++] = ((px shr 8) and 0xFF) / 255f
                grid[idx++] = (px and 0xFF) / 255f
            }
        }
        if (smallColor != bitmap) smallColor.recycle()
        return ImageSignature(dHashBits = hash, rgbGrid = grid)
    }

    private fun luminance(pixel: Int): Int {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }

    private fun similarityScore(a: ImageSignature, b: ImageSignature): Double {
        val hamming = java.lang.Long.bitCount(a.dHashBits xor b.dHashBits)
        val structSim = 1.0 - (hamming / 64.0)

        var colorDiffSum = 0.0
        for (i in a.rgbGrid.indices) {
            colorDiffSum += abs(a.rgbGrid[i] - b.rgbGrid[i])
        }
        val colorSim = 1.0 - (colorDiffSum / a.rgbGrid.size.toDouble())
        return (structSim * 0.55) + (colorSim * 0.45)
    }

    fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull()
    }

    private fun loadRemoteSignature(imageUrl: String): ImageSignature? {
        urlSignatureCache[imageUrl]?.let { return it }
        return runCatching {
            val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                doInput = true
                connect()
            }
            conn.inputStream.use { input ->
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                val bmp = BitmapFactory.decodeStream(input, null, opts) ?: return@runCatching null
                val sig = computeSignature(bmp)
                bmp.recycle()
                urlSignatureCache[imageUrl] = sig
                sig
            }
        }.getOrNull()
    }

    suspend fun findMatchingProducts(
        queryBitmap: Bitmap,
        products: List<ProductDto>
    ): List<VisualMatchResult> = withContext(Dispatchers.IO) {
        val querySig = computeSignature(queryBitmap)
        val withPhotos = products.filter { !it.imageUrl.isNullOrBlank() }
        if (withPhotos.isEmpty()) return@withContext emptyList()

        withPhotos.mapNotNull { prod ->
            val url = prod.imageUrl ?: return@mapNotNull null
            val targetSig = loadRemoteSignature(url) ?: return@mapNotNull null
            val sim = similarityScore(querySig, targetSig)
            val pct = (sim * 100.0).toInt().coerceIn(0, 100)
            VisualMatchResult(product = prod, scorePercent = pct)
        }
            .filter { it.scorePercent >= 48 }
            .sortedByDescending { it.scorePercent }
            .take(8)
    }
}
