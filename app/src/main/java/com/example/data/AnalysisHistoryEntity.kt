package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.ai.ChartAnalysisResult
import com.example.ai.TrendClassification

@Entity(tableName = "analysis_history")
data class AnalysisHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMillis: Long,
    val trend: String,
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
    val isDemoAnalysis: Boolean,
    val languageName: String,
    val engineUsed: String = "Gemini Free Vision",
    val realChartDetected: Boolean = false,
    val candleCountDetected: Int = 0,
    val bullishCount: Int = 0,
    val bearishCount: Int = 0
)

fun AnalysisHistoryEntity.toDomain(): ChartAnalysisResult = ChartAnalysisResult(
    id = id,
    timestampMillis = timestampMillis,
    trend = TrendClassification.fromRaw(trend),
    statusHeadline = statusHeadline,
    platform = platform,
    chartType = chartType,
    visiblePriceLevels = visiblePriceLevels,
    candlestickSummary = candlestickSummary,
    structureAndZones = structureAndZones,
    indicatorsObserved = indicatorsObserved,
    volatilityAndMomentum = volatilityAndMomentum,
    conflictsAndUncertainty = conflictsAndUncertainty,
    compactSummary = compactSummary,
    isDemoAnalysis = isDemoAnalysis,
    languageName = languageName,
    engineUsed = engineUsed,
    realChartDetected = realChartDetected,
    candleCountDetected = candleCountDetected,
    bullishCount = bullishCount,
    bearishCount = bearishCount
)

fun ChartAnalysisResult.toEntity(): AnalysisHistoryEntity = AnalysisHistoryEntity(
    id = id,
    timestampMillis = timestampMillis,
    trend = trend.label,
    statusHeadline = statusHeadline,
    platform = platform,
    chartType = chartType,
    visiblePriceLevels = visiblePriceLevels,
    candlestickSummary = candlestickSummary,
    structureAndZones = structureAndZones,
    indicatorsObserved = indicatorsObserved,
    volatilityAndMomentum = volatilityAndMomentum,
    conflictsAndUncertainty = conflictsAndUncertainty,
    compactSummary = compactSummary,
    isDemoAnalysis = isDemoAnalysis,
    languageName = languageName,
    engineUsed = engineUsed,
    realChartDetected = realChartDetected,
    candleCountDetected = candleCountDetected,
    bullishCount = bullishCount,
    bearishCount = bearishCount
)
