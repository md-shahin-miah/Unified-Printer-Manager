package com.valt.upm.printer.data.encoder

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

/**
 * Converts ARGB bitmaps to 1-bit raster format suitable for ESC/POS `GS v 0`
 * and similar raster commands.
 *
 * CPU-bound — callers should invoke from `Dispatchers.Default`.
 */
internal object BitmapRasterizer {

    data class Raster(
        val bytes: ByteArray,
        val widthBytes: Int,
        val heightDots: Int
    ) {
        val widthDots: Int get() = widthBytes * 8

        override fun equals(other: Any?): Boolean = this === other || (
            other is Raster &&
                widthBytes == other.widthBytes &&
                heightDots == other.heightDots &&
                bytes.contentEquals(other.bytes)
            )

        override fun hashCode(): Int {
            var r = bytes.contentHashCode()
            r = 31 * r + widthBytes
            r = 31 * r + heightDots
            return r
        }
    }

    /**
     * @param targetWidthDots desired raster width in printer dots. The source bitmap is scaled
     *                        proportionally before thresholding.
     * @param dither          Floyd–Steinberg dithering; without it, photos turn into harsh blobs.
     */
    fun rasterize(source: Bitmap, targetWidthDots: Int, dither: Boolean): Raster {
        val scaled = scaleToWidth(source, targetWidthDots)
        val w = scaled.width
        val h = scaled.height
        val gray = toGrayscale(scaled)
        val mono = if (dither) ditherFloydSteinberg(gray, w, h) else threshold(gray)
        return packRows(mono, w, h)
    }

    /** Render a text snippet to a bitmap when an on-printer font is unreliable. */
    fun textToBitmap(text: String, widthDots: Int, textSizePx: Float = 24f): Bitmap {
        val paint = Paint().apply {
            isAntiAlias = true
            color = Color.BLACK
            textSize = textSizePx
        }
        val lines = text.split('\n')
        val fm = paint.fontMetrics
        val lineHeight = (fm.descent - fm.ascent + fm.leading)
        val height = (lineHeight * lines.size).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(widthDots, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp).apply { drawColor(Color.WHITE) }
        var y = -fm.ascent
        for (line in lines) {
            canvas.drawText(line, 0f, y, paint)
            y += lineHeight
        }
        return bmp
    }

    private fun scaleToWidth(source: Bitmap, widthDots: Int): Bitmap {
        if (source.width == widthDots) return source
        val ratio = widthDots.toFloat() / source.width.toFloat()
        val targetHeight = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, widthDots, targetHeight, true)
    }

    private fun toGrayscale(bitmap: Bitmap): IntArray {
        val w = bitmap.width
        val h = bitmap.height
        val argb = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        val gray = IntArray(w * h)
        for (i in argb.indices) {
            val c = argb[i]
            val a = (c ushr 24) and 0xFF
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            gray[i] = if (a < 128) 255 else ((r * 299 + g * 587 + b * 114) / 1000)
        }
        return gray
    }

    private fun ditherFloydSteinberg(gray: IntArray, width: Int, height: Int): BooleanArray {
        val buf = gray.copyOf()
        val out = BooleanArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val idx = y * width + x
                val old = buf[idx].coerceIn(0, 255)
                val newPx = if (old < 128) 0 else 255
                out[idx] = newPx == 0
                val err = old - newPx
                if (x + 1 < width) buf[idx + 1] += err * 7 / 16
                if (y + 1 < height) {
                    if (x > 0) buf[idx + width - 1] += err * 3 / 16
                    buf[idx + width] += err * 5 / 16
                    if (x + 1 < width) buf[idx + width + 1] += err * 1 / 16
                }
            }
        }
        return out
    }

    private fun threshold(gray: IntArray): BooleanArray {
        val out = BooleanArray(gray.size)
        for (i in gray.indices) out[i] = gray[i] < 128
        return out
    }

    private fun packRows(mono: BooleanArray, width: Int, height: Int): Raster {
        val widthBytes = (width + 7) / 8
        val bytes = ByteArray(widthBytes * height)
        for (y in 0 until height) {
            for (xByte in 0 until widthBytes) {
                var b = 0
                for (bit in 0 until 8) {
                    val x = xByte * 8 + bit
                    if (x < width && mono[y * width + x]) {
                        b = b or (0x80 ushr bit)
                    }
                }
                bytes[y * widthBytes + xByte] = b.toByte()
            }
        }
        return Raster(bytes, widthBytes, height)
    }
}
