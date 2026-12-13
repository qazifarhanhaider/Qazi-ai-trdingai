package com.example.ai

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class ChartClarity {
    CLEAR_CHART,
    BLURRY_OR_INCOMPLETE,
    NO_CHART,
    BLANK_OR_SECURE
}

data class DetectedCandle(
    val centerX: Float,
    val centerY: Float,
    val minY: Int,
    val maxY: Int,
    val widthPx: Int,
    val heightPx: Int,
    val isBullish: Boolean,
    val hasWickEvidence: Boolean
)

data class ChartDetectionReport(
    val clarity: ChartClarity,
    val realChartDetected: Boolean,
    val backgroundUniformity: Float,
    val edgeSharpness: Float,
    val candles: List<DetectedCandle>,
    val bullishCount: Int,
    val bearishCount: Int,
    val wickCount: Int,
    val horizontalSpreadRatio: Float,
    val verticalStaggerStdDev: Float,
    val slopeRatio: Float,
    val higherHighs: Int,
    val higherLows: Int,
    val lowerHighs: Int,
    val lowerLows: Int,
    val recentBullRatio: Float,
    val avgCandleSpanRatio: Float
)

/**
 * Pure Kotlin 2D candlestick morphology & chart-canvas detector.
 * Operates on scaled ARGB pixel buffers so it can run identically in production and JVM tests.
 */
object ChartDetectorCore {

