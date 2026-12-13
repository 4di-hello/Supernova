package com.supernova.launcher.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory

// Pictures that came from outside the launcher's own drawing: an icon
// stored on an item (which a backup file can carry), another launcher's
// icon from its backup, an app's drawable. Each is read at no more than an
// icon needs. A few kilobytes of PNG can claim a picture of a gigabyte, and
// decoded whole that ran the launcher out of memory each time it started.
object OutsidePictures {

    // A stored icon's bytes, and as base64: about twice what
    // GalleryIconCodec writes.
    private const val MAX_BYTES = 512 * 1024
    const val MAX_BASE64_CHARS = MAX_BYTES * 4 / 3 + 4

    // Picture bytes as a bitmap sampled down to icon size, its header read
    // first. Null for what isn't a picture or is too big to be an icon.
    fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (bytes.isNotEmpty() && bytes.size <= MAX_BYTES) {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        }
        val sample = sampleSize(bounds.outWidth, bounds.outHeight) ?: return null
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    // The power-of-two step a picture of this size is decoded at: its short
    // side kept at icon size or above, its pixels within MAX_DECODED_PIXELS.
    // Null when it isn't one (BitmapFactory leaves -1 or 0) or claims to be
    // bigger than any icon's source.
    internal fun sampleSize(width: Int, height: Int): Int? {
        val pixels = width.toLong() * height
        if (width <= 0 || height <= 0 || pixels > MAX_SOURCE_PIXELS) return null
        var sample = 1
        while (minOf(width, height) / (sample * 2) >= GalleryIconCodec.ICON_SIZE) sample *= 2
        while ((width.toLong() / sample) * (height / sample) > MAX_DECODED_PIXELS) sample *= 2
        return sample
    }

    // A drawable's size to draw it at: its own, scaled down so its long side
    // is no more than MAX_DRAWN_SIDE; icon size when it has none. An app's
    // drawable can claim any size.
    internal fun drawnSize(intrinsicWidth: Int, intrinsicHeight: Int): Pair<Int, Int> {
        val w = intrinsicWidth.takeIf { it > 0 } ?: GalleryIconCodec.ICON_SIZE
        val h = intrinsicHeight.takeIf { it > 0 } ?: GalleryIconCodec.ICON_SIZE
        val long = maxOf(w, h)
        if (long <= MAX_DRAWN_SIDE) return w to h
        return maxOf(1, (w.toLong() * MAX_DRAWN_SIDE / long).toInt()) to
            maxOf(1, (h.toLong() * MAX_DRAWN_SIDE / long).toInt())
    }

    // A source bigger than 8192 x 8192 is no icon; a decoded one stays
    // within 4 MB (1024 x 1024 at 4 bytes each).
    private const val MAX_SOURCE_PIXELS = 8192L * 8192L
    private const val MAX_DECODED_PIXELS = 1024L * 1024L
    private const val MAX_DRAWN_SIDE = GalleryIconCodec.ICON_SIZE * 4
}
