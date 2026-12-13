package com.example

import com.example.ai.AiEngineMode
import com.example.ai.AppLanguage
import com.example.ai.LogoPositionPreset
import com.example.ai.TrendClassification
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun trendClassification_parsesRawValuesSafely() {
        assertEquals(TrendClassification.UPWARD_TREND, TrendClassification.fromRaw("UPWARD TREND"))
        assertEquals(TrendClassification.DOWNWARD_TREND, TrendClassification.fromRaw("downward_trend"))
        assertEquals(TrendClassification.INSUFFICIENT_DATA, TrendClassification.fromRaw("choppy"))
        assertEquals(TrendClassification.INSUFFICIENT_DATA, TrendClassification.fromRaw(null))
    }

    @Test
    fun languageLogoAndEngineMode_fallbacksWork() {
        assertEquals(AppLanguage.URDU, AppLanguage.fromCode("ur"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("unknown"))
        assertEquals(LogoPositionPreset.TOP_LEFT, LogoPositionPreset.fromName("TOP_LEFT"))
        assertEquals(LogoPositionPreset.MID_RIGHT, LogoPositionPreset.fromName(null))
        assertEquals(AiEngineMode.ON_DEVICE_ONLY, AiEngineMode.fromName("ON_DEVICE_ONLY"))
        assertEquals(AiEngineMode.AUTO_FREE, AiEngineMode.fromName(null))
    }
}
