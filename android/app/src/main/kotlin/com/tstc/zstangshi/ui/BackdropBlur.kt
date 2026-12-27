package com.tstc.zstangshi.ui

import android.graphics.Bitmap

/** 用于弹层快照和无 RenderEffect 的底栏。只处理降采样后的区域，滚动时复用缓冲。 */
internal class BackdropBlur {
    private var pixels = IntArray(0)
    private var scratch = IntArray(0)

    fun apply(bitmap: Bitmap, radius: Int) {
        val w = bitmap.width
        val h = bitmap.height
        if (pixels.size != w * h) {
            pixels = IntArray(w * h)
            scratch = IntArray(w * h)
        }
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        repeat(2) {
            blurAndTranspose(pixels, scratch, w, h, radius)
            blurAndTranspose(scratch, pixels, h, w, radius)
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    // 横向滑窗，写入时转置，下一遍就能用相同的窗口处理纵向。边缘复制最近的像素。
    private fun blurAndTranspose(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val size = radius * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val c = src[row + i.coerceIn(0, w - 1)]
                a += c ushr 24
                r += (c ushr 16) and 255
                g += (c ushr 8) and 255
                b += c and 255
            }
            for (x in 0 until w) {
                dst[x * h + y] = ((a / size) shl 24) or ((r / size) shl 16) or
                    ((g / size) shl 8) or (b / size)
                val old = src[row + (x - radius).coerceAtLeast(0)]
                val next = src[row + (x + radius + 1).coerceAtMost(w - 1)]
                a += (next ushr 24) - (old ushr 24)
                r += ((next ushr 16) and 255) - ((old ushr 16) and 255)
                g += ((next ushr 8) and 255) - ((old ushr 8) and 255)
                b += (next and 255) - (old and 255)
            }
        }
    }
}