    fun inspectPixels(
        argbPixels: IntArray,
        width: Int,
        height: Int
    ): ChartDetectionReport {
        if (width < 64 || height < 64 || argbPixels.size < width * height) {
            return emptyReport(ChartClarity.BLANK_OR_SECURE)
        }

        // 1. Detect blank, uniform, or Android FLAG_SECURE black screen.
        if (isBlankOrUniform(argbPixels, width, height)) {
            return emptyReport(ChartClarity.BLANK_OR_SECURE)
        }

        val leftX = (width * 0.05f).toInt().coerceAtLeast(1)
        val rightX = (width * 0.86f).toInt().coerceAtMost(width - 2)
        val topY = (height * 0.11f).toInt().coerceAtLeast(1)
        val bottomY = (height * 0.80f).toInt().coerceAtMost(height - 2)
        val plotW = (rightX - leftX).coerceAtLeast(1)
        val plotH = (bottomY - topY).coerceAtLeast(1)

        // 2. Dominant plot background color + uniformity.
        val (bgR, bgG, bgB, bgUniformity) = estimatePlotBackground(
            argbPixels, width, leftX, rightX, topY, bottomY
        )

        // 3. Connected-component scan of narrow vertical bullish/bearish candlestick structures.
        val maskW = plotW
        val maskH = plotH
        val pixelClass = ByteArray(maskW * maskH) // 0=bg/other, 1=bullish, 2=bearish

        for (dy in 0 until maskH) {
            val sy = topY + dy
            val rowOffset = sy * width
            val maskRow = dy * maskW
            for (dx in 0 until maskW) {
                val sx = leftX + dx
                val px = argbPixels[rowOffset + sx]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF

                val distToBg = abs(r - bgR) + abs(g - bgG) + abs(b - bgB)
                if (distToBg < 36) continue

                val isBullish = g >= 72 && (g - r) >= 22 && (g - b) >= 10
                val isBearish = r >= 78 && (r - g) >= 22 && (r - b) >= 12
                if (isBullish) {
                    pixelClass[maskRow + dx] = 1
                } else if (isBearish) {
                    pixelClass[maskRow + dx] = 2
                }
            }
        }

        val visited = BooleanArray(maskW * maskH)
        val queueX = IntArray(maskW * maskH)
        val queueY = IntArray(maskW * maskH)
        val rawCandles = mutableListOf<DetectedCandle>()

        for (y in 0 until maskH) {
            for (x in 0 until maskW) {
                val startIdx = y * maskW + x
                val cls = pixelClass[startIdx]
                if (cls == 0.toByte() || visited[startIdx]) continue

                var head = 0
                var tail = 0
                queueX[tail] = x
                queueY[tail] = y
                tail++
                visited[startIdx] = true

                var minX = x
                var maxX = x
                var minY = y
                var maxY = y
                var count = 0

                while (head < tail) {
                    val cx = queueX[head]
                    val cy = queueY[head]
                    head++
                    count++

                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy

                    // 4-connected neighbors of same candle polarity
                    if (cx > 0) {
                        val ni = cy * maskW + (cx - 1)
                        if (!visited[ni] && pixelClass[ni] == cls) {
                            visited[ni] = true
                            queueX[tail] = cx - 1
                            queueY[tail] = cy
                            tail++
                        }
                    }
                    if (cx + 1 < maskW) {
                        val ni = cy * maskW + (cx + 1)
                        if (!visited[ni] && pixelClass[ni] == cls) {
                            visited[ni] = true
                            queueX[tail] = cx + 1
                            queueY[tail] = cy
                            tail++
                        }
                    }
                    if (cy > 0) {
                        val ni = (cy - 1) * maskW + cx
                        if (!visited[ni] && pixelClass[ni] == cls) {
                            visited[ni] = true
                            queueX[tail] = cx
                            queueY[tail] = cy - 1
                            tail++
                        }
                    }
                    if (cy + 1 < maskH) {
                        val ni = (cy + 1) * maskW + cx
                        if (!visited[ni] && pixelClass[ni] == cls) {
                            visited[ni] = true
                            queueX[tail] = cx
                            queueY[tail] = cy + 1
                            tail++
                        }
                    }
                }

                val compW = maxX - minX + 1
                val compH = maxY - minY + 1
                val boxArea = (compW * compH).coerceAtLeast(1)
                val fillRatio = count.toFloat() / boxArea.toFloat()

                // Reject tiny speckles/text anti-aliasing and massive full-panel boxes
                if (compH < 6 || count < 10) continue
                if (compH > (maskH * 0.70f)) continue

                // Reject wide flat UI buttons, banners, progress bars, and solid cards:
                // Any wide region (> 22px at ~480px width) with flat top/bottom edges is UI, NOT candles.
                if (compW > (width * 0.045f).coerceAtLeast(22f)) {
                    // Check if it's a flat UI button/rectangle vs a jagged cluster of touching candles
                    val topBottomVary = measureVerticalEdgeVariation(
                        pixelClass, maskW, cls, minX, maxX, minY, maxY
                    )
                    if (compW > (width * 0.10f) || (fillRatio > 0.68f && topBottomVary < 3f)) {
                        continue
                    }
                    // If jagged cluster of 2-3 touching candles, split proportionally but cap strictly
                    if (topBottomVary >= 3f && compH >= 8) {
                        val subCount = (compW / 9).coerceIn(2, 4)
                        val stepW = compW.toFloat() / subCount
                        for (s in 0 until subCount) {
                            val sx = minX + stepW * (s + 0.5f)
                            rawCandles.add(
                                DetectedCandle(
                                    centerX = sx,
                                    centerY = (minY + maxY) / 2f,
                                    minY = minY,
                                    maxY = maxY,
                                    widthPx = (compW / subCount).coerceAtLeast(2),
                                    heightPx = compH,
                                    isBullish = cls == 1.toByte(),
                                    hasWickEvidence = fillRatio < 0.75f
                                )
                            )
                        }
                    }
                    continue
                }

                // Single isolated candle shape validation:
                // Must be vertical (taller than wide, or narrow stem with wick/body structure)
                val isVerticalCandle = compH >= (compW * 1.1f) && compW <= (width * 0.042f).coerceAtLeast(18f)
                if (!isVerticalCandle) continue
                if (fillRatio < 0.22f) continue

                // Check for wick evidence: thinner pixel rows (width <= 3px) at top or bottom of component
                val hasWick = hasThinWickCap(pixelClass, maskW, cls, minX, maxX, minY, maxY, compW)

                rawCandles.add(
                    DetectedCandle(
                        centerX = (minX + maxX) / 2f,
                        centerY = (minY + maxY) / 2f,
                        minY = minY,
                        maxY = maxY,
                        widthPx = compW,
                        heightPx = compH,
                        isBullish = cls == 1.toByte(),
                        hasWickEvidence = hasWick || fillRatio < 0.72f
                    )
                )
            }
        }

        // Deduplicate/sort candles left-to-right; merge vertically stacked fragments at the exact same X
        // (e.g., if a candle wick gap split one candle into body + detached wick tip)
        val candles = consolidateCandles(rawCandles).sortedBy { it.centerX }

        val sharpness = computeEdgeSharpness(argbPixels, width, leftX, rightX, topY, bottomY, candles)

        if (candles.isEmpty()) {
            return emptyReport(ChartClarity.NO_CHART, bgUniformity, sharpness)
        }

        val minCX = candles.minOf { it.centerX }
        val maxCX = candles.maxOf { it.centerX }
        val horizontalSpreadRatio = (maxCX - minCX) / maskW.toFloat()

        val meanY = candles.map { it.centerY }.average().toFloat()
        val varianceY = candles.map { (it.centerY - meanY) * (it.centerY - meanY) }.average().toFloat()
        val verticalStaggerStdDev = sqrt(varianceY)

        // Require horizontal spread & vertical price stagger so a vertical icon column or flat tab bar is rejected.
        val hasChartSpatialGeometry =
            bgUniformity >= 0.38f &&
                candles.size >= 6 &&
                horizontalSpreadRatio >= 0.22f &&
                verticalStaggerStdDev >= 4.0f

        val clarity = when {
            !hasChartSpatialGeometry && candles.size in 3..5 && horizontalSpreadRatio >= 0.16f && sharpness < 24f ->
                ChartClarity.BLURRY_OR_INCOMPLETE
            !hasChartSpatialGeometry ->
                ChartClarity.NO_CHART
            sharpness < 24f ->
                ChartClarity.BLURRY_OR_INCOMPLETE
            else ->
                ChartClarity.CLEAR_CHART
        }

        val realChartDetected = clarity == ChartClarity.CLEAR_CHART
        val bullCount = candles.count { it.isBullish }
        val bearCount = candles.count { !it.isBullish }
        val wickCount = candles.count { it.hasWickEvidence }

        // Compute directional progression across early / middle / recent thirds ONLY from verified candles.
        val thirdSize = (candles.size / 3).coerceAtLeast(1)
        val early = candles.take(thirdSize)
        val middle = candles.drop(thirdSize).take(thirdSize).ifEmpty { early }
        val recent = candles.takeLast(thirdSize)

        val earlyCentroid = early.map { it.centerY }.average().toFloat()
        val recentCentroid = recent.map { it.centerY }.average().toFloat()
        val slopeRatio = (earlyCentroid - recentCentroid) / maskH.toFloat()

        val earlyTop = early.minOf { it.minY }
        val midTop = middle.minOf { it.minY }
        val recentTop = recent.minOf { it.minY }

        val earlyBot = early.maxOf { it.maxY }
        val midBot = middle.maxOf { it.maxY }
        val recentBot = recent.maxOf { it.maxY }

        var hh = 0
        var hl = 0
        var lh = 0
        var ll = 0
        if (midTop < earlyTop - 4) hh++ else if (midTop > earlyTop + 4) lh++
        if (recentTop < midTop - 4) hh++ else if (recentTop > midTop + 4) lh++
        if (midBot < earlyBot - 4) hl++ else if (midBot > earlyBot + 4) ll++
        if (recentBot < midBot - 4) hl++ else if (recentBot > midBot + 4) ll++

        val recentSeq = candles.takeLast(minOf(6, candles.size))
        val recentBullRatio = recentSeq.count { it.isBullish }.toFloat() / recentSeq.size.coerceAtLeast(1)
        val avgSpan = candles.map { it.heightPx.toFloat() / maskH.toFloat() }.average().toFloat()

        return ChartDetectionReport(
            clarity = clarity,
            realChartDetected = realChartDetected,
            backgroundUniformity = bgUniformity,
            edgeSharpness = sharpness,
            candles = candles,
            bullishCount = bullCount,
            bearishCount = bearCount,
            wickCount = wickCount,
            horizontalSpreadRatio = horizontalSpreadRatio,
            verticalStaggerStdDev = verticalStaggerStdDev,
            slopeRatio = slopeRatio,
            higherHighs = hh,
            higherLows = hl,
            lowerHighs = lh,
            lowerLows = ll,
            recentBullRatio = recentBullRatio,
            avgCandleSpanRatio = avgSpan
        )
    }

