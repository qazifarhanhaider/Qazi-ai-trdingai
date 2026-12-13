package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

private const val TAG = "OnDeviceChartAnalyzer"
private const val OCR_TIMEOUT_MS = 2_500L

private val PAIR_REGEX = Regex("\\b([A-Z]{2,5}/[A-Z]{2,5}(?:\\s*OTC)?)\\b")
private val TIMEFRAME_REGEX = Regex("\\b(M1|M5|M15|M30|H1|H4|D1|1m|5m|15m|30m|1h|4h|1d)\\b")
private val PRICE_REGEX = Regex("\\b\\d{1,6}(?:,\\d{3})*\\.\\d{2,5}\\b")
private val RSI_VALUE_REGEX = Regex("RSI[^0-9]{0,10}(\\d{1,2}(?:\\.\\d)?)")

class OnDeviceChartAnalyzer {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun analyze(
        bitmap: Bitmap,
        language: AppLanguage,
        isDemo: Boolean,
        fallbackReason: String? = null,
        precomputedDetection: ChartDetectionReport? = null,
        frameTimestampNs: Long = 0L
    ): ChartAnalysisResult = withContext(Dispatchers.Default) {
        val detection = precomputedDetection ?: ChartDetector.inspectBitmap(bitmap)

        // STRICT NO-CHART, NO-SIGNAL RULE:
        // Do not run directional analysis or invent candle counts when no genuine chart exists.
        if (detection.clarity == ChartClarity.BLANK_OR_SECURE) {
            return@withContext AnalysisValidator.buildBlockedResult(
                headline = AnalysisValidator.NO_CHART_HEADLINE,
                message = AnalysisValidator.CHART_NOT_CLEAR_MESSAGE,
                engineUsed = "On-Device Free Vision (Privacy Guard)",
                isDemo = isDemo,
                languageName = language.displayName,
                frameTimestampNs = frameTimestampNs
            )
        }

        if (detection.clarity == ChartClarity.BLURRY_OR_INCOMPLETE) {
            return@withContext AnalysisValidator.buildBlockedResult(
                headline = "CHART NOT CLEAR",
                message = AnalysisValidator.CHART_NOT_CLEAR_MESSAGE,
                engineUsed = "On-Device Free Vision (Chart Clarity Check)",
                isDemo = isDemo,
                languageName = language.displayName,
                frameTimestampNs = frameTimestampNs
            )
        }

        if (!detection.realChartDetected || detection.candles.size < 6) {
            return@withContext AnalysisValidator.buildBlockedResult(
                headline = AnalysisValidator.NO_CHART_HEADLINE,
                message = AnalysisValidator.NO_CHART_MESSAGE,
                engineUsed = "On-Device Free Vision (Chart Detector)",
                isDemo = isDemo,
                languageName = language.displayName,
                frameTimestampNs = frameTimestampNs
            )
        }

        val ocrText = extractTextSafely(bitmap)
        val platform = detectPlatform(ocrText)
        val chartType = detectChartType(ocrText, detection)
        val priceLevels = extractVisiblePrices(ocrText)
        val indicators = extractVisibleIndicators(ocrText)

        val classification = classifyTrend(detection)
        val statusHeadline = if (classification == TrendClassification.INSUFFICIENT_DATA) {
            "SIDEWAYS OR CONFLICTING CHART STRUCTURE"
        } else {
            ""
        }

        val candleDesc = buildCandlestickSummary(detection)
        val structureDesc = buildStructureSummary(detection, classification)
        val momentumDesc = buildMomentumSummary(detection)
        val conflictDesc = buildConflictsSummary(detection, classification, fallbackReason)
        val compact = buildLocalizedSummary(
            language = language,
            trend = classification,
            detection = detection,
            chartType = chartType,
            indicators = indicators,
            fallbackReason = fallbackReason
        )

        ChartAnalysisResult(
            trend = classification,
            statusHeadline = statusHeadline,
            platform = platform,
            chartType = chartType,
            visiblePriceLevels = priceLevels,
            candlestickSummary = candleDesc,
            structureAndZones = structureDesc,
            indicatorsObserved = indicators,
            volatilityAndMomentum = momentumDesc,
            conflictsAndUncertainty = conflictDesc,
            compactSummary = compact,
            isDemoAnalysis = isDemo,
            languageName = language.displayName,
            engineUsed = "On-Device Free Vision (ML Kit + Candle CV)",
            realChartDetected = true,
            candleCountDetected = detection.candles.size,
            bullishCount = detection.bullishCount,
            bearishCount = detection.bearishCount,
            frameTimestampNs = frameTimestampNs
        )
    }

