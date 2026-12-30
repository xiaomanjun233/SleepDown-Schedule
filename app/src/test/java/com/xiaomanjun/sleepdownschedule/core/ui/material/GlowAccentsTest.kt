package com.xiaomanjun.sleepdownschedule.core.ui.material

import com.xiaomanjun.sleepdownschedule.ui.material.contrastingAccent
import com.xiaomanjun.sleepdownschedule.ui.material.glowHomeAccents
import com.xiaomanjun.sleepdownschedule.ui.material.wallpaperThemeAccent

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class GlowAccentsTest {
    @Test fun materialToneKeepsWallpaperAccentsChromaticAndLeavesTheButtonSeedUntouched() {
        // A mid-tone wallpaper previously drove the dark Dock accent nearly to white to reach
        // contrast against pixels behind the material. The Dock follows its own light/dark tone.
        for (seed in listOf(0xff2563eb.toInt(), 0xffb91c1c.toInt(), 0xff16a34a.toInt(), 0xffeab308.toInt())) {
            val originalHct = FloatArray(3).also { ColorUtils.colorToM3HCT(seed, it) }
            for (dark in listOf(false, true)) {
                val accents = glowHomeAccents(seed, dark)
                val actualHct = FloatArray(3).also { ColorUtils.colorToM3HCT(accents.dock, it) }
                val actualHsl = FloatArray(3).also { ColorUtils.colorToHSL(accents.dock, it) }
                assertEquals(seed, accents.button)
                val distance = kotlin.math.abs(originalHct[0] - actualHct[0])
                assertTrue("CAM16 hue should stay stable (diff=$distance)", minOf(distance, 360f - distance) < 4f)
                assertTrue("The selected item must retain vivid chroma (${actualHct[1]})", actualHct[1] >= 40f)
                assertTrue("The selected item must retain high saturation (${actualHsl[1]})", actualHsl[1] >= 0.55f)
                assertTrue("The accent must not wash out to white (${actualHsl[2]})", actualHsl[2] < 0.8f)
                assertTrue(ColorUtils.calculateContrast(accents.dock, if (dark) Color.BLACK else Color.WHITE) >= 4.5)
            }
        }
    }

    @Test fun monetScoringPrefersVividSubjectOverLargerMutedBackground() {
        val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        // 75% muted grayish-blue background + 25% vivid coral accent subject
        bitmap.eraseColor(0xff6b7a8c.toInt())
        for (y in 0 until 20) {
            for (x in 0 until 20) {
                bitmap.setPixel(x, y, 0xffff3b5c.toInt())
            }
        }
        val actual = requireNotNull(wallpaperThemeAccent(bitmap))
        val targetHct = FloatArray(3).also { ColorUtils.colorToM3HCT(0xffff3b5c.toInt(), it) }
        val actualHct = FloatArray(3).also { ColorUtils.colorToM3HCT(actual, it) }
        val distance = kotlin.math.abs(targetHct[0] - actualHct[0])
        assertTrue("Expected vivid coral hue, got ${actualHct[0]} vs ${targetHct[0]}", minOf(distance, 360f - distance) < 12f)
        assertTrue("Expected balanced vivid chroma in [46, 68], got ${actualHct[1]}", actualHct[1] in 46f..68f)
        bitmap.recycle()
    }

    @Test fun monetSeedAvoidsOversaturationOnVividNeonWallpapers() {
        val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xffff0055.toInt())
        val seed = requireNotNull(wallpaperThemeAccent(bitmap))
        val hct = FloatArray(3).also { ColorUtils.colorToM3HCT(seed, it) }
        assertTrue("Seed chroma should be vivid yet controlled (${hct[1]})", hct[1] in 46f..68f)
        assertTrue("Seed tone should work on both light and dark surfaces (${hct[2]})", hct[2] in 50f..68f)
        bitmap.recycle()
    }

    @Test fun veryDarkWallpapersKeepTheirHueInsteadOfFallingBackToBlue() {
        for (seed in listOf(0xff2b1010.toInt(), 0xff0c2812.toInt(), 0xff20102b.toInt())) {
            val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(seed)
            val actual = requireNotNull(wallpaperThemeAccent(bitmap))
            val originalHct = FloatArray(3).also { ColorUtils.colorToM3HCT(seed, it) }
            val actualHct = FloatArray(3).also { ColorUtils.colorToM3HCT(actual, it) }
            val actualHsv = FloatArray(3).also { Color.colorToHSV(actual, it) }
            val distance = kotlin.math.abs(originalHct[0] - actualHct[0])
            assertTrue("CAM16 hue should stay stable (diff=$distance)", minOf(distance, 360f - distance) < 4f)
            assertTrue("Brightened dark wallpaper should be vivid (V=${actualHsv[2]})", actualHsv[2] >= 0.66f)
            bitmap.recycle()
        }
    }

    @Test fun neutralWallpaperLeavesTheDefaultAccentAvailable() {
        val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xff151515.toInt())
        assertNull(wallpaperThemeAccent(bitmap))
        bitmap.recycle()
    }

    @Test fun dockAccentsStayReadableOnBothBackgrounds() {
        for (seed in listOf(0xff2563eb.toInt(), 0xffb91c1c.toInt(), 0xff16a34a.toInt(), 0xffeab308.toInt())) {
            val darkBackground = 0xff151820.toInt()
            val lightBackground = 0xffeeeeee.toInt()
            val lightAccent = contrastingAccent(seed, darkBackground)
            val darkAccent = contrastingAccent(seed, lightBackground)
            assertTrue(ColorUtils.calculateLuminance(lightAccent) > ColorUtils.calculateLuminance(darkAccent))
            assertTrue(ColorUtils.calculateContrast(lightAccent, darkBackground) >= 4.5)
            assertTrue(ColorUtils.calculateContrast(darkAccent, lightBackground) >= 4.5)
        }
    }

    @Test fun defaultBlueWithoutWallpaperStaysPureSystemBlue() {
        val defaultBlue = 0xFF007AFF.toInt()
        for (bg in listOf(Color.WHITE, 0xFFF5F6F8.toInt(), 0xFFF1F1F3.toInt(), Color.BLACK, 0xFF151820.toInt())) {
            val resolved = contrastingAccent(defaultBlue, bg)
            val hsv = FloatArray(3).also { Color.colorToHSV(resolved, it) }
            assertTrue("Default blue hue should stay pure system blue (${hsv[0]})", hsv[0] in 205f..216f)
            assertTrue("Default blue saturation should stay crisp (${hsv[1]})", hsv[1] >= 0.85f)
            assertTrue("Default blue must remain readable on ${Integer.toHexString(bg)}", ColorUtils.calculateContrast(resolved, bg) >= 4.5)
        }
    }
}
