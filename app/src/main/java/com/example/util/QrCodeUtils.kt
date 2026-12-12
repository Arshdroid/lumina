package com.example.util

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object QrCodeUtils {

    fun buildEventDeepLink(eventCode: String): String =
        "lumina://event/${eventCode.trim().uppercase()}"

    fun extractEventCode(rawPayload: String): String {
        val trimmed = rawPayload.trim()
        val deepLinkPrefix = "lumina://event/"
        return when {
            trimmed.startsWith(deepLinkPrefix, ignoreCase = true) ->
                trimmed.substringAfter(deepLinkPrefix).substringBefore("?").trim().uppercase()
            trimmed.contains("/event/", ignoreCase = true) ->
                trimmed.substringAfterLast("/event/").substringBefore("?").trim().uppercase()
            else -> trimmed.uppercase()
        }
    }

    fun generateQrBitmap(
        content: String,
        sizePx: Int = 512,
        darkColor: Int = Color.parseColor("#14191F"),
        lightColor: Int = Color.parseColor("#FFFFFF")
    ): Bitmap? {
        return try {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 2
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix[x, y]) darkColor else lightColor
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        } catch (_: Exception) {
            null
        }
    }
}
