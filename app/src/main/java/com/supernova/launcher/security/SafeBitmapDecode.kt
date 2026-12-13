package com.supernova.launcher.security

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.supernova.launcher.runLogged

// Bounded bitmap decoder for untrusted inline icons (JSON backups, SQLite BLOBs,
// external drawables). Rejects oversized payloads and inspects dimensions before
// allocating pixel memory to prevent OOM crashes and persistent boot loops.
object SafeBitmapDecode {

    const val TARGET_ICON_PX = 192
    const val MAX_RAW_BYTES = 256 * 1024
    const val MAX_BASE64_CHARS = 360 * 1024
    const val MAX_DIMENSION = 2048

    fun isWithinByteBudget(size: Int, maxBytes: Int = MAX_RAW_BYTES): Boolean =
        size in 1..maxBytes

    fun isWithinDimensions(width: Int, height: Int, maxDimension: Int = MAX_DIMENSION): Boolean =
        width in 1..maxDimension && height in 1..maxDimension

    // Power-of-two sample factor keeping decoded output near targetPx.
    fun computeSampleSize(width: Int, height: Int, targetPx: Int = TARGET_ICON_PX): Int {
        if (width <= 0 || height <= 0 || targetPx <= 0) return 1
        var sample = 1
        val longEdge = maxOf(width, height)
        while (longEdge / (sample * 2) >= targetPx) {
            sample *= 2
        }
        return sample
    }

    // Caps intrinsic drawable sizes so malicious vector bounds cannot force a huge bitmap.
    fun boundedDrawableSize(
        intrinsicWidth: Int,
        intrinsicHeight: Int,
        fallbackPx: Int = TARGET_ICON_PX,
        maxPx: Int = TARGET_ICON_PX
    ): Pair<Int, Int> {
        val rawW = if (intrinsicWidth > 0) intrinsicWidth else fallbackPx
        val rawH = if (intrinsicHeight > 0) intrinsicHeight else fallbackPx
        val longEdge = maxOf(rawW, rawH)
        if (longEdge <= maxPx) return rawW to rawH
        val scale = maxPx.toFloat() / longEdge.toFloat()
        val w = (rawW * scale).toInt().coerceIn(1, maxPx)
        val h = (rawH * scale).toInt().coerceIn(1, maxPx)
        return w to h
    }

    fun decodeBase64(base64: String, targetPx: Int = TARGET_ICON_PX): Bitmap? {
        if (base64.isEmpty() || base64.length > MAX_BASE64_CHARS) return null
        return runLogged("decode stored picture") {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            decodeBytes(bytes, targetPx)
        }.getOrNull()
    }

    fun decodeBytes(bytes: ByteArray, targetPx: Int = TARGET_ICON_PX): Bitmap? {
        if (!isWithinByteBudget(bytes.size)) return null
        return runLogged("decode bounded bitmap") {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (!isWithinDimensions(bounds.outWidth, bounds.outHeight)) return@runLogged null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()
    }
}
