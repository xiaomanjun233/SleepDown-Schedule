package com.xiaomanjun.sleepdownschedule.core.ui.text

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CourseTextContrastTest {
    private val blue = Color(0xFF64B5F6)

    private fun hct(color: Color): FloatArray = FloatArray(3).also {
        ColorUtils.colorToM3HCT(color.toArgb(), it)
    }

    @Test fun wallpaperLetteringKeepsCourseHueAndFollowsTheBackgroundPolarity() {
        val brightPage = courseTextColorForPage(blue, hasWallpaper = true, lightText = false)
        val darkPage = courseTextColorForPage(blue, hasWallpaper = true, lightText = true)
        val seedHct = hct(blue)
        val brightHct = hct(brightPage)
        val darkHct = hct(darkPage)

        // Bright surface uses vivid deep ink meeting WCAG AA 4.5:1.
        assertTrue(brightPage.luminance() < 0.19f)
        assertTrue(1.05f / (brightPage.luminance() + 0.05f) >= 4.45f)
        assertTrue("Expected vivid bright-page chroma, got ${brightHct[1]}", brightHct[1] >= 40f)
        assertTrue(brightPage.blue > brightPage.red)

        // Dark surface uses vivid luminous ink meeting 4.5:1 without halving saturation.
        assertTrue(darkPage.luminance() > 0.25f)
        assertTrue(darkPage.blue > darkPage.red)
        assertTrue("Expected vivid dark-page chroma, got ${darkHct[1]}", darkHct[1] >= 40f)
        assertTrue((darkPage.luminance() + 0.05f) / (0.02f + 0.05f) >= 4.5f)

        val darkHueDelta = abs(seedHct[0] - darkHct[0]).let { minOf(it, 360f - it) }
        val brightHueDelta = abs(seedHct[0] - brightHct[0]).let { minOf(it, 360f - it) }
        assertTrue("Expected dark HCT hue delta < 6, got $darkHueDelta", darkHueDelta < 6f)
        assertTrue("Expected bright HCT hue delta < 6, got $brightHueDelta", brightHueDelta < 6f)

        val pink = courseTextColorForPage(Color(0xFFF48FB1), hasWallpaper = true, lightText = true)
        assertTrue(pink.red > pink.blue)
        assertNotEquals(darkPage, pink)

        // Flat card ink at AA 4.5:1 keeps far higher chroma than the old AAA 7:1 RGB lerp.
        val flatMint = vividAccentInkColor(Color(0xFF4CAF50), Color(0xFFE8F5E9), minimumContrast = 4.5f)
        assertTrue(ColorUtils.calculateContrast(flatMint.toArgb(), 0xFFE8F5E9.toInt()) >= 4.5)
        assertTrue("Expected vivid green ink chroma, got ${hct(flatMint)[1]}", hct(flatMint)[1] >= 35f)
    }

    @Test fun flatCardsUseLighterCourseInkAndNeutralSeedsStayNeutral() {
        val flatInk = courseTextColorForPage(blue, hasWallpaper = false, lightText = false)
        assertTrue(flatInk.luminance() > blue.luminance())
        assertTrue(flatInk.blue > flatInk.green && flatInk.green > flatInk.red)
        val neutral = courseTextColorForPage(Color(0xFF444444), hasWallpaper = true, lightText = true)
        assertEquals(neutral.red, neutral.green, 0.01f)
        assertEquals(neutral.green, neutral.blue, 0.01f)
    }

    @Test fun shadowPolarityFollowsTheColoredGlyphAndProtectsLowContrastRegions() {
        val lightBlue = courseTextColorForPage(blue, hasWallpaper = true, lightText = true)
        assertTrue(courseTextNeedsDarkShadow(lightBlue))
        assertFalse(courseTextNeedsDarkShadow(Color(0xFF001199)))
        assertTrue(courseTextNeedsDarkShadow(Color(0xFF888888))) // luminance below 0.5
        assertTrue(softTextShadowStrength(FloatArray(20) { lightBlue.luminance() }, lightBlue.luminance()) > 0f)
    }

    @Test fun monochromeCardShadowProtectsWithoutChangingPolarity() {
        assertTrue(softTextShadowStrength(FloatArray(20) { 0.01f }, 0f) > 0f)
        assertEquals(0f, softTextShadowStrength(FloatArray(20) { 0.9f }, 0f), 0f)
    }
}