    private fun consolidateCandles(raw: List<DetectedCandle>): List<DetectedCandle> {
        if (raw.size <= 1) return raw
        val sorted = raw.sortedBy { it.centerX }
        val merged = mutableListOf<DetectedCandle>()
        for (c in sorted) {
            val prev = merged.lastOrNull()
            if (prev != null && abs(c.centerX - prev.centerX) <= 3.5f && c.isBullish == prev.isBullish) {
                val minY = minOf(prev.minY, c.minY)
                val maxY = maxOf(prev.maxY, c.maxY)
                merged[merged.lastIndex] = prev.copy(
                    centerX = (prev.centerX + c.centerX) / 2f,
                    centerY = (minY + maxY) / 2f,
                    minY = minY,
                    maxY = maxY,
                    widthPx = maxOf(prev.widthPx, c.widthPx),
                    heightPx = maxY - minY + 1,
                    hasWickEvidence = prev.hasWickEvidence || c.hasWickEvidence
                )
            } else {
                merged.add(c)
            }
        }
        return merged
    }

    private fun hasThinWickCap(
        pixelClass: ByteArray,
        maskW: Int,
        cls: Byte,
        minX: Int,
        maxX: Int,
        minY: Int,
        maxY: Int,
        compW: Int
    ): Boolean {
        if (compW < 4) return true // Narrow enough to be a candle/wick itself
        var thinTopOrBottomRows = 0
        for (y in minY..maxY) {
            var rowWidth = 0
            for (x in minX..maxX) {
                if (pixelClass[y * maskW + x] == cls) rowWidth++
            }
            if (rowWidth in 1..maxOf(2, compW / 2)) {
                thinTopOrBottomRows++
            }
        }
        return thinTopOrBottomRows >= 2
    }

