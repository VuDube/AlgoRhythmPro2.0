package com.algorhythm.pro.imaging

import android.graphics.ImageFormat

object YuvToRgb {

    fun convert(
        yPlane: ByteArray,
        uPlane: ByteArray,
        vPlane: ByteArray,
        width: Int,
        height: Int,
        yRowStride: Int,
        uvRowStride: Int,
        uvPixelStride: Int
    ): ByteArray {
        val argb = ByteArray(width * height * 3)
        var outputOffset = 0
        for (row in 0 until height) {
            for (col in 0 until width) {
                val yIndex = row * yRowStride + col
                val y = (yPlane[yIndex].toInt() and 0xFF) - 16
                val uvRow = row / 2
                val uvCol = col / 2
                val uIndex = uvRow * uvRowStride + uvCol * uvPixelStride
                val u = (uPlane[uIndex].toInt() and 0xFF) - 128
                val v = (vPlane[uIndex].toInt() and 0xFF) - 128

                var r = (1192 * y + 1634 * v) shr 10
                var g = (1192 * y - 833 * v - 400 * u) shr 10
                var b = (1192 * y + 2066 * u) shr 10

                r = if (r < 0) 0 else if (r > 255) 255 else r
                g = if (g < 0) 0 else if (g > 255) 255 else g
                b = if (b < 0) 0 else if (b > 255) 255 else b

                argb[outputOffset++] = r.toByte()
                argb[outputOffset++] = g.toByte()
                argb[outputOffset++] = b.toByte()
            }
        }
        return argb
    }

    fun isSupportedFormat(format: Int): Boolean = format == ImageFormat.YUV_420_888
}
