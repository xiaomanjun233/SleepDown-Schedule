package com.xiaomanjun.sleepdownschedule.feature.ai.files

import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.normalizedForRequest
import com.xiaomanjun.sleepdownschedule.feature.ai.model.toProviderConfig
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AiPdfRenderingTest {
    @Test fun undecodableImagesCannotFallBackToSendingTheOriginalBytes() {
        val invalid = AiImportFile(Uri.EMPTY, "term.png", "image/png", "not an image".toByteArray())
        assertThrows(IllegalArgumentException::class.java) { encodeAgentImageAttachment(invalid) }
    }

    @Test fun selectableTextUsesPagesOnAnImageOnlyEndpoint(): Unit = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = ByteArrayOutputStream()
        val document = PdfDocument()
        try {
            for (number in 1..2) {
                val page = document.startPage(PdfDocument.PageInfo.Builder(480, 320, number).create())
                val paint = Paint().apply { color = Color.BLACK; textSize = 12f }
                repeat(8) { row ->
                    page.canvas.drawText("Monday course teacher Friday classroom $number", 10f, 24f + 22f * row, paint)
                }
                document.finishPage(page)
            }
            document.writeTo(bytes)
        } finally {
            document.close()
        }
        val pdf = AiImportFile(Uri.EMPTY, "term.pdf", "application/pdf", bytes.toByteArray())
        val provider = AiImportSettings(AiProviderPresets.custom.copy(supportsVision = true,
            supportsFileUpload = true, baseUrl = "https://example.test/v1"), "").toProviderConfig().normalizedForRequest()
        assertFalse(canSendNativePdf(provider))
        assertNull(extractAiImportTextPreview(pdf))
        val result = DefaultScheduleFilePreprocessor(app).preprocess(pdf, provider) as PreprocessResult.Images
        assertEquals(listOf(0, 1), result.images.map { it.pageIndex })
        for (image in result.images) {
            assertEquals("image/jpeg", image.mimeType)
            val jpeg = Base64.decode(image.base64, Base64.DEFAULT)
            val bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
            assertTrue(bitmap.width > 0 && bitmap.height > 0)
            bitmap.recycle()
        }
        val batch = prepareAiImportBatch(app, listOf(pdf, pdf.copy(displayName = "term2.pdf")))
        assertTrue(batch.pdfs.isEmpty())
        assertEquals(2, batch.images.size)
        assertFalse(batch.text.contains("Monday"))
        AiMaterialWorkspace.fromFile(app, pdf).use { workspace ->
            val second = buildJsonObject { put("page", 2) }
            assertFalse(workspace.execute(ReadImportMaterialTool, second).text.contains("Monday"))
            assertEquals(1, workspace.execute(ViewImportDetailTool, second).image?.pageIndex)
        }
    }
}
