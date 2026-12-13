package com.example.ai

/**
 * Mandatory second validation pass before any analysis result is displayed to the user.
 * Enforces: NO REAL CHART = NO ANALYSIS = NO DIRECTIONAL SIGNAL.
 */
object AnalysisValidator {

    const val NO_CHART_HEADLINE = "NO TRADING CHART DETECTED"
    const val NO_CHART_MESSAGE =
        "Sorry, no visible trading chart or candlesticks were detected on your screen. Please open a trading chart and try again."
    const val CHART_NOT_CLEAR_MESSAGE = "CHART NOT CLEAR — PLEASE TRY AGAIN."

    fun validateBeforeDisplay(
        candidate: ChartAnalysisResult,
        detection: ChartDetectionReport,
        isLiveCapture: Boolean,
        frameTimestampNs: Long,
        previousFrameTimestampNs: Long
    ): ChartAnalysisResult {
        // 1. Live captures must carry a genuinely fresh MediaProjection frame timestamp.
        if (isLiveCapture && (frameTimestampNs <= 0L || frameTimestampNs == previousFrameTimestampNs)) {
            return buildBlockedResult(
                headline = "STALE OR INVALID SCREEN FRAME",
                message = CHART_NOT_CLEAR_MESSAGE,
                engineUsed = candidate.engineUsed,
                isDemo = candidate.isDemoAnalysis,
                languageName = candidate.languageName,
                frameTimestampNs = frameTimestampNs
            )
        }

        // 2. Blank / FLAG_SECURE / unreadable screen check.
        if (detection.clarity == ChartClarity.BLANK_OR_SECURE) {
            return buildBlockedResult(
                headline = NO_CHART_HEADLINE,
                message = CHART_NOT_CLEAR_MESSAGE,
                engineUsed = candidate.engineUsed,
                isDemo = candidate.isDemoAnalysis,
                languageName = candidate.languageName,
                frameTimestampNs = frameTimestampNs
            )
        }

        // 3. Blurry or incomplete chart check.
        if (detection.clarity == ChartClarity.BLURRY_OR_INCOMPLETE) {
            return buildBlockedResult(
                headline = "CHART NOT CLEAR",
                message = CHART_NOT_CLEAR_MESSAGE,
                engineUsed = candidate.engineUsed,
                isDemo = candidate.isDemoAnalysis,
                languageName = candidate.languageName,
                frameTimestampNs = frameTimestampNs
            )
        }

        // 4. Strict No-Chart, No-Signal gate:
        // If computer vision confirmed NO chart geometry, NEVER allow UPWARD/DOWNWARD TREND.
        if (!detection.realChartDetected || detection.candles.size < 6 || !candidate.realChartDetected) {
            return buildBlockedResult(
                headline = NO_CHART_HEADLINE,
                message = NO_CHART_MESSAGE,
                engineUsed = candidate.engineUsed,
                isDemo = candidate.isDemoAnalysis,
                languageName = candidate.languageName,
                frameTimestampNs = frameTimestampNs
            )
        }

        // 5. Reject fabricated candle counts or directional signals when extracted candle data is empty.
        if (candidate.trend != TrendClassification.INSUFFICIENT_DATA &&
            candidate.candleCountDetected < 5
        ) {
            return candidate.copy(
                trend = TrendClassification.INSUFFICIENT_DATA,
                statusHeadline = "INSUFFICIENT CANDLE EVIDENCE",
                compactSummary = CHART_NOT_CLEAR_MESSAGE,
                conflictsAndUncertainty = "Directional signal cancelled by validation gate because extracted candle count was insufficient."
            )
        }

        return candidate
    }

    fun buildBlockedResult(
        headline: String,
        message: String,
        engineUsed: String,
        isDemo: Boolean,
        languageName: String,
        frameTimestampNs: Long
    ): ChartAnalysisResult {
        return ChartAnalysisResult(
            trend = TrendClassification.INSUFFICIENT_DATA,
            statusHeadline = headline,
            platform = "No Chart Visible",
            chartType = "None Detected",
            visiblePriceLevels = "None",
            candlestickSummary = "No genuine candlestick formations detected.",
            structureAndZones = "No chart boundaries or price progression verified.",
            indicatorsObserved = "None",
            volatilityAndMomentum = "Not evaluated (no chart)",
            conflictsAndUncertainty = message,
            compactSummary = message,
            isDemoAnalysis = isDemo,
            languageName = languageName,
            engineUsed = engineUsed,
            realChartDetected = false,
            candleCountDetected = 0,
            bullishCount = 0,
            bearishCount = 0,
            frameTimestampNs = frameTimestampNs
        )
    }
}