    private fun measureVerticalEdgeVariation(
        pixelClass: ByteArray,
        maskW: Int,
        cls: Byte,
        minX: Int,
        maxX: Int,
        minY: Int,
        maxY: Int
    ): Float {
        val tops = mutableListOf<Int>()
        val bottoms = mutableListOf<Int>()
        for (x in minX..maxX step 2) {
            var colTop = -1
            var colBot = -1
            for (y in minY..maxY) {
                if (pixelClass[y * maskW + x] == cls) {
                    if (colTop == -1) colTop = y
                    colBot = y
                }
            }
            if (colTop != -1) {
                tops.add(colTop)
                bottoms.add(colBot)
            }
        }
        if (tops.size < 2) return 0f
        val topRange = (tops.max() - tops.min()).toFloat()
        val botRange = (bottoms.max() - bottoms.min()).toFloat()
        return maxOf(topRange, botRange)
    }

    private data class BgEstimate(val r: Int, val g: Int, val b: Int, val uniformity: Float)

    private fun estimatePlotBackground(
        pixels: IntArray,
        width: Int,
        leftX: Int,
        rightX: Int,
        topY: Int,
        bottomY: Int
    ): BgEstimate {
        val counts = HashMap<Int, Int>(64)
        var total = 0
        var y = topY
        while (y < bottomY) {
            val row = y * width
            var x = leftX
            while (x < rightX) {
                val px = pixels[row + x]
                val qr = ((px shr 16) and 0xFF) / 24
                val qg = ((px shr 8) and 0xFF) / 24
                val qb = (px and 0xFF) / 24
                val key = (qr shl 10) or (qg shl 5) or qb
                counts[key] = (counts[key] ?: 0) + 1
                total++
                x += 4
            }
            y += 4
        }
        val bestKey = counts.maxByOrNull { it.value }?.key ?: 0
        val bgR = ((bestKey shr 10) and 0x1F) * 24 + 12
        val bgG = ((bestKey shr 5) and 0x1F) * 24 + 12
        val bgB = (bestKey and 0x1F) * 24 + 12

        var matches = 0
        y = topY
        while (y < bottomY) {
            val row = y * width
            var x = leftX
            while (x < rightX) {
                val px = pixels[row + x]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                if (abs(r - bgR) + abs(g - bgG) + abs(b - bgB) <= 42) {
                    matches++
                }
                x += 4
            }
            y += 4
        }
        val uniformity = if (total > 0) matches.toFloat() / total.toFloat() else 0f
        return BgEstimate(bgR, bgG, bgB, uniformity)
    }

