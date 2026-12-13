package com.example.ai

enum class TrendClassification(val label: String) {
    UPWARD_TREND("UPWARD TREND"),
    DOWNWARD_TREND("DOWNWARD TREND"),
    INSUFFICIENT_DATA("INSUFFICIENT DATA");

    companion object {
        fun fromRaw(raw: String?): TrendClassification {
            return when (raw?.trim()?.uppercase()) {
                "UPWARD TREND", "UPWARD_TREND", "BULLISH" -> UPWARD_TREND
                "DOWNWARD TREND", "DOWNWARD_TREND", "BEARISH" -> DOWNWARD_TREND
                else -> INSUFFICIENT_DATA
            }
        }
    }
}

enum class AiEngineMode(val label: String, val description: String) {
    AUTO_FREE(
        label = "Auto Free (Cloud + On-Device)",
        description = "Uses free-tier Gemini Vision first and automatically falls back to free on-device CV & ML Kit if cloud quota is unavailable."
    ),
    ON_DEVICE_ONLY(
        label = "On-Device Free Only",
        description = "100% offline free analysis using local candlestick computer vision and Google ML Kit OCR."
    );

    companion object {
        fun fromName(name: String?): AiEngineMode =
            entries.firstOrNull { it.name == name } ?: AUTO_FREE
    }
}

data class ChartAnalysisResult(
    val id: Long = 0L,
    val timestampMillis: Long = System.currentTimeMillis(),
    val trend: TrendClassification,
    val statusHeadline: String = "",
    val platform: String,
    val chartType: String,
    val visiblePriceLevels: String,
    val candlestickSummary: String,
    val structureAndZones: String,
    val indicatorsObserved: String,
    val volatilityAndMomentum: String,
    val conflictsAndUncertainty: String,
    val compactSummary: String,
    val isDemoAnalysis: Boolean = false,
    val languageName: String = "English",
    val engineUsed: String = "Gemini Free Vision",
    val realChartDetected: Boolean = false,
    val candleCountDetected: Int = 0,
    val bullishCount: Int = 0,
    val bearishCount: Int = 0,
    val frameTimestampNs: Long = 0L
)

enum class AppLanguage(val displayName: String, val code: String) {
    ENGLISH("English", "en"),
    URDU("Urdu", "ur"),
    SPANISH("Spanish", "es"),
    ARABIC("Arabic", "ar"),
    FRENCH("French", "fr"),
    HINDI("Hindi", "hi");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

enum class LogoPositionPreset(val label: String) {
    TOP_LEFT("Top Left"),
    TOP_RIGHT("Top Right"),
    MID_RIGHT("Mid Right"),
    BOTTOM_RIGHT("Bottom Right"),
    CUSTOM("Custom Drag");

    companion object {
        fun fromName(name: String?): LogoPositionPreset =
            entries.firstOrNull { it.name == name } ?: MID_RIGHT
    }
}
