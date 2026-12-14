package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.*

import java.io.ByteArrayInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class AiImportFileLimitTest {
    @Test
    fun legacyPdfReaderKeepsTextAcrossCompressedStreams() {
        fun stream(text: String): ByteArray {
            val output = java.io.ByteArrayOutputStream()
            java.util.zip.DeflaterOutputStream(output).use { it.write("($text) Tj".toByteArray()) }
            return "stream\n".toByteArray() + output.toByteArray() + "\nendstream\n".toByteArray()
        }
        assertEquals("Monday\nFriday", extractPdfTextBestEffort(stream("Monday") + stream("Friday")))
    }

    @Test
    fun streamAtLimitIsReadWithoutTruncation() {
        val expected = ByteArray(32 * 1024) { (it % 251).toByte() }

        val actual = ByteArrayInputStream(expected).readBytesWithLimit(expected.size)

        assertArrayEquals(expected, actual)
    }

    @Test
    fun streamLargerThanLimitFailsBeforeAccumulatingTheWholeFile() {
        val limit = 8 * 1024
        val input = ByteArrayInputStream(ByteArray(limit + 1))

        try {
            input.readBytesWithLimit(limit)
            fail("Expected an oversized file to be rejected")
        } catch (error: IllegalArgumentException) {
            assertEquals("文件不能超过 20MB", error.message)
        }
    }
}
