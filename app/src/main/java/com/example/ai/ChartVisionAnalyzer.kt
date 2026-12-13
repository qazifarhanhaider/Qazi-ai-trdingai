package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ChartVisionAnalyzer"
private const val PRIMARY_TIMEOUT_MS = 18_000L
private const val SECONDARY_TIMEOUT_MS = 20_000L
private const val TERTIARY_TIMEOUT_MS = 20_000L
private const val MAX_IMAGE_DIMENSION = 1024

private val PROJECT_BILLING_RESTRICTION_PHRASES = listOf(
    "free tier is not available",
    "set up billing",
    "upgrade to the paid tier",
    "billing must be enabled",
    "paid tier"
)

private val RECOVERABLE_FREE_TIER_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
    "not found",
    "not supported",
    "429",
    "503",
    "504"
)

sealed interface CloudCheckStatus {
    data class CloudFreeReady(val modelName: String) : CloudCheckStatus
    data class OnDeviceFallbackReady(val reason: String) : CloudCheckStatus
}

class ChartVisionAnalyzer {

    private val onDeviceAnalyzer by lazy { OnDeviceChartAnalyzer() }

    @Volatile
    private var projectFreeTierBlocked = false

    private val chartAnalysisSchema = Schema.obj(
        properties = mapOf(
            "isRealTradingChart" to Schema.boolean(
                description = "True ONLY if an actual financial trading chart with recognizable candlestick bodies, wicks, chart area, and price progression is visible. False for dashboards, normal webpages, buttons, menus, or lobbies without a chart."
            ),
            "chartClarity" to Schema.enumeration(
                values = listOf("CLEAR", "BLURRY_OR_INCOMPLETE", "NO_CHART"),
                description = "CLEAR if real trading candles are crisp and readable; BLURRY_OR_INCOMPLETE if obscured/unreadable; NO_CHART if no trading chart is visible."
            ),
            "detectedCandleCount" to Schema.integer(
                description = "Approximate count of genuine candlestick formations visible in the chart area. Must be 0 if no chart is visible."
            ),
            "bullishCandleCount" to Schema.integer(
                description = "Approximate count of bullish (green) candles visible. 0 if no chart."
            ),
            "bearishCandleCount" to Schema.integer(
                description = "Approximate count of bearish (red) candles visible. 0 if no chart."
            ),
            "trendClassification" to Schema.enumeration(
                values = listOf("UPWARD TREND", "DOWNWARD TREND", "INSUFFICIENT DATA"),
                description = "Overall directional evidence across verified candlesticks. MUST be INSUFFICIENT DATA if no chart, blurry, sideways, single-candle, or conflicting."
            ),
            "platform" to Schema.string(
                description = "Detected trading platform or browser if visibly legible (e.g., Quotex, TradingView, MetaTrader, Chrome), or 'Not clearly visible'."
            ),
            "chartType" to Schema.string(
                description = "Chart type, asset pair, and timeframe ONLY if legible (e.g., 'Candlestick • EUR/USD • 1m'), else 'Not clearly visible'."
            ),
            "visiblePriceLevels" to Schema.string(
                description = "Directly legible price levels on axes. Never invent prices."
            ),
            "candlestickSummary" to Schema.string(
                description = "Observed green/red candle bodies, upper/lower wicks, and consecutive momentum."
            ),
            "structureAndZones" to Schema.string(
                description = "HH/HL, LH/LL, sideways range, S/R zones, breakouts/false breakouts, and price rejection."
            ),
            "indicatorsObserved" to Schema.string(
                description = "ONLY indicators visible in image (RSI, MACD, Bollinger Bands, MAs, news). State 'None visible' if absent."
            ),
            "volatilityAndMomentum" to Schema.string(
                description = "Observed volatility, momentum strength, and possible reversal signals."
            ),
            "conflictsAndUncertainty" to Schema.string(
                description = "Confirmed observations vs uncertain interpretations, conflicting signals, or missing detail. No accuracy percentages."
            ),
            "compactSummary" to Schema.string(
                description = "Concise 2-sentence educational paper-trading summary, or exact no-chart notice if isRealTradingChart is false."
            )
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are Smart Chart AI Agent, an educational technical chart-reading vision engine for simulated paper trading only.
            STRICT VISUAL INSPECTION RULES:
            1. FIRST inspect the entire image to verify whether a genuine financial trading chart with multiple visible candlestick bodies, wicks, chart background/grid, and price movement exists.
            2. NEVER mistake app dashboards, UI buttons (e.g., green Buy/Deposit or red Stop/Sell buttons), icons, ads, or a trading website menu without candlesticks for a chart.
            3. If no genuine trading chart is visible, set isRealTradingChart=false, chartClarity="NO_CHART", detectedCandleCount=0, and trendClassification="INSUFFICIENT DATA".
            4. If a chart is blurry, cropped, or unreadable, set chartClarity="BLURRY_OR_INCOMPLETE" and trendClassification="INSUFFICIENT DATA".
            5. ONLY when a clear chart is present: examine candle bodies/wicks, HH/HL, LH/LL, S/R zones, breakouts, price rejection, volatility, and ONLY visibly present indicators (RSI, MACD, Bollinger Bands, MAs). Never invent prices or candle counts.
            """.trimIndent()
        )
    }

    private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = chartAnalysisSchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    // Order prioritizes lowest free-tier quota footprint first, then flagship free-tier fallbacks.
    private val flashLiteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildGenerationConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val hydrogenModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildGenerationConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val flashModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = buildGenerationConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val healthLiteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                maxOutputTokens = 16
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private val healthHydrogenModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                maxOutputTokens = 16
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val healthFlashModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                maxOutputTokens = 16
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    suspend fun analyzeChartBitmap(
        bitmap: Bitmap,
        language: AppLanguage,
        isDemo: Boolean,
        engineMode: AiEngineMode = AiEngineMode.AUTO_FREE,
        frameTimestampNs: Long = System.nanoTime(),
        previousFrameTimestampNs: Long = 0L,
        isLiveCapture: Boolean = false
    ): ChartAnalysisResult {
        // Gate 0: Live screen captures must provide a genuinely new frame timestamp.
        if (isLiveCapture && (frameTimestampNs <= 0L || frameTimestampNs == previousFrameTimestampNs)) {
            return AnalysisValidator.buildBlockedResult(
                headline = "STALE OR INVALID SCREEN FRAME",
                message = AnalysisValidator.CHART_NOT_CLEAR_MESSAGE,
                engineUsed = "Screen Frame Integrity Guard",
                isDemo = isDemo,
                languageName = language.displayName,
                frameTimestampNs = frameTimestampNs
            )
        }

        // Gate 1: Run local 2D candlestick morphology & clarity detection BEFORE any cloud AI call.
        val detection = ChartDetector.inspectBitmap(bitmap)
        when (detection.clarity) {
            ChartClarity.BLANK_OR_SECURE -> {
                return AnalysisValidator.buildBlockedResult(
                    headline = AnalysisValidator.NO_CHART_HEADLINE,
                    message = AnalysisValidator.CHART_NOT_CLEAR_MESSAGE,
                    engineUsed = "Android Privacy & Frame Guard",
                    isDemo = isDemo,
                    languageName = language.displayName,
                    frameTimestampNs = frameTimestampNs
                )
            }
            ChartClarity.BLURRY_OR_INCOMPLETE -> {
                return AnalysisValidator.buildBlockedResult(
                    headline = "CHART NOT CLEAR",
                    message = AnalysisValidator.CHART_NOT_CLEAR_MESSAGE,
                    engineUsed = "Local Chart Clarity Guard",
                    isDemo = isDemo,
                    languageName = language.displayName,
                    frameTimestampNs = frameTimestampNs
                )
            }
            ChartClarity.NO_CHART -> {
                return AnalysisValidator.buildBlockedResult(
                    headline = AnalysisValidator.NO_CHART_HEADLINE,
                    message = AnalysisValidator.NO_CHART_MESSAGE,
                    engineUsed = "Local Chart Detector",
                    isDemo = isDemo,
                    languageName = language.displayName,
                    frameTimestampNs = frameTimestampNs
                )
            }
            ChartClarity.CLEAR_CHART -> Unit
        }

        if (engineMode == AiEngineMode.ON_DEVICE_ONLY) {
            val candidate = onDeviceAnalyzer.analyze(
                bitmap = bitmap,
                language = language,
                isDemo = isDemo,
                fallbackReason = "On-Device Free Only mode selected in Settings.",
                precomputedDetection = detection,
                frameTimestampNs = frameTimestampNs
            )
            return AnalysisValidator.validateBeforeDisplay(
                candidate = candidate,
                detection = detection,
                isLiveCapture = isLiveCapture,
                frameTimestampNs = frameTimestampNs,
                previousFrameTimestampNs = previousFrameTimestampNs
            )
        }

        if (projectFreeTierBlocked) {
            val candidate = onDeviceAnalyzer.analyze(
                bitmap = bitmap,
                language = language,
                isDemo = isDemo,
                fallbackReason = "Cloud Gemini free tier unavailable for this project; using free on-device ML Kit & candlestick vision automatically.",
                precomputedDetection = detection,
                frameTimestampNs = frameTimestampNs
            )
            return AnalysisValidator.validateBeforeDisplay(
                candidate = candidate,
                detection = detection,
                isLiveCapture = isLiveCapture,
                frameTimestampNs = frameTimestampNs,
                previousFrameTimestampNs = previousFrameTimestampNs
            )
        }

        val scaledBitmap = scaleBitmapForVision(bitmap)
        val shouldRecycleScaled = scaledBitmap !== bitmap

        try {
            val prompt = content {
                image(scaledBitmap)
                text(
                    "First verify whether a real candlestick trading chart is visible. " +
                        "Local CV found ${detection.candles.size} candidate candlesticks (${detection.bullishCount} bullish, ${detection.bearishCount} bearish). " +
                        "Write descriptive text in ${language.displayName}; keep enum fields in English."
                )
            }

            val candidates = listOf(
                Triple(flashLiteModel, PRIMARY_TIMEOUT_MS, "Gemini 3.5 Flash-Lite (Free Tier)"),
                Triple(hydrogenModel, SECONDARY_TIMEOUT_MS, "Gemini 4 Hydrogen (Free Tier)"),
                Triple(flashModel, TERTIARY_TIMEOUT_MS, "Gemini 3.8 Flash (Free Tier)")
            )

            var lastReason: String? = null
            for ((model, timeoutMs, modelLabel) in candidates) {
                try {
                    val jsonString = withTimeout(timeoutMs) {
                        val buffer = StringBuilder()
                        model.generateContentStream(prompt).collect { chunk ->
                            buffer.append(chunk.text.orEmpty())
                        }
                        buffer.toString()
                    }
                    if (jsonString.isNotBlank()) {
                        val cloudCandidate = parseJsonToResult(
                            jsonString = jsonString,
                            language = language,
                            isDemo = isDemo,
                            engineUsed = modelLabel,
                            detection = detection,
                            frameTimestampNs = frameTimestampNs
                        )
                        return AnalysisValidator.validateBeforeDisplay(
                            candidate = cloudCandidate,
                            detection = detection,
                            isLiveCapture = isLiveCapture,
                            frameTimestampNs = frameTimestampNs,
                            previousFrameTimestampNs = previousFrameTimestampNs
                        )
                    }
                } catch (e: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    lastReason = "Cloud AI timed out; switched to free on-device chart vision."
                    Log.w(TAG, "$modelLabel timed out; trying next free option", e)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (isProjectBillingRestriction(e)) {
                        projectFreeTierBlocked = true
                        lastReason = "Cloud Gemini free tier is unavailable on this Firebase project; switched automatically to free on-device chart vision."
                        Log.w(TAG, "Project-level free-tier restriction detected; switching to on-device vision", e)
                        break
                    } else if (isRecoverableCloudFailure(e)) {
                        lastReason = "Cloud Gemini free tier busy or unreachable; switched to free on-device chart vision."
                        Log.w(TAG, "$modelLabel unavailable (${e.message}); trying next free model")
                    } else {
                        lastReason = "Cloud vision unavailable; analyzed locally via free on-device vision."
                        Log.e(TAG, "Cloud AI failure on $modelLabel; falling back on-device", e)
                    }
                }
            }

            // Free automatic fallback: real on-device ML Kit OCR + verified candlestick geometry
            val fallbackCandidate = onDeviceAnalyzer.analyze(
                bitmap = scaledBitmap,
                language = language,
                isDemo = isDemo,
                fallbackReason = lastReason,
                precomputedDetection = detection,
                frameTimestampNs = frameTimestampNs
            )
            return AnalysisValidator.validateBeforeDisplay(
                candidate = fallbackCandidate,
                detection = detection,
                isLiveCapture = isLiveCapture,
                frameTimestampNs = frameTimestampNs,
                previousFrameTimestampNs = previousFrameTimestampNs
            )
        } finally {
            if (shouldRecycleScaled && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }
    }

    suspend fun checkConnection(forceResetCache: Boolean = true): CloudCheckStatus {
        if (forceResetCache) {
            projectFreeTierBlocked = false
        }
        val checks = listOf(
            healthLiteModel to "Gemini 3.5 Flash-Lite (Free Tier)",
            healthHydrogenModel to "Gemini 4 Hydrogen (Free Tier)",
            healthFlashModel to "Gemini 3.8 Flash (Free Tier)"
        )
        for ((model, label) in checks) {
            try {
                val reply = withTimeout(10_000L) {
                    model.generateContent("OK").text.orEmpty()
                }
                if (reply.isNotBlank()) {
                    projectFreeTierBlocked = false
                    return CloudCheckStatus.CloudFreeReady(label)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isProjectBillingRestriction(e)) {
                    projectFreeTierBlocked = true
                    return CloudCheckStatus.OnDeviceFallbackReady(
                        "Cloud Gemini free tier unavailable for this project — On-Device Free Vision (ML Kit + Candle CV) is active."
                    )
                }
                Log.w(TAG, "Health check failed on $label: ${e.message}")
            }
        }
        return CloudCheckStatus.OnDeviceFallbackReady(
            "Cloud Gemini unreachable — On-Device Free Vision (ML Kit + Candle CV) is ready offline."
        )
    }

    private fun parseJsonToResult(
        jsonString: String,
        language: AppLanguage,
        isDemo: Boolean,
        engineUsed: String,
        detection: ChartDetectionReport,
        frameTimestampNs: Long
    ): ChartAnalysisResult {
        val json = JSONObject(jsonString)
        val cloudRealChart = json.optBoolean("isRealTradingChart", false)
        val cloudClarity = json.optString("chartClarity", "NO_CHART").uppercase()

        if (!cloudRealChart || cloudClarity == "NO_CHART") {
            return AnalysisValidator.buildBlockedResult(
                headline = AnalysisValidator.NO_CHART_HEADLINE,
                message = AnalysisValidator.NO_CHART_MESSAGE,
                engineUsed = engineUsed,
                isDemo = isDemo,
                languageName = language.displayName,
                frameTimestampNs = frameTimestampNs
            )
        }
        if (cloudClarity == "BLURRY_OR_INCOMPLETE") {
            return AnalysisValidator.buildBlockedResult(
                headline = "CHART NOT CLEAR",
                message = AnalysisValidator.CHART_NOT_CLEAR_MESSAGE,
                engineUsed = engineUsed,
                isDemo = isDemo,
                languageName = language.displayName,
                frameTimestampNs = frameTimestampNs
            )
        }

        val trend = TrendClassification.fromRaw(json.optString("trendClassification"))
        val candleCount = json.optInt("detectedCandleCount", detection.candles.size)
            .takeIf { it > 0 } ?: detection.candles.size
        val bullCount = json.optInt("bullishCandleCount", detection.bullishCount)
            .coerceAtLeast(0)
        val bearCount = json.optInt("bearishCandleCount", detection.bearishCount)
            .coerceAtLeast(0)

        return ChartAnalysisResult(
            trend = trend,
            statusHeadline = if (trend == TrendClassification.INSUFFICIENT_DATA) {
                "SIDEWAYS OR CONFLICTING CHART STRUCTURE"
            } else {
                ""
            },
            platform = json.optString("platform", "Not clearly visible").ifBlank { "Not clearly visible" },
            chartType = json.optString("chartType", "Not clearly visible").ifBlank { "Not clearly visible" },
            visiblePriceLevels = json.optString("visiblePriceLevels", "Not visible").ifBlank { "Not visible" },
            candlestickSummary = json.optString("candlestickSummary", "No clear candle pattern observed."),
            structureAndZones = json.optString("structureAndZones", "Not clearly visible."),
            indicatorsObserved = json.optString("indicatorsObserved", "None visible"),
            volatilityAndMomentum = json.optString("volatilityAndMomentum", "Insufficient visual detail."),
            conflictsAndUncertainty = json.optString("conflictsAndUncertainty", "Educational analysis only; interpret with caution."),
            compactSummary = json.optString("compactSummary", "Educational chart summary generated."),
            isDemoAnalysis = isDemo,
            languageName = language.displayName,
            engineUsed = engineUsed,
            realChartDetected = true,
            candleCountDetected = candleCount,
            bullishCount = bullCount,
            bearishCount = bearCount,
            frameTimestampNs = frameTimestampNs
        )
    }

    private fun isProjectBillingRestriction(e: Exception): Boolean {
        val msg = e.message.orEmpty().lowercase()
        return PROJECT_BILLING_RESTRICTION_PHRASES.any { it in msg }
    }

    private fun isRecoverableCloudFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || Regex("\\b(?:401|403)\\b").containsMatchIn(message)) {
                return false
            }
            return RECOVERABLE_FREE_TIER_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun scaleBitmapForVision(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= MAX_IMAGE_DIMENSION && height <= MAX_IMAGE_DIMENSION) {
            return source
        }
        val ratio = minOf(
            MAX_IMAGE_DIMENSION.toFloat() / width.toFloat(),
            MAX_IMAGE_DIMENSION.toFloat() / height.toFloat()
        )
        val targetWidth = (width * ratio).toInt().coerceAtLeast(1)
        val targetHeight = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
    }
}
