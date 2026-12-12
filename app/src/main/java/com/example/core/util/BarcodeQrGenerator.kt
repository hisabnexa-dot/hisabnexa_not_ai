package com.example.core.util

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter

object BarcodeQrGenerator {

    fun generateQrBitmap(content: String, sizePx: Int = 400): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val matrix = MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bmp.setPixel(x, y, if (matrix[x, y]) Color.parseColor("#071B4A") else Color.WHITE)
                }
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    fun generateBarcodeBitmap(content: String, widthPx: Int = 600, heightPx: Int = 180): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val matrix = MultiFormatWriter().encode(content, BarcodeFormat.CODE_128, widthPx, heightPx)
            val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.RGB_565)
            for (x in 0 until widthPx) {
                for (y in 0 until heightPx) {
                    bmp.setPixel(x, y, if (matrix[x, y]) Color.parseColor("#071B4A") else Color.WHITE)
                }
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }
}
