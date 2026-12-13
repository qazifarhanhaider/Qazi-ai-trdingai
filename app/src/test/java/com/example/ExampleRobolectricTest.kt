package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AppLanguage
import com.example.ai.LogoPositionPreset
import com.example.ai.TrendClassification
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Smart Chart AI Agent", appName)
    }

    @Test
    fun `trend classification parses raw values safely`() {
        assertEquals(TrendClassification.UPWARD_TREND, TrendClassification.fromRaw("UPWARD TREND"))
        assertEquals(TrendClassification.DOWNWARD_TREND, TrendClassification.fromRaw("downward_trend"))
        assertEquals(TrendClassification.INSUFFICIENT_DATA, TrendClassification.fromRaw("choppy"))
        assertEquals(TrendClassification.INSUFFICIENT_DATA, TrendClassification.fromRaw(null))
    }

    @Test
    fun `language and logo preset fallbacks work`() {
        assertEquals(AppLanguage.URDU, AppLanguage.fromCode("ur"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("unknown"))
        assertEquals(LogoPositionPreset.TOP_LEFT, LogoPositionPreset.fromName("TOP_LEFT"))
        assertEquals(LogoPositionPreset.MID_RIGHT, LogoPositionPreset.fromName(null))
    }
}
