package com.example

import com.example.ai.AnalysisValidator
import com.example.ai.ChartAnalysisResult
import com.example.ai.ChartClarity
import com.example.ai.ChartDetectionReport
import com.example.ai.ChartDetectorCore
import com.example.ai.OnDeviceChartAnalyzer
import com.example.ai.TrendClassification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class ChartDetectionPipelineTest {

    private fun toScanBuffer(image: BufferedImage, targetW: Int = 480): Pair<IntArray, Int> {
        val targetH = ((image.height.toFloat() / image.width.coerceAtLeast(1)) * targetW)
            .toInt()
            .coerceAtLeast(120)
        val scaled = BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_ARGB)
        val g = scaled.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.drawImage(image, 0, 0, targetW, targetH, null)
        g.dispose()
        val pixels = scaled.getRGB(0, 0, targetW, targetH, null, 0, targetW)
        return pixels to targetH
    }

    private fun validateWithGate(
        report: ChartDetectionReport,
        frameTimestampNs: Long,
        previousTimestampNs: Long,
        isLiveCapture: Boolean = true
    ): ChartAnalysisResult {
        val candidate = if (!report.realChartDetected) {
            AnalysisValidator.buildBlockedResult(
                headline = AnalysisValidator.NO_CHART_HEADLINE,
                message = AnalysisValidator.NO_CHART_MESSAGE,
                engineUsed = "Test CV",
                isDemo = false,
                languageName = "English",
                frameTimestampNs = frameTimestampNs
            )
        } else {
            ChartAnalysisResult(
                trend = OnDeviceChartAnalyzer.classifyTrend(report),
                platform = "Test Platform",
                chartType = "Candlestick",
                visiblePriceLevels = "None",
                candlestickSummary = "${report.candles.size} candles",
                structureAndZones = "Verified",
                indicatorsObserved = "None visible",
                volatilityAndMomentum = "Normal",
                conflictsAndUncertainty = "None",
                compactSummary = "Valid chart",
                realChartDetected = true,
                candleCountDetected = report.candles.size,
                bullishCount = report.bullishCount,
                bearishCount = report.bearishCount,
                frameTimestampNs = frameTimestampNs
            )
        }
        return AnalysisValidator.validateBeforeDisplay(
            candidate = candidate,
            detection = report,
            isLiveCapture = isLiveCapture,
            frameTimestampNs = frameTimestampNs,
            previousFrameTimestampNs = previousTimestampNs
        )
    }

    private fun drawSyntheticDashboard(width: Int = 480, height: Int = 850): BufferedImage {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.color = Color(8, 17, 34)
        g.fillRect(0, 0, width, height)

        // Hero status card with green status chips and icons
        g.color = Color(15, 29, 54)
        g.fillRoundRect(24, 90, width - 48, 170, 24, 24)
        g.color = Color(16, 185, 129)
        g.fillOval(44, 120, 28, 28)
        g.fillRoundRect(44, 195, 140, 32, 16, 16)

        // Wide crimson "Stop Floating Assistant" button
        g.color = Color(239, 68, 68)
        g.fillRoundRect(24, 290, width - 48, 56, 20, 20)

        // Checklist icons on left column (all stacked at nearly same X!)
        for (i in 0 until 6) {
            val y = 390 + i * 54
            g.color = Color(15, 29, 54)
            g.fillRoundRect(24, y, width - 48, 42, 14, 14)
            g.color = Color(34, 197, 94)
            g.fillOval(42, y + 11, 20, 20)
            g.color = Color(148, 163, 184)
            g.fillRect(80, y + 15, 200, 12)
        }
        g.dispose()
        return img
    }

    private fun drawNormalChromeWebsite(width: Int = 480, height: Int = 850): BufferedImage {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.color = Color(248, 250, 252)
        g.fillRect(0, 0, width, height)

        // Browser bar + colored banners + text lines + CTA buttons
        g.color = Color(226, 232, 240)
        g.fillRect(0, 0, width, 68)
        g.color = Color(30, 64, 175)
        g.fillRoundRect(20, 96, width - 40, 130, 16, 16)
        g.color = Color(22, 163, 74)
        g.fillRoundRect(24, 250, 180, 44, 12, 12)
        g.color = Color(220, 38, 38)
        g.fillRoundRect(230, 250, 180, 44, 12, 12)
        g.color = Color(51, 65, 85)
        for (row in 0 until 10) {
            g.fillRect(24, 330 + row * 34, width - 64, 14)
        }
        g.dispose()
        return img
    }

    private fun drawQuotexNonChartMenu(width: Int = 480, height: Int = 850): BufferedImage {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.color = Color(28, 31, 46)
        g.fillRect(0, 0, width, height)

        // Header + Deposit button
        g.color = Color(39, 43, 64)
        g.fillRect(0, 0, width, 72)
        g.color = Color(15, 175, 89)
        g.fillRoundRect(width - 150, 16, 130, 40, 10, 10)

        // Center card saying "Market Closed / Account Settings" without candlesticks
        g.color = Color(36, 40, 58)
        g.fillRoundRect(24, 150, width - 48, 240, 16, 16)
        g.color = Color(148, 163, 184)
        g.fillRect(60, 210, 260, 16)
        g.fillRect(60, 244, 320, 12)
        g.fillRect(60, 274, 290, 12)

        // Quotex UP (Green) and DOWN (Red) action buttons at bottom without chart
        g.color = Color(15, 175, 89)
        g.fillRoundRect(24, 560, 200, 58, 12, 12)
        g.color = Color(239, 68, 68)
        g.fillRoundRect(256, 560, 200, 58, 12, 12)
        g.dispose()
        return img
    }

    private fun drawSyntheticCandlestickChart(bullish: Boolean, width: Int = 480, height: Int = 360): BufferedImage {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.color = Color(14, 21, 37)
        g.fillRect(0, 0, width, height)

        // Subtle grid lines
        g.color = Color(26, 36, 58)
        for (gx in 40 until width step 60) g.drawLine(gx, 20, gx, height - 20)
        for (gy in 40 until height step 50) g.drawLine(20, gy, width - 20, gy)

        val green = Color(16, 185, 129)
        val red = Color(239, 68, 68)
        val candleCount = 16
        val startX = 48
        val stepX = 20

        for (i in 0 until candleCount) {
            val isBull = if (bullish) (i % 4 != 2) else (i % 4 == 2)
            val progress = i.toFloat() / (candleCount - 1)
            val centerY = if (bullish) {
                (260 - progress * 155 + (if (i % 2 == 0) 6 else -6)).toInt()
            } else {
                (90 + progress * 155 + (if (i % 2 == 0) -6 else 6)).toInt()
            }
            val bodyH = 22 + (i % 3) * 6
            val wickTop = centerY - bodyH / 2 - 12
            val wickBot = centerY + bodyH / 2 + 12
            val cx = startX + i * stepX
            val color = if (isBull) green else red
            g.color = color
            g.stroke = BasicStroke(2f)
            g.drawLine(cx, wickTop, cx, wickBot)
            g.fillRect(cx - 4, centerY - bodyH / 2, 9, bodyH)
        }
        g.dispose()
        return img
    }

    private fun boxBlur(source: BufferedImage, radius: Int): BufferedImage {
        val w = source.width
        val h = source.height
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var r = 0
                var g = 0
                var b = 0
                var count = 0
                for (dy in -radius..radius) {
                    val ny = (y + dy).coerceIn(0, h - 1)
                    for (dx in -radius..radius) {
                        val nx = (x + dx).coerceIn(0, w - 1)
                        val px = source.getRGB(nx, ny)
                        r += (px shr 16) and 0xFF
                        g += (px shr 8) and 0xFF
                        b += px and 0xFF
                        count++
                    }
                }
                val argb = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
                out.setRGB(x, y, argb)
            }
        }
        return out
    }

    @Test
    fun test1_ownAppDashboard_neverProducesChartSignal() {
        val (pixels, h) = toScanBuffer(drawSyntheticDashboard())
        val report = ChartDetectorCore.inspectPixels(pixels, 480, h)
        assertFalse("Own dashboard must not be detected as a chart", report.realChartDetected)

        val result = validateWithGate(report, frameTimestampNs = 1000L, previousTimestampNs = 0L)
        assertEquals(TrendClassification.INSUFFICIENT_DATA, result.trend)
        assertEquals(AnalysisValidator.NO_CHART_HEADLINE, result.statusHeadline)
        assertEquals(AnalysisValidator.NO_CHART_MESSAGE, result.compactSummary)
    }

    @Test
    fun test2_normalChromeWebsite_neverProducesChartSignal() {
        val (pixels, h) = toScanBuffer(drawNormalChromeWebsite())
        val report = ChartDetectorCore.inspectPixels(pixels, 480, h)
        assertFalse("Normal Chrome website must not be detected as a chart", report.realChartDetected)

        val result = validateWithGate(report, frameTimestampNs = 2000L, previousTimestampNs = 1000L)
        assertEquals(TrendClassification.INSUFFICIENT_DATA, result.trend)
        assertEquals(AnalysisValidator.NO_CHART_HEADLINE, result.statusHeadline)
        assertEquals(0, result.candleCountDetected)
    }

    @Test
    fun test3_quotexLobbyWithoutChart_neverProducesChartSignal() {
        val (pixels, h) = toScanBuffer(drawQuotexNonChartMenu())
        val report = ChartDetectorCore.inspectPixels(pixels, 480, h)
        assertFalse("Quotex non-chart screen with green/red buttons must be rejected", report.realChartDetected)

        val result = validateWithGate(report, frameTimestampNs = 3000L, previousTimestampNs = 2000L)
        assertEquals(TrendClassification.INSUFFICIENT_DATA, result.trend)
        assertEquals(AnalysisValidator.NO_CHART_HEADLINE, result.statusHeadline)
        assertEquals(AnalysisValidator.NO_CHART_MESSAGE, result.compactSummary)
    }

    @Test
    fun test4_realTradingCharts_detectAccurateCandlesAndDirection() {
        // Synthetic clean bullish and bearish charts
        val (bullPx, bullH) = toScanBuffer(drawSyntheticCandlestickChart(bullish = true))
        val bullReport = ChartDetectorCore.inspectPixels(bullPx, 480, bullH)
        assertTrue(
            "Bullish chart must be detected (clarity=${bullReport.clarity}, candles=${bullReport.candles.size}, bg=${bullReport.backgroundUniformity}, spread=${bullReport.horizontalSpreadRatio})",
            bullReport.realChartDetected
        )
        assertEquals(TrendClassification.UPWARD_TREND, OnDeviceChartAnalyzer.classifyTrend(bullReport))

        val (bearPx, bearH) = toScanBuffer(drawSyntheticCandlestickChart(bullish = false))
        val bearReport = ChartDetectorCore.inspectPixels(bearPx, 480, bearH)
        assertTrue("Bearish chart must be detected", bearReport.realChartDetected)
        assertEquals(TrendClassification.DOWNWARD_TREND, OnDeviceChartAnalyzer.classifyTrend(bearReport))

        // Bundled generated chart JPEGs on disk
        val drawableDir = listOf(
            File("src/main/res/drawable"),
            File("app/src/main/res/drawable")
        ).firstOrNull { it.exists() } ?: error("Drawable directory not found")

        val bullishImg = ImageIO.read(File(drawableDir, "img_demo_chart_bullish_1797160431793.jpg"))
        val (realBullPx, realBullH) = toScanBuffer(bullishImg)
        val realBullReport = ChartDetectorCore.inspectPixels(realBullPx, 480, realBullH)
        assertTrue(
            "Real bullish drawable must be detected (clarity=${realBullReport.clarity}, candles=${realBullReport.candles.size}, spread=${realBullReport.horizontalSpreadRatio}, bg=${realBullReport.backgroundUniformity}, sharp=${realBullReport.edgeSharpness})",
            realBullReport.realChartDetected
        )
        assertEquals(TrendClassification.UPWARD_TREND, OnDeviceChartAnalyzer.classifyTrend(realBullReport))

        val bearishImg = ImageIO.read(File(drawableDir, "img_demo_chart_bearish_1797160431205.jpg"))
        val (realBearPx, realBearH) = toScanBuffer(bearishImg)
        val realBearReport = ChartDetectorCore.inspectPixels(realBearPx, 480, realBearH)
        assertTrue(
            "Real bearish drawable must be detected (clarity=${realBearReport.clarity}, candles=${realBearReport.candles.size}, spread=${realBearReport.horizontalSpreadRatio}, bg=${realBearReport.backgroundUniformity}, sharp=${realBearReport.edgeSharpness})",
            realBearReport.realChartDetected
        )
        assertEquals(TrendClassification.DOWNWARD_TREND, OnDeviceChartAnalyzer.classifyTrend(realBearReport))
    }

    @Test
    fun test5_blurryChart_returnsChartNotClearInsufficientData() {
        val sharpChart = drawSyntheticCandlestickChart(bullish = true)
        val blurred = boxBlur(sharpChart, radius = 8)
        val (pixels, h) = toScanBuffer(blurred)
        val report = ChartDetectorCore.inspectPixels(pixels, 480, h)
        assertFalse("Heavily blurred chart must NOT return a directional signal", report.realChartDetected)

        val result = validateWithGate(report, frameTimestampNs = 5000L, previousTimestampNs = 4000L)
        assertEquals(TrendClassification.INSUFFICIENT_DATA, result.trend)
    }

    @Test
    fun test6_switchingFromChartToNonChartApp_analyzesNewScreenNotCached() {
        val (chartPx, chartH) = toScanBuffer(drawSyntheticCandlestickChart(bullish = true))
        val chartReport = ChartDetectorCore.inspectPixels(chartPx, 480, chartH)
        val firstScan = validateWithGate(chartReport, frameTimestampNs = 10_000L, previousTimestampNs = 0L)
        assertEquals(TrendClassification.UPWARD_TREND, firstScan.trend)

        // User switches away from trading chart to Chrome website -> next scan MUST reject chart
        val (sitePx, siteH) = toScanBuffer(drawNormalChromeWebsite())
        val siteReport = ChartDetectorCore.inspectPixels(sitePx, 480, siteH)
        val secondScan = validateWithGate(siteReport, frameTimestampNs = 20_000L, previousTimestampNs = firstScan.frameTimestampNs)
        assertEquals(TrendClassification.INSUFFICIENT_DATA, secondScan.trend)
        assertEquals(AnalysisValidator.NO_CHART_HEADLINE, secondScan.statusHeadline)
    }

    @Test
    fun test7_repeatedScansRejectStaleFrameAndProcessFreshFramesIndependently() {
        val (chartPx, chartH) = toScanBuffer(drawSyntheticCandlestickChart(bullish = false))
        val chartReport = ChartDetectorCore.inspectPixels(chartPx, 480, chartH)

        val scan1 = validateWithGate(chartReport, frameTimestampNs = 30_000L, previousTimestampNs = 0L)
        assertEquals(TrendClassification.DOWNWARD_TREND, scan1.trend)

        // Stale frame (same frameTimestampNs) MUST be blocked even if pixel buffer had a chart
        val staleScan = validateWithGate(chartReport, frameTimestampNs = 30_000L, previousTimestampNs = 30_000L)
        assertEquals(TrendClassification.INSUFFICIENT_DATA, staleScan.trend)
        assertEquals(AnalysisValidator.CHART_NOT_CLEAR_MESSAGE, staleScan.compactSummary)

        // Fresh frame with new timestamp & different bullish chart produces fresh UPWARD_TREND
        val (bullPx, bullH) = toScanBuffer(drawSyntheticCandlestickChart(bullish = true))
        val bullReport = ChartDetectorCore.inspectPixels(bullPx, 480, bullH)
        val scan2 = validateWithGate(bullReport, frameTimestampNs = 40_000L, previousTimestampNs = scan1.frameTimestampNs)
        assertEquals(TrendClassification.UPWARD_TREND, scan2.trend)
    }
}
