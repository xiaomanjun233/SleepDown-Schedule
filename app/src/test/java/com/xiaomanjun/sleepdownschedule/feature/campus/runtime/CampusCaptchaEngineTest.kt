package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import android.app.Application
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCaptchaPreprocess
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusLinearCaptchaModelSpec
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CampusCaptchaEngineTest {
    @Test
    fun linearCharWindowsIgnoreMarginXWhenSampling() {
        // FAFU-style geometry: 72×27, margin_x=22, pad=2, top=1, bottom=5, char_count=4.
        // piece = (72 - 22) / 8 = 6, window width = 16, sampled rows = 21.
        // Correct windows start at pad + c * 12 (= 2, 14, 26, 38).
        // The previous formula marginX/2 + c*12 - pad started 7px too far right (9, 21, 33, 45).
        val width = 72
        val height = 27
        val marginX = 22
        val pad = 2
        val top = 1
        val bottom = 5
        val charCount = 4
        val piece = (width - marginX) / (2 * charCount)
        val winW = 2 * piece + 2 * pad
        val rows = height - top - bottom
        val featCount = 1 + winW * rows

        val weights = FloatArray(2 * featCount)
        weights[featCount + 1] = 10f

        val pixels = IntArray(width * height) { 0xFF000000.toInt() }
        for (c in 0 until charCount) {
            val x = pad + c * 2 * piece
            pixels[top * width + x] = 0xFFFFFFFF.toInt()
        }

        val model = CampusLinearCaptchaModelSpec(
            name = "fafu_like",
            alphabet = "01",
            charCount = charCount,
            weightsDtype = "float32",
            weightsByteSize = weights.size * 4,
            preprocess = CampusCaptchaPreprocess(),
            marginX = marginX,
            pad = pad,
            top = top,
            bottom = bottom,
            weightsBase64 = encodeFloats(weights),
        )
        assertEquals("1111", CampusCaptchaEngine.solvePixels(model, pixels, width, height))
    }

    private fun encodeFloats(values: FloatArray): String {
        val buf = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        values.forEach { buf.putFloat(it) }
        return Base64.getEncoder().encodeToString(buf.array())
    }
}