    private suspend fun extractTextSafely(bitmap: Bitmap): String {
        return withTimeoutOrNull(OCR_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                try {
                    val image = InputImage.fromBitmap(bitmap, 0)
                    recognizer.process(image)
                        .addOnSuccessListener { result ->
                            if (cont.isActive) cont.resume(result.text.orEmpty())
                        }
                        .addOnFailureListener { e ->
                            Log.w(TAG, "ML Kit OCR skipped: ${e.message}")
                            if (cont.isActive) cont.resume("")
                        }
                } catch (e: Exception) {
                    Log.w(TAG, "ML Kit initialization fallback: ${e.message}")
                    if (cont.isActive) cont.resume("")
                }
            }
        }.orEmpty()
    }

    private fun detectPlatform(ocr: String): String {
        val lower = ocr.lowercase(Locale.ROOT)
        return when {
            "quotex" in lower -> "Quotex"
            "tradingview" in lower -> "TradingView"
            "pocket option" in lower -> "Pocket Option"
            "metatrader" in lower || "mt4" in lower || "mt5" in lower -> "MetaTrader"
            "binance" in lower -> "Binance"
            "olymp" in lower -> "Olymp Trade"
            "forex" in lower || "spot" in lower -> "Trading Terminal"
            "chrome" in lower -> "Google Chrome Web Chart"
            else -> "Trading Chart (Platform unlabeled)"
        }
    }

    private fun detectChartType(ocr: String, detection: ChartDetectionReport): String {
        val pair = PAIR_REGEX.find(ocr.uppercase(Locale.ROOT))?.groupValues?.get(1)
        val tf = TIMEFRAME_REGEX.find(ocr)?.groupValues?.get(1)
        val base = "Candlestick (${detection.candles.size} candles)"
        return listOfNotNull(base, pair, tf).joinToString(" • ")
    }

    private fun extractVisiblePrices(ocr: String): String {
        val prices = PRICE_REGEX.findAll(ocr)
            .map { it.value }
            .distinct()
            .take(6)
            .toList()
        return if (prices.isEmpty()) {
            "No legible price axis numbers detected"
        } else {
            "Observed axis prices: ${prices.joinToString(", ")}"
        }
    }

    private fun extractVisibleIndicators(ocr: String): String {
        val upper = ocr.uppercase(Locale.ROOT)
        val found = mutableListOf<String>()
        val rsiMatch = RSI_VALUE_REGEX.find(upper)
        if (rsiMatch != null) {
            found.add("RSI (${rsiMatch.groupValues[1]})")
        } else if ("RSI" in upper) {
            found.add("RSI")
        }
        if ("MACD" in upper) found.add("MACD")
        if ("BOLLINGER" in upper || "BB(" in upper || "BB " in upper) found.add("Bollinger Bands")
        if ("EMA" in upper) found.add("EMA")
        if ("SMA" in upper || "MA " in upper || "MA20" in upper || "MA50" in upper) found.add("Moving Average")
        if ("STOCH" in upper) found.add("Stochastic")
        if ("VOLUME" in upper || "VOL " in upper) found.add("Volume")
        if ("NEWS" in upper) found.add("Market News Tab")

        return if (found.isEmpty()) {
            "None clearly visible"
        } else {
            found.joinToString(", ")
        }
    }

    companion object {

        fun classifyTrend(detection: ChartDetectionReport): TrendClassification {
            if (!detection.realChartDetected || detection.candles.size < 6) {
                return TrendClassification.INSUFFICIENT_DATA
            }

            val bullishStructure = detection.higherHighs + detection.higherLows
            val bearishStructure = detection.lowerHighs + detection.lowerLows

            val strongUp = detection.slopeRatio >= 0.055f &&
                bullishStructure >= bearishStructure &&
                detection.recentBullRatio >= 0.35f
            val veryStrongUp = detection.slopeRatio >= 0.12f &&
                detection.bullishCount >= detection.bearishCount

            val strongDown = detection.slopeRatio <= -0.055f &&
                bearishStructure >= bullishStructure &&
                detection.recentBullRatio <= 0.65f
            val veryStrongDown = detection.slopeRatio <= -0.12f &&
                detection.bearishCount >= detection.bullishCount

            return when {
                (strongUp || veryStrongUp) && !strongDown -> TrendClassification.UPWARD_TREND
                (strongDown || veryStrongDown) && !strongUp -> TrendClassification.DOWNWARD_TREND
                else -> TrendClassification.INSUFFICIENT_DATA
            }
        }

        private fun buildCandlestickSummary(detection: ChartDetectionReport): String {
            val total = detection.candles.size
            val recentPct = (detection.recentBullRatio * 100).toInt()
            return "Verified $total individual candlesticks (${detection.bullishCount} bullish green, " +
                "${detection.bearishCount} bearish red, ${detection.wickCount} with visible upper/lower wicks). " +
                "Recent candles are $recentPct% bullish vs ${100 - recentPct}% bearish."
        }

        private fun buildStructureSummary(
            detection: ChartDetectionReport,
            trend: TrendClassification
        ): String {
            val slopePct = (detection.slopeRatio * 100).toInt()
            return when (trend) {
                TrendClassification.UPWARD_TREND ->
                    "Ascending progression (+$slopePct% vertical chart shift) with ${detection.higherHighs} higher highs and ${detection.higherLows} higher lows."
                TrendClassification.DOWNWARD_TREND ->
                    "Descending progression ($slopePct% vertical chart shift) with ${detection.lowerHighs} lower highs and ${detection.lowerLows} lower lows."
                TrendClassification.INSUFFICIENT_DATA ->
                    "Sideways or conflicting structure (net slope ${slopePct}%; HH=${detection.higherHighs}, HL=${detection.higherLows}, LH=${detection.lowerHighs}, LL=${detection.lowerLows})."
            }
        }

        private fun buildMomentumSummary(detection: ChartDetectionReport): String {
            val spanLabel = when {
                detection.avgCandleSpanRatio >= 0.22f -> "Elevated candle range and wick expansion"
                detection.avgCandleSpanRatio >= 0.10f -> "Moderate candlestick volatility"
                else -> "Tight consolidation candle range"
            }
            return "$spanLabel across ${detection.candles.size} verified candles (recent bull ratio ${(detection.recentBullRatio * 100).toInt()}%)."
        }

        private fun buildConflictsSummary(
            detection: ChartDetectionReport,
            trend: TrendClassification,
            fallbackReason: String?
        ): String {
            val notes = mutableListOf<String>()
            if (trend == TrendClassification.INSUFFICIENT_DATA) {
                notes.add("Candles show range-bound consolidation or mixed highs/lows without a clean directional bias.")
            } else if (detection.higherHighs > 0 && detection.lowerLows > 0) {
                notes.add("Mixed swing extremes detected; watch for nearby support/resistance rejection.")
            }
            notes.add(
                fallbackReason ?: "Analyzed locally via free Google ML Kit OCR & 2D candlestick geometry."
            )
            return notes.joinToString(" ")
        }

        private fun buildLocalizedSummary(
            language: AppLanguage,
            trend: TrendClassification,
            detection: ChartDetectionReport,
            chartType: String,
            indicators: String,
            fallbackReason: String?
        ): String {
            val reasonNote = if (fallbackReason != null) " (On-Device Free Fallback)" else " (On-Device Free)"
            val total = detection.candles.size
            val slopePct = (detection.slopeRatio * 100).toInt()
            return when (language) {
                AppLanguage.URDU -> "$chartType پر $total کینڈلز میں ${trend.label} مشاہدہ کیا گیا (سبز: ${detection.bullishCount}، سرخ: ${detection.bearishCount}، انڈیکیٹرز: $indicators)۔$reasonNote"
                AppLanguage.SPANISH -> "$chartType muestra ${trend.label} en $total velas reales (${detection.bullishCount} alcistas, ${detection.bearishCount} bajistas, pendiente $slopePct%). Indicadores: $indicators.$reasonNote"
                AppLanguage.ARABIC -> "يُظهر $chartType اتجاه ${trend.label} عبر $total شمعة حقيقية (${detection.bullishCount} صاعدة، ${detection.bearishCount} هابطة). المؤشرات: $indicators.$reasonNote"
                AppLanguage.FRENCH -> "$chartType indique ${trend.label} sur $total chandeliers réels (${detection.bullishCount} haussiers, ${detection.bearishCount} baissiers). Indicateurs : $indicators.$reasonNote"
                AppLanguage.HINDI -> "$chartType में $total वास्तविक कैंडल्स में ${trend.label} मिला (बुलिश: ${detection.bullishCount}, बियरिश: ${detection.bearishCount}, इंडिकेटर: $indicators)।$reasonNote"
                AppLanguage.ENGLISH -> "$chartType shows ${trend.label} across $total verified candles (${detection.bullishCount} green, ${detection.bearishCount} red, slope $slopePct%). Indicators: $indicators.$reasonNote"
            }
        }
    }
}
