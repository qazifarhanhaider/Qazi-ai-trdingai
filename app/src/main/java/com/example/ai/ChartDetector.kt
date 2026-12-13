package com.example.ai

import android.graphics.Bitmap

object ChartDetector {
    private const val SCAN_WIDTH = 480

    fun inspectBitmap(bitmap: Bitmap): ChartDetectionReport {
        val ratio = SCAN_WIDTH.toFloat() / bitmap.width.coerceAtLeast(1).toFloat()
        val targetW = SCAN_WIDTH
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(120)

        val working = if (bitmap.width == targetW && bitmap.height == targetH &&
            bitmap.config == Bitmap.Config.ARGB_8888
        ) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true).let { scaled ->
                if (scaled.config == Bitmap.Config.ARGB_8888) scaled
                else scaled.copy(Bitmap.Config.ARGB_8888, false).also {
                    if (scaled !== bitmap) scaled.recycle()
                }
            }
        }

        return try {
            val pixels = IntArray(targetW * targetH)
            working.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
            ChartDetectorCore.inspectPixels(pixels, targetW, targetH)
        } finally {
            if (working !== bitmap && !working.isRecycled) {
                working.recycle()
            }
        }
    }
}