    private fun computeEdgeSharpness(
        pixels: IntArray,
        width: Int,
        leftX: Int,
        rightX: Int,
        topY: Int,
        bottomY: Int,
        candles: List<DetectedCandle>
    ): Float {
        if (candles.isNotEmpty()) {
            var candleEdgeSum = 0.0
            var candleSamples = 0
            for (candle in candles) {
                val cx = leftX + candle.centerX.roundToInt()
                val halfSpan = (candle.widthPx / 2) + 3
                val xStart = (cx - halfSpan).coerceAtLeast(leftX)
                val xEnd = (cx + halfSpan).coerceAtMost(rightX - 2)
                val yStart = (topY + candle.minY).coerceAtLeast(topY)
                val yEnd = (topY + candle.maxY).coerceAtMost(bottomY - 1)
                if (xEnd <= xStart || yEnd < yStart) continue

                var maxStepInCandle = 0
                var y = yStart
                while (y <= yEnd) {
                    val row = y * width
                    for (x in xStart until xEnd) {
                        val c1 = pixels[row + x]
                        val c2 = pixels[row + x + 2]
                        val l1 = (((c1 shr 16) and 0xFF) + ((c1 shr 8) and 0xFF) + (c1 and 0xFF)) / 3
                        val l2 = (((c2 shr 16) and 0xFF) + ((c2 shr 8) and 0xFF) + (c2 and 0xFF)) / 3
                        val step = abs(l1 - l2)
                        if (step > maxStepInCandle) {
                            maxStepInCandle = step
                        }
                    }
                    y += 2
                }
                candleEdgeSum += maxStepInCandle
                candleSamples++
            }
            if (candleSamples > 0) {
                return (candleEdgeSum / candleSamples).toFloat()
            }
        }

        var gradSum = 0L
        var samples = 0
        var y = topY + 2
        while (y < bottomY - 2) {
            val row = y * width
            var x = leftX + 2
            while (x < rightX - 2) {
                val c = pixels[row + x]
                val rPx = pixels[row + x + 2]
                val bPx = pixels[(y + 2) * width + x]
                val lumaC = (((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF)) / 3
                val lumaR = (((rPx shr 16) and 0xFF) + ((rPx shr 8) and 0xFF) + (rPx and 0xFF)) / 3
                val lumaB = (((bPx shr 16) and 0xFF) + ((bPx shr 8) and 0xFF) + (bPx and 0xFF)) / 3
                gradSum += abs(lumaC - lumaR) + abs(lumaC - lumaB)
                samples++
                x += 4
            }
            y += 4
        }
        return if (samples > 0) gradSum.toFloat() / samples.toFloat() else 0f
    }

    private fun isBlankOrUniform(pixels: IntArray, width: Int, height: Int): Boolean {
        val centerPx = pixels[(height / 2) * width + (width / 2)]
        val baseR = (centerPx shr 16) and 0xFF
        val baseG = (centerPx shr 8) and 0xFF
        val baseB = centerPx and 0xFF

        var maxDiff = 0
        var brightnessSum = 0L
        var samples = 0
        val stepY = (height / 12).coerceAtLeast(1)
        val stepX = (width / 12).coerceAtLeast(1)
        var y = stepY
        while (y < height - stepY) {
            var x = stepX
            while (x < width - stepX) {
                val p = pixels[y * width + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val diff = maxOf(abs(r - baseR), abs(g - baseG), abs(b - baseB))
                if (diff > maxDiff) maxDiff = diff
                brightnessSum += (r + g + b)
                samples++
                x += stepX
            }
            y += stepY
        }
        val avgChannel = if (samples > 0) brightnessSum / (samples * 3L) else 0L
        return (maxDiff < 8 && avgChannel < 14) || maxDiff < 5
    }

    private fun emptyReport(
        clarity: ChartClarity,
        uniformity: Float = 0f,
        sharpness: Float = 0f
    ) = ChartDetectionReport(
        clarity = clarity,
        realChartDetected = false,
        backgroundUniformity = uniformity,
        edgeSharpness = sharpness,
        candles = emptyList(),
        bullishCount = 0,
        bearishCount = 0,
        wickCount = 0,
        horizontalSpreadRatio = 0f,
        verticalStaggerStdDev = 0f,
        slopeRatio = 0f,
        higherHighs = 0,
        higherLows = 0,
        lowerHighs = 0,
        lowerLows = 0,
        recentBullRatio = 0.5f,
        avgCandleSpanRatio = 0f
    )
}
